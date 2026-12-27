package com.itskxi.money.data.capture

import com.itskxi.money.data.db.TransactionDao
import com.itskxi.money.domain.TransactionStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Photos and recordings that the AI made entries from. The owner can look at or listen to them while the entry waits;
 * once it is confirmed they are deleted.
 *
 * @param directory a folder that no backup includes.
 */
class EvidenceStore(
    database: () -> CaptureDatabase,
    private val transactions: TransactionDao,
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val dao by lazy { database().evidenceDao() }
    private val lock = Mutex()

    /** What each waiting entry was made from, by entry. */
    fun observe(): Flow<Map<String, EvidenceEntity>> = dao.observeAll().map { rows -> rows.associateBy { it.entryId } }

    suspend fun of(entryId: String): EvidenceEntity? = dao.byEntry(entryId)

    /** Null when the file is gone. */
    fun file(evidence: EvidenceEntity): File? = evidence.fileName?.let { File(directory, it) }?.takeIf { it.isFile }

    /**
     * Keeps [bytes] for [entries], which share it.
     *
     * @param extension "jpg" or "aac".
     */
    suspend fun keep(bytes: ByteArray, extension: String, entries: List<EvidenceEntity>) = lock.withLock {
        val name = withContext(ioDispatcher) {
            try {
                directory.mkdirs()
                "${UUID.randomUUID()}.$extension".also { File(directory, it).writeBytes(bytes) }
            } catch (_: IOException) {
                // Without room for it the words are kept alone.
                null
            }
        }
        entries.forEach { dao.insert(it.copy(fileName = name)) }
    }

    /** The owner set when it was paid. */
    suspend fun timeIsSet(entryId: String) = dao.timeIsSet(entryId)

    /** The entry was confirmed: nothing has to be proved any more. */
    suspend fun drop(entryId: String) = lock.withLock {
        dao.delete(entryId)
        deleteUnused()
    }

    /** Drops what belongs to entries that are confirmed or deleted by now. Run when the app starts, so Undo still works before. */
    suspend fun clean() = lock.withLock {
        dao.all().forEach { if (transactions.byId(it.entryId)?.status != TransactionStatus.PENDING) dao.delete(it.entryId) }
        deleteUnused()
    }

    private suspend fun deleteUnused() {
        val used = dao.all().mapNotNull { it.fileName }.toSet()
        withContext(ioDispatcher) { directory.listFiles()?.forEach { if (it.name !in used) it.delete() } }
    }
}
