package com.example.learnai

data class ChatMessage(
    val role: Role,
    val content: String,
)

enum class Role {
    User,
    Assistant,
}
