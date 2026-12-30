package com.itskxi.money.data.capture

import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.domain.NoticeReading
import com.itskxi.money.domain.PaymentKind
import com.itskxi.money.domain.PaymentNotice
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.noticeAmount
import com.itskxi.money.domain.readNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Payments read from notifications, kept on the phone for 30 days so none is recorded twice and those without
 * an account can wait for one (docs/PLAN.md, section 7.2). Of the apps the owner chose, what fits no rule is kept for a
 * week, so a rule can be made from it.
 */
class CaptureRepository(
    database: CaptureDatabase,
    private val recorder: PaymentRecorder,
    private val transactions: TransactionRepository,
    private val ruleStore: PaymentRuleStore,
    private val apps: CaptureApps,
    private val clock: Clock,
    private val shops: ShopMemory? = null,
    /** A payment was just made, and [entryId] waits to be confirmed. `person` is who was paid or sent the money. */
    private val onPayment: (entryId: String, person: String?) -> Unit = { _, _ -> },
) {
    private val dao = database.captureDao()
    private val unread = database.unreadDao()
    private val mutex = Mutex()

    val rules: StateFlow<PaymentRules> = ruleStore.rules

    /** Newest first. */
    fun observe(): Flow<List<CaptureEntity>> = dao.observeAll()

    /** Notifications no rule fits, newest first. */
    fun observeUnread(): Flow<List<UnreadEntity>> = unread.observeAll()

    /** What this notification says, or null when it is no payment. */
    fun notice(capture: CaptureEntity): PaymentNotice? = (read(capture) as? NoticeReading.Payment)?.notice

    fun read(capture: CaptureEntity): NoticeReading {
        if (!apps.reads(capture.packageName)) return NoticeReading.Nothing
        return readNotice(capture.packageName, capture.title, capture.text, ruleStore.rules.value, recorder.accounts::isOwner)
    }

    /** What paid: the app, or the card its rule reads. */
    fun source(capture: CaptureEntity, notice: PaymentNotice): PaymentSource =
        PaymentSource.app(apps.of(capture.packageName) ?: CaptureApp(capture.packageName, capture.packageName), notice.card)

    /** The notification that entry [entryId] was made from, while it is still kept. */
    suspend fun ofEntry(entryId: String): CaptureEntity? = maker(entryId) ?: dao.ofEntry(entryId).firstOrNull()

    private suspend fun maker(entryId: String) = if (entryId.startsWith(ENTRY_PREFIX)) dao.byId(entryId.removePrefix(ENTRY_PREFIX)) else null

    /**
     * Records the payment a notification tells about. Apps the owner did not choose, messages with one-time codes, what a
     * rule ignores, and repeats of the same message are dropped without being stored.
     *
     * @return true when it was a new payment.
     */
    suspend fun capture(packageName: String, title: String, text: String, postedAt: LocalDateTime): Boolean {
        val capture = CaptureEntity(UUID.randomUUID().toString(), packageName, title.trim(), text.trim(), postedAt)
        // One at a time, or two copies arriving together would both look new.
        return mutex.withLock {
            when (val reading = read(capture)) {
                is NoticeReading.Payment -> {
                    deleteOldNow()
                    if (dao.existsSince(packageName, capture.title, capture.text, postedAt.minusSeconds(REPEAT_SECONDS))) return@withLock false
                    recordWaitingNow(null)
                    learnShopsNow()
                    dao.insert(capture)
                    (record(capture) as? RecordResult.Added)?.let { onPayment(it.entryId, reading.notice.person) }
                    true
                }
                NoticeReading.Unread -> {
                    deleteOldNow()
                    keepUnread(capture)
                    false
                }
                NoticeReading.Ignored, NoticeReading.Nothing -> false
            }
        }
    }

    private suspend fun keepUnread(capture: CaptureEntity) = with(capture) {
        // Equal messages with an amount can be two payments; news is shown once.
        val since = if (noticeAmount(title, text) != null) postedAt.minusSeconds(REPEAT_SECONDS) else postedAt.minusDays(UNREAD_DAYS)
        unread.deleteSame(packageName, title, text, since)
        unread.insert(UnreadEntity(id, packageName, title, text, postedAt))
        unread.keepNewest(UNREAD_MAX)
    }

    /**
     * Records the payments of [source], or of every source, that had no account when they came and have one now:
     * the owner chose it, added one with a fitting name, or restored a backup.
     *
     * @return how many entries were added.
     */
    suspend fun recordWaiting(source: PaymentSource? = null): Int = mutex.withLock { recordWaitingNow(source) }

    private suspend fun recordWaitingNow(source: PaymentSource?): Int = dao.waiting()
        .filter { row -> notice(row)?.let { source == null || source(row, it).key == source.key } == true }
        .count { record(it) is RecordResult.Added }

    private suspend fun record(capture: CaptureEntity): RecordResult? {
        val notice = notice(capture) ?: return null
        val payment = CapturedPayment(
            id = ENTRY_PREFIX + capture.id,
            kind = notice.kind,
            amountSen = notice.amountSen,
            person = notice.person,
            source = source(capture, notice),
            at = capture.postedAt.truncatedTo(ChronoUnit.MINUTES),
            outcome = notice.outcome,
            currency = notice.currency,
            shopCategoryId = if (notice.kind == PaymentKind.PAID) shops?.categoryOf(notice.person) else null,
        )
        val result = recorder.record(payment, taken = dao.entryIdsOf(capture.packageName).toSet(), heardElsewhere = dao.entryIdsOfOthers(capture.packageName).toSet())
        when (result) {
            is RecordResult.Added -> dao.setEntry(capture.id, result.entryId)
            is RecordResult.AlreadyThere -> dao.setEntry(capture.id, result.entryId)
            RecordResult.NoAccount -> Unit
        }
        return result
    }

    /**
     * Saves a rule of the owner and adds what it can read now among the notifications no rule fitted.
     *
     * @param entryId entry the rule was made from. While it waits to be confirmed it is made again by the rule.
     * @return how many entries were added.
     */
    suspend fun saveRule(rule: PaymentRule, entryId: String? = null): Int = change(entryId) { ruleStore.save(rule) }

    /** Lets a rule count before the others from now on. */
    suspend fun putRuleFirst(id: String): Int = change(null) { ruleStore.putFirst(id) }

    /** Adds what the rules of a restored backup can read now. */
    suspend fun rulesReplaced(): Int = change(null) {}

    /**
     * Apps that may be missing payments: they have a rule for payments, but their last [MISSING] notifications with an
     * amount fitted none, as when an app words them differently since an update.
     */
    suspend fun appsMissingPayments(): List<CaptureApp> = mutex.withLock {
        val unread = unread.all()
        val rules = ruleStore.rules.value.own
        apps.chosen.value.filter { app ->
            if (rules.none { it.packageName == app.packageName && it.outcome.result != RuleResult.IGNORE }) return@filter false
            val last = dao.lastOf(app.packageName)
            unread.count { it.packageName == app.packageName && (last == null || it.postedAt > last) && noticeAmount(it.title, it.text) != null } >= MISSING
        }
    }

    /** Forgets what no rule fitted. */
    suspend fun clearUnread() = mutex.withLock { unread.clear() }

    /** Stops reading an app: its rules and its unread notifications go, its entries stay. */
    suspend fun removeApp(packageName: String) = mutex.withLock {
        learnShopsNow()
        apps.remove(packageName)
        ruleStore.deleteOf(packageName)
        unread.deleteOf(packageName)
    }

    /** Entries it made stay as they are. */
    suspend fun deleteRule(id: String) = mutex.withLock {
        learnShopsNow()
        ruleStore.delete(id)
        sortWaitingNow()
        recordWaitingNow(null)
    }

    private suspend fun change(entryId: String?, save: () -> Unit): Int = mutex.withLock {
        // By the rules as they were, and by the new ones, which may point out more shops.
        learnShopsNow()
        save()
        learnShopsNow()
        sortWaitingNow()
        entryId?.let { remake(it) }
        var added = 0
        for (row in unread.all()) {
            val capture = CaptureEntity(row.id, row.packageName, row.title, row.text, row.postedAt)
            val reading = read(capture)
            if (reading == NoticeReading.Unread) continue
            if (reading is NoticeReading.Payment) {
                dao.insert(capture)
                if (record(capture) is RecordResult.Added) added++
            }
            unread.delete(row.id)
        }
        added + recordWaitingNow(null)
    }

    /**
     * Only an entry made from a notification, never one the owner typed or confirmed. Another app may have told of the
     * same payment; when this notification no longer stands for it, that one does.
     */
    private suspend fun remake(entryId: String) {
        val capture = maker(entryId) ?: return
        val entry = transactions.byId(entryId) ?: return
        if (entry.status != TransactionStatus.PENDING) return
        val others = dao.ofEntry(entryId).filter { it.id != capture.id }
        transactions.delete(entryId)
        others.forEach { dao.setEntry(it.id, null) }
        if (notice(capture) == null) {
            dao.delete(capture.id)
            others.forEach { record(it) }
            return
        }
        // The others still tell of the same payment, whatever the rule made of it, so they must not add it again.
        val now = when (val result = record(capture)) {
            is RecordResult.Added -> result.entryId
            is RecordResult.AlreadyThere -> result.entryId
            RecordResult.NoAccount, null -> {
                transactions.restore(entryId)
                entryId
            }
        }
        others.forEach { dao.setEntry(it.id, now) }
    }

    /** Removes what is older than [KEEP_DAYS] days and unread ones older than [UNREAD_DAYS]. A waiting payment whose rule is gone is unread again. */
    suspend fun deleteOld() = mutex.withLock { deleteOldNow() }

    private suspend fun deleteOldNow() {
        val now = LocalDateTime.now(clock)
        // While the notifications still tell which shop an entry was for.
        val oldest = now.minusDays(KEEP_DAYS)
        if (dao.hasBefore(oldest)) learnShopsNow()
        dao.deleteBefore(oldest)
        unread.deleteBefore(now.minusDays(UNREAD_DAYS))
        sortWaitingNow()
    }

    /** The categories the owner confirmed, also those they changed since; the newest payment of a shop counts. */
    private suspend fun learnShopsNow() {
        if (shops == null) return
        val learned = mutableListOf<Pair<String, String>>()
        val recorded = dao.recorded()
        val entries = transactions.byIds(recorded.mapNotNull { it.entryId }).associateBy { it.id }
        for (capture in recorded) {
            val entry = entries[capture.entryId] ?: continue
            val category = entry.categoryId?.takeIf { entry.type == TransactionType.EXPENSE && entry.status == TransactionStatus.CONFIRMED && entry.deletedAt == null }
            // "Other" is where payments go that nobody sorted.
            if (category == null || category == OTHER) continue
            notice(capture)?.takeIf { it.kind == PaymentKind.PAID }?.person?.let { learned += it to category }
        }
        shops.learn(learned)
    }

    /** The newest notification that [rule] reads, to show it with. */
    suspend fun sampleOf(rule: PaymentRule): CaptureEntity? =
        observe().first().firstOrNull { ruleStore.rules.value.ownFor(it.packageName, it.title, it.text)?.id == rule.id }

    /** What waits for an account although its rule is gone becomes unread again. When it is too old for that list, it waits on for another rule. */
    private suspend fun sortWaitingNow() {
        val newest = LocalDateTime.now(clock).minusDays(UNREAD_DAYS)
        for (capture in dao.waiting()) {
            val reading = read(capture)
            if (reading is NoticeReading.Payment) continue
            if (reading == NoticeReading.Unread) {
                if (capture.postedAt < newest) continue
                keepUnread(capture)
            }
            dao.delete(capture.id)
        }
    }

    companion object {
        const val KEEP_DAYS = 30L
        const val UNREAD_DAYS = 7L

        /** An entry made from a notification is named after it. */
        private const val ENTRY_PREFIX = "capture-"

        private const val OTHER = "expense.other"
        private const val MISSING = 3

        /** A chatty app must not fill the phone. */
        private const val UNREAD_MAX = 200

        /** Longer apart, equal messages are two payments. Taking one for a repeat would lose it; the other way round the owner sees both. */
        private const val REPEAT_SECONDS = 20L
    }
}
