package com.example.learnai.voice

enum class VoiceAgentPhase {
    Idle,
    Recording,
    Transcribing,
    Thinking,
    Speaking,
    Error,
}

data class VoiceAgentUiState(
    val phase: VoiceAgentPhase = VoiceAgentPhase.Idle,
    val asrText: String? = null,
    val lastError: String? = null,
)
