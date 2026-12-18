package dev.johnoreilly.confetti

import dev.johnoreilly.confetti.preview.sessionDetails
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which agenda items are coffee breaks and which are parties, with KotlinConf 2026's real titles. */
class BreakKindTest {
    private fun session(title: String, type: String) = sessionDetails.copy(title = title, type = type)

    @Test
    fun serviceSessionsTitledAsBreaksAreCoffeeBreaks() {
        // All of KotlinConf 2026's breaks are service sessions.
        for (title in listOf("Coffee Break", "Break", "Lunch", "Breakfast")) {
            assertTrue(session(title, "service").isCoffeeBreak(), title)
        }
    }

    @Test
    fun breakSessionsAreCoffeeBreaksWhateverTheirTitle() {
        assertTrue(session("Afternoon refreshments", "break").isCoffeeBreak())
    }

    @Test
    fun otherServiceSessionsAreNot() {
        assertFalse(session("Registration", "service").isCoffeeBreak())
        assertFalse(session("Opening keynote", "service").isCoffeeBreak())
    }

    @Test
    fun talksAreNeverBreaksEvenWithBreakInTheTitle() {
        assertFalse(session("Breaking Frozen Frames: Phased Rendering for Feature Rich UIs", "talk").isCoffeeBreak())
        assertFalse(session("Lunch and learn: Compose", "talk").isCoffeeBreak())
    }

    @Test
    fun partiesAreSocialAndNotCoffeeBreaks() {
        val party = session("Party!", "service")
        assertTrue(party.isSocial())
        assertFalse(party.isCoffeeBreak())
        assertTrue(session("Speakers' reception", "service").isSocial())
        // A party with "break" in its title is still a party.
        assertFalse(session("Break party", "service").isCoffeeBreak())
    }
}
