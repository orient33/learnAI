package com.example.learnai

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.learnai.ui.MarkdownText
import com.example.learnai.ui.SourcesList

@Composable
fun ChatScreen(
    vm: ChatViewModel,
    modifier: Modifier = Modifier,
) {
    val messages by vm.messages.collectAsState()
    val isStreaming by vm.isStreaming.collectAsState()
    val lastError by vm.lastError.collectAsState()
    val canRetry by vm.canRetry.collectAsState()
    val voiceState by vm.voiceState.collectAsState()

    val ctx = LocalContext.current
    val requestMicPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) vm.startVoiceInput() else vm.stopVoiceInput()
        },
    )

    var input by remember { mutableStateOf("") }

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedImageBase64 by remember { mutableStateOf<String?>(null) }
    var selectedImageMime by remember { mutableStateOf<String?>(null) }

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            selectedImageUri = uri
        },
    )

    LaunchedEffect(selectedImageUri) {
        val uri = selectedImageUri ?: return@LaunchedEffect
        try {
            val (b64, mime) = vm.prepareImageBase64(uri)
            selectedImageBase64 = b64
            selectedImageMime = mime
        } catch (e: Exception) {
            selectedImageUri = null
            selectedImageBase64 = null
            selectedImageMime = null
            // Fallback: surface via assistant bubble.
            vm.appendSystemError("图片处理失败：${e.message ?: "unknown"}")
        }
    }

    Column(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages) { msg ->
                MessageBubble(msg)
            }

            val asr = voiceState.asrText
            if (!asr.isNullOrBlank()) {
                item {
                    AsrPreviewBubble(text = asr)
                }
            }
        }

        if (lastError != null && canRetry && !isStreaming) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = lastError?.userMessage ?: "",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { vm.retryLast() }) {
                    Text("Retry")
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Gallery (session-scoped): pick image -> encode base64 -> next Send uses vision.
                    IconButton(
                        enabled = !isStreaming,
                        onClick = { pickImage.launch("image/*") },
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null)
                    }

                    // Camera placeholder (to be implemented later).
                    IconButton(
                        enabled = false,
                        onClick = {},
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                    }

                    IconButton(
                        enabled = !isStreaming,
                        onClick = {},
                        modifier = Modifier.pointerInteropFilter { ev ->
                            when (ev.action) {
                                android.view.MotionEvent.ACTION_DOWN -> {
                                    val granted = ContextCompat.checkSelfPermission(
                                        ctx,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED

                                    if (granted) {
                                        vm.startVoiceInput()
                                    } else {
                                        requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
                                    }

                                    true
                                }

                                android.view.MotionEvent.ACTION_UP,
                                android.view.MotionEvent.ACTION_CANCEL -> {
                                    vm.stopVoiceInput()
                                    true
                                }

                                else -> false
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null)
                    }
                }

                if (isStreaming) {
                    Button(onClick = { vm.stop() }) { Text("Stop") }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    modifier = Modifier.weight(1f),
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        val hint = when (voiceState.phase) {
                            com.example.learnai.voice.VoiceAgentPhase.Recording -> "Listening..."
                            com.example.learnai.voice.VoiceAgentPhase.Thinking -> "Thinking..."
                            com.example.learnai.voice.VoiceAgentPhase.Speaking -> "Speaking..."
                            com.example.learnai.voice.VoiceAgentPhase.Error -> voiceState.lastError ?: "Voice error"
                            else -> if (selectedImageBase64 != null) "Ask about the selected image..." else "Say something..."
                        }
                        Text(hint)
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (selectedImageBase64 != null) {
                                val b64 = selectedImageBase64 ?: return@KeyboardActions
                                val mime = selectedImageMime
                                selectedImageUri = null
                                selectedImageBase64 = null
                                selectedImageMime = null
                                vm.sendVision(prompt = input, imageBase64 = b64, imageMime = mime)
                                input = ""
                            } else {
                                vm.send(input)
                                input = ""
                            }
                        },
                    ),
                    singleLine = true,
                )

                if (!isStreaming) {
                    Button(
                        onClick = {
                            if (selectedImageBase64 != null) {
                                val b64 = selectedImageBase64 ?: return@Button
                                val mime = selectedImageMime
                                selectedImageUri = null
                                selectedImageBase64 = null
                                selectedImageMime = null
                                vm.sendVision(prompt = input, imageBase64 = b64, imageMime = mime)
                                input = ""
                            } else {
                                vm.send(input)
                                input = ""
                            }
                        },
                    ) {
                        Text("Send")
                    }
                }
            }
        }
    }
}

@Composable
private fun AsrPreviewBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp))
                .padding(10.dp),
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage) {
    val isUser = msg.role == Role.User
    val bg = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .background(bg, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MarkdownText(
                markdown = msg.content,
            )

            val b64 = msg.imageBase64
            if (!b64.isNullOrBlank()) {
                val bmp = remember(b64) {
                    try {
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } catch (_: Exception) {
                        null
                    }
                }

                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }

            if (!isUser) {
                SourcesList(sources = msg.sources)
            }
        }
    }
}
