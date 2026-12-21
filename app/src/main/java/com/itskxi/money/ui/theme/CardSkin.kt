package com.itskxi.money.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset

/**
 * Preset account card faces (docs/DESIGN.md, section 2). Each account stores the [key] of its skin;
 * an uploaded card photo, when present, is drawn instead of the gradient.
 */
enum class CardSkin(
    val key: String,
    private val stops: List<Color>,
    /** True for the vertical three-stop "custom cover" demo gradient. */
    private val vertical: Boolean,
    val content: Color,
) {
    EWallet("ewallet", listOf(Color(0xFF2D83E6), Color(0xFF1B5DB5)), vertical = false, content = Color.White),
    Bank("bank", listOf(Color(0xFF1B365D), Color(0xFF4974AA), Color(0xFF9BC0E6)), vertical = true, content = Color.White),
    Cash("cash", listOf(Color(0xFF66758C), Color(0xFF434E62)), vertical = false, content = Color.White),
    Transit("transit", listOf(Color(0xFF6458C2), Color(0xFF443996)), vertical = false, content = Color.White),
    Gold("gold", listOf(Color(0xFFDEC078), Color(0xFFB28E3E)), vertical = false, content = Color(0xFF2D2008)),
    Silver("silver", listOf(Color(0xFFB4C1D0), Color(0xFF8595A8)), vertical = false, content = Color(0xFF182638)),
    ;

    /** Background brush sized to the card: a 135° diagonal, or top-to-bottom for [Bank]. */
    fun brush(width: Float, height: Float): Brush =
        if (vertical) {
            Brush.verticalGradient(stops, startY = 0f, endY = height)
        } else {
            Brush.linearGradient(stops, start = Offset.Zero, end = Offset(width, height))
        }

    companion object {
        /** Looks up a stored skin key, falling back to [Bank] for unknown keys. */
        fun fromKey(key: String?): CardSkin = entries.firstOrNull { it.key == key } ?: Bank
    }
}
