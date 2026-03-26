package com.example.learnai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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

    var expanded by remember(sources) { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ChatSource?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        Divider(modifier = Modifier.padding(vertical = 8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sources (${sources.size})",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )

            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
            )
        }

        if (expanded) {
            sources.forEachIndexed { idx, s ->
                Text(
                    text = "[${idx + 1}] ${s.sourceId}#${s.chunkId} (${String.format("%.2f", s.score)})",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selected = s },
                )
                Text(
                    text = s.content,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selected = s }
                        .padding(bottom = 8.dp),
                )
            }
        }

        if (selected != null) {
            SourceDetailDialog(
                source = selected!!,
                onDismiss = { selected = null },
            )
        }
    }
}
