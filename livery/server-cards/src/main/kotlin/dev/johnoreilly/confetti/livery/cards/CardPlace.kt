package dev.johnoreilly.confetti.livery.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.compose.LiverySlot

/** Whatever cards the server has for a place, one under the other. A card that nothing can draw takes no room. */
@Composable
fun CardPlace(cards: PlaceCards, designs: CardDesigns, modifier: Modifier = Modifier, theme: Bindings = Bindings.EMPTY) {
    LaunchedEffect(cards) { cards.follow() }
    val shown by cards.cards.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (card in shown) key(card.id) {
            LiverySlot(item = card.id, data = card to theme, host = designs.host, modifier = Modifier.fillMaxWidth(), fallback = {}) {
                designs.plan(card, theme)
            }
        }
    }
}
