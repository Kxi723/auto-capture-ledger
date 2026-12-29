package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Names and cards the owner points out. Every message here is made up. */
class WordPlaceTest {
    /** Points at [words] in [text]. */
    private fun place(text: String, words: String, title: String = "", inTitle: Boolean = false): WordPlace? {
        val all = (if (inTitle) title else text).wordList()
        val wanted = words.wordList()
        val first = all.windowed(wanted.size).indexOf(wanted)
        return WordPlace.of(title, text, inTitle, first, first + wanted.size - 1)
    }

    @Test
    fun findsAnotherNameInTheSamePlace() {
        val from = place("RM50.00 received from ALEX TAN on 3 Jan 2027.", "ALEX TAN")!!
        assertEquals("MEI LING BINTI ALI", from.find("", "RM1,250.00 received from MEI LING BINTI ALI on 14 Feb 2027."))
        assertNull(from.find("", "Your statement is ready"))
        val start = place("ALEX TAN sent you RM 5.00", "ALEX TAN")!!
        assertEquals("BO", start.find("", "BO sent you RM 1,000.50"))
        val end = place("You paid RM5.00 to KOPI STALL.", "KOPI STALL.")!!
        assertEquals("TEH HOUSE (KL)", end.find("", "You paid RM12.00 to TEH HOUSE (KL)."))
    }

    @Test
    fun aNumberInANameIsNotTakenForTheAmount() {
        val shop = place("KOPI STALL RM8.90", "KOPI STALL")!!
        assertEquals("SHOP 24 MART", shop.find("", "SHOP 24 MART RM12.00"))
    }

    @Test
    fun findsCards() {
        val card = place("RM20.00 spent at KOPI STALL with card 4321 on 3 Jan", "4321")!!
        assertEquals("8765", card.find("", "RM9.00 spent at TEH HOUSE with card 8765 on 14 Feb"))
        // Only the word next to it stays the same.
        val masked = place("SHOP A card *4321", "*4321")!!
        assertEquals("8765", masked.find("", "KEDAI B card *8765"))
        assertEquals("8765", place("Paid RM5.00 with card (4321) at KOPI", "(4321)")!!.find("", "Paid RM5.00 with card (8765) at KOPI"))
        assertEquals("8765", place("Card 4321 $12.50 at KOPI", "4321")!!.find("", "Card 8765 $5 at KOPI"))
        val title = place("KOPI STALL RM5.00", "Blue Card", title = "Blue Card", inTitle = true)!!
        assertEquals("Red Card", title.find("Red Card", "TEH HOUSE RM5.00"))
    }

    @Test
    fun wordsThatCannotBeFoundAgainAreRefused() {
        assertNull(place("Paid RM5.00 -", "-"))
        assertNull(WordPlace.of("", "Paid", false, 0, 3))
        assertNull(WordPlace.of("", "", false, 0, 0))
        assertNotNull(place("a (b) c", "(b)"))
    }

    @Test
    fun marksInTheWordsAroundItAreNoPattern() {
        val name = place("Paid (QR) to: ALEX [ok]", "ALEX")!!
        assertEquals("BO", name.find("", "Paid (QR) to: BO [ok]"))
    }
}
