package com.greeeatt.ocr

data class OcrWord(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val lineIndex: Int,
    val confidence: Float
)

data class OcrResult(val text: String, val words: List<OcrWord>, val meanConfidence: Int)
