package com.greeeatt.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

class OcrEngine(context: Context) {
    private val appContext = context.applicationContext

    fun recognize(bitmap: Bitmap): OcrResult {
        val root = installModels()
        val api = TessBaseAPI()
        try {
            check(api.init(root.absolutePath, "rus+eng", TessBaseAPI.OEM_LSTM_ONLY)) {
                "Не удалось загрузить встроенные модели русского и английского OCR"
            }
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setVariable("preserve_interword_spaces", "1")
            api.setImage(bitmap)
            val text = api.getUTF8Text()?.trim().orEmpty()
            val words = readWords(api)
            return OcrResult(text, words, api.meanConfidence())
        } finally {
            api.recycle()
        }
    }

    private fun installModels(): File {
        val root = File(appContext.filesDir, "tesseract")
        val data = File(root, "tessdata")
        check(data.exists() || data.mkdirs()) { "Не удалось подготовить OCR-модели" }
        listOf("eng.traineddata", "rus.traineddata").forEach { name ->
            val target = File(data, name)
            if (target.isFile && target.length() > 3_000_000L) return@forEach
            val temporary = File(data, name + ".tmp")
            appContext.assets.open("tessdata/" + name).use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            check(temporary.length() > 3_000_000L) { "Модель OCR повреждена: " + name }
            if (target.exists()) target.delete()
            check(temporary.renameTo(target)) { "Не удалось установить модель: " + name }
        }
        return root
    }

    private fun readWords(api: TessBaseAPI): List<OcrWord> {
        val iterator = api.getResultIterator()
        val result = ArrayList<OcrWord>()
        val wordLevel = TessBaseAPI.PageIteratorLevel.RIL_WORD
        val lineLevel = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
        var line = -1
        try {
            iterator.begin()
            do {
                if (iterator.isAtBeginningOf(lineLevel)) line++
                val text = iterator.getUTF8Text(wordLevel)?.trim().orEmpty()
                val rect = iterator.getBoundingRect(wordLevel)
                if (text.isNotEmpty() && rect.width() > 0 && rect.height() > 0) {
                    result.add(OcrWord(text, rect.left.toFloat(), rect.top.toFloat(),
                        rect.right.toFloat(), rect.bottom.toFloat(), line.coerceAtLeast(0),
                        iterator.confidence(wordLevel)))
                }
            } while (iterator.next(wordLevel))
        } finally {
            iterator.delete()
        }
        return result
    }
}
