package com.example.learnai

import org.json.JSONArray
import org.json.JSONObject

object RagTrailerParser {
    private const val START = "[[SOURCES_JSON]]"
    private const val END = "[[/SOURCES_JSON]]"

    data class ParseResult(
        val answerText: String,
        val sources: List<ChatSource>,
    )

    fun parse(raw: String): ParseResult {
        val startIdx = raw.indexOf(START)
        if (startIdx < 0) return ParseResult(answerText = raw, sources = emptyList())

        val endIdx = raw.indexOf(END, startIndex = startIdx)
        if (endIdx < 0) return ParseResult(answerText = raw, sources = emptyList())

        val answer = raw.substring(0, startIdx).trimEnd()

        val jsonStart = startIdx + START.length
        val jsonText = raw.substring(jsonStart, endIdx)
            .trim()
            .trimStart('\n')
            .trim()

        val sources = try {
            val obj = JSONObject(jsonText)
            val arr: JSONArray = obj.optJSONArray("sources") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    add(
                        ChatSource(
                            sourceId = s.optString("source_id"),
                            chunkId = s.optString("chunk_id"),
                            score = s.optDouble("score"),
                            content = s.optString("content"),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }

        return ParseResult(answerText = answer, sources = sources)
    }
}
