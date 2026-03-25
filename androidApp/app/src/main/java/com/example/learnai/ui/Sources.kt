package com.example.learnai.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.learnai.ChatSource

@Composable
fun SourcesList(
    sources: List<ChatSource>,
    modifier: Modifier = Modifier,
) {
    if (sources.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Divider(modifier = Modifier.padding(vertical = 8.dp))
        Text(
            text = "Sources",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        sources.forEachIndexed { idx, s ->
            Text(
                text = "[${idx + 1}] ${s.sourceId}#${s.chunkId} (${String.format("%.2f", s.score)})",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = s.content,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}
