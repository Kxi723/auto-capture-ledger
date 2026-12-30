package com.itskxi.money.domain

/**
 * Where a notification names someone, or the card that paid: between the words before and after it. The owner shows
 * it once by tapping the words in a notification, and later ones are read the same way.
 *
 * @property inTitle in the title, not the text.
 * @property before the nearest words before it; empty when it is the first thing there.
 * @property after the nearest words after it; empty when it goes on to the end.
 */
data class WordPlace(val inTitle: Boolean, val before: String, val after: String) {
    /** What stands there in this notification; null when the words around it are not there. */
    fun find(title: String, text: String): String? {
        val part = (if (inTitle) title else text).separated()
        val left = before.wordList()
        val right = after.wordList()
        val lefts = contexts(left.lastOrNull())
        val rights = contexts(right.firstOrNull())
        // Fewer words will do when those further off differ, such as a shop before "with card".
        for (loose in listOf(false, true)) for (step in 0 until maxOf(lefts.size, rights.size)) {
            val leftCount = lefts.getOrElse(step) { lefts.last() }
            val rightCount = rights.getOrElse(step) { rights.last() }
            val start = if (left.isEmpty()) "^" else """(?:^|\s)${left.takeLast(leftCount).joinToString("""\s""") { pattern(it, loose) }}\s"""
            val end = if (right.isEmpty()) "$" else """\s${right.take(rightCount).joinToString("""\s""") { pattern(it, loose) }}(?:\s|$)"""
            val found = Regex("$start(.+?)$end", RegexOption.IGNORE_CASE).find(part)?.groupValues?.get(1)?.replace(EDGE, "")?.cleanName()
            if (found != null) return found
        }
        return null
    }

    companion object {
        /** The place of the words number [first] to [last] of the title or text, see [wordList]. Null when nothing readable is there. */
        fun of(title: String, text: String, inTitle: Boolean, first: Int, last: Int): WordPlace? {
            val words = (if (inTitle) title else text).wordList()
            if (first !in words.indices || last !in first..words.lastIndex) return null
            val before = words.take(first).let { it.takeLast(contexts(it.lastOrNull()).first()) }
            val after = words.drop(last + 1).let { it.take(contexts(it.firstOrNull()).first()) }
            val place = WordPlace(inTitle, before.joinToString(" "), after.joinToString(" "))
            // Compared without spaces, which not every script has.
            val chosen = words.subList(first, last + 1).joinToString(" ").cleanName()?.replace(" ", "") ?: return null
            return place.takeIf { it.find(title, text)?.replace(" ", "") == chosen }
        }

        /** How many words around it are compared, the most first. One Chinese character is too little to go by when there are more. */
        private fun contexts(nearest: String?) = if (nearest != null && nearest.isDense()) DENSE_CONTEXT else CONTEXT

        /**
         * Amounts, dates and numbers differ from one notification to the next, so any other fits as well.
         *
         * @param loose also "100" for "12.50". Only when nothing better is there, or the 24 of "SHOP 24" would do.
         */
        private fun pattern(word: String, loose: Boolean) = when {
            loose && word.first().isDigit() -> """\S*\d\S*"""
            AMOUNT_WORD.containsMatchIn(word) -> """(?:\S*\d\.\d{2}\S*|[A-Za-z]{0,3}\p{Sc}\d\S*|[A-Za-z]{2,3}\d\S*)"""
            word.any(Char::isDigit) -> """\S*\d\S*"""
            else -> Regex.escape(word)
        }

        private val CONTEXT = listOf(2, 1)
        private val DENSE_CONTEXT = listOf(4, 3, 2)
        private val AMOUNT_WORD = Regex("""\d\.\d{2}(?!\d)|\p{Sc}\d""")
    }
}

/** The words of a title or text, as [WordPlace.of] counts them. In scripts without spaces every character is one. */
fun String.wordList(): List<String> = separated().split(' ', EDGE_CHAR).filter { it.isNotEmpty() }

/** With an [EDGE] around every character of a script without spaces, and around its marks. */
private fun String.separated(): String = buildString {
    val line = this@separated.squeezed()
    var index = 0
    var afterDense = false
    while (index < line.length) {
        val code = line.codePointAt(index)
        val dense = isDense(code)
        // An accent or a vowel sign belongs to the character before it.
        val joins = when (Character.getType(code).toByte()) {
            Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
            else -> false
        }
        if (isNotEmpty() && last() != ' ' && code != ' '.code && !joins && (dense || afterDense)) append(EDGE_CHAR)
        appendCodePoint(code)
        if (!joins) afterDense = dense
        index += Character.charCount(code)
    }
}

private fun isDense(code: Int): Boolean = when (Character.UnicodeScript.of(code)) {
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL,
    Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR,
    -> true
    // Chinese full stops and brackets, but not a wide yen sign, which belongs to its amount.
    else -> (code in 0x3001..0x30FF || code in 0xFF01..0xFF65) && !Character.isDigit(code) && Character.getType(code).toByte() != Character.CURRENCY_SYMBOL
}

private fun String.isDense() = isNotEmpty() && isDense(codePointAt(0))

/** Whether it has letters of a script that says much with few of them. */
internal fun String.hasDenseScript() = any { it.isLetter() && isDense(it.code) }

/** Without the marks around it; null when nothing readable is left, or it is too long to be a name. */
internal fun String.cleanName(): String? =
    trim { !it.isLetterOrDigit() && !it.isAccent() && !(it == ')' && '(' in trim().drop(1)) }.takeIf { name -> name.length in 1..NAME_MAX && name.any(Char::isLetterOrDigit) }

/** A vowel sign or tone of Thai, or an accent of its own. */
private fun Char.isAccent() = category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK || category == CharCategory.ENCLOSING_MARK

internal fun String.squeezed() = trim().replace(SPACES, " ")

private const val NAME_MAX = 60
private val SPACES = Regex("[\\s\u00A0\u202F\u3000]+")

/** Stands where a word ends without a space. Texts have none of their own, see [squeezed]. */
private const val EDGE_CHAR = '\t'
private const val EDGE = "\t"
