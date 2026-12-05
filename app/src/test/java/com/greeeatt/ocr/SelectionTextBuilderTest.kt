package com.greeeatt.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTextBuilderTest {
    private val sample = listOf(
        OcrWord("Привет", 0f, 0f, 50f, 20f, 0, 98f),
        OcrWord("мир!", 55f, 0f, 95f, 20f, 0, 97f),
        OcrWord("Hello", 0f, 30f, 48f, 50f, 1, 96f),
        OcrWord("world.", 52f, 30f, 100f, 50f, 1, 95f)
    )
    @Test fun keepsReadingOrderAndLineBreaks() {
        assertEquals("Привет мир!\nHello world.", SelectionTextBuilder.build(sample, 0, 3))
    }
    @Test fun reversedSelectionIsNormalized() {
        assertEquals("Hello world.", SelectionTextBuilder.build(sample, 3, 2))
    }
    @Test fun invalidSelectionIsEmpty() {
        assertEquals("", SelectionTextBuilder.build(sample, -1, 2))
        assertEquals("", SelectionTextBuilder.build(emptyList(), 0, 0))
    }
}
