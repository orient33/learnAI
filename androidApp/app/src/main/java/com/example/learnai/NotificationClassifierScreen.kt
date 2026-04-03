package com.example.learnai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.learnai.notify.NotificationClassifier
import com.example.learnai.notify.NotificationModelLoader

@Composable
fun NotificationClassifierScreen() {
    val ctx = LocalContext.current

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    var results by remember { mutableStateOf<List<Pair<String, Float>>>(emptyList()) }

    val classifier = remember {
        val model = NotificationModelLoader.loadFromAssets(ctx)
        NotificationClassifier(model)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("通知分类（端侧）", style = MaterialTheme.typography.headlineSmall)
        Text("类别：新闻 / 广告 / 社交 / 系统 / 其他", style = MaterialTheme.typography.bodySmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; error = null },
                    label = { Text("内容") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                )

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val t = title.trim()
                            val c = content.trim()
                            if (t.isBlank() && c.isBlank()) {
                                error = "标题或内容至少填一个"
                                return@Button
                            }

                            val text = buildString {
                                if (t.isNotBlank()) append(t)
                                if (t.isNotBlank() && c.isNotBlank()) append("\n")
                                if (c.isNotBlank()) append(c)
                            }

                            val top = classifier.predictTopK(text, k = 5)
                            results = top.map { it.label to it.score }
                        },
                    ) {
                        Text("分类")
                    }

                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (results.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("结果", style = MaterialTheme.typography.titleMedium)
                    results.forEach { (label, score) ->
                        Text("$label: ${String.format("%.3f", score)}")
                    }
                }
            }
        }
    }
}
