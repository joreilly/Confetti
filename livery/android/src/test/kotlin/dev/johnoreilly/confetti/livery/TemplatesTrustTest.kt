package dev.johnoreilly.confetti.livery

import ee.schimke.livery.client.TrustPolicy
import okio.ByteString.Companion.decodeBase64
import org.junit.Assert.assertEquals
import org.junit.Test

/** What each build accepts from the templates channel. */
class TemplatesTrustTest {
    private val pub = "38Q2gu6OQR+lzqvfTE5pbEbGEcZ3X9CNAOq1aTa1HmA="

    /** Debug: any channel over https, signed or not (a PR's, a fork's). */
    @Test fun debugTakesUnsignedChannels() {
        assertEquals(TrustPolicy.AllowUnsigned, templatesTrust(signed = false, keyId = "confetti", publicKey = pub))
    }

    /** Release: only manifests signed by the workflow's key, under its key id. */
    @Test fun releaseTrustsOnlyTheWorkflowsKey() {
        val trust = templatesTrust(signed = true, keyId = "confetti", publicKey = pub) as TrustPolicy.Signed
        assertEquals(listOf("confetti"), trust.keys.map { it.keyId })
        assertEquals(pub.decodeBase64(), trust.keys.single().publicKey)
    }

    /** Release with no key in the build trusts nothing (and has no templates URL to fetch). */
    @Test fun releaseWithoutAKeyTrustsNothing() {
        assertEquals(TrustPolicy.Signed(emptyList()), templatesTrust(signed = true, keyId = "confetti", publicKey = ""))
    }
}
