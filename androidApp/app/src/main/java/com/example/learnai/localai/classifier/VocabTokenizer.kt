package com.example.learnai.localai.classifier

object VocabTokenizer {
    private val punctRegex = Regex("[^\\p{L}\\p{N}\\s]")
    private val wsRegex = Regex("\\s+")

    fun normalize(text: String): String {
        val lowered = text.lowercase()
        val noPunct = lowered.replace(punctRegex, " ")
        return noPunct.replace(wsRegex, " ").trim()
    }

    fun tokenize(normalized: String): List<String> {
        if (normalized.isBlank()) return emptyList()
        return normalized.split(' ').filter { it.isNotBlank() }
    }

    /**
     * vocabLines must include:
     *  index 0: <PAD>
     *  index 1: <OOV>
     */
    fun buildIndex(vocabLines: List<String>): Map<String, Int> {
        val map = HashMap<String, Int>(vocabLines.size)
        for ((i, t) in vocabLines.withIndex()) {
            map[t] = i
        }
        return map
    }

    fun encode(text: String, vocabIndex: Map<String, Int>, seqLen: Int): IntArray {
        val ids = IntArray(seqLen) { 0 }
        val toks = tokenize(normalize(text))
        val oov = 1
        for (i in 0 until minOf(seqLen, toks.size)) {
            ids[i] = vocabIndex[toks[i]] ?: oov
        }
        return ids
    }
}
