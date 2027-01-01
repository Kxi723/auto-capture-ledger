package com.itskxi.money.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour the app uses, as named tokens. Values come from docs/DESIGN.md (section 2),
 * which was taken from the final prototype tools/final-prototype.html.
 */
@Immutable
data class MoneyColors(
    val bgStage: Color,
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgSubtle: Color,
    val bgAccentSoft: Color,
    val bgAccentTint: Color,
    val accent: Color,
    val accentBright: Color,
    val accentPressed: Color,
    val accentInk: Color,
    val onAccent: Color,
    val pendingAccent: Color,
    val pendingBg: Color,
    val pendingBadgeBg: Color,
    val pendingInk: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val borderHairline: Color,
    val borderStrong: Color,
    /** Calendar heat levels 1..5, light to dark. */
    val heat: List<Color>,
    /** The category tiles on Stats, from the largest to the small ones. */
    val tiles: List<Color>,
    /** How many of the first [tiles] are dark enough to need [onAccent] on them. */
    val tilesOnAccent: Int,
    /** Words of deleting and of errors. */
    val danger: Color,
    /** Money going out. */
    val expense: Color,
    /** Money coming in. */
    val income: Color,
    /** Runs once around an entry that waits for a look: red, blue, teal, yellow. */
    val pendingRing: List<Color>,
    /** The soft lights behind the pages, with their own strength. */
    val lights: List<Color>,
    /** Cards on a page with blue light, which shines through a little, and the fine line around them. */
    val panel: Color,
    val panelRim: Color,
    /** The month and its totals on top of a page, without a line around. */
    val panelTop: Color,
    /** The plate of an entry that waits, lying over its panel. */
    val plate: Color,
    /** Tint of the glass of the bottom bar and of the IOUs line. */
    val barGlass: Color,
    val stripGlass: Color,
    /** Light along the upper edge of glass tiles, and the darker lower edge. */
    val tileRim: Color,
    val tileEdge: Color,
    /** The six months on Stats: one that is not chosen. */
    val monthBlock: Color,
    /** Shadows, and the wash over card photos. Dark on both looks. */
    val shade: Color,
    val isDark: Boolean,
)

/** The light look, chosen by the owner on 2026-12-21. */
val DustyBlueColors = MoneyColors(
    bgStage = Color(0xFFE4E8EE),
    bgCanvas = Color(0xFFF4F6F9),
    bgSurface = Color(0xFFFFFFFF),
    bgSubtle = Color(0xFFEAEFF5),
    bgAccentSoft = Color(0xFFE3EBF5),
    bgAccentTint = Color(0xFFC7D6EA),
    accent = Color(0xFF4E6FA3),
    accentBright = Color(0xFF6A8BBF),
    accentPressed = Color(0xFF3C5A89),
    accentInk = Color(0xFF456596),
    onAccent = Color(0xFFFFFFFF),
    pendingAccent = Color(0xFF7478C4),
    pendingBg = Color(0xFFF8F8FC),
    pendingBadgeBg = Color(0xFFECECF8),
    pendingInk = Color(0xFF575BA6),
    inkPrimary = Color(0xFF1C2636),
    inkSecondary = Color(0xFF4C5B70),
    inkMuted = Color(0xFF5D6C82),
    borderHairline = Color(0xFFE2E7EF),
    borderStrong = Color(0xFFC9D3E0),
    heat = listOf(
        Color(0xFFEEF2F7), Color(0xFFDAE3F0), Color(0xFFB4C6DF), Color(0xFF819EC8), Color(0xFF4E6FA3),
    ),
    tiles = listOf(
        Color(0xFF41659F), Color(0xFF5B82BD), Color(0xFFA6C2E6), Color(0xFFC3D8F2), Color(0xFFDCE9F9),
    ),
    tilesOnAccent = 2,
    danger = Color(0xFF9F4949),
    expense = Color(0xFFCF4B4B),
    income = Color(0xFF1C2636),
    pendingRing = listOf(Color(0xFFEA4335), Color(0xFF4285F4), Color(0xFF1FB08F), Color(0xFFFBBC04)),
    lights = listOf(Color(0x6B408CFC), Color(0x6160C0FF), Color(0x3876B6FA), Color(0x57489EFC)),
    panel = Color(0xD1FFFFFF),
    panelRim = Color(0xE0FFFFFF),
    panelTop = Color(0xB8FFFFFF),
    plate = Color(0xFFFCFDFF),
    barGlass = Color(0x8FF8FBFF),
    stripGlass = Color(0x75FFFFFF),
    tileRim = Color(0x8CFFFFFF),
    tileEdge = Color(0x59183262),
    monthBlock = Color(0xFFCDE1F9),
    shade = Color(0xFF1C2636),
    isDark = false,
)

/** The dark look: the same dusty blues on a deep slate, chosen by the owner on 2026-12-26. */
val DarkBlueColors = MoneyColors(
    bgStage = Color(0xFF070B12),
    bgCanvas = Color(0xFF0B1018),
    bgSurface = Color(0xFF222F45),
    bgSubtle = Color(0xFF2D3C56),
    bgAccentSoft = Color(0xFF2F4263),
    bgAccentTint = Color(0xFF3C557E),
    accent = Color(0xFF5479B3),
    accentBright = Color(0xFF7C9DCF),
    accentPressed = Color(0xFF41628F),
    accentInk = Color(0xFFA6C0E6),
    onAccent = Color(0xFFFFFFFF),
    pendingAccent = Color(0xFF7478C4),
    pendingBg = Color(0xFF1E2136),
    pendingBadgeBg = Color(0xFF2E3152),
    pendingInk = Color(0xFFB9BCF0),
    inkPrimary = Color(0xFFE6ECF5),
    inkSecondary = Color(0xFFC0CDE0),
    inkMuted = Color(0xFFA6B8D2),
    borderHairline = Color(0xFF34445F),
    borderStrong = Color(0xFF4C5F80),
    heat = listOf(
        Color(0xFF2C3B55), Color(0xFF344A6B), Color(0xFF3D5984), Color(0xFF486BA0), Color(0xFF557FBD),
    ),
    tiles = listOf(
        Color(0xFF4F7FC8), Color(0xFF3F68AA), Color(0xFF345A94), Color(0xFF2C4A7B), Color(0xFF263F69),
    ),
    tilesOnAccent = 2,
    danger = Color(0xFFE58F8F),
    expense = Color(0xFFE6ECF5),
    income = Color(0xFF7FD6AE),
    pendingRing = listOf(Color(0xFFFF6659), Color(0xFF6BA3FF), Color(0xFF38D6AF), Color(0xFFFFD449)),
    lights = listOf(Color(0x612C6CD4), Color(0x474090E0), Color(0x3D3476D0), Color(0x422A72D2)),
    panel = Color(0xE626344C),
    panelRim = Color(0x38BEDAFF),
    panelTop = Color(0xE0243249),
    plate = Color(0xFF2F415E),
    barGlass = Color(0xA31A2538),
    stripGlass = Color(0x80304262),
    tileRim = Color(0x40D6EAFF),
    tileEdge = Color(0x99081224),
    monthBlock = Color(0xFF365381),
    shade = Color(0xFF000000),
    isDark = true,
)

/** The looks the owner can pick from. [Light] is the default. */
enum class ThemePalette(val colors: MoneyColors) {
    Light(DustyBlueColors),
    Dark(DarkBlueColors),
    ;

    companion object {
        /** The look stored as [name]; [Light] for null or an unknown one, such as an older palette. */
        fun of(name: String?): ThemePalette = entries.firstOrNull { it.name == name } ?: Light
    }
}
