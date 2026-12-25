package com.itskxi.money.data.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AiInput
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/** Turns the bytes around, so a test can see that the stored text is not the key itself. */
class FakeBox(var otherPhone: Boolean = false) : SecretBox {
    override fun seal(plain: ByteArray) = plain.reversedArray()
    override fun open(sealed: ByteArray) = if (otherPhone) throw GeneralSecurityException() else sealed.reversedArray()
}

class FakeModel(var answer: () -> String) : AiModel {
    var asked = 0
    var used: String? = null
    override suspend fun ask(key: String, model: String, prompt: String, mimeType: String, bytes: ByteArray): String = answer().also { asked++; used = model }
    override suspend fun models(key: String): List<AiModelInfo> {
        answer()
        return listOf(AiModelInfo("gemini-sample", "Sample"))
    }
}

@RunWith(AndroidJUnit4::class)
class AiReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
    private val box = FakeBox()
    private val key = AiKey(prefs, box)
    private val model = FakeModel { """{"entries":[{"type":"expense","amount":"12.50","category":"E1"}]}""" }
    private val sample = "sample-key-for-tests-only"
    private lateinit var db: MoneyDatabase
    private lateinit var reader: AiReader

    @Before
    fun setUp() = runTest {
        val clock = Clock.fixed(Instant.parse("2026-12-20T05:07:00Z"), ZoneOffset.ofHours(8))
        db = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        reader = AiReader(db, key, model, clock)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun read() = reader.read(AiInput.Receipt, "image/jpeg", byteArrayOf(1))

    @Test
    fun theKeyIsStoredSealed() {
        key.set(sample)
        assertEquals(sample, AiKey(prefs, box).get())
        assertFalse(prefs.all.values.any { sample in it.toString() })
        // Copied to another phone it is useless, and counts as no key.
        box.otherPhone = true
        assertNull(key.get())
        assertFalse(key.isSet.value)
        assertNull(AiKey.clean("two words are not a key"))
        assertEquals(sample, AiKey.clean(" $sample\n"))
    }

    @Test
    fun keepsAKeyUnlessGoogleRefusesIt() = runTest {
        model.answer = { throw AiHttpException(400, badKey = true) }
        assertEquals(AiResult.KeyRefused, reader.setKey(sample))
        assertFalse(key.isSet.value)
        model.answer = { throw IOException() }
        assertEquals(AiResult.Offline, reader.setKey(sample))
        assertTrue(key.isSet.value)
        reader.removeKey()
        assertNull(key.get())
    }

    @Test
    fun readsWithTheOwnersCategories() = runTest {
        assertEquals(AiResult.KeyRefused, read())
        assertEquals(0, model.asked)
        key.set(sample)
        val entry = (read() as AiResult.Entries).entries.single()
        assertEquals(1_250L to "expense.food", entry.amountSen to entry.categoryId)
    }

    @Test
    fun tellsProblemsApart() = runTest {
        key.set(sample)
        val cases = listOf<Pair<() -> String, AiResult>>(
            { """{"entries":[]}""" } to AiResult.Nothing,
            { throw AiHttpException(429) } to AiResult.LimitReached,
            { throw AiHttpException(400) } to AiResult.Failed,
            { throw AiHttpException(404) } to AiResult.ModelGone,
            { throw AiHttpException(503) } to AiResult.Failed,
            { throw AiHttpException(403, badKey = true) } to AiResult.KeyRefused,
            { throw IOException("no network") } to AiResult.Offline,
        )
        cases.forEach { (answer, expected) ->
            model.answer = answer
            assertEquals(expected, read())
        }
    }

    @Test
    fun usesTheChosenModelAndRemembersIt() = runTest {
        assertNull(reader.models())
        key.set(sample)
        read()
        assertEquals(AiKey.DEFAULT_MODEL, model.used)
        val offered = reader.models()!!.single().id
        key.setModel(offered)
        read()
        assertEquals(offered, model.used)
        // Removing the key keeps the choice.
        key.clear()
        assertEquals(offered, AiKey(prefs, box).model.value)
        key.set(sample)
        model.answer = { throw IOException() }
        assertNull(reader.models())
    }

    @Test
    fun listsOnlyModelsThatSuit() {
        fun row(id: String, methods: String = "\"generateContent\",\"countTokens\"") =
            """{"name":"models/$id","displayName":"Name of $id","supportedGenerationMethods":[$methods]}"""
        val ids = listOf(
            "gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemini-helium", "gemini-9-flash", "gemini-9-flash-image", "gemini-9-pro-preview",
            "gemini-9-flash-001", "gemini-9-live", "gemini-embedding-2", "gemma-4", "gemini-flash-lite-latest",
        )
        val answer = """{"models":[${ids.joinToString(",") { row(it) }},${row("gemini-count-only", "\"countTokens\"")}]}"""
        val models = GeminiClient.suitableModels(answer)
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-helium", "gemini-flash-lite-latest", "gemini-9-flash", "gemini-3.1-flash-lite"),
            models.map { it.id },
        )
        assertEquals("Name of gemini-helium", models[1].name)
        assertEquals(emptyList<AiModelInfo>(), GeminiClient.suitableModels("{}"))
    }

    @Test
    fun takesOnlyTheAnswerFromTheReply() {
        val reply = """{"candidates":[{"content":{"parts":[{"text":"hm","thought":true},{"text":"{\"a\""},{"text":":1}"}]}}]}"""
        assertEquals("""{"a":1}""", GeminiClient.answerText(reply))
        assertEquals("", GeminiClient.answerText("""{"promptFeedback":{"blockReason":"OTHER"}}"""))
    }

    /** Only when asked for: Google checks the shape of a request before its key, so a made-up key is enough. */
    @Test
    fun googleUnderstandsTheRequest() = runTest {
        org.junit.Assume.assumeTrue(System.getenv("MM_ONLINE") == "1")
        val error = runCatching { GeminiClient().ask("not-a-real-key-000000000000", AiKey.DEFAULT_MODEL, "Hello", "audio/aac", byteArrayOf(1)) }.exceptionOrNull()
        assertEquals(400 to true, (error as AiHttpException).let { it.code to it.badKey })
    }
}
