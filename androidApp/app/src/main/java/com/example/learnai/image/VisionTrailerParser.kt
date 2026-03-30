package com.example.learnai.image

import org.json.JSONObject

object VisionTrailerParser {
    private const val START = "[[VISION_JSON]]"
    private const val END = "[[/VISION_JSON]]"

    data class ParseResult(
        val answerText: String,
        val visionJson: JSONObject?,
    )

    fun parse(raw: String): ParseResult {
        val startIdx = raw.indexOf(START)
        if (startIdx < 0) return ParseResult(answerText = raw, visionJson = null)

        val endIdx = raw.indexOf(END, startIndex = startIdx)
        if (endIdx < 0) return ParseResult(answerText = raw, visionJson = null)

        val answer = raw.substring(0, startIdx).trimEnd()

        val jsonStart = startIdx + START.length
        val jsonText = raw.substring(jsonStart, endIdx)
            .trim()
            .trimStart('\n')
            .trim()

        val obj = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            null
        }

        return ParseResult(answerText = answer, visionJson = obj)
    }
}
