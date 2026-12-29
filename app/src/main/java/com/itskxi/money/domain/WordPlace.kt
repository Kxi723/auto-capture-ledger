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
        val part = (if (inTitle) title else text).squeezed()
        val left = before.wordList()
        val right = after.wordList()
        // The nearest word alone will do when the one next to it differs, such as a shop before "with card".
        for (count in CONTEXT_WORDS downTo 1) {
            val start = if (left.isEmpty()) "^" else """(?:^|\s)${left.takeLast(count).joinToString("""\s""", transform = ::pattern)}\s"""
            val end = if (right.isEmpty()) "$" else """\s${right.take(count).joinToString("""\s""", transform = ::pattern)}(?:\s|$)"""
            val found = Regex("$start(.+?)$end", RegexOption.IGNORE_CASE).find(part)?.groupValues?.get(1)?.cleanName()
            if (found != null) return found
        }
        return null
    }

    companion object {
        /** The place of the words number [first] to [last] of the title or text, see [wordList]. Null when nothing readable is there. */
        fun of(title: String, text: String, inTitle: Boolean, first: Int, last: Int): WordPlace? {
            val words = (if (inTitle) title else text).wordList()
            if (first !in words.indices || last !in first..words.lastIndex) return null
            val place = WordPlace(inTitle, words.subList(maxOf(0, first - CONTEXT_WORDS), first).joinToString(" "), words.drop(last + 1).take(CONTEXT_WORDS).joinToString(" "))
            return place.takeIf { it.find(title, text) == words.subList(first, last + 1).joinToString(" ").cleanName() && it.find(title, text) != null }
        }

        /** Amounts, dates and numbers differ from one notification to the next, so any other fits as well. */
        private fun pattern(word: String) = when {
            AMOUNT_WORD.containsMatchIn(word) -> """(?:\S*\d\.\d{2}\S*|[A-Za-z]{0,3}\p{Sc}\d\S*|[A-Za-z]{2,3}\d\S*)"""
            word.any(Char::isDigit) -> """\S*\d\S*"""
            else -> Regex.escape(word)
        }

        private const val CONTEXT_WORDS = 2
        private val AMOUNT_WORD = Regex("""\d\.\d{2}(?!\d)|\p{Sc}\d""")
    }
}

/** The words of a title or text, as [WordPlace.of] counts them. */
fun String.wordList(): List<String> = squeezed().split(' ').filter { it.isNotEmpty() }

/** Without the marks around it; null when nothing readable is left, or it is too long to be a name. */
internal fun String.cleanName(): String? =
    trim { !it.isLetterOrDigit() && !(it == ')' && '(' in trim().drop(1)) }.takeIf { name -> name.length in 1..NAME_MAX && name.any(Char::isLetterOrDigit) }

internal fun String.squeezed() = trim().replace(SPACES, " ")

private const val NAME_MAX = 60
private val SPACES = Regex("\\s+")
