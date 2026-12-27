package com.itskxi.money.data.capture

import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.PaymentNotice
import com.itskxi.money.domain.readPaymentNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Payments read from notifications, kept on the phone for 30 days so none is recorded twice and those without
 * an account can wait for one (docs/PLAN.md, section 7.2).
 */
class CaptureRepository(database: CaptureDatabase, private val recorder: PaymentRecorder, private val clock: Clock) {
    private val dao = database.captureDao()
    private val mutex = Mutex()

    /** Newest first. */
    fun observe(): Flow<List<CaptureEntity>> = dao.observeAll()

    /**
     * Records the payment a notification tells about. Everything that is not a payment, such as offers and
     * messages with one-time codes, and repeats of the same message are dropped without being stored.
     *
     * @return true when it was a new payment.
     */
    suspend fun capture(packageName: String, title: String, text: String, postedAt: LocalDateTime): Boolean {
        val capture = CaptureEntity(UUID.randomUUID().toString(), packageName, title.trim(), text.trim(), postedAt)
        if (capture.notice() == null) return false
        // One at a time, or two copies arriving together would both look new.
        return mutex.withLock {
            deleteOld()
            if (dao.existsSince(packageName, capture.title, capture.text, postedAt.minusSeconds(REPEAT_SECONDS))) return@withLock false
            recordWaitingNow(null)
            dao.insert(capture)
            record(capture)
            true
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
        .filter { row -> row.notice()?.let { source == null || it.source.key == source.key } == true }
        .count { record(it) is RecordResult.Added }

    private suspend fun record(capture: CaptureEntity): RecordResult? {
        val notice = capture.notice() ?: return null
        val payment = CapturedPayment(
            id = "capture-${capture.id}",
            kind = notice.kind,
            amountSen = notice.amountSen,
            person = notice.person,
            source = notice.source,
            at = capture.postedAt.truncatedTo(ChronoUnit.MINUTES),
            entrySource = EntrySource.NOTIFICATION,
        )
        val result = recorder.record(payment, taken = dao.entryIds().toSet())
        when (result) {
            is RecordResult.Added -> dao.setEntry(capture.id, result.entryId)
            is RecordResult.AlreadyThere -> dao.setEntry(capture.id, result.entryId)
            RecordResult.NoAccount -> Unit
        }
        return result
    }

    /** Removes what is older than [KEEP_DAYS] days, and offers that earlier versions kept. */
    suspend fun deleteOld() {
        dao.deleteBefore(LocalDateTime.now(clock).minusDays(KEEP_DAYS))
        dao.waiting().filter { it.notice() == null }.forEach { dao.delete(it.id) }
    }

    companion object {
        const val KEEP_DAYS = 30L

        /** Longer apart, equal messages are two payments. Taking one for a repeat would lose it; the other way round the owner sees both. */
        private const val REPEAT_SECONDS = 20L
    }
}

/** What this notification says, or null when it is not a payment that can be read. */
fun CaptureEntity.notice(): PaymentNotice? = PaymentApp.of(packageName)?.let { readPaymentNotice(it, title, text) }

/** What paid: a card, or the eWallet itself. */
val PaymentNotice.source: PaymentSource get() = card?.let(PaymentSource::card) ?: PaymentSource.Tng
