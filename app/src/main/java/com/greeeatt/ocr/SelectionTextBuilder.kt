package com.greeeatt.ocr

object SelectionTextBuilder {
    fun build(words: List<OcrWord>, firstIndex: Int, lastIndex: Int): String {
        if (words.isEmpty() || firstIndex < 0 || lastIndex < 0) return ""
        val start = minOf(firstIndex, lastIndex)
        val end = maxOf(firstIndex, lastIndex).coerceAtMost(words.lastIndex)
        if (start > end) return ""
        return buildString {
            for (index in start..end) {
                if (index > start) append(
                    if (words[index].lineIndex != words[index - 1].lineIndex) "\n" else " "
                )
                append(words[index].text)
            }
        }.trim()
    }
}
