package com.example.learnai

data class ChatMessage(
    val role: Role,
    val content: String,
    val id: Long? = null,
)

enum class Role {
    User,
    Assistant,
}
