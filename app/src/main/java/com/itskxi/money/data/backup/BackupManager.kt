package com.itskxi.money.data.backup

import androidx.room.withTransaction
import com.itskxi.money.data.capture.CaptureSettings
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a backup file holds, read from its manifest. */
data class BackupInfo(
    val createdAt: LocalDateTime,
    val accounts: Int,
    val transactions: Int,
    val covers: Int,
    /** Rules for automatic payments, or null when it has none of these settings. */
    val rules: Int? = null,
)

/** A backup file that has been read and checked, ready for [BackupManager.restore]. */
class ParsedBackup internal constructor(
    val info: BackupInfo,
    internal val data: BackupData,
    internal val covers: Map<String, ByteArray>,
    internal val autoAdd: JSONObject? = null,
)

/** The file is not a backup this app can read; nothing was changed. */
class InvalidBackupException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Writes and restores backups: one zip file holding `manifest.json`, `data.json` (every row of
 * every table, deleted ones included), `auto-add.json` (apps, rules and accounts for automatic payments) and the card photos under `covers/`.
 *
 * Restoring first reads and checks the whole file ([read]), then replaces the ledger in one
 * database transaction ([restore]), so a bad file never leaves a half-restored ledger.
 *
 * @param coversDir app-private folder of card photos (files/covers, see CoverStore).
 */
class BackupManager(
    private val database: MoneyDatabase,
    private val coversDir: File,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Starts the name of every backup this app makes. The test app has its own, see [prefixFor]. */
    private val prefix: String = PREFIX,
    /** Takes over the currencies of a backup that was restored. */
    private val useCurrencies: (CurrencyPair) -> Unit = {},
    /** What is set up for automatic payments, or null when nothing is. */
    private val autoAdd: () -> JSONObject? = { null },
    /** Takes over what a restored backup has set up for them. */
    private val useAutoAdd: (JSONObject) -> Unit = {},
) {
    private val dao = database.backupDao()

    /** Suggested file name for a backup made now, e.g. "backup-20261221-1530.zip". */
    fun fileName(): String = "$prefix${LocalDateTime.now(clock).format(FileStamp)}.zip"

    /** True for a file that this app named, not the other one that uses the same Drive folder. */
    fun isOwn(name: String): Boolean = name.removePrefix(OLD_START).let { it.startsWith(prefix) && it.getOrNull(prefix.length)?.isDigit() == true }

    /** True before the owner has added or restored anything. */
    suspend fun isEmpty(): Boolean = withContext(ioDispatcher) { dao.accounts().isEmpty() }

    /** Writes a complete backup of the ledger to [out] (the caller closes it). */
    suspend fun write(out: OutputStream): BackupInfo = withContext(ioDispatcher) {
        // One read transaction, so the snapshot is consistent even if an entry is saved meanwhile.
        val data = database.withTransaction {
            BackupData(dao.accounts(), dao.categories(), dao.persons(), dao.transactions(), dao.recurringRules(), dao.budgets(), Currencies.pair)
        }
        val coverFiles = data.accounts.mapNotNull { it.coverImagePath?.let(::File) }
            .filter { it.isFile && it.parentFile?.canonicalPath == coversDir.canonicalPath }
        val info = BackupInfo(LocalDateTime.now(clock), data.accounts.size, data.transactions.size, coverFiles.size)

        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(manifest(info).toString(2).toByteArray())
        zip.closeEntry()
        zip.putNextEntry(ZipEntry(DATA))
        zip.write(BackupCodec.encode(data).toString().toByteArray())
        zip.closeEntry()
        autoAdd()?.let {
            zip.putNextEntry(ZipEntry(AUTO_ADD))
            zip.write(it.toString().toByteArray())
            zip.closeEntry()
        }
        coverFiles.forEach { file ->
            zip.putNextEntry(ZipEntry(COVERS_PREFIX + file.name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
        info
    }

    /**
     * Reads and checks a backup without changing anything.
     *
     * @throws InvalidBackupException when [input] is not a readable backup of this app.
     */
    suspend fun read(input: InputStream): ParsedBackup = withContext(ioDispatcher) {
        var manifest: JSONObject? = null
        var data: BackupData? = null
        var autoAdd: JSONObject? = null
        val covers = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when {
                        entry.isDirectory -> Unit
                        entry.name == MANIFEST -> manifest = JSONObject(zip.readLimited(MAX_JSON_BYTES).decodeToString())
                        entry.name == DATA -> data = BackupCodec.decode(JSONObject(zip.readLimited(MAX_JSON_BYTES).decodeToString()))
                        // The ledger matters more: without them the rest can still be restored.
                        entry.name == AUTO_ADD -> autoAdd = zip.readLimited(MAX_JSON_BYTES).decodeToString().let { runCatching { JSONObject(it) }.getOrNull() }
                        entry.name.startsWith(COVERS_PREFIX) -> {
                            // Keep only the bare file name, so a crafted path cannot escape files/covers.
                            val name = entry.name.substringAfterLast('/')
                            if (SAFE_NAME.matches(name)) covers[name] = zip.readLimited(MAX_COVER_BYTES)
                        }
                    }
                }
            }
        } catch (e: JSONException) {
            throw InvalidBackupException("The backup data cannot be read", e)
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException("The backup data cannot be read", e)
        } catch (e: java.util.zip.ZipException) {
            throw InvalidBackupException("This is not a backup file", e)
        } catch (e: EOFException) {
            throw InvalidBackupException("The backup file is not complete", e)
        } catch (e: DateTimeException) {
            throw InvalidBackupException("The backup data cannot be read", e)
        } catch (e: NullPointerException) {
            // A date that every row has is missing.
            throw InvalidBackupException("The backup data cannot be read", e)
        }
        val m = manifest ?: throw InvalidBackupException("This is not a backup file")
        if (m.optString("format") != FORMAT) throw InvalidBackupException("This is not a backup file")
        if (m.optInt("formatVersion") > FORMAT_VERSION) {
            throw InvalidBackupException("This backup was made by a newer version of the app")
        }
        val d = data ?: throw InvalidBackupException("The backup has no data")
        val createdAt = runCatching { LocalDateTime.parse(m.getString("createdAt")) }
            .getOrElse { throw InvalidBackupException("The backup date cannot be read", it) }
        val rules = autoAdd?.let(CaptureSettings::ruleCount)
        ParsedBackup(BackupInfo(createdAt, d.accounts.size, d.transactions.size, covers.size, rules), d, covers, autoAdd.takeIf { rules != null })
    }

    /**
     * Replaces the whole ledger with [backup]. Card photos are written to [coversDir] and the
     * accounts are pointed at them.
     */
    suspend fun restore(backup: ParsedBackup) = withContext(ioDispatcher) {
        coversDir.mkdirs()
        val written = backup.covers.mapValues { (name, bytes) ->
            File(coversDir, name).also { it.writeBytes(bytes) }.absolutePath
        }
        val accounts = backup.data.accounts.map { account ->
            val name = account.coverImagePath?.substringAfterLast('/')?.substringAfterLast('\\')
            account.copy(coverImagePath = name?.let(written::get))
        }
        // Parents before children, so the category foreign key holds while inserting.
        val categories = backup.data.categories.sortedBy { if (it.parentId == null) 0 else 1 }
        database.withTransaction {
            dao.clearBudgets()
            dao.clearRecurringRules()
            dao.clearTransactions()
            dao.clearPersons()
            dao.clearCategories()
            dao.clearAccounts()
            dao.insertAccounts(accounts)
            dao.insertCategories(categories)
            dao.insertPersons(backup.data.persons)
            dao.insertTransactions(backup.data.transactions)
            dao.insertRecurringRules(backup.data.recurringRules)
            dao.insertBudgets(backup.data.budgets)
        }
        useCurrencies(backup.data.currencies)
        // They name accounts of the ledger that was just restored, and read amounts in its currencies.
        backup.autoAdd?.let { runCatching { useAutoAdd(it) } }
        // Remove photos no account uses any more (from the ledger that was replaced).
        val keep = accounts.mapNotNull { it.coverImagePath }.toSet()
        coversDir.listFiles()?.filter { it.absolutePath !in keep }?.forEach { it.delete() }
    }

    private fun manifest(info: BackupInfo) = JSONObject()
        .put("format", FORMAT)
        .put("formatVersion", FORMAT_VERSION)
        .put("schemaVersion", SCHEMA_VERSION)
        .put("createdAt", info.createdAt.toString())
        .put("accounts", info.accounts)
        .put("transactions", info.transactions)
        .put("covers", info.covers)

    private fun InputStream.readLimited(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > limit) throw InvalidBackupException("The backup file is too large")
        }
        return out.toByteArray()
    }

    companion object {
        const val MIME_TYPE = "application/zip"

        /** Every backup starts with it, also those of the test app. */
        const val PREFIX = "backup-"

        /** Stood before [PREFIX] until 2026-12-27; backups with it are still found, restored and cleared away. */
        private const val OLD_START = "money-"
        private const val TEST_PREFIX = "${PREFIX}dev-"

        fun prefixFor(packageName: String): String = if (packageName.endsWith(".dev")) TEST_PREFIX else PREFIX

        /** True for a backup of either app, whenever it was made. */
        fun isBackup(name: String): Boolean = name.removePrefix(OLD_START).startsWith(PREFIX)

        /** True for a backup that the test app made since it has a name of its own. */
        fun isFromTestApp(name: String): Boolean = name.removePrefix(OLD_START).startsWith(TEST_PREFIX)

        private const val FORMAT = "money-backup"
        private const val FORMAT_VERSION = 1

        /** Room schema version the data was written with. */
        private const val SCHEMA_VERSION = MoneyDatabase.VERSION
        private const val MANIFEST = "manifest.json"
        private const val DATA = "data.json"
        private const val AUTO_ADD = "auto-add.json"
        private const val COVERS_PREFIX = "covers/"
        private const val MAX_JSON_BYTES = 64 * 1024 * 1024
        private const val MAX_COVER_BYTES = 16 * 1024 * 1024
        private val SAFE_NAME = Regex("""[A-Za-z0-9._-]{1,128}""")
        private val FileStamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    }
}
