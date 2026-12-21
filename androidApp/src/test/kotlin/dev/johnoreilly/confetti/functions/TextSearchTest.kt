package dev.johnoreilly.confetti.functions

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSearchTest {

    private data class Talk(val title: String, val tags: String = "", val description: String = "")

    private val talks = listOf(
        Talk("Testing Compose UIs", description = "Screenshot tests with Roborazzi"),
        Talk("Kotlin Multiplatform in production", tags = "Kotlin"),
        Talk("On-device AI with Gemini Nano", tags = "AI/ML"),
        Talk("Coroutines deep dive", tags = "Kotlin", description = "Testing coroutines too"),
    )

    private fun search(query: String) = talks.rankByQuery(query) {
        listOf(it.title weighted 3, it.tags weighted 3, it.description weighted 1)
    }.map { it.title }

    @Test
    fun `ranks title matches above description matches`() {
        assertEquals(
            listOf("Testing Compose UIs", "Coroutines deep dive"),
            search("testing"),
        )
    }

    @Test
    fun `matches word prefixes case-insensitively`() {
        assertEquals(listOf("Coroutines deep dive"), search("COROUTINE"))
    }

    @Test
    fun `scores each query word`() {
        assertEquals(
            listOf("Coroutines deep dive", "Kotlin Multiplatform in production"),
            search("kotlin coroutines"),
        )
    }

    @Test
    fun `ignores filler words`() {
        assertEquals(listOf("On-device AI with Gemini Nano"), search("talks about AI"))
    }

    @Test
    fun `keeps input order for an empty query`() {
        assertEquals(talks.map { it.title }, search("  "))
    }

    @Test
    fun `drops items matching nothing`() {
        assertEquals(emptyList<String>(), search("blockchain"))
    }
}
