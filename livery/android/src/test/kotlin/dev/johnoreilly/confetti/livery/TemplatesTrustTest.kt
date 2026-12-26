package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.livery.client.TrustPolicy
import okio.ByteString.Companion.decodeBase64
import org.junit.Assert.assertEquals

/** What each build accepts from the templates channel. */
val TemplatesTrustTest by testSuite {
    val pub = "38Q2gu6OQR+lzqvfTE5pbEbGEcZ3X9CNAOq1aTa1HmA="

    /** Debug: any channel over https, signed or not (a PR's, a fork's). */
    test("debugTakesUnsignedChannels") {
        assertEquals(TrustPolicy.AllowUnsigned, templatesTrust(signed = false, keyId = "confetti", publicKey = pub))
    }

    /** Release: only manifests signed by the workflow's key, under its key id. */
    test("releaseTrustsOnlyTheWorkflowsKey") {
        val trust = templatesTrust(signed = true, keyId = "confetti", publicKey = pub) as TrustPolicy.Signed
        assertEquals(listOf("confetti"), trust.keys.map { it.keyId })
        assertEquals(pub.decodeBase64(), trust.keys.single().publicKey)
    }

    /** Release with no key in the build trusts nothing (and has no templates URL to fetch). */
    test("releaseWithoutAKeyTrustsNothing") {
        assertEquals(TrustPolicy.Signed(emptyList()), templatesTrust(signed = true, keyId = "confetti", publicKey = ""))
    }
}
