package com.itskxi.money.data.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID

/** A backup file in the owner's Drive. */
data class DriveFile(val id: String, val name: String, val createdAt: Instant, val sizeBytes: Long)

/** The Drive API answered with an error; [code] is the HTTP status (401 means the token expired). */
class DriveHttpException(val code: Int, message: String) : IOException(message)

/** The few Drive operations backups need. Fake it in tests. */
interface DriveFiles {
    /** Id of the backup folder, created on first use. */
    suspend fun folderId(token: String): String
    suspend fun upload(token: String, folderId: String, name: String, mimeType: String, bytes: ByteArray): DriveFile
    /** Files in the folder, newest first. */
    suspend fun list(token: String, folderId: String): List<DriveFile>
    suspend fun download(token: String, fileId: String): ByteArray
    suspend fun delete(token: String, fileId: String)
}

/**
 * [DriveFiles] over the Drive v3 REST API with plain HTTPS. With the `drive.file` scope it only
 * ever sees the folder and files this app created.
 */
class DriveRestClient(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : DriveFiles {

    override suspend fun folderId(token: String): String = withContext(ioDispatcher) {
        val query = "mimeType='$FOLDER_MIME' and name='$FOLDER_NAME' and trashed=false"
        val found = JSONObject(request(token, "GET", "$API/files?q=${enc(query)}&spaces=drive&fields=files(id)"))
            .getJSONArray("files")
        if (found.length() > 0) return@withContext found.getJSONObject(0).getString("id")
        val body = JSONObject().put("name", FOLDER_NAME).put("mimeType", FOLDER_MIME).toString()
        JSONObject(request(token, "POST", "$API/files?fields=id", body.toByteArray(), "application/json; charset=UTF-8"))
            .getString("id")
    }

    override suspend fun upload(
        token: String,
        folderId: String,
        name: String,
        mimeType: String,
        bytes: ByteArray,
    ): DriveFile = withContext(ioDispatcher) {
        val boundary = "money-${UUID.randomUUID()}"
        val metadata = JSONObject().put("name", name).put("mimeType", mimeType)
            .put("parents", org.json.JSONArray().put(folderId)).toString()
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n".toByteArray())
            write("--$boundary\r\nContent-Type: $mimeType\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val json = JSONObject(
            request(token, "POST", "$UPLOAD/files?uploadType=multipart&fields=$FILE_FIELDS", body, "multipart/related; boundary=$boundary"),
        )
        json.toDriveFile()
    }

    override suspend fun list(token: String, folderId: String): List<DriveFile> = withContext(ioDispatcher) {
        val query = "'$folderId' in parents and trashed=false"
        val json = JSONObject(
            request(token, "GET", "$API/files?q=${enc(query)}&orderBy=createdTime%20desc&pageSize=200&fields=files($FILE_FIELDS)"),
        )
        val files = json.getJSONArray("files")
        (0 until files.length()).map { files.getJSONObject(it).toDriveFile() }
    }

    override suspend fun download(token: String, fileId: String): ByteArray = withContext(ioDispatcher) {
        requestBytes(token, "GET", "$API/files/${enc(fileId)}?alt=media")
    }

    override suspend fun delete(token: String, fileId: String) {
        withContext(ioDispatcher) { requestBytes(token, "DELETE", "$API/files/${enc(fileId)}") }
    }

    private fun request(token: String, method: String, url: String, body: ByteArray? = null, contentType: String? = null): String =
        requestBytes(token, method, url, body, contentType).decodeToString()

    private fun requestBytes(
        token: String,
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null,
    ): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val error = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                throw DriveHttpException(code, "Drive answered $code ${error.take(300)}")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toDriveFile() = DriveFile(
        id = getString("id"),
        name = getString("name"),
        createdAt = optString("createdTime").takeIf { it.isNotEmpty() }?.let(Instant::parse) ?: Instant.EPOCH,
        sizeBytes = optString("size").toLongOrNull() ?: 0L,
    )

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    companion object {
        /** Name of the folder the backups go into, at the top of the owner's Drive. */
        const val FOLDER_NAME = "Money backups"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        private const val FILE_FIELDS = "id,name,createdTime,size"
        private const val TIMEOUT_MILLIS = 30_000
    }
}
