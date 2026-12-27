package dev.johnoreilly.confetti.benchmark

import android.os.ParcelFileDescriptor
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.regex.Pattern

// NAME_ASCENDING runs browse before startup so a conference is already selected before collecting
// the startup profile (representing returning-user cold starts onto HomeScreen).
@LargeTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BaselineProfile {
    @get:Rule
    val baselineRule = BaselineProfileRule()

    // Wear OS emulator images run dex2oat on CPUs 2,3 (dalvik.vm.dex2oat-cpu-set) but only have
    // 2 CPUs, so compiling the app for profiling fails. They're userdebug builds where the shell
    // user can su, so point dex2oat at the CPUs that exist; on a device without su this is a no-op.
    @Before
    fun fixDex2oatCpuSet() {
        val cpus = (0 until Runtime.getRuntime().availableProcessors()).joinToString(",")
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("su root setprop dalvik.vm.dex2oat-cpu-set $cpus")
        // Read to EOF so setprop has finished before collection compiles the app
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    @Test
    fun browse() {
        baselineRule.collect(
            packageName = PACKAGE_NAME,
        ) {
            pressHome()
            startActivityAndWait()

            device.openHomeScreen()
            conferenceSeeded = true

            // Day chips ("Monday", "Tuesday", ...) sit below Bookmarked Sessions on HomeScreen.
            val dayChip = device.findByScrollingDown(DAY_PATTERN)
                ?: error("Conference day chip didn't load; screen: ${device.describeScreen()}")
            dayChip.click()

            // Wait for navigation away from HomeScreen and for real session cards (not disabled
            // PlaceholderButtons) to load on SessionsScreen.
            device.waitUntil(10_000) { !isOnHomeScreen(DAY_PATTERN) }
            device.wait(Until.hasObject(By.clickable(true).enabled(true)), 30_000)

            // Browse through the day's sessions.
            device.scrollDownUp(swipes = 2)

            // Open the first visible session to profile SessionDetailView too.
            device.findObject(By.clickable(true).enabled(true))?.let { sessionCard ->
                sessionCard.click()
                device.waitForIdle()
                device.scrollDownUp(swipes = 1)
            }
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
            check(device.waitUntil(30_000) { isOnHomeScreen(DAY_PATTERN) }) {
                "Returning-user Home screen did not appear during startup profile collection; screen: ${device.describeScreen()}"
            }
        }
    }

    private fun ensureConferenceSelected() {
        if (conferenceSeeded) return
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.pressHome()
        device.executeShellCommand("am start -W -n $PACKAGE_NAME/.wear.MainActivity")
        device.openHomeScreen()
        device.executeShellCommand("am force-stop $PACKAGE_NAME")
        conferenceSeeded = true
    }

    private fun UiDevice.openHomeScreen() {
        // On first launch the app opens ConferencesView; on later iterations the selected
        // conference is already saved and it opens straight to HomeScreen.
        if (!waitUntil(5_000) { isOnHomeScreen(DAY_PATTERN) }) {
            val conferenceChip = waitForConferenceChip(60_000)
                ?: error("Conference list didn't load; screen: ${describeScreen()}")
            conferenceChip.click()
            check(waitUntil(30_000) { isOnHomeScreen(DAY_PATTERN) }) {
                "Home screen didn't open after selecting a conference; screen: ${describeScreen()}"
            }
        }
    }

    private fun UiDevice.isOnHomeScreen(dayPattern: Pattern): Boolean =
        hasObject(By.text("Bookmarked Sessions")) ||
            hasObject(By.text("No upcoming sessions")) ||
            hasObject(By.text("All Bookmarks")) ||
            hasObject(By.text("Conference Days")) ||
            hasObject(By.text(dayPattern))

    private fun UiDevice.waitForConferenceChip(timeoutMs: Long): UiObject2? {
        val deadline = System.currentTimeMillis() + timeoutMs
        val nonEmpty = Pattern.compile(".+")
        while (System.currentTimeMillis() < deadline) {
            // If an error occurred while the emulator network was still coming up, tap Retry.
            findObject(By.desc("Retry"))?.click()

            val list = findObject(By.scrollable(true))
            val chip = list?.findObjects(By.clickable(true).enabled(true))?.firstOrNull { node ->
                !node.text.isNullOrBlank() || node.hasObject(By.text(nonEmpty))
            }
            if (chip != null) return chip
            Thread.sleep(500)
        }
        return null
    }

    private fun UiDevice.waitUntil(timeoutMs: Long, condition: UiDevice.() -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(250)
        }
        return condition()
    }

    private fun UiDevice.findByScrollingDown(textPattern: Pattern): UiObject2? {
        val selector = By.text(textPattern)
        repeat(6) {
            findObject(selector)?.let { return it }
            swipeDown()
        }
        wait(Until.findObject(selector), 30_000)?.let { return it }
        swipeDown()
        return wait(Until.findObject(selector), 5_000)
    }

    private fun UiDevice.scrollDownUp(swipes: Int) {
        repeat(swipes) { swipeDown() }
        repeat(swipes) { swipeUp() }
    }

    private fun UiDevice.swipeDown() {
        swipe(displayWidth / 2, displayHeight * 3 / 4, displayWidth / 2, displayHeight / 4, 20)
        waitForIdle()
    }

    private fun UiDevice.swipeUp() {
        swipe(displayWidth / 2, displayHeight / 4, displayWidth / 2, displayHeight * 3 / 4, 20)
        waitForIdle()
    }

    private fun UiDevice.describeScreen(): String {
        val texts = findObjects(By.text(Pattern.compile(".+")))
            .mapNotNull { it.text }
            .distinct()
            .take(12)
        val descs = findObjects(By.desc(Pattern.compile(".+")))
            .mapNotNull { it.contentDescription }
            .distinct()
            .take(8)
        return "texts=$texts descs=$descs"
    }

    companion object {
        private const val PACKAGE_NAME = "dev.johnoreilly.confetti"
        private val DAY_PATTERN: Pattern = Pattern.compile(
            "Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday",
        )
        private var conferenceSeeded = false
    }
}
