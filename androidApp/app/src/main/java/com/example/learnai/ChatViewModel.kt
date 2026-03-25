package com.example.learnai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.learnai.data.ChatRepository
import com.example.learnai.db.DbProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.learnai.ui.ConversationItem
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val api = ChatApi()
    private val settingsStore = com.example.learnai.settings.SettingsStore(app)

    private val repo = ChatRepository(DbProvider.get(app).chatDao())

    private val _baseUrl = MutableStateFlow("")
    val baseUrl: StateFlow<String> = _baseUrl

    private val _conversations = MutableStateFlow<List<ConversationItem>>(emptyList())
    val conversations: StateFlow<List<ConversationItem>> = _conversations

    private val _selectedConversationId = MutableStateFlow<Long?>(null)
    val selectedConversationId: StateFlow<Long?> = _selectedConversationId

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming

    private var streamJob: Job? = null
    private var conversationId: Long? = null

    init {
        viewModelScope.launch {
            _baseUrl.value = settingsStore.current().baseUrl
            settingsStore.settingsFlow.collect { s ->
                _baseUrl.value = s.baseUrl
            }
        }

        viewModelScope.launch {
            repo.observeConversations().collect { rows ->
                _conversations.value = rows.map { c ->
                    ConversationItem(
                        id = c.id,
                        title = c.title ?: "(未命名)",
                        updatedAtMs = c.updatedAtMs,
                    )
                }

                if (_selectedConversationId.value == null) {
                    val first = rows.firstOrNull()
                    _selectedConversationId.value = first?.id
                } else {
                    val selected = _selectedConversationId.value
                    if (selected != null && rows.none { it.id == selected }) {
                        _selectedConversationId.value = rows.firstOrNull()?.id
                    }
                }
            }
        }

        viewModelScope.launch {
            _selectedConversationId
                .flatMapLatest { cid ->
                    conversationId = cid
                    if (cid == null) {
                        flowOf(emptyList())
                    } else {
                        repo.observeMessages(cid)
                    }
                }
                .collect { rows ->
                    _messages.value = rows.map { row ->
                        ChatMessage(
                            role = if (row.role == "user") Role.User else Role.Assistant,
                            content = row.content,
                            id = row.id,
                        )
                    }
                }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || _isStreaming.value) return

        val cid = conversationId
        if (cid == null) return

        val baseUrl = _baseUrl.value
        if (baseUrl.isBlank()) {
            // still allow local persistence; just skip streaming
            viewModelScope.launch {
                repo.addMessage(cid, role = "user", content = text)
                repo.touchConversation(cid)
            }
            return
        }

        _isStreaming.value = true

        streamJob = viewModelScope.launch {
            repo.touchConversation(cid)
            val userMsgId = repo.addMessage(cid, role = "user", content = text)

            // Default title: first user question first 10 chars
            val conv = repo.getConversation(cid)
            if (conv?.title.isNullOrBlank()) {
                val t = text.trim().take(10)
                if (t.isNotBlank()) {
                    repo.renameConversation(cid, t)
                }
            }

            val assistantMsgId = repo.addMessage(cid, role = "assistant", content = "")

            try {
                api.streamV3(
                    baseUrl = baseUrl,
                    messages = _messages.value + ChatMessage(Role.User, text, id = userMsgId),
                    onChunk = { chunk ->
                        viewModelScope.launch {
                            val current = _messages.value.lastOrNull { it.id == assistantMsgId }
                            val updated = (current?.content ?: "") + chunk
                            repo.updateMessageContent(assistantMsgId, updated)
                        }
                    },
                    isCancelled = { streamJob?.isCancelled == true },
                )
            } catch (e: Exception) {
                val msg = e.message ?: "(no message)"
                repo.updateMessageContent(assistantMsgId, "[error] ${e::class.java.simpleName}: $msg")
            } finally {
                repo.touchConversation(cid)
                _isStreaming.value = false
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
    }

    fun selectConversation(conversationId: Long) {
        stop()
        _selectedConversationId.value = conversationId
    }

    fun newConversation() {
        viewModelScope.launch {
            stop()
            _messages.value = emptyList()
            val id = repo.createConversation()
            _selectedConversationId.value = id
        }
    }

    fun renameConversation(conversationId: Long, title: String) {
        viewModelScope.launch {
            repo.renameConversation(conversationId, title.trim())
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            stop()
            repo.deleteConversation(conversationId)
        }
    }
}
