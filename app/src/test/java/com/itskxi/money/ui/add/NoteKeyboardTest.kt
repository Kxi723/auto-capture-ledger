package com.itskxi.money.ui.add

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** The phone's keyboard comes for the note and goes again; 1dp is 1px here. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h780dp-mdpi")
class NoteKeyboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun keyboard(height: Int) {
        compose.runOnUiThread {
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(content.getChildAt(0) as View, insets)
        }
        compose.waitForIdle()
    }

    private fun card() = compose.onNodeWithContentDescription("Bank").getUnclippedBoundsInRoot()

    private fun note() = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()

    @Test
    fun thePageOnlySlidesAndComesBack() {
        compose.setContent {
            MoneyTheme {
                AddEntryScreen(
                    AddEntryUiState(loading = false, accounts = listOf(AccountOption("a", "Bank")), accountId = "a", aiReady = true, occurredAt = LocalDateTime.of(2026, 12, 20, 13, 7)),
                    AddEntryActions(),
                )
            }
        }
        compose.waitForIdle()
        val cardBefore = card()
        val noteBefore = note()
        compose.onNode(hasSetTextAction()).performClick().assertIsFocused()

        val height = 340
        keyboard(height)
        val slid = noteBefore.top - note().top
        assertTrue("slid $slid", slid > 0.dp)
        val pageHeight = compose.activity.findViewById<View>(android.R.id.content).height
        assertTrue("note ${note()}", note().bottom.value <= pageHeight - height + 1)
        // Nothing got another size or place within the page, so there is nothing to jump.
        assertEquals((cardBefore.bottom - cardBefore.top).value, (card().bottom - card().top).value, 0.6f)
        assertEquals(slid.value, (cardBefore.top - card().top).value, 1f)

        keyboard(0)
        assertEquals(noteBefore.top.value, note().top.value, 0.6f)
        // Putting the keyboard away also ends writing.
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
    }
}
