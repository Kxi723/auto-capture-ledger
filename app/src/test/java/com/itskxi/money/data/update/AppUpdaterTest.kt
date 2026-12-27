package com.itskxi.money.data.update

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.zip.GZIPOutputStream

@RunWith(AndroidJUnit4::class)
class AppUpdaterTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val app = ByteArray(300_000) { (it * 31).toByte() }
    private val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(app) } }.toByteArray()
    private val sha = MessageDigest.getInstance("SHA-256").digest(app).joinToString("") { "%02x".format(it) }
    private val prefs: SharedPreferences = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("update-${UUID.randomUUID()}", Context.MODE_PRIVATE)
    private val folder by lazy { File(temporary.root, "updates") }

    /** The site: file name to contents. */
    private val site = mutableMapOf("kept.test.json" to info(5).toByteArray(), "kept.test-5.bin" to packed)
    private val asked = mutableListOf<String>()

    private fun info(code: Int, file: String = "kept.test-$code.bin", hash: String = sha) =
        """{"versionCode":$code,"versionName":"1.$code","notes":"New look","file":"$file","fileBytes":${packed.size},"sha256":"$hash"}"""

    private fun updater(installed: Long = 4, day: String = "2026-12-27", genuine: Boolean = true) = AppUpdater(
        prefs, Clock.fixed(Instant.parse("${day}T04:00:00Z"), ZoneOffset.ofHours(8)), folder, "kept.test", installed,
        open = { name -> asked += name; site[name]?.inputStream() ?: throw IOException("offline") },
        isGenuine = { _, _ -> genuine },
    )

    @Test
    fun looksOnceADayAndRemembersWhatItFound() = runTest {
        val first = updater()
        assertEquals(CheckResult.Found, first.check())
        assertEquals(CheckResult.Found, first.check())
        assertEquals(1, asked.size)
        assertEquals(UpdateState(parseUpdate(info(5))), first.state.value)
        // Known at the next start without asking, also when there is no network.
        site.clear()
        val next = updater(day = "2026-12-28")
        assertEquals("1.5", next.state.value.update?.versionName)
        assertEquals(CheckResult.Failed, next.check())
        assertEquals("1.5", next.state.value.update?.versionName)
        // Gone once it is installed.
        assertNull(updater(installed = 5).state.value.update)
    }

    @Test
    fun aVersionThatIsNotNewerIsNone() = runTest {
        folder.mkdirs()
        File(folder, "4.apk").writeText("old")
        val updater = updater(installed = 5)
        assertEquals(CheckResult.UpToDate, updater.check(force = true))
        assertNull(updater.state.value.update)
        assertFalse(folder.exists())
        // The first page of a website instead of the file.
        site["kept.test.json"] = "<!DOCTYPE html><html></html>".toByteArray()
        assertEquals(CheckResult.Failed, updater.check(force = true))
    }

    @Test
    fun fetchesTheAppOnce() = runTest {
        val updater = updater()
        assertNull(updater.download())
        updater.check()
        val file = updater.download()!!
        assertArrayEquals(app, file.readBytes())
        assertEquals(file, updater.download())
        assertEquals(1, asked.count { it.endsWith(".bin") })
        assertEquals(UpdateState.Phase.Idle, updater.state.value.phase)
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    @Test
    fun keepsNothingThatIsNotWhatWasPromised() = runTest {
        site["kept.test-5.bin"] = packed.copyOf(packed.size / 2)
        val broken = updater().also { it.check() }
        assertNull(broken.download())
        site["kept.test-5.bin"] = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(1) } }.toByteArray()
        assertNull(broken.download())
        site["kept.test-5.bin"] = packed
        assertNull(updater(genuine = false).download())
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
        // Trying again works.
        assertArrayEquals(app, broken.download()!!.readBytes())
    }

    @Test
    fun theVersionFileCannotPointElsewhere() {
        assertEquals(5L, parseUpdate(info(5))?.versionCode)
        for (file in listOf("https://example.com/a.bin", "../a.bin", "/a.bin", "a/b.bin", "", "a?b")) assertNull(file, parseUpdate(info(5, file)))
        assertNull(parseUpdate(info(5, hash = "abc")))
        assertNull(parseUpdate(info(0)))
        assertNull(parseUpdate("{}"))
    }
}
