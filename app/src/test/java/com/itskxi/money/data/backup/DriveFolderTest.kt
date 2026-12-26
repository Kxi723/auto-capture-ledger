package com.itskxi.money.data.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.URLDecoder

/** The backup folder, against a small stand-in for Drive that answers over HTTP. */
@RunWith(AndroidJUnit4::class)
class DriveFolderTest {
    /** Folder names by id. */
    private val folders = mutableMapOf<String, String>()
    private val changes = mutableListOf<String>()
    private var refuse = 0

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/drive/v3/files") { call ->
            val body = call.requestBody.readBytes().decodeToString()
            val override = call.requestHeaders.getFirst("X-HTTP-Method-Override")
            var code = 200
            val answer = when {
                call.requestMethod == "GET" -> {
                    val name = Regex("name='([^']*)'").find(URLDecoder.decode(call.requestURI.rawQuery, "UTF-8"))!!.groupValues[1]
                    val ids = folders.filterValues { it == name }.keys.map { JSONObject().put("id", it) }
                    JSONObject().put("files", JSONArray(ids))
                }
                override == "PATCH" && refuse != 0 -> JSONObject().also { code = refuse }
                override == "PATCH" -> {
                    val id = call.requestURI.path.substringAfterLast('/')
                    folders[id] = JSONObject(body).getString("name")
                    changes += "renamed $id"
                    JSONObject().put("id", id)
                }
                else -> {
                    folders["new"] = JSONObject(body).getString("name")
                    changes += "created"
                    JSONObject().put("id", "new")
                }
            }
            val bytes = answer.toString().toByteArray()
            call.sendResponseHeaders(code, bytes.size.toLong())
            call.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val client = DriveRestClient(host = "http://127.0.0.1:${server.address.port}")

    private fun folder() = runBlocking { client.folderId("token") }

    @After
    fun tearDown() = server.stop(0)

    @Test
    fun theOldFolderIsRenamedOnceAndKept() {
        folders["old"] = "Money backups"
        assertEquals("old", folder())
        assertEquals("old", folder())
        assertEquals(mapOf("old" to "Kept"), folders)
        assertEquals(listOf("renamed old"), changes)
    }

    @Test
    fun withoutAFolderOneIsCreated() {
        assertEquals("new", folder())
        assertEquals("new", folder())
        assertEquals(mapOf("new" to "Kept"), folders)
        assertEquals(listOf("created"), changes)
    }

    @Test
    fun backupsGoOnWhenTheNameCannotBeChanged() {
        folders["old"] = "Money backups"
        refuse = 403
        assertEquals("old", folder())
        refuse = 401
        assertEquals(401, assertThrows(DriveHttpException::class.java) { folder() }.code)
    }
}
