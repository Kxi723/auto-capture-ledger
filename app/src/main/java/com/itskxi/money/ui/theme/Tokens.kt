package com.itskxi.money.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.dp

/** Corner radii (docs/DESIGN.md, section 3). */
object MoneyRadius {
    val Card = 18.dp
    val Hero = 22.dp
    val Tile = 14.dp
    /** An entry that waits, floating over its panel. */
    val Plate = 16.dp
    val Panel = 16.dp
}

/** Fixed sizes used across screens (docs/DESIGN.md, sections 4 to 7). */
object MoneySize {
    val LedgerRow = 48.dp
    val LedgerTextStart = 14.dp
    val DayHeader = 32.dp
    val CalendarCell = 58.dp
    val AssetsBlock = 69.dp
    val IouDock = 42.dp
    val NavBarWidth = 288.dp
    val NavBarHeight = 60.dp
    val NavBarGap = 10.dp
    val NavMarker = 44.dp
    val NavIcon = 23.dp

    /** Free space between the panels and the sides of the screen. */
    val PageSide = 12.dp

    /** Real bank cards are 85.60 × 53.98 mm. */
    const val CARD_ASPECT_RATIO = 1.586f

    /** Clockwise tilt of the account card art drawn behind ledger rows. */
    const val ROW_CARD_TILT_DEGREES = 5f
}

/** Animation timing (docs/DESIGN.md, section 3). */
object MoneyMotion {
    const val FAST_MILLIS = 180
    const val MEDIUM_MILLIS = 260
    const val FLIP_MILLIS = 420

    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
}
