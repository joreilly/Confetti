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

class LteInterceptorTest {
    @Test
    fun lteNeedsTheSetting() {
        assertThrows(IOException::class.java) { request(onLte = true, allowLte = false) }
    }

    @Test
    fun lteIsUsedOnceAllowed() {
        assertEquals(200, request(onLte = true, allowLte = true))
    }

    @Test
    fun otherNetworksNeverNeedTheSetting() {
        assertEquals(200, request(onLte = false, allowLte = false))
    }

    /** The status of a request that would reach a server answering 200. */
    private fun request(onLte: Boolean, allowLte: Boolean): Int = OkHttpClient.Builder()
        .addInterceptor(LteInterceptor({ onLte }, { allowLte }))
        .addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("".toResponseBody()).build()
        }
        .build()
        .newCall(Request.Builder().url("https://confetti-app.dev/").build())
        .execute()
        .use { it.code }
}
