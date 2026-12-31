package dev.johnoreilly.confetti.ui.components

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertNull

val ChatItemCardTest by testSuite {
    test("theSummaryIsTheFirstParagraphOnOneLine") {
        assertEquals("One. Two.", "\n One.\nTwo.\n\nThree.".firstParagraph())
        assertEquals("One.", "One.\r\n \r\nTwo.".firstParagraph())
    }

    test("noTextLeavesNothingToExpand") {
        assertNull(null.firstParagraph())
        assertNull(" \n\n ".firstParagraph())
    }
}
