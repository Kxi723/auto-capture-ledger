package com.itskxi.money.ui.theme

import android.graphics.Bitmap
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.ui.theme.transition.DealTransition
import com.itskxi.money.ui.theme.transition.HorizonTransition
import com.itskxi.money.ui.theme.transition.RippleTransition
import com.itskxi.money.ui.theme.transition.ThemeTransition
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Visual review sheets and boundary assertions for the three theme transitions.
 * Record with: gradlew recordRoborazziDebug (images go to app/build/outputs/roborazzi).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1640dp-h1880dp-mdpi")
class ThemeTransitionScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun rippleSheet() = captureSheet("transition-ripple", "RippleTransition", RippleTransition)

    @Test
    fun horizonSheet() = captureSheet("transition-horizon", "HorizonTransition", HorizonTransition)

    @Test
    fun dealSheet() = captureSheet("transition-deal", "DealTransition", DealTransition)

    @Test
    @Config(qualifiers = "w384dp-h832dp-mdpi")
    fun progressOneMatchesScreenWithoutOldImage() {
        val transitions = listOf(RippleTransition, HorizonTransition, DealTransition)
        val width = FRAME_WIDTH_DP
        val height = FRAME_HEIGHT_DP
        val origin = Offset(width * ORIGIN_X_FRACTION, height * ORIGIN_Y_FRACTION)

        for (transition in transitions) {
            for (toDark in listOf(true, false)) {
                val oldPalette = if (toDark) ThemePalette.Light else ThemePalette.Dark
                val newPalette = if (toDark) ThemePalette.Dark else ThemePalette.Light
                val oldImage = renderOldMockBitmap(oldPalette, width, height, density = 1f)

                val baseline = renderNewOnlyCanvas(newPalette, width, height)
                val withTransitionAtOne = renderNewWithDrawOld(
                    newPalette = newPalette,
                    old = oldImage,
                    transition = transition,
                    toDark = toDark,
                    progress = 1f,
                    origin = origin,
                    width = width,
                    height = height,
                )

                val expectedPixels = IntArray(width * height)
                val actualPixels = IntArray(width * height)
                baseline.readPixels(expectedPixels)
                withTransitionAtOne.readPixels(actualPixels)
                assertArrayEquals(
                    "${transition::class.simpleName} (toDark=$toDark) at progress=1 must match no-old screen",
                    expectedPixels,
                    actualPixels,
                )

                // Also confirm placeNew returns the layer to exact identity at progress = 1.
                val layerScope = GraphicsLayerScope()
                with(transition) { layerScope.placeNew(toDark = toDark, progress = 1f) }
                assertEquals(1f, layerScope.scaleX, 0f)
                assertEquals(1f, layerScope.scaleY, 0f)
                assertEquals(0f, layerScope.translationX, 0f)
                assertEquals(0f, layerScope.translationY, 0f)
                assertEquals(0f, layerScope.rotationZ, 0f)
                assertEquals(1f, layerScope.alpha, 0f)
                assertFalse(layerScope.clip)

                // And confirm progress = 0 reproduces the old screen unchanged.
                val atZero = renderNewWithDrawOld(
                    newPalette = newPalette,
                    old = oldImage,
                    transition = transition,
                    toDark = toDark,
                    progress = 0f,
                    origin = origin,
                    width = width,
                    height = height,
                )
                val oldPixels = IntArray(width * height)
                val zeroPixels = IntArray(width * height)
                oldImage.readPixels(oldPixels)
                atZero.readPixels(zeroPixels)
                assertArrayEquals(
                    "${transition::class.simpleName} (toDark=$toDark) at progress=0 must match old screen",
                    oldPixels,
                    zeroPixels,
                )
            }
        }
    }

    private fun captureSheet(
        fileName: String,
        title: String,
        transition: ThemeTransition,
    ) {
        compose.setContent {
            MoneyTheme(ThemePalette.Light) {
                TransitionReviewSheet(title = title, transition = transition)
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$fileName.png")
    }
}

private const val FRAME_WIDTH_DP = 384
private const val FRAME_HEIGHT_DP = 832
private const val ORIGIN_X_FRACTION = 0.81f
private const val ORIGIN_Y_FRACTION = 0.53f
private val PROGRESS_STEPS = listOf(0f, 0.35f, 0.7f, 1f)

@Composable
private fun TransitionReviewSheet(
    title: String,
    transition: ThemeTransition,
) {
    val density = LocalDensity.current
    val widthPx = with(density) { FRAME_WIDTH_DP.dp.roundToPx() }
    val heightPx = with(density) { FRAME_HEIGHT_DP.dp.roundToPx() }
    val lightOld = remember(widthPx, heightPx, density.density) {
        renderOldMockBitmap(ThemePalette.Light, widthPx, heightPx, density.density)
    }
    val darkOld = remember(widthPx, heightPx, density.density) {
        renderOldMockBitmap(ThemePalette.Dark, widthPx, heightPx, density.density)
    }

    Column(
        modifier = Modifier
            .background(Color(0xFFD5DCE6))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = "$title (${transition.durationMillis} ms)",
            style = MoneyTheme.type.pageTitle,
            color = DustyBlueColors.inkPrimary,
        )

        TransitionRow(
            label = "Light -> Dark",
            toDark = true,
            newPalette = ThemePalette.Dark,
            oldBitmap = lightOld,
            transition = transition,
        )

        TransitionRow(
            label = "Dark -> Light",
            toDark = false,
            newPalette = ThemePalette.Light,
            oldBitmap = darkOld,
            transition = transition,
        )
    }
}

@Composable
private fun TransitionRow(
    label: String,
    toDark: Boolean,
    newPalette: ThemePalette,
    oldBitmap: ImageBitmap,
    transition: ThemeTransition,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (progress in PROGRESS_STEPS) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "$label · p = $progress",
                        style = MoneyTheme.type.rowTitle,
                        color = DustyBlueColors.inkPrimary,
                    )
                    TransitionFrame(
                        toDark = toDark,
                        newPalette = newPalette,
                        oldBitmap = oldBitmap,
                        transition = transition,
                        progress = progress,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransitionFrame(
    toDark: Boolean,
    newPalette: ThemePalette,
    oldBitmap: ImageBitmap,
    transition: ThemeTransition,
    progress: Float,
) {
    MoneyTheme(newPalette) {
        Box(
            modifier = Modifier
                .size(width = FRAME_WIDTH_DP.dp, height = FRAME_HEIGHT_DP.dp)
                .clipToBounds()
                .background(MoneyTheme.colors.bgStage),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        with(transition) { placeNew(toDark = toDark, progress = progress) }
                    },
            ) {
                NewThemeMockScreen(newPalette)
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val origin = Offset(size.width * ORIGIN_X_FRACTION, size.height * ORIGIN_Y_FRACTION)
                with(transition) {
                    drawOld(
                        old = oldBitmap,
                        toDark = toDark,
                        progress = progress,
                        origin = origin,
                    )
                }
            }
        }
    }
}

@Composable
private fun NewThemeMockScreen(palette: ThemePalette) {
    val c = palette.colors
    val t = MoneyTheme.type
    val modeLabel = if (c.isDark) "Dark" else "Light"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgCanvas)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Me", style = t.pageTitle, color = c.inkPrimary)

        // Hero accent card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MoneyRadius.Hero))
                .background(c.bgAccentSoft)
                .border(1.dp, c.borderHairline, RoundedCornerShape(MoneyRadius.Hero))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Total assets", style = t.dayHeader, color = c.accentInk)
            Text("RM 12,480.50", style = t.assetsAmount, color = c.inkPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accent)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(modeLabel, style = t.rowMeta, color = c.onAccent)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.bgAccentTint)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("MYR", style = t.rowMeta, color = c.accentInk)
                }
            }
        }

        // First settings card
        MockSettingsCard(
            heading = "Tracking",
            rows = listOf(
                "Categories" to "19 groups",
                "Budgets" to "RM 2,400",
                "Repeating entries" to "4 active",
            ),
            colors = c,
        )

        // Second settings card with the Theme switch aligned to the transition origin
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("General", style = t.dayHeader, color = c.inkMuted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MoneyRadius.Card))
                    .background(c.bgSurface)
                    .border(1.dp, c.borderHairline, RoundedCornerShape(MoneyRadius.Card))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Theme", style = t.rowTitle, color = c.inkPrimary)
                        Text("Dusty Blue · $modeLabel", style = t.rowMeta, color = c.inkMuted)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.accent)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(modeLabel, style = t.rowMeta, color = c.onAccent)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(c.borderHairline),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Include unconfirmed entries", style = t.rowTitle, color = c.inkPrimary)
                    Text("On", style = t.rowMeta, color = c.accentInk)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(c.borderHairline),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Use Singapore dollars", style = t.rowTitle, color = c.inkPrimary)
                    Text("Off", style = t.rowMeta, color = c.inkMuted)
                }
            }
        }

        // Swatch strip showing theme palette shift clearly
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            c.heat.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(swatch),
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // Bottom navigation bar block
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MoneyRadius.Card))
                .background(c.bgSurface)
                .border(1.dp, c.borderHairline, RoundedCornerShape(MoneyRadius.Card))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Ledger", style = t.rowMeta, color = c.inkMuted)
            Text("Stats", style = t.rowMeta, color = c.inkMuted)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = t.pageTitle, color = c.onAccent)
            }
            Text("Accounts", style = t.rowMeta, color = c.inkMuted)
            Text("Me", style = t.rowMeta, color = c.accent)
        }
    }
}

@Composable
private fun MockSettingsCard(
    heading: String,
    rows: List<Pair<String, String>>,
    colors: MoneyColors,
) {
    val t = MoneyTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(heading, style = t.dayHeader, color = colors.inkMuted)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MoneyRadius.Card))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(MoneyRadius.Card))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.borderHairline),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = t.rowTitle, color = colors.inkPrimary)
                    Text(value, style = t.rowMeta, color = colors.inkMuted)
                }
            }
        }
    }
}

/**
 * Programmatically draws a full-screen mock of the outgoing [palette] at [widthPx] x [heightPx]
 * to act as the captured `old` [ImageBitmap] passed to [ThemeTransition.drawOld].
 */
private fun renderOldMockBitmap(
    palette: ThemePalette,
    widthPx: Int,
    heightPx: Int,
    density: Float,
): ImageBitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val c = palette.colors
    val d = density
    fun px(dp: Float) = dp * d

    val fill = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val stroke = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = px(1f)
    }
    val text = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val modeLabel = if (c.isDark) "Dark" else "Light"

    // Background canvas
    canvas.drawColor(c.bgCanvas.toArgb())

    // Page title
    text.color = c.inkPrimary.toArgb()
    text.textSize = px(20f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText("Me", px(20f), px(44f), text)

    // Hero accent card
    val heroRect = RectF(px(20f), px(62f), widthPx - px(20f), px(188f))
    fill.color = c.bgAccentSoft.toArgb()
    canvas.drawRoundRect(heroRect, px(22f), px(22f), fill)
    stroke.color = c.borderHairline.toArgb()
    canvas.drawRoundRect(heroRect, px(22f), px(22f), stroke)

    text.color = c.accentInk.toArgb()
    text.textSize = px(12f)
    text.typeface = Typeface.DEFAULT
    canvas.drawText("Total assets", px(38f), px(90f), text)

    text.color = c.inkPrimary.toArgb()
    text.textSize = px(26f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText("RM 12,480.50", px(38f), px(124f), text)

    // Accent pill inside hero card
    val pillRect = RectF(px(38f), px(142f), px(112f), px(168f))
    fill.color = c.accent.toArgb()
    canvas.drawRoundRect(pillRect, px(10f), px(10f), fill)
    text.color = c.onAccent.toArgb()
    text.textSize = px(11f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText(modeLabel, px(54f), px(159f), text)

    // First settings group ("Tracking")
    text.color = c.inkMuted.toArgb()
    text.textSize = px(11.5f)
    text.typeface = Typeface.DEFAULT
    canvas.drawText("Tracking", px(20f), px(214f), text)

    val card1 = RectF(px(20f), px(224f), widthPx - px(20f), px(366f))
    fill.color = c.bgSurface.toArgb()
    canvas.drawRoundRect(card1, px(18f), px(18f), fill)
    stroke.color = c.borderHairline.toArgb()
    canvas.drawRoundRect(card1, px(18f), px(18f), stroke)

    val group1Rows = listOf("Categories" to "19 groups", "Budgets" to "RM 2,400", "Repeating entries" to "4 active")
    group1Rows.forEachIndexed { idx, (leftLabel, rightLabel) ->
        val baseY = px(258f + idx * 44f)
        if (idx > 0) {
            fill.color = c.borderHairline.toArgb()
            canvas.drawRect(px(36f), baseY - px(24f), widthPx - px(36f), baseY - px(23f), fill)
        }
        text.color = c.inkPrimary.toArgb()
        text.textSize = px(13f)
        text.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(leftLabel, px(36f), baseY, text)
        text.color = c.inkMuted.toArgb()
        text.textSize = px(11f)
        text.typeface = Typeface.DEFAULT
        canvas.drawText(rightLabel, widthPx - px(96f), baseY, text)
    }

    // Second settings group ("General") with Theme toggle aligned near origin (0.78, 0.58)
    text.color = c.inkMuted.toArgb()
    text.textSize = px(11.5f)
    canvas.drawText("General", px(20f), px(398f), text)

    val card2 = RectF(px(20f), px(408f), widthPx - px(20f), px(574f))
    fill.color = c.bgSurface.toArgb()
    canvas.drawRoundRect(card2, px(18f), px(18f), fill)
    stroke.color = c.borderHairline.toArgb()
    canvas.drawRoundRect(card2, px(18f), px(18f), stroke)

    text.color = c.inkPrimary.toArgb()
    text.textSize = px(13f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText("Theme", px(36f), px(442f), text)
    text.color = c.inkMuted.toArgb()
    text.textSize = px(11f)
    text.typeface = Typeface.DEFAULT
    canvas.drawText("Dusty Blue · $modeLabel", px(36f), px(458f), text)

    val toggleRect = RectF(widthPx - px(108f), px(430f), widthPx - px(36f), px(458f))
    fill.color = c.accent.toArgb()
    canvas.drawRoundRect(toggleRect, px(14f), px(14f), fill)
    text.color = c.onAccent.toArgb()
    text.textSize = px(11f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText(modeLabel, widthPx - px(88f), px(448f), text)

    fill.color = c.borderHairline.toArgb()
    canvas.drawRect(px(36f), px(480f), widthPx - px(36f), px(481f), fill)
    text.color = c.inkPrimary.toArgb()
    text.textSize = px(13f)
    text.typeface = Typeface.DEFAULT_BOLD
    canvas.drawText("Include unconfirmed entries", px(36f), px(508f), text)

    fill.color = c.borderHairline.toArgb()
    canvas.drawRect(px(36f), px(526f), widthPx - px(36f), px(527f), fill)
    canvas.drawText("Use Singapore dollars", px(36f), px(554f), text)

    // Heat swatch bar
    val swatchGap = px(8f)
    val swatchW = (widthPx - px(40f) - swatchGap * 4f) / 5f
    c.heat.forEachIndexed { idx, color ->
        val left = px(20f) + idx * (swatchW + swatchGap)
        fill.color = color.toArgb()
        canvas.drawRoundRect(RectF(left, px(598f), left + swatchW, px(626f)), px(8f), px(8f), fill)
    }

    // Bottom navigation bar
    val navRect = RectF(px(20f), heightPx - px(84f), widthPx - px(20f), heightPx - px(24f))
    fill.color = c.bgSurface.toArgb()
    canvas.drawRoundRect(navRect, px(18f), px(18f), fill)
    stroke.color = c.borderHairline.toArgb()
    canvas.drawRoundRect(navRect, px(18f), px(18f), stroke)
    fill.color = c.accent.toArgb()
    canvas.drawCircle(widthPx * 0.5f, heightPx - px(54f), px(20f), fill)

    return bitmap.asImageBitmap()
}

private fun renderNewOnlyCanvas(
    newPalette: ThemePalette,
    width: Int,
    height: Int,
): ImageBitmap {
    val target = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = ComposeCanvas(target),
        size = Size(width.toFloat(), height.toFloat()),
    ) {
        drawNewBackdrop(newPalette.colors)
    }
    return target
}

private fun renderNewWithDrawOld(
    newPalette: ThemePalette,
    old: ImageBitmap,
    transition: ThemeTransition,
    toDark: Boolean,
    progress: Float,
    origin: Offset,
    width: Int,
    height: Int,
): ImageBitmap {
    val target = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = ComposeCanvas(target),
        size = Size(width.toFloat(), height.toFloat()),
    ) {
        drawNewBackdrop(newPalette.colors)
        with(transition) {
            drawOld(
                old = old,
                toDark = toDark,
                progress = progress,
                origin = origin,
            )
        }
    }
    return target
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNewBackdrop(colors: MoneyColors) {
    drawRect(colors.bgCanvas)
    drawRoundRect(
        color = colors.bgSurface,
        topLeft = Offset(20f, 80f),
        size = Size(size.width - 40f, 180f),
        cornerRadius = CornerRadius(18f, 18f),
    )
    drawRoundRect(
        color = colors.accent,
        topLeft = Offset(40f, 300f),
        size = Size(140f, 44f),
        cornerRadius = CornerRadius(12f, 12f),
    )
    drawRoundRect(
        color = colors.bgAccentSoft,
        topLeft = Offset(20f, 380f),
        size = Size(size.width - 40f, 220f),
        cornerRadius = CornerRadius(18f, 18f),
    )
}
