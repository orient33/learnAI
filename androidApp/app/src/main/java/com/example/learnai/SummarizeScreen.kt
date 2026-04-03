package com.example.learnai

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.learnai.local.LocalSummarizer
import com.example.learnai.settings.SettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SummarizeScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val store = remember { SettingsStore(ctx.applicationContext) }
    val summarizer = remember { LocalSummarizer(ctx.applicationContext, store) }

    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    val outputBuf = remember { StringBuilder() }
    var status by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableStateOf(0) }

    LaunchedEffect(running) {
        if (!running) {
            elapsedSec = 0
            return@LaunchedEffect
        }
        elapsedSec = 0
        while (running) {
            delay(1_000)
            elapsedSec += 1
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("端侧总结（llama.cpp）", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("输入文本") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !running,
                        onClick = {
                            scope.launch {
                                status = "准备并加载模型（首次会拷贝很久）..."
                                try {
                                    val path = summarizer.ensureModelReadyAndLoaded()
                                    status = "模型已加载：$path"
                                } catch (e: Exception) {
                                    status = "失败：${e.message}"
                                }
                            }
                        },
                    ) {
                        Text("加载模型")
                    }

                    Button(
                        enabled = !running,
                        onClick = {
                            if (input.isBlank()) {
                                status = "请输入要总结的文本"
                                return@Button
                            }
                            running = true
                            outputBuf.setLength(0)
                            output = ""
                            status = "生成中... (${elapsedSec}s)"

                            scope.launch {
                                try {
                                    var lastUiMs = android.os.SystemClock.uptimeMillis()
                                    summarizer.summarizeStream(input, maxChars = 100) { chunk ->
                                        outputBuf.append(chunk)

                                        val now = android.os.SystemClock.uptimeMillis()
                                        if (now - lastUiMs >= 100) {
                                            output = outputBuf.toString()
                                            lastUiMs = now
                                        }
                                    }
                                    output = outputBuf.toString()
                                    status = "完成"
                                } catch (e: Exception) {
                                    status = "失败：${e.message}"
                                } finally {
                                    running = false
                                }
                            }
                        },
                    ) {
                        Text("总结")
                    }

                    Button(
                        enabled = running,
                        onClick = {
                            summarizer.cancel()
                            status = "已请求停止..."
                        },
                    ) {
                        Text("停止")
                    }

                    Spacer(modifier = Modifier.weight(1f))
                }

                if (status != null) {
                    val text = if (running) {
                        "生成中... (${elapsedSec}s)"
                    } else {
                        status!!
                    }
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }

                if (output.isNotBlank()) {
                    Text("输出：", style = MaterialTheme.typography.titleSmall)
                    Text(output)
                }

                Text(
                    "系统信息：${summarizer.llamaSystemInfo()}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
