package dev.johnoreilly.confetti.wear

import androidx.compose.ui.graphics.Color
import dev.johnoreilly.confetti.auth.User

data class AppUiState(
    val defaultConference: String? = null,
    val seedColor: Color?,
    val user: User? = null
)
