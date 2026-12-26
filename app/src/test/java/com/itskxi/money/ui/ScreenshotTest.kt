package com.itskxi.money.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.R
import com.itskxi.money.domain.formatSen
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders screens on the JVM so the UI can be reviewed without a phone.
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun appShell() {
        // Every tab needs the real database (see their own tests), so this is only the bottom bar.
        compose.setContent { MoneyTheme { MoneyBottomBar(selected = MainTab.Stats, onSelect = {}, onAdd = {}) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/app-shell.png")
    }

    /** The launcher icon as the phone puts it together, large and small, and its one colour version. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun launcherIcon() {
        val icon = ApplicationProvider.getApplicationContext<Context>().getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val sheet = Bitmap.createBitmap(1400, 520, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFFE9EEF5.toInt()) }
        var x = 20
        for (size in listOf(480, 160, 80)) {
            icon.setBounds(x, 20, x + size, 20 + size)
            icon.draw(canvas)
            x += size + 20
        }
        val one = icon.monochrome!!.mutate().apply { setTint(0xFF33507C.toInt()) }
        one.setBounds(x - 80, -60, x + 560, 580)
        one.draw(canvas)
        File("build/outputs/roborazzi/launcher-icon.png").apply { parentFile!!.mkdirs() }.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "w384dp-h1900dp-xxhdpi")
    fun designSystem() {
        compose.setContent { MoneyTheme { DesignSystemSheet() } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/design-system.png")
    }
}

/** One page showing every palette, card skin, icon and text style, for visual review. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignSystemSheet() {
    val colors = MoneyTheme.colors
    val type = MoneyTheme.type
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.bgCanvas)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Design system", style = type.pageTitle, color = colors.inkPrimary)

        ThemePalette.entries.forEach { palette ->
            val c = palette.colors
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(palette.name, style = type.rowTitle, color = colors.inkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        c.accent, c.accentBright, c.accentInk, c.pendingAccent, c.inkPrimary,
                        c.inkMuted, c.bgAccentTint, c.bgAccentSoft, c.bgCanvas,
                    ).forEach { Swatch(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { c.heat.forEach { Swatch(it) } }
            }
        }

        Text("Card skins", style = type.rowTitle, color = colors.inkSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardSkin.entries.forEach { skin ->
                Box(
                    Modifier
                        .width(110.dp)
                        .aspectRatio(MoneySize.CARD_ASPECT_RATIO)
                        .clip(RoundedCornerShape(10.dp))
                        .drawBehind { drawRect(skin.brush(size.width, size.height)) }
                        .padding(8.dp),
                ) {
                    Text(skin.key.uppercase(), style = type.navLabel, color = skin.content)
                }
            }
        }

        Text("Icons (${MoneyIcons.keys.size})", style = type.rowTitle, color = colors.inkSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MoneyIcons.keys.forEach { key ->
                Icon(MoneyIcons.byKey(key), contentDescription = key, tint = colors.inkPrimary, modifier = Modifier.size(24.dp))
            }
        }

        Text("Type", style = type.rowTitle, color = colors.inkSecondary)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MoneyRadius.Card))
                .background(colors.bgSurface)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("RM ${formatSen(636_725)}", style = type.assetsAmount, color = colors.inkPrimary)
            Text("RM ${formatSen(481_255)}", style = type.cardBalance, color = colors.inkPrimary)
            Text("E-wallet", style = type.cardName, color = colors.inkPrimary)
            Text("Sun, 20 Dec          Spent RM 57.70", style = type.dayHeader, color = colors.inkSecondary)
            Text("Meals · Chicken rice", style = type.rowTitle, color = colors.inkPrimary)
            Text("12:40 · E-wallet", style = type.rowMeta, color = colors.inkMuted)
            Text("−RM 9.50   +RM 0.21", style = type.rowAmount, color = colors.inkPrimary)
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color),
    )
}
