package com.example.learnai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.learnai.localai.classifier.ClassScore
import com.example.learnai.localai.classifier.ClassifierConfig
import com.example.learnai.localai.classifier.TfliteFloatVectorTextClassifier
import com.example.learnai.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LocalClassifierScreen() {
    val ctx = LocalContext.current
    val store = remember { SettingsStore(ctx.applicationContext) }

    var enabled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        store.settingsFlow.collect { s ->
            enabled = s.enableLocalClassifier
        }
    }

    var text by remember {
        mutableStateOf("\n\n【示例】\n外卖到了，放门口\n\n【示例】\n银行提醒：本月账单已出\n".trimIndent())
    }
    var result by remember { mutableStateOf<List<ClassScore>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("端侧分类 (TFLite)", style = MaterialTheme.typography.headlineSmall)

        if (!enabled) {
            Text(
                "当前未启用：请在 设置 -> 启用端侧分类 (TFLite) 打开开关。",
                color = MaterialTheme.colorScheme.error,
            )
        }

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Text") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
        )

        val scope = androidx.compose.runtime.rememberCoroutineScope()

        Button(
            enabled = enabled,
            onClick = {
                error = null
                result = emptyList()

                // Keep it simple: create per-click.
                // If we later integrate notification pipeline, we can keep a singleton instance.
                val classifier = TfliteFloatVectorTextClassifier(ctx.applicationContext)

                scope.launch {
                    try {
                        val r = classifier.classify(text, ClassifierConfig(topK = 3, threshold = 0.1f))
                        result = r
                    } catch (t: Throwable) {
                        error = t.message ?: t.toString()
                        android.util.Log.i("df", "error.$error")
                    } finally {
                        withContext(Dispatchers.Default) {
                            classifier.close()
                        }
                    }
                }
            },
        ) {
            Text("分类")
        }

        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("结果", style = MaterialTheme.typography.titleMedium)
                if (result.isEmpty()) {
                    Text("(空)")
                } else {
                    result.forEach { s ->
                        Text("${s.label}: ${String.format("%.3f", s.score)}")
                    }
                }
            }
        }

        Text(
            "说明：当前 demo 使用简单 hashing 向量化预处理，后续替换为与你的通知分类模型一致的 tokenizer。",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
