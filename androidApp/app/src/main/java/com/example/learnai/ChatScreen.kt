package com.example.learnai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import com.example.learnai.ui.MarkdownText
import com.example.learnai.ui.SourcesList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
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
                        else -> "Say something..."
                    }
                    Text(hint)
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        vm.send(input)
                        input = ""
                    },
                ),
                singleLine = true,
            )

            IconButton(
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

            if (isStreaming) {
                Button(onClick = { vm.stop() }) { Text("Stop") }
            } else {
                Button(
                    onClick = {
                        vm.send(input)
                        input = ""
                    },
                ) {
                    Text("Send")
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
    val fg = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .background(bg, RoundedCornerShape(12.dp))
                .padding(10.dp),
        ) {
            MarkdownText(
                markdown = msg.content,
            )
            if (!isUser) {
                SourcesList(sources = msg.sources)
            }
        }
    }
}
