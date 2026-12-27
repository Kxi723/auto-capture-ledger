package com.itskxi.money.ui.accounts

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CardPhotoTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private fun photo(): File = temp.newFile("card.jpg").also { file ->
        val bitmap = Bitmap.createBitmap(793, 500, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, 793f, 500f, 0xFF7A2F8F.toInt(), 0xFF2F8FBF.toInt(), Shader.TileMode.CLAMP) }
        Canvas(bitmap).drawPaint(paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    @Test
    fun aPhotoStandsForTheName() {
        val path = photo().absolutePath
        compose.setContent {
            MoneyTheme {
                Column {
                    val card = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO)
                    AccountCardFace("Travel", path, "RM 12.00", card, onSettings = {})
                    AccountCardFace("Savings", null, "RM 34.00", card, onSettings = {})
                }
            }
        }
        // The photo is read on another thread.
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Travel").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("TRAVEL").assertDoesNotExist()
        compose.onNodeWithContentDescription("Travel").assertExists()
        compose.onNodeWithText("SAVINGS").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/card-photo.png")
    }

    @Test
    fun aLogoAloneOnOneColourIsFound() {
        fun card(vararg textAt: Float): Bitmap = Bitmap.createBitmap(793, 500, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF2F6FBF.toInt())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 90f }
            textAt.forEach { canvas.drawText("SAMPLE", 200f, it, paint) }
        }
        val logo = findLoneLogo(card(270f))!!
        assertEquals(0xFF2F6FBF.toInt(), logo.around)
        // Letters 65 pixels high above the line at 270, from 200 to the right.
        assertTrue(logo.top in 0.35f..0.42f && logo.bottom in 0.53f..0.6f && logo.left in 0.22f..0.27f)
        // A mark at the top, more than a mark, or nothing at all.
        assertNull(findLoneLogo(card(90f)))
        assertNull(findLoneLogo(card(90f, 270f)))
        assertNull(findLoneLogo(card()))
        assertNull(findLoneLogo(BitmapFactory.decodeFile(photo().path)))
    }
}
