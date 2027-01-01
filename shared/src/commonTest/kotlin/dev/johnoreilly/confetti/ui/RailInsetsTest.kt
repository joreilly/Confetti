package dev.johnoreilly.confetti.ui

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertContentEquals

val RailInsetsTest by testSuite {
    val tabs = intArrayOf(68, 68, 68, 64)

    test("tabs stay where they are with the camera below them") {
        assertContentEquals(intArrayOf(0, 68, 136, 204), placeAround(listOf(300..340), tabs))
    }

    test("a tab the camera would cover moves below it, with those after it") {
        assertContentEquals(intArrayOf(0, 68, 180, 248), placeAround(listOf(146..180), tabs))
    }

    test("tabs pass each of two cameras") {
        assertContentEquals(intArrayOf(20, 88, 180, 248), placeAround(listOf(0..20, 160..180), tabs))
    }
}
