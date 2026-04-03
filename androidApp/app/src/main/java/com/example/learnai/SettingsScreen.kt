package com.example.learnai

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.learnai.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: ChatViewModel,
) {
    val ctx = LocalContext.current
    val baseUrl by vm.baseUrl.collectAsState()

    val store = remember { SettingsStore(ctx.applicationContext) }

    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var drawerWidthDp by remember { mutableStateOf("") }
    var localGgufUri by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        store.settingsFlow.collect { s ->
            host = s.host
            port = s.port.toString()
            drawerWidthDp = s.drawerWidthDp.toString()
            localGgufUri = s.localGgufModelUri
        }
    }

    val pkg = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val versionName = pkg.versionName ?: ""
    val versionCode = pkg.longVersionCode

    val pickGguf = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult

            try {
                // Persist permission so we can open the GGUF later without re-picking.
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: Exception) {
                // Best-effort. Some providers may not support persistable permission.
            }

            localGgufUri = uri.toString()
            CoroutineScope(Dispatchers.IO).launch {
                store.setLocalGgufModelUri(uri.toString())
            }
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it; error = null },
                    label = { Text("Host / IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            // Pick llama.cpp GGUF from Downloads/temp/ (suggested) via SAF.
                            pickGguf.launch(arrayOf("*/*"))
                        },
                    ) {
                        Text(if (localGgufUri.isNullOrBlank()) "选择 GGUF 模型" else "重新选择 GGUF")
                    }
                    Text(
                        text = localGgufUri ?: "未选择（建议选择 Downloads/llama-3.2-1b-instruct-q4_k_m.gguf）. 可从 huggingface.co 下载",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it; error = null },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = drawerWidthDp,
                    onValueChange = { drawerWidthDp = it; error = null },
                    label = { Text("Drawer 宽度 (dp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val p = port.toIntOrNull()
                            val w = drawerWidthDp.toIntOrNull()
                            if (host.isBlank()) {
                                error = "Host 不能为空"
                                return@Button
                            }
                            if (p == null || p !in 1..65535) {
                                error = "Port 必须是 1..65535"
                                return@Button
                            }
                            if (w == null || w !in 200..420) {
                                error = "Drawer 宽度必须是 200..420"
                                return@Button
                            }

                            // save/apply
                            CoroutineScope(Dispatchers.IO).launch {
                                store.setHostPort(host.trim(), p)
                                store.setDrawerWidthDp(w)
                            }
                        },
                    ) {
                        Text("保存")
                    }

                    Spacer(modifier = Modifier.weight(1f))
                }

                Text("当前 baseUrl：$baseUrl", style = MaterialTheme.typography.bodySmall)
                Text("真机开发可用 adb reverse：adb reverse tcp:8000 tcp:8000", style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("关于", style = MaterialTheme.typography.titleMedium)
                Text("versionName: $versionName")
                Text("versionCode: $versionCode")
            }
        }
    }
}
