package com.example.learnai.local

import android.content.Context
import com.example.learnai.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LocalSummarizer(
    private val ctx: Context,
    private val settingsStore: SettingsStore,
) {
    suspend fun ensureModelReadyAndLoaded(): String = withContext(Dispatchers.IO) {
        val s = settingsStore.settingsFlow.first()
        val uri = s.localGgufModelUri ?: throw IllegalStateException("未选择 GGUF 模型（去设置页选择）")
        val f = GgufModelCopier.ensureCopied(ctx, uri)
        settingsStore.setLocalGgufCopiedPath(f.absolutePath)

        // Load in native (may take time)
        LlamaNative.loadModel(f.absolutePath)

        f.absolutePath
    }

    fun cancel() {
        LlamaNative.cancel()
    }

    fun llamaSystemInfo(): String = LlamaNative.version()

    suspend fun summarizeStream(text: String, maxChars: Int, onToken: (String) -> Unit) =
        withContext(Dispatchers.Default) {
            LlamaNative.summarize(text, maxChars, LlamaNative.OnTokenCallback(onToken))
        }
}
