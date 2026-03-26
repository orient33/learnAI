package com.example.learnai

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun IngestScreen(
    vm: ChatViewModel,
) {
    val ctx = LocalContext.current
    val baseUrl by vm.baseUrl.collectAsState()

    var collection by remember { mutableStateOf("default") }
    var sourceId by remember { mutableStateOf("") }
    var contentType by remember { mutableStateOf("text/markdown") }
    var chunkSize by remember { mutableStateOf("800") }
    var chunkOverlap by remember { mutableStateOf("120") }

    var content by remember { mutableStateOf("") }

    val uiState by vm.ingestState.collectAsState()
    val collectionsState by vm.collectionsState.collectAsState()

    var showClearConfirm by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val text = readTextFromUri(ctx, uri)
                if (text != null) {
                    content = text
                    if (sourceId.isBlank()) {
                        sourceId = guessSourceId(ctx, uri)
                    }
                    if (contentType.isBlank()) {
                        contentType = guessContentType(uri)
                    }
                } else {
                    vm.setIngestError("无法读取文件")
                }
            }
        },
    )

    LaunchedEffect(uiState.lastUsedSourceId) {
        if (sourceId.isBlank() && uiState.lastUsedSourceId != null) {
            sourceId = uiState.lastUsedSourceId!!
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("导入（Ingest）", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("baseUrl：$baseUrl", style = MaterialTheme.typography.bodySmall)

                OutlinedTextField(
                    value = collection,
                    onValueChange = { collection = it },
                    label = { Text("Collection") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = collectionsState.status != CollectionsStatus.Loading,
                        onClick = { vm.refreshCollections() },
                    ) {
                        Text(if (collectionsState.status == CollectionsStatus.Loading) "刷新中..." else "刷新列表")
                    }

                    if (collectionsState.status == CollectionsStatus.Error && !collectionsState.lastError.isNullOrBlank()) {
                        Text(
                            collectionsState.lastError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (collectionsState.collections.isNotEmpty()) {
                    Text(
                        "Collections (${collectionsState.collections.size}):",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    collectionsState.collections.forEach { c ->
                        val selected = collection == c
                        Text(
                            text = if (selected) "✓ $c" else c,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    collection = c
                                    vm.setIngestError("已选择：$c")
                                }
                                .padding(vertical = 4.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = sourceId,
                    onValueChange = { sourceId = it },
                    label = { Text("source_id") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = contentType,
                    onValueChange = { contentType = it },
                    label = { Text("content_type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = chunkSize,
                        onValueChange = { chunkSize = it },
                        label = { Text("chunk_size") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = chunkOverlap,
                        onValueChange = { chunkOverlap = it },
                        label = { Text("chunk_overlap") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { openDocLauncher.launch(arrayOf("text/plain", "text/markdown")) }) {
                        Text("选择文件")
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Button(
                        enabled = uiState.status != IngestStatus.Ingesting,
                        onClick = {
                            vm.ingest(
                                collection = collection.trim().ifBlank { "default" },
                                sourceId = sourceId.trim().ifBlank { "pasted" },
                                contentType = contentType.trim().ifBlank { "text/plain" },
                                content = content,
                                chunkSize = chunkSize.toIntOrNull() ?: 800,
                                chunkOverlap = chunkOverlap.toIntOrNull() ?: 120,
                            )
                        },
                    ) {
                        Text(if (uiState.status == IngestStatus.Ingesting) "导入中..." else "导入")
                    }

                    Button(
                        enabled = uiState.status != IngestStatus.Ingesting,
                        onClick = { showClearConfirm = true },
                    ) {
                        Text("清空")
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("内容（粘贴或从文件读取）") },
                    minLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                when (uiState.status) {
                    IngestStatus.Idle -> {}
                    IngestStatus.Ingesting -> Text("处理中...", style = MaterialTheme.typography.bodySmall)
                    IngestStatus.Success -> {
                        val r = uiState.lastResult
                        val c = uiState.lastClearResult
                        when {
                            r != null -> {
                                Text(
                                    "完成：collection=${r.collection}，chunks_added=${r.chunksAdded}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            c != null -> {
                                Text(
                                    "已清空：collection=${c.collection}，deleted=${c.deleted}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    IngestStatus.Error -> {
                        if (!uiState.lastError.isNullOrBlank()) {
                            Text(uiState.lastError!!, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        if (showClearConfirm) {
            val col = collection.trim().ifBlank { "default" }

            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = { Text("清空 collection？") },
                text = { Text("将清空 collection：$col\n此操作不可恢复。") },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearConfirm = false
                            vm.clearCollection(col)
                        },
                    ) {
                        Text("确认清空")
                    }
                },
                dismissButton = {
                    Button(onClick = { showClearConfirm = false }) {
                        Text("取消")
                    }
                },
            )
        }

        Text(
            "提示：真机可用 adb reverse tcp:8000 tcp:8000，然后把 host 配成 127.0.0.1。",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private suspend fun readTextFromUri(context: Context, uri: Uri): String? {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader().use { it.readText() }
            }
        } catch (_: Exception) {
            null
        }
    }
}

private fun guessSourceId(context: Context, uri: Uri): String {
    val name = try {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && it.moveToFirst()) it.getString(idx) else null
        }
    } catch (_: Exception) {
        null
    }

    return name ?: uri.lastPathSegment ?: "document"
}

private fun guessContentType(uri: Uri): String {
    val s = uri.toString().lowercase()
    return when {
        s.endsWith(".md") || s.endsWith(".markdown") -> "text/markdown"
        s.endsWith(".txt") -> "text/plain"
        else -> "text/plain"
    }
}
