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
    val pendingBorder: Color,
    val pendingShadow: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val borderHairline: Color,
    val borderStrong: Color,
    /** Calendar heat levels 1..5, light to dark. */
    val heat: List<Color>,
    /** Category colours for charts, in ranking order. */
    val chart: List<Color>,
    val swipeIgnore: Color,
    val swipeDelete: Color,
)

private val SwipeIgnore = Color(0xFF68778C)
private val SwipeDelete = Color(0xFF9F4949)

/** Default palette chosen by the owner on 2026-12-21. */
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
    pendingBorder = Color(0x527478C4),
    pendingShadow = Color(0x267478C4),
    inkPrimary = Color(0xFF1C2636),
    inkSecondary = Color(0xFF4C5B70),
    inkMuted = Color(0xFF5D6C82),
    borderHairline = Color(0xFFE2E7EF),
    borderStrong = Color(0xFFC9D3E0),
    heat = listOf(
        Color(0xFFEEF2F7), Color(0xFFDAE3F0), Color(0xFFB4C6DF), Color(0xFF819EC8), Color(0xFF4E6FA3),
    ),
    chart = listOf(
        Color(0xFF6A8BBF), Color(0xFF4A6A9B), Color(0xFF8FAAD4), Color(0xFF36527D),
        Color(0xFFB1C4E2), Color(0xFF6F829E), Color(0xFFCBD7EA),
    ),
    swipeIgnore = SwipeIgnore,
    swipeDelete = SwipeDelete,
)

/** Alternative palette offered in Me → Theme. */
val SkyBlueColors = MoneyColors(
    bgStage = Color(0xFFE2ECF7),
    bgCanvas = Color(0xFFF4F8FD),
    bgSurface = Color(0xFFFFFFFF),
    bgSubtle = Color(0xFFE9F2FC),
    bgAccentSoft = Color(0xFFDFEEFD),
    bgAccentTint = Color(0xFFC7E0FB),
    accent = Color(0xFF2F75CC),
    accentBright = Color(0xFF3B82D6),
    accentPressed = Color(0xFF235FA8),
    accentInk = Color(0xFF2461AE),
    onAccent = Color(0xFFFFFFFF),
    pendingAccent = Color(0xFF5B5FE0),
    pendingBg = Color(0xFFF9F9FF),
    pendingBadgeBg = Color(0xFFECECFD),
    pendingInk = Color(0xFF4649BD),
    pendingBorder = Color(0x4D5B5FE0),
    pendingShadow = Color(0x245B5FE0),
    inkPrimary = Color(0xFF142136),
    inkSecondary = Color(0xFF455975),
    inkMuted = Color(0xFF586D8A),
    borderHairline = Color(0xFFE2ECF7),
    borderStrong = Color(0xFFC6DAEF),
    heat = listOf(
        Color(0xFFEAF3FD), Color(0xFFCEE3FA), Color(0xFF99C4F5), Color(0xFF5C9CEB), Color(0xFF2F75CC),
    ),
    chart = listOf(
        Color(0xFF3B82D6), Color(0xFF6AA3E6), Color(0xFF1F59A6), Color(0xFF95BFF0),
        Color(0xFF5075B8), Color(0xFFB7D3F5), Color(0xFF7D95BD),
    ),
    swipeIgnore = SwipeIgnore,
    swipeDelete = SwipeDelete,
)

/** Alternative palette offered in Me → Theme. */
val PowderNavyColors = MoneyColors(
    bgStage = Color(0xFFE0EAF5),
    bgCanvas = Color(0xFFF5F8FC),
    bgSurface = Color(0xFFFFFFFF),
    bgSubtle = Color(0xFFEBF2FA),
    bgAccentSoft = Color(0xFFDCEBFA),
    bgAccentTint = Color(0xFFA9CFF2),
    accent = Color(0xFF1E3A5F),
    accentBright = Color(0xFFA9CFF2),
    accentPressed = Color(0xFF142945),
    accentInk = Color(0xFF1E3A5F),
    onAccent = Color(0xFFFFFFFF),
    pendingAccent = Color(0xFF4A55C8),
    pendingBg = Color(0xFFF8F8FE),
    pendingBadgeBg = Color(0xFFE7E9FA),
    pendingInk = Color(0xFF3842A6),
    pendingBorder = Color(0x4D4A55C8),
    pendingShadow = Color(0x264A55C8),
    inkPrimary = Color(0xFF152842),
    inkSecondary = Color(0xFF3C5370),
    inkMuted = Color(0xFF526885),
    borderHairline = Color(0xFFDEE8F4),
    borderStrong = Color(0xFFBBD3EC),
    heat = listOf(
        Color(0xFFEDF4FC), Color(0xFFD4E7F9), Color(0xFFA9CFF2), Color(0xFF5A8AC2), Color(0xFF1E3A5F),
    ),
    chart = listOf(
        Color(0xFF1E3A5F), Color(0xFF5483B8), Color(0xFF89B6E3), Color(0xFF315987),
        Color(0xFFA9CFF2), Color(0xFF7095BE), Color(0xFFC5DEF6),
    ),
    swipeIgnore = SwipeIgnore,
    swipeDelete = SwipeDelete,
)

/** The three palettes the owner can pick from. [DustyBlue] is the default. */
enum class ThemePalette(val displayName: String, val colors: MoneyColors) {
    DustyBlue("Dusty Blue", DustyBlueColors),
    SkyBlue("Sky Blue", SkyBlueColors),
    PowderNavy("Powder & Navy", PowderNavyColors),
    ;

    companion object {
        /** The palette stored as [name]; [DustyBlue] for null or an unknown one. */
        fun of(name: String?): ThemePalette = entries.firstOrNull { it.name == name } ?: DustyBlue
    }
}
