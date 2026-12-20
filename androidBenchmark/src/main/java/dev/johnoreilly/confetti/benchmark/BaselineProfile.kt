package dev.johnoreilly.confetti.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern

// Same journey as maestro/Confetti.flow: welcome screen -> conference list -> schedule.
// Conferences come from the live backend, so pick the first one rather than a name that goes stale.
@LargeTest
class BaselineProfile {
    @get:Rule
    val baselineRule = BaselineProfileRule()

    @Test
    fun startup() {
        baselineRule.collect(
            packageName = "dev.johnoreilly.confetti",
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
        }
    }

    @Test
    fun openAndScroll() {
        baselineRule.collect(
            packageName = "dev.johnoreilly.confetti",
        ) {
            pressHome()
            startActivityAndWait()

            // Only shown on first launch; retry once in case the animated onboarding swallows the first tap.
            device.wait(Until.findObject(By.text("Skip")), 5_000)?.click()
            if (device.wait(Until.hasObject(By.text("Welcome to Confetti")), 2_000)) {
                device.findObject(By.text("Skip"))?.click()
            }

            // On later iterations the selected conference is already saved and the app opens straight to Schedule.
            val dayTabPattern = Pattern.compile("\\d{2} \\w+, \\d{4}")
            if (!device.wait(Until.hasObject(By.text(dayTabPattern)), 5_000)) {
                val conferenceList = device.wait(Until.findObject(By.scrollable(true)), 60_000)
                    ?: error("Conference list didn't load")
                conferenceList.children.first().click()
                device.wait(Until.hasObject(By.text(dayTabPattern)), 30_000)
            }

            device.wait(Until.findObject(By.scrollable(true)), 10_000)?.let { device.downUp(it) }
        }
    }

    private fun UiDevice.downUp(element: UiObject2) {
        element.setGestureMargin(displayWidth / 4)

        element.fling(Direction.DOWN)
        waitForIdle()
        element.fling(Direction.UP)
        waitForIdle()
    }
}
