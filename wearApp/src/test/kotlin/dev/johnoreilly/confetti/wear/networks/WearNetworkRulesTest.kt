package dev.johnoreilly.confetti.wear.networks

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class WearNetworkRulesTest {
    @Test
    fun lteNeedsTheSetting() {
        assertThrows(IOException::class.java) { request(onLte = true) }
    }

    @Test
    fun lteIsUsedOnceAllowed() {
        assertEquals(200, request(onLte = true, allowLte = true))
    }

    @Test
    fun otherNetworksNeedNoSetting() {
        assertEquals(200, request())
    }

    @Test
    fun firebaseLogsWaitForCharging() {
        assertThrows(IOException::class.java) { request(FIREBASE_LOGS) }
        assertEquals(200, request(FIREBASE_LOGS, charging = true))
    }

    @Test
    fun firebaseLogsNeedTheSettingOnLte() {
        assertThrows(IOException::class.java) { request(FIREBASE_LOGS, onLte = true, charging = true) }
    }

    /** The status of a request that would reach a server answering 200. */
    private fun request(
        url: String = "https://confetti-app.dev/graphql",
        onLte: Boolean = false,
        allowLte: Boolean = false,
        charging: Boolean = false,
    ): Int = OkHttpClient.Builder()
        .addInterceptor(WearNetworkRules({ onLte }, { allowLte }, { charging }))
        .addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("".toResponseBody()).build()
        }
        .build()
        .newCall(Request.Builder().url(url).build())
        .execute()
        .use { it.code }

    private companion object {
        const val FIREBASE_LOGS = "https://firebaselogging-pa.googleapis.com/v1/firelog/legacy/batchlog"
    }
}
