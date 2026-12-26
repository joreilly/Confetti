package dev.johnoreilly.confetti.wear.widget

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.wear.remote.interactions.RemoteActivityHelper
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.wear.di.ConferenceSnapshotGraph
import kotlinx.coroutines.launch
import kotlinx.coroutines.guava.await

/**
 * Directions to the conference venue, from a widget or complication tap: no UI of its own. It opens
 * the watch's maps app on the venue, else the phone's (with a note on the watch saying so), else
 * says there's nowhere to show it.
 */
class DirectionsActivity : ComponentActivity() {
    private val source: ConferenceSnapshotSource by lazy { graph<ConferenceSnapshotGraph>().conferenceSnapshots }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val venue = (source.load() as? ConferenceSnapshotSource.Result.Ready)?.snapshot?.venue
            when {
                venue == null -> toast("No venue to show")
                openOnWatch(venue) -> Unit
                openOnPhone(venue) -> toast("Opened on your phone")
                else -> toast("No maps app found")
            }
            finish()
        }
    }

    private fun openOnWatch(venue: ConferenceSnapshot.Venue): Boolean =
        listOfNotNull(navigationUri(venue), geoUri(venue)).any { uri ->
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }

    private suspend fun openOnPhone(venue: ConferenceSnapshot.Venue): Boolean = runCatching {
        RemoteActivityHelper(this).startRemoteActivity(
            Intent(Intent.ACTION_VIEW, webUri(venue)).addCategory(Intent.CATEGORY_BROWSABLE),
        ).await()
    }.isSuccess

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        /** Turn-by-turn on the watch, where Maps is installed: only with coordinates. */
        fun navigationUri(venue: ConferenceSnapshot.Venue): Uri? =
            if (venue.hasLocation) Uri.parse("google.navigation:q=${venue.latitude},${venue.longitude}") else null

        /** Any maps app, on the venue's pin (or a search for its address). */
        fun geoUri(venue: ConferenceSnapshot.Venue): Uri = if (venue.hasLocation) {
            Uri.parse("geo:${venue.latitude},${venue.longitude}?q=${venue.latitude},${venue.longitude}(${Uri.encode(venue.name)})")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(listOfNotNull(venue.name, venue.address).joinToString(", "))}")
        }

        /** Directions in the phone's browser or maps app. */
        fun webUri(venue: ConferenceSnapshot.Venue): Uri {
            val destination = if (venue.hasLocation) "${venue.latitude},${venue.longitude}"
            else listOfNotNull(venue.name, venue.address).joinToString(", ")
            return Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(destination)}")
        }

        fun intent(context: Context, conference: String): PendingIntent = PendingIntent.getActivity(
            context,
            conference.hashCode(),
            Intent(context, DirectionsActivity::class.java)
                .putExtra("conference", conference)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
