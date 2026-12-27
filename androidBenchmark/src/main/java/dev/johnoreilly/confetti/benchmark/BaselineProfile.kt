package dev.johnoreilly.confetti.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.regex.Pattern

// Same journey as maestro/Confetti.flow: welcome screen -> conference list -> schedule.
// Conferences come from the live backend, so pick the first one rather than a name that goes stale.
// NAME_ASCENDING runs openAndScroll before startup so onboarding is completed and a conference is
// selected before collecting the startup profile (representing returning-user cold starts).
@LargeTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BaselineProfile {
    @get:Rule
    val baselineRule = BaselineProfileRule()

    @Test
    fun openAndScroll() {
        baselineRule.collect(
            packageName = PACKAGE_NAME,
        ) {
            pressHome()
            startActivityAndWait()

            device.openSchedule()
            conferenceSeeded = true

            device.wait(Until.findObject(By.scrollable(true)), 10_000)?.let { device.downUp(it) }
        }
    }

    @Test
    fun startup() {
        ensureConferenceSelected()

        baselineRule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            check(device.wait(Until.hasObject(By.text(DAY_TAB_PATTERN)), 30_000)) {
                "Returning-user schedule did not appear during startup profile collection"
            }
        }
    }

    private fun ensureConferenceSelected() {
        if (conferenceSeeded) return
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.pressHome()
        device.executeShellCommand("am start -W -n $PACKAGE_NAME/.MainActivity")
        device.openSchedule()
        device.executeShellCommand("am force-stop $PACKAGE_NAME")
        conferenceSeeded = true
    }

    private fun UiDevice.openSchedule() {
        // On returning launches the selected conference is already saved and the app opens straight to Schedule.
        if (wait(Until.hasObject(By.text(DAY_TAB_PATTERN)), 3_000)) return

        // Only shown on first launch; retry once in case the animated onboarding swallows the first tap.
        wait(Until.findObject(By.text("Skip")), 5_000)?.click()
        if (wait(Until.hasObject(By.text("Welcome to Confetti")), 2_000)) {
            findObject(By.text("Skip"))?.click()
        }

        if (!wait(Until.hasObject(By.text(DAY_TAB_PATTERN)), 5_000)) {
            val conferenceList = wait(Until.findObject(By.scrollable(true)), 60_000)
                ?: error("Conference list didn't load")
            conferenceList.children.first().click()
            check(wait(Until.hasObject(By.text(DAY_TAB_PATTERN)), 30_000)) {
                "Schedule did not open after selecting a conference"
            }
        }
    }

    private fun UiDevice.downUp(element: UiObject2) {
        element.setGestureMargin(displayWidth / 4)

        element.fling(Direction.DOWN)
        waitForIdle()
        element.fling(Direction.UP)
        waitForIdle()
    }

    companion object {
        private const val PACKAGE_NAME = "dev.johnoreilly.confetti"
        private val DAY_TAB_PATTERN: Pattern = Pattern.compile("\\d{2} \\w+, \\d{4}")
        private var conferenceSeeded = false
    }
}
