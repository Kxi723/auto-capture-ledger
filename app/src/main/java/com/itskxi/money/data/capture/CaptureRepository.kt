package com.itskxi.money.data.capture

import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.looksLikeSecurityCode
import com.itskxi.money.domain.maskDigits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

/** Payment notifications kept on the phone for 30 days (docs/PLAN.md, section 7.2). */
class CaptureRepository(database: CaptureDatabase, private val clock: Clock) {
    private val dao = database.captureDao()
    private val mutex = Mutex()

    /** Newest first. */
    fun observe(): Flow<List<CaptureEntity>> = dao.observeAll()

    /**
     * Keeps a notification of a [PaymentApp]. Other apps, empty messages and repeats of the same message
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
            dao.insert(CaptureEntity(UUID.randomUUID().toString(), packageName, cleanTitle, cleanText, postedAt)) != -1L
        }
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
