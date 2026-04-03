package com.example.learnai.local

import android.content.Context
import android.net.Uri
import java.io.File

object GgufModelCopier {
    fun copiedModelFile(ctx: Context): File = File(ctx.filesDir, "models/llama/model.gguf")

    fun ensureCopied(ctx: Context, sourceUri: String): File {
        val src = Uri.parse(sourceUri)
        val dst = copiedModelFile(ctx)
        dst.parentFile?.mkdirs()

        // If already exists and non-empty, keep it.
        if (dst.exists() && dst.length() > 0) return dst

        ctx.contentResolver.openInputStream(src).use { input ->
            requireNotNull(input) { "Unable to open model Uri" }
            dst.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        return dst
    }
}
