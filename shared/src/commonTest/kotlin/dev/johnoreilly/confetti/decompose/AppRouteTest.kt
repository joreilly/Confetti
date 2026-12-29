package dev.johnoreilly.confetti.decompose

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertNull

val AppRouteTest by testSuite {
    val pages = HomeTab.entries.map { ConferencePage.Home(it) } + listOf(
        ConferencePage.Session("1023"),
        ConferencePage.Speaker("a b/ü%"),
        ConferencePage.Settings,
        ConferencePage.Assistant,
        ConferencePage.Venue,
        ConferencePage.Search,
    )

    test("everyRouteReadsBackFromItsPath") {
        val routes = listOf(AppRoute.Conferences) + pages.map { AppRoute.Conference("kotlinconf2026", it) }
        for (route in routes) assertEquals(route, AppRoute.fromPath(route.toPath()))
        assertEquals(routes.size, routes.map { it.toPath() }.toSet().size)
    }

    test("sessionPathIsTheOneTheAppsOpen") {
        val route = AppRoute.Conference("devfeststockholm2023", ConferencePage.Session("123"))
        assertEquals("/conference/devfeststockholm2023/session/123", route.toPath())
    }

    test("idsAreEncoded") {
        val route = AppRoute.Conference("c", ConferencePage.Speaker("a b/ü%"))
        assertEquals("/conference/c/speaker/a%20b%2F%C3%BC%25", route.toPath())
    }

    testSuite("otherPathsAreNoRoute") {
        for (path in listOf(
            "", "/", "/conference", "/conference/", "/conference/c/session", "/conference/c/other",
            "/conference/c/venue/1", "/conference/c/session/1/2", "/conference/c%2", "/conference/c%zz", "/livery/pr/2141",
        )) {
            test("\"$path\"") {
                assertNull(AppRoute.fromPath(path), path)
            }
        }
    }
}
