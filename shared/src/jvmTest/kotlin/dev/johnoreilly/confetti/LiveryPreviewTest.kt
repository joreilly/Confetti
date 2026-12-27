package dev.johnoreilly.confetti

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveryPreviewTest {
    @Test
    fun roundTrips() {
        val preview = LiveryPreview(2141, 1_800_000_000_000)
        assertEquals(preview, LiveryPreview.decode(preview.encode()))
    }

    @Test
    fun nothingStoredIsNoPreview() {
        assertNull(LiveryPreview.decode(""))
        assertNull(LiveryPreview.decode("2141"))
        assertNull(LiveryPreview.decode("x@1"))
    }

    @Test
    fun endsAfterItsHour() {
        val preview = LiveryPreview(1, untilEpochMs = 1_000 + LiveryPreview.DURATION_MS)
        assertTrue(preview.isActive(1_000))
        assertFalse(preview.isActive(1_000 + LiveryPreview.DURATION_MS))
    }

    @Test
    fun devSettingsRoundTrip() {
        val dev = LiveryDevSettings(
            slowLoading = true,
            enabledOverride = true,
            forcedSeason = "halloween",
            preview = LiveryPreview(2187, 1_800_000_000_000),
        )
        assertEquals(dev, LiveryDevSettings.decode(dev.encode()))
        assertEquals(LiveryDevSettings(), LiveryDevSettings.decode(""))
        assertEquals(LiveryDevSettings(), LiveryDevSettings.decode("not json"))
    }
}
