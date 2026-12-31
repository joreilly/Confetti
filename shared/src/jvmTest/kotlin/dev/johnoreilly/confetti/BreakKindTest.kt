package dev.johnoreilly.confetti

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.preview.sessionDetails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which agenda items are coffee breaks and which are parties, with KotlinConf 2026's real titles. */
val BreakKindTest by testSuite {
    fun session(title: String, type: String) = sessionDetails.copy(title = title, type = type)

    testSuite("serviceSessionsTitledAsBreaksAreCoffeeBreaks") {
        for (title in listOf("Coffee Break", "Break", "Lunch", "Breakfast")) {
            test(title) {
                // All of KotlinConf 2026's breaks are service sessions.
                assertTrue(session(title, "service").isCoffeeBreak(), title)
            }
        }
    }

    test("breakSessionsAreCoffeeBreaksWhateverTheirTitle") {
        assertTrue(session("Afternoon refreshments", "break").isCoffeeBreak())
    }

    test("otherServiceSessionsAreNot") {
        assertFalse(session("Registration", "service").isCoffeeBreak())
        assertFalse(session("Opening keynote", "service").isCoffeeBreak())
    }

    test("talksAreNeverBreaksEvenWithBreakInTheTitle") {
        assertFalse(session("Breaking Frozen Frames: Phased Rendering for Feature Rich UIs", "talk").isCoffeeBreak())
        assertFalse(session("Lunch and learn: Compose", "talk").isCoffeeBreak())
    }

    test("partiesAreSocialAndNotCoffeeBreaks") {
        val party = session("Party!", "service")
        assertTrue(party.isSocial())
        assertFalse(party.isCoffeeBreak())
        assertTrue(session("Speakers' reception", "service").isSocial())
        // A party with "break" in its title is still a party.
        assertFalse(session("Break party", "service").isCoffeeBreak())
    }
}
