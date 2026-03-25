package com.example.learnai.data

import com.example.learnai.db.ChatDao
import com.example.learnai.db.ConversationEntity
import com.example.learnai.db.MessageEntity
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val dao: ChatDao,
) {
    fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

    suspend fun createConversation(nowMs: Long = System.currentTimeMillis()): Long {
        return dao.insertConversation(
            ConversationEntity(createdAtMs = nowMs, updatedAtMs = nowMs, title = null),
        )
    }

    suspend fun renameConversation(conversationId: Long, title: String, nowMs: Long = System.currentTimeMillis()) {
        dao.renameConversation(conversationId, title, nowMs)
    }

    suspend fun deleteConversation(conversationId: Long) {
        dao.deleteConversation(conversationId)
    }

    suspend fun touchConversation(conversationId: Long, nowMs: Long = System.currentTimeMillis()) {
        dao.touchConversation(conversationId, nowMs)
    }

    suspend fun getConversation(conversationId: Long): ConversationEntity? = dao.getConversation(conversationId)

    suspend fun getOrCreateConversationId(nowMs: Long = System.currentTimeMillis()): Long {
        val latest = dao.getLatestConversation()
        if (latest != null) return latest.id

        return dao.insertConversation(
            ConversationEntity(createdAtMs = nowMs, updatedAtMs = nowMs),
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
