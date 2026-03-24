package com.example.learnai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel : ViewModel() {
    // TODO: make configurable (settings screen / BuildConfig)
    // For real devices during development, use `adb reverse tcp:8000 tcp:8000`.
    private val api = ChatApi(baseUrl = "http://127.0.0.1:8000")

    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(ChatMessage(Role.Assistant, "Hello!")),
    )
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming

    private var streamJob: Job? = null

    fun send(text: String) {
        if (text.isBlank() || _isStreaming.value) return

        val userMsg = ChatMessage(Role.User, text)
        _messages.update { it + userMsg + ChatMessage(Role.Assistant, "") }
        _isStreaming.value = true

        streamJob = viewModelScope.launch {
            try {
                api.streamV3(
                    messages = _messages.value.map {
                        when (it.role) {
                            Role.User -> it
                            Role.Assistant -> it
                        }
                    },
                    onChunk = { chunk ->
                        _messages.update { list ->
                            if (list.isEmpty()) list
                            else {
                                val last = list.last()
                                if (last.role != Role.Assistant) list
                                else list.dropLast(1) + last.copy(content = last.content + chunk)
                            }
                        }
                    },
                    isCancelled = { streamJob?.isCancelled == true },
                )
            } catch (e: Exception) {
                val msg = e.message ?: "(no message)"
                _messages.update { list ->
                    list + ChatMessage(Role.Assistant, "[error] ${e::class.java.simpleName}: $msg")
                }
            } finally {
                _isStreaming.value = false
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
    }
}
