package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.RedirectingFetcher
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.protocol.Manifest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The developer option that slows Livery's I/O: off by default, and when on, only reads wait. */
class LiveryDevDelayTest {
    private val wait = 200.milliseconds
    private val bytes = "rc:template".encodeUtf8()
    private val fetcher = object : RedirectingFetcher {
        override suspend fun get(url: String, etag: String?) = FetchResult.Ok(bytes, null)
        override suspend fun get(url: String, etag: String?, maxBytes: Long, allowRedirect: (to: String) -> Boolean) = FetchResult.Ok(bytes, null)
    }

    @After fun off() {
        ConfettiLiveryDevOptions.backgroundDelay = Duration.ZERO
    }

    private fun took(block: suspend () -> Unit): Duration {
        val start = TimeSource.Monotonic.markNow()
        runBlocking { block() }
        return start.elapsedNow()
    }

    @Test fun offByDefaultNothingWaits() {
        assertEquals(Duration.ZERO, ConfettiLiveryDevOptions.backgroundDelay)
        val store = DevDelayedBlobStore(MemoryBlobStore())
        val elapsed = took {
            store.put("a", bytes)
            store.get("a")
            DevDelayedFetcher(fetcher).get("https://example.invalid/m", null)
        }
        assertTrue("took $elapsed", elapsed < wait)
    }

    @Test fun readsAndFetchesWaitWhenOn() {
        ConfettiLiveryDevOptions.backgroundDelay = wait
        val store = DevDelayedBlobStore(MemoryBlobStore())
        runBlocking { store.put("a", bytes) }
        assertTrue(took { assertEquals(bytes, store.get("a")) } >= wait)
        assertTrue(took { DevDelayedFetcher(fetcher).get("https://example.invalid/m", null) } >= wait)
        assertTrue(took { DevDelayedFetcher(fetcher).get("https://example.invalid/m", null, 10) { true } } >= wait)
    }

    @Test fun writesNeverWait() {
        ConfettiLiveryDevOptions.backgroundDelay = wait
        val store = DevDelayedBlobStore(MemoryBlobStore())
        val elapsed = took { store.put("a", bytes); store.keys(); store.delete("a") }
        assertTrue("took $elapsed", elapsed < wait)
    }

    @Test fun aBundledCatalogsTemplatesWaitButItsManifestDoesNot() {
        ConfettiLiveryDevOptions.backgroundDelay = wait
        val manifest = Manifest(catalog = "t", serial = 1, generatedAtEpochMs = 0, expiresAtEpochMs = 1)
        val bundled = TemplateRepository.Bundled(manifest) { bytes }.devDelayed()
        val start = TimeSource.Monotonic.markNow()
        assertEquals("t", bundled.manifest.catalog)
        assertTrue(start.elapsedNow() < wait)
        assertTrue(took { assertEquals(bytes, bundled.read("sha")) } >= wait)
    }
}
