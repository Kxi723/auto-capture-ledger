package com.itskxi.money.domain

/**
 * A built-in category from docs/CATEGORIES.md v1.0.
 *
 * @property code stable identifier, also used as the database id, e.g. "expense.food.meals".
 * @property parentCode null for a top-level category.
 * @property iconKey key into MoneyIcons; subcategories use their parent's icon.
 */
data class DefaultCategory(
    val code: String,
    val kind: CategoryKind,
    val name: String,
    val iconKey: String,
    val parentCode: String? = null,
)

/** The 19 top-level and 57 subcategories seeded on first launch, in display order. */
object DefaultCategories {

    val all: List<DefaultCategory> = buildList {
        fun group(kind: CategoryKind, slug: String, name: String, icon: String, vararg subs: Pair<String, String>) {
            val prefix = if (kind == CategoryKind.EXPENSE) "expense" else "income"
            val parent = "$prefix.$slug"
            add(DefaultCategory(parent, kind, name, icon))
            subs.forEach { (subSlug, subName) ->
                add(DefaultCategory("$parent.$subSlug", kind, subName, icon, parentCode = parent))
            }
        }

        val e = CategoryKind.EXPENSE
        group(
            e, "food", "Food & Drinks", "food",
            "meals" to "Meals", "drinks" to "Drinks", "snacks" to "Snacks & Desserts",
            "groceries" to "Groceries", "delivery" to "Delivery",
        )
        group(
            e, "transport", "Transport", "transport",
            "fuel" to "Fuel", "parking" to "Parking", "toll" to "Toll",
            "transit" to "Public Transit", "ehailing" to "E-hailing", "carcare" to "Car Care",
        )
        group(
            e, "home", "Home", "home",
            "rent" to "Rent", "utilities" to "Water & Electricity", "internet" to "Internet",
            "household" to "Household Supplies", "repairs" to "Repairs",
        )
        group(
            e, "bills", "Bills & Subscriptions", "bills",
            "mobile" to "Mobile Plan", "streaming" to "Streaming & Music",
            "software" to "AI & Software", "othersubs" to "Other Subscriptions",
        )
        group(
            e, "shopping", "Shopping", "shopping",
            "online" to "Online", "clothing" to "Clothing", "electronics" to "Electronics",
            "personal" to "Personal Items",
        )
        group(
            e, "entertainment", "Entertainment", "entertainment",
            "outings" to "Outings", "movies" to "Movies", "games" to "Games", "travel" to "Travel",
        )
        group(
            e, "dating", "Dating", "dating",
            "dining" to "Dining", "gifts" to "Gifts", "flowers" to "Flowers", "activities" to "Activities",
        )
        group(
            e, "social", "Social", "social",
            "treats" to "Treats", "gifts" to "Gifts", "angpau" to "Angpau", "donations" to "Donations",
        )
        group(
            e, "health", "Care & Health", "health",
            "haircut" to "Haircut", "personalcare" to "Personal Care", "medical" to "Medical",
            "pharmacy" to "Pharmacy", "fitness" to "Fitness",
        )
        group(
            e, "education", "Education", "edu",
            "courses" to "Courses", "books" to "Books & Stationery", "tools" to "Academic Tools",
        )
        group(
            e, "finance", "Insurance & Finance", "finance",
            "insurance" to "Insurance", "bankfees" to "Bank Fees", "tax" to "Tax",
        )
        group(e, "other", "Other", "other", "misc" to "Misc")

        val i = CategoryKind.INCOME
        group(i, "salary", "Salary", "salary", "basic" to "Basic", "ot" to "OT", "bonus" to "Bonus", "allowance" to "Allowance")
        group(i, "family", "Family Support", "family")
        group(
            i, "interest", "Interest & Returns", "interest",
            "wallet" to "Wallet Interest", "bank" to "Bank Interest", "investment" to "Investment Returns",
        )
        group(i, "cashback", "Cashback & Rewards", "cashback")
        group(i, "gifts", "Gifts & Angpau", "angpau")
        group(i, "education", "Education Funding", "edu")
        group(i, "other", "Other Income", "other", "lottery" to "Lottery", "misc" to "Misc")
    }

    /** Top-level categories of [kind], in display order. */
    fun topLevel(kind: CategoryKind): List<DefaultCategory> =
        all.filter { it.kind == kind && it.parentCode == null }
}
