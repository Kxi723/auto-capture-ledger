package com.itskxi.money.domain

import com.itskxi.money.ui.icons.MoneyIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCategoriesTest {

    private val all = DefaultCategories.all

    @Test
    fun matchesCategoriesDocCounts() {
        assertEquals(12, DefaultCategories.topLevel(CategoryKind.EXPENSE).size)
        assertEquals(7, DefaultCategories.topLevel(CategoryKind.INCOME).size)
        assertEquals(76, all.size)
    }

    @Test
    fun codesAreUnique() {
        assertEquals(all.size, all.map { it.code }.toSet().size)
    }

    @Test
    fun everySubcategoryHasATopLevelParentOfTheSameKind() {
        val topLevel = all.filter { it.parentCode == null }.associateBy { it.code }
        all.filter { it.parentCode != null }.forEach { sub ->
            val parent = topLevel[sub.parentCode]
            assertTrue("${sub.code} has no top-level parent", parent != null)
            assertEquals(sub.code, parent!!.kind, sub.kind)
            assertTrue(sub.code.startsWith(parent.code + "."))
        }
    }

    @Test
    fun namesArePlainEnglishWithoutEmoji() {
        all.forEach { category ->
            assertTrue(
                "'${category.name}' must be printable ASCII",
                category.name.all { it.code in 0x20..0x7E },
            )
        }
    }

    @Test
    fun everyIconKeyExists() {
        all.forEach { category ->
            assertTrue("missing icon '${category.iconKey}'", category.iconKey in MoneyIcons.keys)
        }
    }
}
