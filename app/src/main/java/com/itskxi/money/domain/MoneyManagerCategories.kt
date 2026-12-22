package com.itskxi.money.domain

/**
 * A guess for an old category.
 *
 * @property categoryId a built-in category id (they equal their codes).
 * @property sure false when only the group, or nothing, was recognised; the owner should check it.
 */
data class CategorySuggestion(val categoryId: String, val sure: Boolean)

/**
 * Suggests a category from general words in the old names, English or Chinese. The old main
 * category picks the group ("Transport"), the old subcategory the category inside it ("Parking").
 * When the group is unknown the subcategory alone decides.
 *
 * Only general words belong here, never names of people or places from the owner's data.
 */
fun suggestCategory(key: MmCategoryKey): CategorySuggestion {
    val prefix = if (key.kind == CategoryKind.EXPENSE) "expense" else "income"
    val groups = if (key.kind == CategoryKind.EXPENSE) ExpenseGroups else IncomeGroups
    val leaves = if (key.kind == CategoryKind.EXPENSE) ExpenseLeaves else IncomeLeaves
    val other = "$prefix.other"

    val group = groups.firstOrNull { it.matches(key.category) }?.code
    val sub = key.subcategory
    if (sub.isNotEmpty()) {
        val inGroup = leaves.firstOrNull { group != null && it.code.startsWith("$group.") && it.matches(sub) }
        // Another group's category: "Shopping, Movies". Dating only ever comes from its own group.
        val anywhere = inGroup ?: leaves.firstOrNull { !it.code.startsWith("expense.dating.") && it.matches(sub) }
        if (anywhere != null) return CategorySuggestion(anywhere.code, sure = true)
        if (isOther(sub) && group != null) return CategorySuggestion(group, sure = true)
        return CategorySuggestion(group ?: other, sure = false)
    }
    val leaf = leaves.firstOrNull { !it.code.startsWith("expense.dating.") && it.matches(key.category) }
    return when {
        leaf != null -> CategorySuggestion(leaf.code, sure = true)
        group != null -> CategorySuggestion(group, sure = true)
        isOther(key.category) -> CategorySuggestion(other, sure = true)
        else -> CategorySuggestion(other, sure = false)
    }
}

private class Rule(val code: String, private val words: List<String>) {
    /** A word starting with "=" must be the whole name; others may appear anywhere in it. */
    fun matches(name: String): Boolean {
        val text = name.trim().lowercase()
        return words.any { if (it.startsWith("=")) text == it.drop(1) else it in text }
    }
}

private fun rule(code: String, vararg words: String) = Rule(code, words.toList())

private val OtherWords = Rule("", listOf("other", "lain-lain", "其他", "杂费", "雜費", "misc"))
private fun isOther(name: String) = OtherWords.matches(name)

private val ExpenseGroups = listOf(
    rule("expense.dating", "dating", "约会", "約會", "❤", "🩷", "💕", "💗", "💖"),
    rule("expense.food", "food", "dining", "膳食", "餐饮", "餐飲"),
    rule("expense.transport", "transport", "交通"),
    rule("expense.home", "household", "=住", "宿舍", "居家", "=home"),
    rule("expense.bills", "bills", "账单", "帳單"),
    rule("expense.shopping", "shopping", "购物", "購物"),
    rule("expense.entertainment", "entertainment", "娱乐", "娛樂"),
    rule("expense.social", "social", "人情"),
    rule("expense.health", "health", "健康"),
    rule("expense.education", "education", "学习", "學習", "發展", "发展"),
    rule("expense.finance", "insurance", "保险", "保險", "great eastern", "tax"),
    rule("expense.other", "other", "lain-lain", "其他", "杂费", "雜費"),
)

// Order matters: the first match wins, so narrow words come before broad ones.
private val ExpenseLeaves = listOf(
    rule("expense.dating.dining", "restaurant", "dessert", "tea", "吃"),
    rule("expense.dating.gifts", "gift", "礼物", "禮物"),
    rule("expense.dating.flowers", "flower", "花"),
    rule("expense.dating.activities", "activit", "movie", "outing"),

    rule("expense.bills.mobile", "umobile", "mobile", "电话", "電話", "phone"),
    rule("expense.bills.streaming", "spotify", "netflix", "music"),
    rule("expense.entertainment.movies", "movie", "电影", "電影"),
    rule("expense.social.treats", "请吃", "請吃", "treat"),
    rule("expense.social.gifts", "gift", "礼物", "禮物"),
    rule("expense.social.angpau", "angpau", "红包", "紅包"),
    rule("expense.social.donations", "donation", "捐"),
    rule("expense.health.haircut", "haircut", "剪头发", "剪頭髮"),
    rule("expense.health.personalcare", "personal care"),
    rule("expense.health.fitness", "badminton", "🏸", "gym", "fitness"),
    rule("expense.health.medical", "medical", "doctor", "医", "醫"),

    rule("expense.food.groceries", "grocer", "食材", "买菜", "fruit", "水果", "🍎", "自己煮"),
    rule("expense.food.snacks", "snack", "dessert", "desert", "小吃", "ais cream", "ice cream", "🍨", "🍦"),
    rule("expense.food.drinks", "drink", "minum", "kopi", "coffee", "飲料", "饮料", "🧋", "🧃", "☕"),
    rule(
        "expense.food.meals",
        "meal", "dining", "restaurant", "cafeteria", "makan", "nasi", "roti", "食堂", "餐", "下课", "下課", "吃",
        "🍲", "🍛", "🍜", "🍞", "🍙", "🍴",
    ),

    rule("expense.transport.fuel", "fuel", "petrol", "油费", "油費"),
    rule("expense.transport.parking", "parking", "停车", "停車"),
    rule("expense.transport.toll", "toll", "过路费"),
    rule("expense.transport.ehailing", "hailing", "grab", "taxi"),
    rule("expense.transport.transit", "public transport", "bus", "erl", "mrt", "lrt", "beam", "🛴"),

    rule("expense.home.internet", "internet", "wifi", "网络", "網絡"),
    rule("expense.home.utilities", "utilit", "electric", "water", "gas", "水", "电", "電", "⚡", "💧"),
    rule("expense.home.rent", "rent", "房租"),
    rule("expense.home.repairs", "maintenance", "repair", "维修"),
    rule("expense.home.household", "household", "essential", "日常用品", "日用品", "家具", "傢俱"),

    rule("expense.bills.othersubs", "subscription", "订阅", "訂閱"),
    rule("expense.shopping.online", "shopee", "lazada", "网购", "網購"),
    rule("expense.shopping.clothing", "cloth", "衣服"),
    rule("expense.shopping.electronics", "gadget", "electronic", "predator", "💻"),
    rule("expense.entertainment.games", "game", "游戏", "遊戲"),
    rule("expense.entertainment.outings", "outing", "karaoke", "唱k", "班聚", "出游"),
    rule("expense.education.books", "文具", "stationery", "book"),
    rule("expense.finance.insurance", "insurance", "保险", "保險", "great eastern"),
    rule("expense.finance.tax", "=tax", "税"),
)

private val IncomeGroups = listOf(
    rule("income.family", "family", "家庭"),
    rule("income.gifts", "gift", "红包", "紅包"),
    rule("income.interest", "interest", "利息"),
    rule("income.salary", "salary", "薪", "工资", "工資"),
    rule("income.cashback", "cashback", "reward", "回扣"),
    rule("income.education", "scholarship", "奖学金"),
    rule("income.other", "other", "其他"),
)

private val IncomeLeaves = listOf(
    rule("income.salary.basic", "=basic", "底薪"),
    rule("income.salary.ot", "=ot", "overtime", "加班"),
    rule("income.salary.bonus", "=bonus", "奖金", "獎金"),
    rule("income.salary.allowance", "=allowance", "津贴", "津貼"),
    rule("income.interest", "interest", "利息"),
    rule("income.gifts", "gift", "红包", "紅包"),
    rule("income.other.lottery", "lottery", "马票", "馬票"),
)
