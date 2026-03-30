package com.example.learnai.image

object VisionImageTrailerParser {
    private const val START = "[[VISION_IMAGE]]"
    private const val END = "[[/VISION_IMAGE]]"

    data class ParseResult(
        val content: String,
        val imageBase64: String?,
        val imageMime: String?,
    )

    fun parse(raw: String): ParseResult {
        val startIdx = raw.indexOf(START)
        if (startIdx < 0) return ParseResult(content = raw, imageBase64 = null, imageMime = null)

        val endIdx = raw.indexOf(END, startIndex = startIdx)
        if (endIdx < 0) return ParseResult(content = raw, imageBase64 = null, imageMime = null)

        val trailer = raw.substring(startIdx + START.length, endIdx).trim('\n', ' ', '\t')
        val lines = trailer.split('\n')
        val mime = lines.firstOrNull()?.trim().orEmpty().ifBlank { null }
        val b64 = lines.drop(1).joinToString("\n").trim().ifBlank { null }

        val content = raw.removeRange(startIdx, endIdx + END.length).trimEnd()
        return ParseResult(content = content, imageBase64 = b64, imageMime = mime)
    }
}
