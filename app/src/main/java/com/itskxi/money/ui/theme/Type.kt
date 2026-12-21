package com.itskxi.money.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Tabular (fixed-width) digits so amounts line up in lists. */
private const val TabularNumbers = "tnum"

/**
 * The app's named text styles (docs/DESIGN.md, section 3). Colours are applied by the caller,
 * so each style only fixes size, weight and spacing. The system font is used throughout.
 */
@Immutable
data class MoneyTypography(
    /** Total assets amount on the Accounts page. */
    val assetsAmount: TextStyle = TextStyle(
        fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.025).em,
        lineHeight = 30.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** Balance on the back of an account card. */
    val cardBalance: TextStyle = TextStyle(
        fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.025).em,
        lineHeight = 35.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** Account name on the front of an account card. */
    val cardName: TextStyle = TextStyle(
        fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em, lineHeight = 26.sp,
    ),
    /** Page titles such as Stats and Me. */
    val pageTitle: TextStyle = TextStyle(
        fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, lineHeight = 24.sp,
    ),
    val calendarDay: TextStyle = TextStyle(
        fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp, fontFeatureSettings = TabularNumbers,
    ),
    val calendarAmount: TextStyle = TextStyle(
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** First line of a ledger row: "Meals · Chicken rice". */
    val rowTitle: TextStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp),
    /** Amount at the right of a ledger row. */
    val rowAmount: TextStyle = TextStyle(
        fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** Sticky day header: "Sun, 20 Dec … Spent RM 57.70". */
    val dayHeader: TextStyle = TextStyle(
        fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** Second line of a ledger row: "12:40 · E-wallet". */
    val rowMeta: TextStyle = TextStyle(
        fontSize = 11.sp, fontWeight = FontWeight.Normal, lineHeight = 13.sp, fontFeatureSettings = TabularNumbers,
    ),
    /** Bottom navigation labels. */
    val navLabel: TextStyle = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 12.sp),
)

/** Material 3 type scale derived from [MoneyTypography], for stock components. */
internal fun MoneyTypography.toMaterialTypography(): Typography = Typography(
    titleLarge = pageTitle,
    titleMedium = rowTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = rowTitle.copy(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp),
    bodyMedium = rowTitle.copy(fontWeight = FontWeight.Normal),
    bodySmall = rowMeta,
    labelLarge = rowTitle,
    labelMedium = dayHeader,
    labelSmall = navLabel,
)
