package com.itskxi.money.data.update

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.Signature
import androidx.core.content.edit
import com.itskxi.money.data.update.UpdateState.Phase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDate
import java.util.zip.GZIPInputStream

/** A version offered on the updates branch. */
data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    /** What is new, in a few words; may be empty. */
    val notes: String,
    /** Name of the gzipped app beside the version file. */
    val file: String,
    /** Size of [file], for the progress. */
    val fileBytes: Long,
    /** SHA-256 of the unpacked app, in small letters. */
    val sha256: String,
)

/** @property update a newer version than the installed one, or null. */
data class UpdateState(val update: AppUpdate? = null, val phase: Phase = Phase.Idle, val progress: Float = 0f) {
    enum class Phase { Idle, Checking, Downloading }
}

enum class CheckResult { Found, UpToDate, Failed }

/**
 * Reads the version file; null when it is anything else, such as the web page a site shows for a missing file.
 * Only a plain file name is taken from it, so it can never point to another address or folder.
 */
fun parseUpdate(text: String): AppUpdate? = try {
    with(JSONObject(text)) {
        AppUpdate(
            versionCode = getLong("versionCode"),
            versionName = getString("versionName").trim().take(30),
            notes = optString("notes").trim().take(300),
            file = getString("file"),
            fileBytes = getLong("fileBytes"),
            sha256 = getString("sha256"),
        ).takeIf { it.versionCode > 0 && it.versionName.isNotEmpty() && it.fileBytes in 1..MAX_BYTES && FILE.matches(it.file) && SHA256.matches(it.sha256) }
    }
} catch (_: JSONException) {
    null
}

/**
 * Looks once a day for a newer version of this app in its public repository, and fetches it when asked. The request
 * carries nothing about the owner or the ledger. Android asks before it installs, and takes only an app signed with
 * the same key.
 *
 * @param directory downloads go here; emptied when they are no longer needed.
 * @param open the file of that name on the site; throws without a network.
 * @param isGenuine whether a downloaded file really is this app in that version.
 */
class AppUpdater(
    private val prefs: SharedPreferences,
    private val clock: Clock,
    private val directory: File,
    private val packageName: String,
    private val installedCode: Long,
    private val open: (name: String) -> InputStream,
    private val isGenuine: (File, AppUpdate) -> Boolean,
) {
    private val mutable = MutableStateFlow(UpdateState(prefs.getString(KEY_FOUND, null)?.let(::parseUpdate)?.takeIf { it.versionCode > installedCode }))
    private val busy = Mutex()

    val state: StateFlow<UpdateState> = mutable.asStateFlow()

    /** @param force also when it was done today already. Failing keeps what was known. */
    suspend fun check(force: Boolean = false): CheckResult {
        val known = if (state.value.update != null) CheckResult.Found else CheckResult.UpToDate
        val today = LocalDate.now(clock).toString()
        if (!force && prefs.getString(KEY_CHECKED_ON, null) == today || !busy.tryLock()) return known
        try {
            mutable.update { it.copy(phase = Phase.Checking) }
            val text = withContext(Dispatchers.IO) { open("$packageName.json").use { it.readUpTo(MAX_INFO_BYTES).decodeToString() } }
            val found = parseUpdate(text) ?: return CheckResult.Failed
            val newer = found.takeIf { it.versionCode > installedCode }
            prefs.edit {
                putString(KEY_CHECKED_ON, today)
                if (newer != null) putString(KEY_FOUND, text) else remove(KEY_FOUND)
            }
            mutable.update { it.copy(update = newer) }
            if (newer == null) withContext(Dispatchers.IO) { directory.deleteRecursively() }
            return if (newer != null) CheckResult.Found else CheckResult.UpToDate
        } catch (_: IOException) {
            return CheckResult.Failed
        } finally {
            mutable.update { it.copy(phase = Phase.Idle) }
            busy.unlock()
        }
    }

    /** The newer version as a file ready to install, fetched unless it is here already; null when that failed. */
    suspend fun download(): File? {
        val update = state.value.update ?: return null
        if (!busy.tryLock()) return null
        try {
            mutable.update { it.copy(phase = Phase.Downloading, progress = 0f) }
            return withContext(Dispatchers.IO) { fetch(update) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } finally {
            mutable.update { it.copy(phase = Phase.Idle, progress = 0f) }
            busy.unlock()
        }
    }

    private fun fetch(update: AppUpdate): File? {
        val app = File(directory, "${update.versionCode}.apk")
        if (app.isFile && sha256Of(app.inputStream()) == update.sha256 && isGenuine(app, update)) return app
        directory.deleteRecursively()
        directory.mkdirs()
        val part = File(directory, "download.apk")
        try {
            val packed = Counting(open(update.file)) { read ->
                // A hundred steps are enough for a bar.
                val percent = (read * 100 / update.fileBytes).coerceAtMost(100) / 100f
                mutable.update { if (it.progress == percent) it else it.copy(progress = percent) }
            }
            GZIPInputStream(packed, BUFFER).use { from ->
                part.outputStream().use { to ->
                    val buffer = ByteArray(BUFFER)
                    var total = 0L
                    while (true) {
                        val count = from.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) throw IOException("The download is too large")
                        to.write(buffer, 0, count)
                    }
                }
            }
            if (sha256Of(part.inputStream()) != update.sha256 || !isGenuine(part, update)) return null
            return app.takeIf { part.renameTo(it) }
        } finally {
            part.delete()
        }
    }

    companion object {
        private const val FILE_NAME = "app_update"
        private const val KEY_CHECKED_ON = "checked_on"
        private const val KEY_FOUND = "found"

        /** Folder in the cache; res/xml/file_paths.xml lets the installer read it. */
        private const val DIRECTORY = "updates"

        fun create(context: Context, clock: Clock = Clock.systemDefaultZone()): AppUpdater {
            val app = context.applicationContext
            return AppUpdater(
                prefs = app.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE),
                clock = clock,
                directory = File(app.cacheDir, DIRECTORY),
                packageName = app.packageName,
                installedCode = app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode,
                open = ::openOnSite,
                isGenuine = { file, update -> isThisApp(app, file, update) },
            )
        }
    }
}

/** Same package, the promised version, and the key that signed the installed app. Android checks the key again. */
private fun isThisApp(context: Context, file: File, update: AppUpdate): Boolean {
    val packages = context.packageManager
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val info = packages.getPackageArchiveInfo(file.path, flags) ?: return false
    val own = packages.getPackageInfo(context.packageName, flags)
    fun signers(from: Array<Signature>?) = from.orEmpty().toSet()
    val expected = signers(own.signingInfo?.apkContentsSigners)
    return info.packageName == context.packageName && info.longVersionCode == update.versionCode &&
        expected.isNotEmpty() && signers(info.signingInfo?.apkContentsSigners) == expected
}

private fun openOnSite(name: String): InputStream {
    val connection = URL(SITE + name).openConnection() as HttpURLConnection
    connection.connectTimeout = TIMEOUT_MILLIS
    connection.readTimeout = TIMEOUT_MILLIS
    // The default would name the phone model.
    connection.setRequestProperty("User-Agent", "Android")
    connection.setRequestProperty("Accept-Encoding", "identity")
    connection.useCaches = false
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Answer ${connection.responseCode}")
        return object : FilterInputStream(connection.inputStream) {
            override fun close() {
                super.close()
                connection.disconnect()
            }
        }
    } catch (e: IOException) {
        connection.disconnect()
        throw e
    }
}

/** Tells [onRead] how many bytes have passed. */
private class Counting(from: InputStream, private val onRead: (Long) -> Unit) : FilterInputStream(from) {
    private var total = 0L

    override fun read(): Int = super.read().also { if (it >= 0) onRead(++total) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
        if (it > 0) {
            total += it
            onRead(total)
        }
    }
}

private fun InputStream.readUpTo(limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var length = 0
    while (length < limit) {
        val count = read(buffer, length, limit - length)
        if (count < 0) break
        length += count
    }
    return buffer.copyOf(length)
}

private fun sha256Of(stream: InputStream): String = stream.use {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(BUFFER)
    while (true) {
        val count = it.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

/** The branch that holds only app files; tools/push-update.ps1 fills it. */
private const val SITE = "https://raw.githubusercontent.com/Kxi723/auto-capture-ledger/updates/"
private const val TIMEOUT_MILLIS = 15_000
private const val BUFFER = 64 * 1024
private const val MAX_INFO_BYTES = 16 * 1024
private const val MAX_BYTES = 200L * 1024 * 1024
private val FILE = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
private val SHA256 = Regex("[0-9a-f]{64}")
