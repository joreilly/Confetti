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
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern

@LargeTest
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
    fun browse() {
        baselineRule.collect(
            packageName = "dev.johnoreilly.confetti",
        ) {
            pressHome()
            startActivityAndWait()

            // On first launch the app opens the conference picker; on later iterations the
            // selected conference is already saved and it opens straight to HomeScreen (which
            // always shows the Settings EdgeButton).
            val homeSettings = By.desc("Settings")
            if (!device.wait(Until.hasObject(homeSettings), 5_000)) {
                val conferenceChip = device.wait(
                    Until.findObject(By.clickable(true).enabled(true).text(Pattern.compile(".+"))),
                    60_000,
                ) ?: error("Conference list didn't load")
                conferenceChip.click()
                check(device.wait(Until.hasObject(homeSettings), 30_000)) {
                    "Home screen didn't open after selecting a conference"
                }
            }

            // Day chips ("Monday", "Tuesday", ...) sit below Bookmarked Sessions on HomeScreen.
            val dayPattern = Pattern.compile(
                "Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday",
            )
            val dayChip = device.findByScrollingDown(dayPattern)
                ?: error("Conference day chip didn't load")
            dayChip.click()

            // Wait for navigation away from HomeScreen and for real session cards (not disabled
            // PlaceholderButtons) to load on SessionsScreen.
            device.wait(Until.gone(homeSettings), 10_000)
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
}
