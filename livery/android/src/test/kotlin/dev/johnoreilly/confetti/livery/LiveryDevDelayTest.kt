package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.RedirectingFetcher
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.protocol.Manifest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** The developer option that slows Livery's I/O: off by default, and when on, only reads wait. */
val LiveryDevDelayTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    testFixture { LiveryDevDelayTestFixture() } closeWith { off() } asContextForEach {
        test("offByDefaultNothingWaits") {
            assertEquals(Duration.ZERO, ConfettiLiveryDevOptions.backgroundDelay)
            val store = DevDelayedBlobStore(MemoryBlobStore())
            val elapsed = took {
                store.put("a", bytes)
                store.get("a")
                DevDelayedFetcher(fetcher).get("https://example.invalid/m", null)
            }
            assertTrue("took $elapsed", elapsed < wait)
        }

        test("readsAndFetchesWaitWhenOn") {
            ConfettiLiveryDevOptions.backgroundDelay = wait
            val store = DevDelayedBlobStore(MemoryBlobStore())
            store.put("a", bytes)
            assertTrue(took { assertEquals(bytes, store.get("a")) } >= wait)
            assertTrue(took { DevDelayedFetcher(fetcher).get("https://example.invalid/m", null) } >= wait)
            assertTrue(took { DevDelayedFetcher(fetcher).get("https://example.invalid/m", null, 10) { true } } >= wait)
        }

        test("writesNeverWait") {
            ConfettiLiveryDevOptions.backgroundDelay = wait
            val store = DevDelayedBlobStore(MemoryBlobStore())
            val elapsed = took { store.put("a", bytes); store.keys(); store.delete("a") }
            assertTrue("took $elapsed", elapsed < wait)
        }

        test("aBundledCatalogsTemplatesWaitButItsManifestDoesNot") {
            ConfettiLiveryDevOptions.backgroundDelay = wait
            val manifest = Manifest(catalog = "t", serial = 1, generatedAtEpochMs = 0, expiresAtEpochMs = 1)
            val bundled = TemplateRepository.Bundled(manifest) { bytes }.devDelayed()
            val start = TimeSource.Monotonic.markNow()
            assertEquals("t", bundled.manifest.catalog)
            assertTrue(start.elapsedNow() < wait)
            assertTrue(took { assertEquals(bytes, bundled.read("sha")) } >= wait)
        }
    }
}

private class LiveryDevDelayTestFixture {
    val wait = 200.milliseconds
    val bytes = "rc:template".encodeUtf8()
    val fetcher = object : RedirectingFetcher {
        override suspend fun get(url: String, etag: String?) = FetchResult.Ok(bytes, null)
        override suspend fun get(url: String, etag: String?, maxBytes: Long, allowRedirect: (to: String) -> Boolean) = FetchResult.Ok(bytes, null)
    }

    suspend fun took(block: suspend () -> Unit): Duration {
        val start = TimeSource.Monotonic.markNow()
        block()
        return start.elapsedNow()
    }

    fun off() {
        ConfettiLiveryDevOptions.backgroundDelay = Duration.ZERO
    }
}
