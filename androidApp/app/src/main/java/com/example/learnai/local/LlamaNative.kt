package com.example.learnai.local

object LlamaNative {
    init {
        System.loadLibrary("learnai_native")
    }

    external fun version(): String

    external fun loadModel(modelPath: String)

    external fun summarize(inputText: String, maxChars: Int, onTokenCb: OnTokenCallback)

    external fun cancel()

    fun interface OnTokenCallback {
        fun onToken(token: String)
    }
}
