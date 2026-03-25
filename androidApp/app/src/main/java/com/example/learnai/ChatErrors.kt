package com.example.learnai

sealed class ChatError(
    open val userMessage: String,
) {
    data class Network(
        override val userMessage: String = "Network error",
    ) : ChatError(userMessage)

    data class Timeout(
        override val userMessage: String = "Request timed out",
    ) : ChatError(userMessage)

    data class Http(
        val code: Int,
        val body: String?,
        override val userMessage: String = if (code == 429) "Too many requests" else "Request failed ($code)",
    ) : ChatError(userMessage)

    data class Cancelled(
        override val userMessage: String = "Cancelled",
    ) : ChatError(userMessage)

    data class Unknown(
        override val userMessage: String = "Unexpected error",
    ) : ChatError(userMessage)
}

sealed class StreamResult {
    data object Completed : StreamResult()

    data class Failed(
        val error: ChatError,
    ) : StreamResult()

    data object Cancelled : StreamResult()
}
