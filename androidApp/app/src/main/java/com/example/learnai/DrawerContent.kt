package com.example.learnai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.learnai.ui.ConversationItem
import com.example.learnai.ui.ConversationRow
import com.example.learnai.ui.DeleteConversationDialog
import com.example.learnai.ui.RenameConversationDialog

@Composable
fun AppDrawerContent(
    current: AppRoute,
    conversations: List<ConversationItem>,
    selectedConversationId: Long?,
    onSelectConversation: (Long) -> Unit,
    onNewConversation: () -> Unit,
    onRenameConversation: (Long, String) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    var renameTarget by remember { mutableStateOf<ConversationItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ConversationItem?>(null) }

    if (renameTarget != null) {
        RenameConversationDialog(
            title = renameText,
            onTitleChange = { renameText = it },
            onDismiss = { renameTarget = null },
            onConfirm = {
                val t = renameText.trim()
                if (t.isNotBlank()) {
                    onRenameConversation(renameTarget!!.id, t)
                }
                renameTarget = null
            },
        )
    }

    if (deleteTarget != null) {
        DeleteConversationDialog(
            title = deleteTarget!!.title,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                onDeleteConversation(deleteTarget!!.id)
                deleteTarget = null
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "",
                style = MaterialTheme.typography.titleMedium,
            )

            IconButton(onClick = onNewConversation) {
                Icon(Icons.Filled.Add, contentDescription = null)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f, fill = true),
        ) {
            items(conversations, key = { it.id }) { c ->
                ConversationRow(
                    item = c,
                    selected = selectedConversationId == c.id,
                    onSelect = { onSelectConversation(c.id) },
                    onRename = {
                        renameTarget = c
                        renameText = c.title
                    },
                    onDelete = { deleteTarget = c },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
            label = { Text("导入") },
            selected = current == AppRoute.Ingest,
            onClick = { onNavigate(AppRoute.Ingest) },
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
            label = { Text("通知分类") },
            selected = current == AppRoute.NotificationClassifier,
            onClick = { onNavigate(AppRoute.NotificationClassifier) },
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
            label = { Text("端侧总结") },
            selected = current == AppRoute.Summarize,
            onClick = { onNavigate(AppRoute.Summarize) },
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            label = { Text("设置") },
            selected = current == AppRoute.Settings,
            onClick = { onNavigate(AppRoute.Settings) },
        )
    }
}
