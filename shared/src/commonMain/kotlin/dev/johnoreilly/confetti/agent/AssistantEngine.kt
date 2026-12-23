package dev.johnoreilly.confetti.agent

/** What answers the conference assistant's questions, where the platform offers a choice. */
enum class AssistantEngine {
    /** A model on the device: questions don't leave it, but few devices have one. */
    ON_DEVICE,

    /** A cloud model: works on more devices, but questions are sent to it. */
    CLOUD;

    companion object {
        val Default = ON_DEVICE

        fun fromString(value: String?): AssistantEngine =
            entries.firstOrNull { it.name == value } ?: Default
    }
}
