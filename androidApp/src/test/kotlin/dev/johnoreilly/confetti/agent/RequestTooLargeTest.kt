package dev.johnoreilly.confetti.agent

import com.google.mlkit.genai.common.GenAiException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which failures make the assistant forget the conversation and ask again. */
class RequestTooLargeTest {

    private fun failure(code: Int) = GenAiException("refused", null, code)

    @Test
    fun `a prompt over the limit is too large, wrapped or not`() {
        val tooLarge = failure(GenAiException.ErrorCode.REQUEST_TOO_LARGE)

        assertTrue(tooLarge.isRequestTooLarge())
        assertTrue(IllegalStateException("agent failed", tooLarge).isRequestTooLarge())
    }

    @Test
    fun `any other failure is not`() {
        assertFalse(failure(GenAiException.ErrorCode.BUSY).isRequestTooLarge())
        assertFalse(IllegalStateException("offline").isRequestTooLarge())
    }
}
