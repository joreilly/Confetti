package dev.johnoreilly.confetti

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.preview.lightningSession
import dev.johnoreilly.confetti.preview.sessionDetails
import kotlin.test.assertEquals

val ListTagsTest by testSuite {
    val tracks = setOf("droidCon", "swiftCon", "agentic codingCon")

    test("tracksShownBeforeFormatAndLevel") {
        // Real next.app devCon Berlin 2026 tag list: format, level, then tracks (with repeats).
        val session = sessionDetails.copy(
            tags = listOf("Session", "Introductory and overview", "droidCon", "swiftCon", "swiftCon")
        )
        assertEquals(
            listOf("droidCon", "swiftCon", "Introductory and overview"),
            session.listTags(tracks),
        )
    }

    test("selectedTrackShownFirst") {
        val session = sessionDetails.copy(
            tags = listOf("Keynote", "Intermediate", "droidCon", "agentic codingCon", "droidCon")
        )
        assertEquals(
            listOf("agentic codingCon", "droidCon", "Keynote"),
            session.listTags(tracks, selectedTracks = setOf("agentic codingCon")),
        )
    }

    test("lightningTagDroppedWhenBadgeShown") {
        val session = lightningSession.copy(tags = listOf("Lightning talk", "Intermediate", "swiftCon"))
        assertEquals(listOf("swiftCon", "Intermediate"), session.listTags(tracks))
    }

    test("conferencesWithoutTracksKeepTagOrder") {
        assertEquals(listOf("Kotlin", "Multiplatform", "GraphQL"), sessionDetails.listTags())
    }
}
