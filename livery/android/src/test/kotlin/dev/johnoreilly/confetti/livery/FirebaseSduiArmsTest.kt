package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.testSuite
import org.junit.Assert.assertEquals

val FirebaseSduiArmsTest by testSuite {
    /** The apps' default: native everywhere until Remote Config turns Livery on. */
    test("offByDefaultDrawsNative") {
        val arms = FirebaseSduiArms(config = { null }, enabledByDefault = false)
        assertEquals(SduiExperiment.NATIVE, arms.arm("droidcon"))
        assertEquals(false, arms.liveryEnabled)
    }

    /** `livery_enabled=true` draws Livery for every conference: there's no per-series arm. */
    test("theSwitchTurnsLiveryOnEverywhere") {
        val values = mapOf(FirebaseSduiArms.KILL_SWITCH to "true", "sdui_droidcon" to "native")
        val arms = FirebaseSduiArms(config = { values[it] }, enabledByDefault = false)
        assertEquals(SduiExperiment.LIVERY, arms.arm("droidcon"))
        assertEquals(SduiExperiment.LIVERY, arms.arm("kotlinconf"))
        assertEquals(true, arms.liveryEnabled)
    }

    /** `false` is the kill switch, whatever the default. */
    test("theKillSwitchTurnsLiveryOffEverywhere") {
        val arms = FirebaseSduiArms(config = { mapOf(FirebaseSduiArms.KILL_SWITCH to "false")[it] })
        assertEquals(SduiExperiment.NATIVE, arms.arm("droidcon"))
        assertEquals(SduiExperiment.NATIVE, arms.arm("kotlinconf"))
    }

    /** An unreadable switch value is the default: off stays off, only an explicit `true` turns it on. */
    test("anUnreadableValueIsTheDefault") {
        val values = mapOf(FirebaseSduiArms.KILL_SWITCH to "maybe")
        assertEquals(SduiExperiment.NATIVE, FirebaseSduiArms(config = { values[it] }, enabledByDefault = false).arm("droidcon"))
        assertEquals(SduiExperiment.LIVERY, FirebaseSduiArms(config = { values[it] }, enabledByDefault = true).arm("droidcon"))
    }

    test("aForcedArmWins") {
        assertEquals(SduiExperiment.NATIVE, FirebaseSduiArms(forced = SduiExperiment.NATIVE).arm("kotlinconf"))
        val on = FirebaseSduiArms(forced = SduiExperiment.LIVERY, config = { null }, enabledByDefault = false)
        assertEquals(SduiExperiment.LIVERY, on.arm("kotlinconf"))
        assertEquals(true, on.liveryEnabled)
    }

    /** Shaders on Android 13+ unless Remote Config turns them off; nothing turns them on below 13. */
    test("shadersNeedAndroid13AndTheSwitch") {
        val none = FirebaseSduiArms.RemoteValues { null }
        val off = FirebaseSduiArms.RemoteValues { mapOf(FirebaseSduiArms.SHADERS_SWITCH to "false")[it] }
        val on = FirebaseSduiArms.RemoteValues { mapOf(FirebaseSduiArms.SHADERS_SWITCH to "true")[it] }
        assertEquals(true, shadersSupported(sdkInt = 33, config = none))
        assertEquals(false, shadersSupported(sdkInt = 33, config = off))
        assertEquals(false, shadersSupported(sdkInt = 32, config = on))
    }
}
