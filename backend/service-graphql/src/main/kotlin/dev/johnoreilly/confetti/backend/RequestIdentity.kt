package dev.johnoreilly.confetti.backend

import com.apollographql.apollo.api.ExecutionContext
import com.google.firebase.auth.FirebaseAuthException
import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import dev.johnoreilly.confetti.backend.graphql.DataSource
import dev.johnoreilly.confetti.backend.graphql.DataStoreDataSource
import dev.johnoreilly.confetti.backend.graphql.TestDataSource

/** Which conference a request is about, and who sent it. */
class RequestIdentity(val conference: String, val uid: String?) {
    val maxAge: Long = if (conference == ConferenceId.TestConference.id) 0L else 1800L

    private fun source(): DataSource = when (conference) {
        ConferenceId.TestConference.id -> TestDataSource()
        else -> DataStoreDataSource(conference, uid)
    }

    fun executionContext(): ExecutionContext =
        UidContext(uid) + SourceContext(source()) + ConferenceContext(conference) + MaxAgeContext(maxAge)

    companion object {
        /** Throws a [FirebaseAuthException] for a token that isn't valid. */
        fun of(conference: String?, authorization: String?): RequestIdentity {
            val about = conference ?: ConferenceId.KotlinConf2023.id
            val token = authorization?.substring("Bearer ".length)
            // As many people as a test needs, in the test conference alone.
            val tester = token?.takeIf { about == ConferenceId.TestConference.id && it.startsWith(TESTER) }
            return RequestIdentity(about, tester?.removePrefix(TESTER) ?: token?.firebaseUid())
        }

        private const val TESTER = "testToken-"
    }
}
