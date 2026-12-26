package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val TextSearchTest by testSuite {
    data class Talk(val title: String, val tags: String = "", val description: String = "")

    val talks = listOf(
        Talk("Testing Compose UIs", description = "Screenshot tests with Roborazzi"),
        Talk("Kotlin Multiplatform in production", tags = "Kotlin"),
        Talk("On-device AI with Gemini Nano", tags = "AI/ML"),
        Talk("Coroutines deep dive", tags = "Kotlin", description = "Testing coroutines too"),
    )

    fun search(query: String) = talks.rankByQuery(query) {
        listOf(it.title weighted 3, it.tags weighted 3, it.description weighted 1)
    }.map { it.title }

    test("ranks title matches above description matches") {
        assertEquals(
            listOf("Testing Compose UIs", "Coroutines deep dive"),
            search("testing"),
        )
    }

    test("matches word prefixes case-insensitively") {
        assertEquals(listOf("Coroutines deep dive"), search("COROUTINE"))
    }

    test("scores each query word") {
        assertEquals(
            listOf("Coroutines deep dive", "Kotlin Multiplatform in production"),
            search("kotlin coroutines"),
        )
    }

    test("ignores filler words") {
        assertEquals(listOf("On-device AI with Gemini Nano"), search("talks about AI"))
    }

    test("keeps input order for an empty query") {
        assertEquals(talks.map { it.title }, search("  "))
    }

    test("drops items matching nothing") {
        assertEquals(emptyList<String>(), search("blockchain"))
    }
}
