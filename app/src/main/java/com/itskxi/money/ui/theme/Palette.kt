package com.itskxi.money.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour the app uses, as named tokens. Values come from docs/DESIGN.md (section 2),
 * which was taken from the final prototype design/prototypes/i-blue.html.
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
    /** Eight hues for the categories in charts; ui.stats.categoryColorSlots deals them out. */
    val chart: List<Color>,
    /** For "Other", and for categories beyond the eight hues. */
    val chartOther: Color,
    /** Words of deleting and of errors. */
    val danger: Color,
    /** Money going out. */
    val expense: Color,
    /** Money coming in. */
    val income: Color,
    /** Runs once around an entry that waits for a look: red, blue, teal, yellow. */
    val pendingRing: List<Color>,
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
    chart = listOf(
        Color(0xFF3F74C4), Color(0xFFE2794E), Color(0xFF2A9A7E), Color(0xFFE0A528),
        Color(0xFF8062C6), Color(0xFFD4608F), Color(0xFF6E9A2E), Color(0xFFA8553F),
    ),
    chartOther = Color(0xFF9AA6B8),
    danger = Color(0xFF9F4949),
    expense = Color(0xFFCF4B4B),
    income = Color(0xFF1C2636),
    pendingRing = listOf(Color(0xFFEA4335), Color(0xFF4285F4), Color(0xFF1FB08F), Color(0xFFFBBC04)),
    shade = Color(0xFF1C2636),
    isDark = false,
)

/** The dark look: the same dusty blues on a deep slate, chosen by the owner on 2026-12-26. */
val DarkBlueColors = MoneyColors(
    bgStage = Color(0xFF0C1119),
    bgCanvas = Color(0xFF111722),
    bgSurface = Color(0xFF1A2230),
    bgSubtle = Color(0xFF242E3F),
    bgAccentSoft = Color(0xFF26354C),
    bgAccentTint = Color(0xFF34496A),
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
    inkSecondary = Color(0xFFB3BFD1),
    inkMuted = Color(0xFF8D9BB1),
    borderHairline = Color(0xFF283345),
    borderStrong = Color(0xFF3D4B62),
    heat = listOf(
        Color(0xFF232C3B), Color(0xFF2A384F), Color(0xFF334766), Color(0xFF3F5980), Color(0xFF4E6D9D),
    ),
    chart = listOf(
        Color(0xFF5C8FDB), Color(0xFFD4714A), Color(0xFF2FA287), Color(0xFFC79420),
        Color(0xFF8872DC), Color(0xFFD95C82), Color(0xFF7AA03A), Color(0xFFB5654F),
    ),
    chartOther = Color(0xFF6F7E95),
    danger = Color(0xFFE58F8F),
    expense = Color(0xFFE6ECF5),
    income = Color(0xFF7FD6AE),
    pendingRing = listOf(Color(0xFFF2685C), Color(0xFF6BA1F8), Color(0xFF3CC7A6), Color(0xFFFCCB45)),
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
