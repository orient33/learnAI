package com.example.learnai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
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
import androidx.lifecycle.viewmodel.compose.viewModel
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

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet {
                            val vm: ChatViewModel = viewModel()
                            val conversations by vm.conversations.collectAsState()
                            val selectedConversationId by vm.selectedConversationId.collectAsState()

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
                                    Text(
                                        text = when (route) {
                                            AppRoute.Chat -> "Chat"
                                            AppRoute.Ingest -> "导入"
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
                            )
                        },
                    ) { innerPadding ->
                        val vm: ChatViewModel = viewModel()
                        when (route) {
                            AppRoute.Chat -> ChatScreen(vm = vm, modifier = Modifier.padding(innerPadding))
                            AppRoute.Ingest -> IngestScreen(vm = vm)
                            AppRoute.Settings -> SettingsScreen(vm = vm)
                        }
                    }
                }
            }
        }
    }
}
