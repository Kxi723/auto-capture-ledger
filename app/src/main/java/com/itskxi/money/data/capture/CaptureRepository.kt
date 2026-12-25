package com.itskxi.money.data.capture

import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.PaymentNotice
import com.itskxi.money.domain.looksLikeSecurityCode
import com.itskxi.money.domain.maskDigits
import com.itskxi.money.domain.readPaymentNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Payment notifications kept on the phone for 30 days (docs/PLAN.md, section 7.2). */
class CaptureRepository(database: CaptureDatabase, private val recorder: PaymentRecorder, private val clock: Clock) {
    private val dao = database.captureDao()
    private val mutex = Mutex()

    /** Newest first. */
    fun observe(): Flow<List<CaptureEntity>> = dao.observeAll()

    /**
     * Keeps a notification of a [PaymentApp], and records the payment when it can be read. Other apps, empty messages and repeats of the same message
     * are dropped. When a one-time code may be in it, no digit of the message is stored.
     *
     * @return true when it was kept.
     */
    suspend fun capture(packageName: String, title: String, text: String, postedAt: LocalDateTime): Boolean {
        if (PaymentApp.of(packageName) == null) return false
        val secret = looksLikeSecurityCode(title) || looksLikeSecurityCode(text)
        val cleanTitle = title.trim().let { if (secret) maskDigits(it) else it }
        val cleanText = text.trim().let { if (secret) maskDigits(it) else it }
        if (cleanTitle.isEmpty() && cleanText.isEmpty()) return false
        // One at a time, or two copies arriving together would both look new.
        return mutex.withLock {
            deleteOld()
            if (dao.existsSince(packageName, cleanTitle, cleanText, postedAt.minusMinutes(REPEAT_MINUTES))) return@withLock false
            val capture = CaptureEntity(UUID.randomUUID().toString(), packageName, cleanTitle, cleanText, postedAt)
            dao.insert(capture)
            record(capture)
            true
        }
    }

    /**
     * Records the payment of a kept notification, e.g. once its account was chosen.
     *
     * @return null when the notification is gone or is not a payment that can be read.
     */
    suspend fun record(id: String): RecordResult? = mutex.withLock { dao.byId(id)?.let { record(it) } }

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

    /** Removes what is older than [KEEP_DAYS] days. */
    suspend fun deleteOld() {
        dao.deleteBefore(LocalDateTime.now(clock).minusDays(KEEP_DAYS))
    }

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun clear() = dao.clear()

    companion object {
        const val KEEP_DAYS = 30L
        private const val REPEAT_MINUTES = 2L
    }
}

/** What this notification says, or null when it is not a payment that can be read. */
fun CaptureEntity.notice(): PaymentNotice? = PaymentApp.of(packageName)?.let { readPaymentNotice(it, title, text) }

/** What paid: a card, or the eWallet itself. */
val PaymentNotice.source: PaymentSource get() = card?.let(PaymentSource::card) ?: PaymentSource.Tng
