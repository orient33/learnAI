package com.example.learnai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.learnai.data.ChatRepository
import com.example.learnai.db.DbProvider
import com.example.learnai.image.VisionApi
import com.example.learnai.image.VisionImageTrailerParser
import com.example.learnai.image.VisionTrailerParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.learnai.ui.ConversationItem
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IngestStatus {
    Idle,
    Ingesting,
    Success,
    Error,
}

data class IngestUiState(
    val status: IngestStatus = IngestStatus.Idle,
    val lastResult: IngestApi.IngestResult? = null,
    val lastError: String? = null,
    val lastUsedSourceId: String? = null,
    val lastClearResult: CollectionsApi.ClearResult? = null,
)

enum class CollectionsStatus {
    Idle,
    Loading,
    Success,
    Error,
}

data class CollectionsUiState(
    val status: CollectionsStatus = CollectionsStatus.Idle,
    val collections: List<String> = emptyList(),
    val lastError: String? = null,
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val api = ChatApi()
    private val ingestApi = IngestApi()
    private val collectionsApi = CollectionsApi()
    private val visionApi = VisionApi()
    private val settingsStore = com.example.learnai.settings.SettingsStore(app)

    private val asr = com.example.learnai.voice.AsrClient(app.applicationContext)
    private val tts = com.example.learnai.voice.TtsPlayer(app.applicationContext)

    private val repo = ChatRepository(DbProvider.get(app).chatDao())

    private val maxHistoryChars = 12_000
    private val maxOutputTokens = 2_048

    private val _baseUrl = MutableStateFlow("")
    val baseUrl: StateFlow<String> = _baseUrl

    private val _autoSpeak = MutableStateFlow(true)
    val autoSpeak: StateFlow<Boolean> = _autoSpeak

    private val _voiceState = MutableStateFlow(com.example.learnai.voice.VoiceAgentUiState())
    val voiceState: StateFlow<com.example.learnai.voice.VoiceAgentUiState> = _voiceState

    private val _conversations = MutableStateFlow<List<ConversationItem>>(emptyList())
    val conversations: StateFlow<List<ConversationItem>> = _conversations

    private val _selectedConversationId = MutableStateFlow<Long?>(null)
    val selectedConversationId: StateFlow<Long?> = _selectedConversationId

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming

    private val _lastError = MutableStateFlow<ChatError?>(null)
    val lastError: StateFlow<ChatError?> = _lastError

    private val _canRetry = MutableStateFlow(false)
    val canRetry: StateFlow<Boolean> = _canRetry

    private val _ingestState = MutableStateFlow(IngestUiState())
    val ingestState: StateFlow<IngestUiState> = _ingestState

    private val _collectionsState = MutableStateFlow(CollectionsUiState())
    val collectionsState: StateFlow<CollectionsUiState> = _collectionsState

    private var streamJob: Job? = null
    private var conversationId: Long? = null

    private var lastUserText: String? = null

    init {
        tts.init()

        viewModelScope.launch {
            val current = settingsStore.current()
            _baseUrl.value = current.baseUrl
            _autoSpeak.value = current.autoSpeak

            settingsStore.settingsFlow.collect { s ->
                _baseUrl.value = s.baseUrl
                _autoSpeak.value = s.autoSpeak

                if (!s.autoSpeak) {
                    stopSpeaking()
                }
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
                    // Preserve in-memory fields (e.g. sources) when DB rows update.
                    val prevById = _messages.value.associateBy { it.id }

                    _messages.value = rows.map { row ->
                        val role = if (row.role == "user") Role.User else Role.Assistant
                        val prev = prevById[row.id]

                        val parsed = VisionImageTrailerParser.parse(row.content)

                        ChatMessage(
                            role = role,
                            content = parsed.content,
                            id = row.id,
                            sources = prev?.sources ?: emptyList(),
                            imageBase64 = parsed.imageBase64,
                            imageMime = parsed.imageMime,
                        )
                    }
                }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || _isStreaming.value) return
        stopSpeaking()
        sendInternal(text, isRetry = false)
    }

    fun startVoiceInput() {
        if (_isStreaming.value) return
        stopSpeaking()

        _voiceState.value = com.example.learnai.voice.VoiceAgentUiState(phase = com.example.learnai.voice.VoiceAgentPhase.Recording)

        asr.startOneShot(
            onPartial = { partial ->
                _voiceState.value = _voiceState.value.copy(asrText = partial)
            },
            onFinal = { res ->
                res
                    .onSuccess { text ->
                        _voiceState.value = com.example.learnai.voice.VoiceAgentUiState(phase = com.example.learnai.voice.VoiceAgentPhase.Thinking, asrText = text)
                        sendInternal(text, isRetry = false)
                    }
                    .onFailure { e ->
                        _voiceState.value = com.example.learnai.voice.VoiceAgentUiState(phase = com.example.learnai.voice.VoiceAgentPhase.Error, lastError = e.message)
                    }
            },
        )
    }

    fun stopVoiceInput() {
        asr.cancel()
        if (_voiceState.value.phase == com.example.learnai.voice.VoiceAgentPhase.Recording || _voiceState.value.phase == com.example.learnai.voice.VoiceAgentPhase.Transcribing) {
            _voiceState.value = com.example.learnai.voice.VoiceAgentUiState(phase = com.example.learnai.voice.VoiceAgentPhase.Idle)
        }
    }

    fun stopSpeaking() {
        tts.stop()
        if (_voiceState.value.phase == com.example.learnai.voice.VoiceAgentPhase.Speaking) {
            _voiceState.value = _voiceState.value.copy(phase = com.example.learnai.voice.VoiceAgentPhase.Idle)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoSpeak(enabled)
            if (!enabled) stopSpeaking()
        }
    }

    fun retryLast() {
        if (_isStreaming.value || !_canRetry.value) return
        val t = lastUserText ?: return
        sendInternal(t, isRetry = true)
    }

    private fun sendInternal(text: String, isRetry: Boolean) {
        val cid = conversationId
        if (cid == null) return

        val baseUrl = _baseUrl.value
        if (baseUrl.isBlank()) {
            viewModelScope.launch {
                repo.addMessage(cid, role = "user", content = text)
                repo.touchConversation(cid)
            }
            return
        }

        _lastError.value = null
        _canRetry.value = false
        _isStreaming.value = true

        streamJob = viewModelScope.launch {
            repo.touchConversation(cid)

            val userMsgId = if (isRetry) null else repo.addMessage(cid, role = "user", content = text)
            if (!isRetry) {
                lastUserText = text
            }

            // Default title: first user question first 10 chars
            val conv = repo.getConversation(cid)
            if (!isRetry && conv?.title.isNullOrBlank()) {
                val t = text.trim().take(10)
                if (t.isNotBlank()) {
                    repo.renameConversation(cid, t)
                }
            }

            val assistantMsgId = repo.addMessage(cid, role = "assistant", content = "")
            val raw = StringBuilder()

            val result = api.streamV3(
                baseUrl = baseUrl,
                messages = _messages.value + ChatMessage(Role.User, text, id = userMsgId),
                maxHistoryChars = maxHistoryChars,
                maxOutputTokens = maxOutputTokens,
                onChunk = { chunk ->
                    raw.append(chunk)
                    viewModelScope.launch {
                        val current = _messages.value.lastOrNull { it.id == assistantMsgId }
                        val updated = (current?.content ?: "") + chunk
                        repo.updateMessageContent(assistantMsgId, updated)
                    }
                },
                isCancelled = { streamJob?.isCancelled == true },
                path = "/chat/stream/v3_rag",
            )

            when (result) {
                StreamResult.Completed -> {
                    val parsed = RagTrailerParser.parse(raw.toString())

                    // Persist only the answer text; sources live in memory (ChatMessage.sources) for now.
                    repo.updateMessageContent(assistantMsgId, parsed.answerText)

                    if (parsed.sources.isNotEmpty()) {
                        _messages.value = _messages.value.map {
                            if (it.id == assistantMsgId) it.copy(content = parsed.answerText, sources = parsed.sources) else it
                        }
                    }

                    if (_autoSpeak.value) {
                        _voiceState.value = _voiceState.value.copy(phase = com.example.learnai.voice.VoiceAgentPhase.Speaking)
                        tts.speak(parsed.answerText)
                    }
                }

                StreamResult.Cancelled -> {
                    repo.updateMessageContent(assistantMsgId, "[cancelled]")
                }

                is StreamResult.Failed -> {
                    _lastError.value = result.error
                    _canRetry.value = true

                    val code = when (val e = result.error) {
                        is ChatError.Network -> "NETWORK"
                        is ChatError.Timeout -> "TIMEOUT"
                        is ChatError.Http -> "HTTP_${e.code}"
                        is ChatError.Cancelled -> "CANCELLED"
                        is ChatError.Unknown -> "UNKNOWN"
                    }
                    repo.updateMessageContent(assistantMsgId, "[error][$code] ${result.error.userMessage}")
                }
            }

            repo.touchConversation(cid)
            _isStreaming.value = false
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
        stopSpeaking()
    }

    fun appendSystemError(message: String) {
        viewModelScope.launch {
            val cid = selectedConversationId.value ?: repo.getOrCreateConversationId()
            repo.addMessage(
                conversationId = cid,
                role = "assistant",
                content = "[error][LOCAL] $message",
            )
        }
    }

    fun sendVision(
        prompt: String,
        imageBase64: String,
        imageMime: String?,
    ) {
        streamJob?.cancel()
        _lastError.value = null

        viewModelScope.launch {
            val cid = selectedConversationId.value ?: repo.getOrCreateConversationId()
            repo.touchConversation(cid)

            // Store the user prompt as a normal user message (embed image as a trailer for UI preview).
            val visionTrailer = buildString {
                append("\n\n[[VISION_IMAGE]]\n")
                append(imageMime ?: "")
                append("\n")
                append(imageBase64)
                append("\n[[/VISION_IMAGE]]")
            }
            repo.addMessage(cid, role = "user", content = prompt + visionTrailer)

            val assistantMsgId = repo.addMessage(cid, role = "assistant", content = "")
            _isStreaming.value = true

            val baseUrl = _baseUrl.value
            if (baseUrl.isBlank()) {
                repo.updateMessageContent(assistantMsgId, "[error][CONFIG] baseUrl is blank")
                _isStreaming.value = false
                return@launch
            }

            val raw = StringBuilder()

            val result = visionApi.streamV3Vision(
                baseUrl = baseUrl,
                prompt = prompt,
                imageBase64 = imageBase64,
                imageMime = imageMime,
                onChunk = { chunk ->
                    raw.append(chunk)
                    val parsed = VisionTrailerParser.parse(raw.toString())
                    viewModelScope.launch {
                        repo.updateMessageContent(assistantMsgId, parsed.answerText)
                    }
                },
                isCancelled = { streamJob?.isCancelled == true },
            )

            if (result is StreamResult.Failed) {
                _lastError.value = result.error
                val code = when (val e = result.error) {
                    is ChatError.Network -> "NETWORK"
                    is ChatError.Timeout -> "TIMEOUT"
                    is ChatError.Http -> "HTTP_${e.code}"
                    is ChatError.Cancelled -> "CANCELLED"
                    is ChatError.Unknown -> "UNKNOWN"
                }
                repo.updateMessageContent(assistantMsgId, "[error][$code] ${result.error.userMessage}")
            } else {
                val parsed = VisionTrailerParser.parse(raw.toString())
                repo.updateMessageContent(assistantMsgId, parsed.answerText)
            }

            _isStreaming.value = false
        }.also { job ->
            streamJob = job
        }
    }

    fun prepareImageBase64(uri: android.net.Uri): Pair<String, String> {
        val ctx = getApplication<Application>().applicationContext
        val resolver = ctx.contentResolver

        val mime = resolver.getType(uri) ?: "image/jpeg"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Cannot read image")

        // Decode with a cap to avoid OOM.
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)

        val maxSide = 1600
        var sampleSize = 1
        while (opts.outWidth / sampleSize > maxSide || opts.outHeight / sampleSize > maxSide) {
            sampleSize *= 2
        }

        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Cannot decode image")

        val out = java.io.ByteArrayOutputStream()
        val format = if (mime == "image/png") android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG
        val quality = if (format == android.graphics.Bitmap.CompressFormat.PNG) 100 else 80
        bmp.compress(format, quality, out)

        val b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
        return b64 to mime
    }

    fun ingest(
        collection: String,
        sourceId: String,
        content: String,
        contentType: String,
        chunkSize: Int,
        chunkOverlap: Int,
    ) {
        val baseUrl = _baseUrl.value
        if (baseUrl.isBlank()) {
            _ingestState.value = IngestUiState(status = IngestStatus.Error, lastError = "baseUrl is blank")
            return
        }

        if (content.isBlank()) {
            _ingestState.value = IngestUiState(status = IngestStatus.Error, lastError = "内容不能为空")
            return
        }

        _ingestState.value = IngestUiState(
            status = IngestStatus.Ingesting,
            lastUsedSourceId = sourceId,
            lastClearResult = null,
        )

        viewModelScope.launch {
            val result = ingestApi.ingest(
                baseUrl = baseUrl,
                sourceId = sourceId,
                content = content,
                contentType = contentType,
                collection = collection,
                chunkSize = chunkSize,
                chunkOverlap = chunkOverlap,
            )

            result
                .onSuccess { r ->
                    _ingestState.value = IngestUiState(
                        status = IngestStatus.Success,
                        lastResult = r,
                        lastUsedSourceId = sourceId,
                    )
                }
                .onFailure { e ->
                    _ingestState.value = IngestUiState(
                        status = IngestStatus.Error,
                        lastError = e.message ?: "ingest failed",
                        lastUsedSourceId = sourceId,
                    )
                }
        }
    }

    fun clearCollection(collection: String) {
        val baseUrl = _baseUrl.value
        if (baseUrl.isBlank()) {
            _ingestState.value = _ingestState.value.copy(status = IngestStatus.Error, lastError = "baseUrl is blank")
            return
        }

        _ingestState.value = _ingestState.value.copy(
            status = IngestStatus.Ingesting,
            lastError = null,
            lastResult = null,
            lastClearResult = null,
        )

        viewModelScope.launch {
            val result = collectionsApi.clear(
                baseUrl = baseUrl,
                collection = collection,
            )

            result
                .onSuccess { r ->
                    _ingestState.value = _ingestState.value.copy(
                        status = IngestStatus.Success,
                        lastClearResult = r,
                    )
                }
                .onFailure { e ->
                    _ingestState.value = _ingestState.value.copy(
                        status = IngestStatus.Error,
                        lastError = e.message ?: "clear failed",
                    )
                }
        }
    }

    fun refreshCollections() {
        val baseUrl = _baseUrl.value
        if (baseUrl.isBlank()) {
            _collectionsState.value = CollectionsUiState(status = CollectionsStatus.Error, lastError = "baseUrl is blank")
            return
        }

        _collectionsState.value = _collectionsState.value.copy(status = CollectionsStatus.Loading, lastError = null)

        viewModelScope.launch {
            val result = collectionsApi.list(baseUrl = baseUrl)
            result
                .onSuccess { r ->
                    _collectionsState.value = CollectionsUiState(
                        status = CollectionsStatus.Success,
                        collections = r.collections,
                    )
                }
                .onFailure { e ->
                    _collectionsState.value = CollectionsUiState(
                        status = CollectionsStatus.Error,
                        lastError = e.message ?: "list failed",
                    )
                }
        }
    }

    fun setIngestError(message: String) {
        _ingestState.value = _ingestState.value.copy(status = IngestStatus.Error, lastError = message)
    }

    fun selectConversation(conversationId: Long) {
        stop()
        stopVoiceInput()
        _selectedConversationId.value = conversationId
    }

    fun newConversation() {
        viewModelScope.launch {
            stop()
            stopVoiceInput()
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
            stopVoiceInput()
            repo.deleteConversation(conversationId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopVoiceInput()
        stopSpeaking()
        asr.destroy()
        tts.shutdown()
    }
}
