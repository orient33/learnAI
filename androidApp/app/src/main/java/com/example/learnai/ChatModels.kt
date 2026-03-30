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
    val imageBase64: String? = null,
    val imageMime: String? = null,
)

enum class Role {
    User,
    Assistant,
}
