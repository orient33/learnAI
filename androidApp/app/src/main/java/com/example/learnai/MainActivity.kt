package com.example.learnai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.learnai.settings.SettingsStore
import com.example.learnai.theme.MyAppTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyAppTheme {
                val drawerState = rememberDrawerState(initialValue = androidx.compose.material3.DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                var route by remember { mutableStateOf(AppRoute.Chat) }

                androidx.activity.compose.BackHandler(enabled = drawerState.isOpen) {
                    scope.launch { drawerState.close() }
                }

                androidx.activity.compose.BackHandler(enabled = !drawerState.isOpen && route != AppRoute.Chat) {
                    route = AppRoute.Chat
                }

                val vm: ChatViewModel = viewModel()
                val conversations by vm.conversations.collectAsState()
                val selectedConversationId by vm.selectedConversationId.collectAsState()
                val autoSpeak by vm.autoSpeak.collectAsState()

                val store = remember { SettingsStore(applicationContext) }
                var drawerWidthDp by remember { mutableStateOf(320) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    store.settingsFlow.collect { s ->
                        drawerWidthDp = s.drawerWidthDp
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.width(drawerWidthDp.dp),
                        ) {
                            AppDrawerContent(
                                current = route,
                                conversations = conversations,
                                selectedConversationId = selectedConversationId,
                                onSelectConversation = { id ->
                                    vm.selectConversation(id)
                                    route = AppRoute.Chat
                                    scope.launch { drawerState.close() }
                                },
                                onNewConversation = {
                                    vm.newConversation()
                                    route = AppRoute.Chat
                                    scope.launch { drawerState.close() }
                                },
                                onRenameConversation = { id, title -> vm.renameConversation(id, title) },
                                onDeleteConversation = { id -> vm.deleteConversation(id) },
                                onNavigate = {
                                    route = it
                                    scope.launch { drawerState.close() }
                                },
                            )
                        }
                    },
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    val currentTitle = conversations
                                        .firstOrNull { it.id == selectedConversationId }
                                        ?.title
                                        ?.trim()

                                    Text(
                                        text = when (route) {
                                            AppRoute.Chat -> if (!currentTitle.isNullOrBlank()) currentTitle else "Chat"
                                            AppRoute.Ingest -> "导入"
                                            AppRoute.NotificationClassifier -> "通知分类"
                                            AppRoute.Summarize -> "端侧总结"
                                            AppRoute.Settings -> "设置"
                                        },
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                },
                                navigationIcon = {
                                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                        Icon(Icons.Filled.Menu, contentDescription = null)
                                    }
                                },
                                actions = {
                                    if (route == AppRoute.Chat) {
                                        IconButton(onClick = { vm.setAutoSpeak(!autoSpeak) }) {
                                            Icon(
                                                imageVector = if (autoSpeak) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                                contentDescription = null,
                                            )
                                        }
                                    }
                                },
                            )
                        },
                    ) { innerPadding ->
                        when (route) {
                            AppRoute.Chat -> ChatScreen(vm = vm, modifier = Modifier.padding(innerPadding))
                            AppRoute.Ingest -> IngestScreen(vm = vm)
                            AppRoute.NotificationClassifier -> NotificationClassifierScreen()
                            AppRoute.Summarize -> SummarizeScreen()
                            AppRoute.Settings -> SettingsScreen(vm = vm)
                        }
                    }
                }
            }
        }
    }
}
