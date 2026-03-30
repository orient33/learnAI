package com.example.learnai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

class AsrClient(
    private val appContext: Context,
) {
    private var recognizer: SpeechRecognizer? = null

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
    }

    fun cancel() {
        recognizer?.cancel()
    }

    fun startOneShot(
        localeTag: String? = null,
        onPartial: (String) -> Unit,
        onFinal: (Result<String>) -> Unit,
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onFinal(
                Result.failure(
                    IllegalStateException(
                        "语音识别不可用：系统未提供语音转文字服务。\n" +
                            "可尝试：安装/启用 Google 语音识别(或系统语音输入服务)，并在系统设置里将其设为默认语音输入。",
                    ),
                ),
            )
            return
        }

        val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = sr

        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onError(error: Int) {
                    onFinal(Result.failure(IllegalStateException(errorToMessage(error))))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val list = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val text = list.firstOrNull()?.trim().orEmpty()
                    if (text.isNotBlank()) onPartial(text)
                }

                override fun onResults(results: Bundle?) {
                    val list = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    val text = list.firstOrNull()?.trim().orEmpty()
                    if (text.isBlank()) {
                        onFinal(Result.failure(IllegalStateException("Empty ASR result")))
                        return
                    }
                    onFinal(Result.success(text))
                }
            },
        )

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)

            val tag = localeTag?.trim().takeUnless { it.isNullOrBlank() } ?: Locale.getDefault().toLanguageTag()
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)

            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        sr.startListening(intent)
    }

    private fun errorToMessage(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "语音识别失败：录音出错（ERROR_AUDIO）。请检查麦克风权限/是否被其他应用占用。"
            SpeechRecognizer.ERROR_CLIENT -> "语音识别失败：客户端中断（ERROR_CLIENT）。可尝试按住说话时间更长一些，或重试。"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "语音识别失败：权限不足（ERROR_INSUFFICIENT_PERMISSIONS）。请授予麦克风权限。"
            SpeechRecognizer.ERROR_NETWORK -> "语音识别失败：网络错误（ERROR_NETWORK）。请检查网络后重试。"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "语音识别失败：网络超时（ERROR_NETWORK_TIMEOUT）。请检查网络后重试。"
            SpeechRecognizer.ERROR_NO_MATCH -> "没听清（ERROR_NO_MATCH）。请在安静环境说得更清晰/更长一点。"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "语音识别忙（ERROR_RECOGNIZER_BUSY）。请稍后重试。"
            SpeechRecognizer.ERROR_SERVER -> "语音识别失败：服务端错误（ERROR_SERVER）。请稍后重试。"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到讲话（ERROR_SPEECH_TIMEOUT）。请按住说话并尽快开口。"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "不支持该语言（ERROR_LANGUAGE_NOT_SUPPORTED）。请检查系统语音识别语言设置。"
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "语言包不可用（ERROR_LANGUAGE_UNAVAILABLE）。请下载对应语音识别语言包。"
            else -> "语音识别失败：未知错误（code=$error）。"
        }
    }
}
