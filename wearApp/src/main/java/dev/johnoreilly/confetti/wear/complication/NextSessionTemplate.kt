package dev.johnoreilly.confetti.wear.complication

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import dev.johnoreilly.confetti.wear.preview.TestFixtures

/** The next bookmarked session as [ComplicationData]: its title, or the conference's name, and its room. */
object NextSessionTemplate {
    val supportedTypes = listOf(ComplicationType.SHORT_TEXT, ComplicationType.LONG_TEXT)

    val previewData = NextSessionComplicationData(
        TestFixtures.sessionDetails,
        TestFixtures.kotlinConf2023Config,
        launchIntent = null
    )

    fun render(type: ComplicationType, data: NextSessionComplicationData): ComplicationData {
        val title = text(data.sessionDetails?.title ?: data.conference?.name ?: "Confetti")
        val room = text(data.sessionDetails?.room?.name.orEmpty())
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(room, contentDescription = room)
                .setTitle(title)
                .setTapAction(data.launchIntent)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(room, contentDescription = room)
                .setTitle(title)
                .setTapAction(data.launchIntent)
                .build()

            else -> NoDataComplicationData()
        }
    }

    private fun text(value: String) = PlainComplicationText.Builder(value).build()
}
