package com.example.learnai.data

import com.example.learnai.db.ChatDao
import com.example.learnai.db.ConversationEntity
import com.example.learnai.db.MessageEntity
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val dao: ChatDao,
) {
    suspend fun getOrCreateConversationId(nowMs: Long = System.currentTimeMillis()): Long {
        val latest = dao.getLatestConversation()
        if (latest != null) return latest.id

        return dao.insertConversation(
            ConversationEntity(createdAtMs = nowMs),
        )
    }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> = dao.observeMessages(conversationId)

    suspend fun addMessage(
        conversationId: Long,
        role: String,
        content: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        return dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role,
                content = content,
                createdAtMs = nowMs,
            ),
        )
    }

    suspend fun updateMessageContent(messageId: Long, content: String) {
        val current = dao.getMessage(messageId) ?: return
        dao.updateMessage(current.copy(content = content))
    }

    suspend fun deleteAllConversations() {
        dao.deleteAllConversations()
    }
}
