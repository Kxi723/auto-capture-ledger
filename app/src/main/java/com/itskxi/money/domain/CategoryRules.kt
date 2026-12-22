package com.itskxi.money.domain

/** Longest category name; it must fit on a tile of the add sheet. */
const val CATEGORY_NAME_MAX = 24

/** [name] trimmed, inner spaces collapsed and capped; null when nothing is left. */
fun cleanCategoryName(name: String): String? =
    name.trim().replace(Regex("\\s+"), " ").take(CATEGORY_NAME_MAX).trim().takeIf { it.isNotEmpty() }

/** Icon keys (MoneyIcons.byKey) offered for top-level categories; subcategories use their parent's. */
val CATEGORY_ICON_KEYS = listOf(
    "food", "transport", "home", "bills", "shopping", "entertainment", "dating", "social",
    "health", "edu", "finance", "other", "salary", "family", "interest", "cashback",
    "angpau", "card", "wallet", "bank", "cash", "train", "gem", "globe",
    "sparkles", "tag", "calendar", "camera", "link", "cloud",
)

/** The list with the item at [from] moved to [to]; unchanged when either is out of range. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from == to || from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
