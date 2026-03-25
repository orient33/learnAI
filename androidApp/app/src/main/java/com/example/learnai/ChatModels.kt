package com.example.learnai

data class ChatSource(
    val sourceId: String,
    val chunkId: String,
    val score: Double,
    val content: String,
)

data class ChatMessage(
    val role: Role,
    val content: String,
    val id: Long? = null,
    val sources: List<ChatSource> = emptyList(),
)

enum class Role {
    User,
    Assistant,
}
