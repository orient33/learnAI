package com.example.learnai.localai.classifier

data class ClassScore(
    val label: String,
    val score: Float,
)

data class ClassifierConfig(
    val topK: Int = 3,
    val threshold: Float = 0.2f,
    val maxLen: Int = 256,
    val lowerCase: Boolean = true,
)

interface TextClassifier {
    suspend fun classify(text: String, config: ClassifierConfig = ClassifierConfig()): List<ClassScore>
}
