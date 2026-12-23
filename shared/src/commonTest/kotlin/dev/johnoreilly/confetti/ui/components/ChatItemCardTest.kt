package dev.johnoreilly.confetti.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatItemCardTest {
    @Test
    fun theSummaryIsTheFirstParagraphOnOneLine() {
        assertEquals("One. Two.", "\n One.\nTwo.\n\nThree.".firstParagraph())
        assertEquals("One.", "One.\r\n \r\nTwo.".firstParagraph())
    }

    @Test
    fun noTextLeavesNothingToExpand() {
        assertNull(null.firstParagraph())
        assertNull(" \n\n ".firstParagraph())
    }
}
