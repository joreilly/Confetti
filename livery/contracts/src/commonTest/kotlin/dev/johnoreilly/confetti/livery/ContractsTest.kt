package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

val ContractsTest by testSuite {
    testSuite("noContractDeclaresThemeRoles") {
        AllContracts.forEach { c ->
            test(c.ref) {
                // Theme roles (`theme.<role>`) are Livery's: the host fills them from its colour scheme and a
                // theme pack replaces them, without any contract listing them.
                assertTrue(c.inputs.keys.none { it.startsWith("theme.") })
            }
        }
    }

    test("dataOnlyTakesTheContractsOwnInputs") {
        val data = SessionContract.data(mapOf(SessionContract.title to "Keynote", SessionContract.live to true))
        assertEquals(setOf("title", "live"), data.keys)
        // An input of another contract, even with the same name, is refused.
        assertFailsWith<IllegalArgumentException> { SessionContract.data(mapOf(SpeakerContract.name to "x")) }
    }

    test("conferencesMapToASeries") {
        assertEquals("droidcon", ConferenceSeries.of("droidconlondon2025"))
        assertEquals("kotlinconf", ConferenceSeries.of("kotlinconf2026"))
        assertNull(ConferenceSeries.of("devfestnantes2025"))
    }

    test("contractJsonDeclaresActionsWithTheirArgument") {
        val tickets = ConferenceContract.toJson()["actions"].toString()
        assertTrue("\"url\"" in tickets, tickets)
    }

    test("contractJsonDeclaresListsAndWhenTheyCame") {
        val json = SessionContract.toJson()
        assertEquals(3, json["minor"].toString().toInt())
        val list = json["lists"].toString()
        assertTrue("\"speakerList\"" in list && "\"max\":4" in list && "\"since\":1" in list, list)
        val action = json["actions"].toString()
        assertTrue("\"openSpeaker\":{\"kind\":\"app:open-speaker\",\"args\":{\"id\"" in action, action)
        assertEquals("speakerList.2.name", SessionContract.speakerList.valueName(2, SessionContract.speakerName))
        assertFailsWith<IllegalArgumentException> { SessionContract.speakerList.valueName(4, SessionContract.speakerName) }
    }

    test("bookmarkableIsOptionalSinceMinorTwoAndDefaultsOn") {
        val input = SessionContract.toJson()["inputs"].toString()
        assertTrue("\"bookmarkable\":{\"type\":\"bool\",\"default\":true," in input && "\"since\":2" in input, input)
        // Sent only when off: older catalogs don't declare it, and the default covers true.
        assertNull(SessionCard("Talk").toJson()["bookmarkable"])
        assertEquals("false", SessionCard("Talk", bookmarkable = false).toJson()["bookmarkable"].toString())
    }

    test("listItemsTakeOnlyTheirOwnFields") {
        assertFailsWith<IllegalArgumentException> {
            SessionContract.data(mapOf(SessionContract.speakerList to listOf(mapOf(SessionContract.title to "x"))))
        }
        assertFailsWith<IllegalArgumentException> {
            SessionContract.data(mapOf(SessionContract.speakerList to List(5) { mapOf(SessionContract.speakerName to "n", SessionContract.speakerId to "i") }))
        }
    }

    test("themePackNamesTheMode") {
        assertEquals("droidcon-dark", ConferenceSeries.themePack("droidcon", dark = true))
    }
}
