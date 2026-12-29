package com.itskxi.money.data.capture

import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.NoticeReading
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.PaymentNotice
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.readNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Payments read from notifications, kept on the phone for 30 days so none is recorded twice and those without
 * an account can wait for one (docs/PLAN.md, section 7.2). What has an amount but fits no rule is kept for a week,
 * so the owner can make a rule from it.
 */
class CaptureRepository(
    database: CaptureDatabase,
    private val recorder: PaymentRecorder,
    private val transactions: TransactionRepository,
    private val ruleStore: PaymentRuleStore,
    private val clock: Clock,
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
        val app = PaymentApp.of(capture.packageName) ?: return NoticeReading.Nothing
        return readNotice(app, capture.title, capture.text, ruleStore.rules.value, recorder.accounts::isOwner)
    }

    /** The notification that entry [entryId] was made from, while it is still kept. */
    suspend fun ofEntry(entryId: String): CaptureEntity? = dao.byEntry(entryId)

    /**
     * Records the payment a notification tells about. Offers without an amount, messages with one-time codes, what a
     * rule ignores, and repeats of the same message are dropped without being stored.
     *
     * @return true when it was a new payment.
     */
    suspend fun capture(packageName: String, title: String, text: String, postedAt: LocalDateTime): Boolean {
        val capture = CaptureEntity(UUID.randomUUID().toString(), packageName, title.trim(), text.trim(), postedAt)
        // One at a time, or two copies arriving together would both look new.
        return mutex.withLock {
            when (read(capture)) {
                is NoticeReading.Payment -> {
                    deleteOld()
                    if (dao.existsSince(packageName, capture.title, capture.text, postedAt.minusSeconds(REPEAT_SECONDS))) return@withLock false
                    recordWaitingNow(null)
                    dao.insert(capture)
                    record(capture)
                    true
                }
                NoticeReading.Unread -> {
                    deleteOld()
                    unread.deleteSame(packageName, capture.title, capture.text)
                    unread.insert(UnreadEntity(capture.id, packageName, capture.title, capture.text, postedAt))
                    false
                }
                NoticeReading.Ignored, NoticeReading.Nothing -> false
            }
        }
    }

    /**
     * Records the payments of [source], or of every source, that had no account when they came and have one now:
     * the owner chose it, added one with a fitting name, or restored a backup.
     *
     * @return how many entries were added.
     */
    suspend fun recordWaiting(source: PaymentSource? = null): Int = mutex.withLock { recordWaitingNow(source) }

    private suspend fun recordWaitingNow(source: PaymentSource?): Int = dao.waiting()
        .filter { row -> notice(row)?.let { source == null || it.source.key == source.key } == true }
        .count { record(it) is RecordResult.Added }

    private suspend fun record(capture: CaptureEntity): RecordResult? {
        val notice = notice(capture) ?: return null
        val payment = CapturedPayment(
            id = "capture-${capture.id}",
            kind = notice.kind,
            amountSen = notice.amountSen,
            person = notice.person,
            source = notice.source,
            at = capture.postedAt.truncatedTo(ChronoUnit.MINUTES),
            entrySource = EntrySource.NOTIFICATION,
            outcome = notice.outcome,
        )
        val result = recorder.record(payment, taken = dao.entryIds().toSet())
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

    /** Changes a built-in rule, or puts it back with null; see [saveRule]. */
    suspend fun changeBuiltIn(rule: BuiltInRule, outcome: RuleOutcome?, entryId: String? = null): Int = change(entryId) { ruleStore.change(rule, outcome) }

    /** Entries it made stay as they are. */
    fun deleteRule(id: String) = ruleStore.delete(id)

    private suspend fun change(entryId: String?, save: () -> Unit): Int = mutex.withLock {
        save()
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

    /** Only an entry made from a notification, never one the owner typed or confirmed. */
    private suspend fun remake(entryId: String) {
        val capture = dao.byEntry(entryId) ?: return
        val entry = transactions.byId(entryId) ?: return
        if (entryId != "capture-${capture.id}" || entry.status != TransactionStatus.PENDING) return
        transactions.delete(entryId)
        if (notice(capture) == null) {
            dao.delete(capture.id)
            return
        }
        // It found another entry for the same payment, or was made again under the same id.
        if (record(capture) == RecordResult.NoAccount) transactions.restore(entryId)
    }

    /** Removes what is older than [KEEP_DAYS] days, unread ones older than [UNREAD_DAYS], and what no rule takes for a payment any more. */
    suspend fun deleteOld() {
        val now = LocalDateTime.now(clock)
        dao.deleteBefore(now.minusDays(KEEP_DAYS))
        unread.deleteBefore(now.minusDays(UNREAD_DAYS))
        dao.waiting().filter { notice(it) == null }.forEach { dao.delete(it.id) }
    }

    companion object {
        const val KEEP_DAYS = 30L
        const val UNREAD_DAYS = 7L

        /** Longer apart, equal messages are two payments. Taking one for a repeat would lose it; the other way round the owner sees both. */
        private const val REPEAT_SECONDS = 20L
    }
}

/** What paid: a card, or the eWallet itself. */
val PaymentNotice.source: PaymentSource get() = card?.let(PaymentSource::card) ?: PaymentSource.Tng
