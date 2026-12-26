package dev.johnoreilly.confetti.presentation

interface ConferenceRefresh {
    fun refresh(conference: String, fetchImages: Boolean = false)
}