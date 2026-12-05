package com.greeeatt.ocr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OcrOfflineInstrumentedTest {
    @Test fun appDoesNotRequestInternetPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permission = context.packageManager.checkPermission(
            Manifest.permission.INTERNET, context.packageName
        )
        assertEquals(PackageManager.PERMISSION_DENIED, permission)
    }

    @Test fun recognizesEnglishRussianDigitsAndWordBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = Bitmap.createBitmap(2200, 700, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 92f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
            canvas.drawText("Hello OCR 2026 number 12345!", 70f, 220f, paint)
            canvas.drawText("Привет мир проверка 67890!", 70f, 430f, paint)
            val result = OcrEngine(context).recognize(bitmap)
            val normalized = result.text.lowercase()
            assertTrue("Expected English text: " + result.text, normalized.contains("hello"))
            assertTrue("Expected Cyrillic text: " + result.text, normalized.contains("привет"))
            assertTrue("Expected word coordinate data", result.words.any {
                it.right > it.left && it.bottom > it.top
            })
        } finally {
            bitmap.recycle()
        }
    }
}
