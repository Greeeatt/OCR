package com.greeeatt.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class PhotoSelectionView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private var bitmap: Bitmap? = null
    private var words: List<OcrWord> = emptyList()
    private val imageMatrix = Matrix()
    private val inverseMatrix = Matrix()
    private val values = FloatArray(9)
    private var fitScale = 1f
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(108, 49, 94, 251)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(49, 94, 251) }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private var selectionStart = -1
    private var selectionEnd = -1
    private var downWord = -1
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var longPressed = false
    private var draggingHandle = 0
    private var scaling = false
    var onSelectionChanged: ((Int, Int) -> Unit)? = null

    private val longPress = Runnable {
        if (downWord >= 0 && !moved && draggingHandle == 0 && !scaling) {
            longPressed = true
            selectionStart = downWord
            selectionEnd = downWord
            notifySelection()
            invalidate()
        }
    }

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                scaling = true
                handler.removeCallbacks(longPress)
                return true
            }
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val current = currentScale()
                val desired = (current * detector.scaleFactor).coerceIn(fitScale, fitScale * 8f)
                if (current > 0f) {
                    val factor = desired / current
                    imageMatrix.postScale(factor, factor, detector.focusX, detector.focusY)
                }
                invalidate()
                return true
            }
            override fun onScaleEnd(detector: ScaleGestureDetector) { scaling = false }
        })

    fun setBitmap(value: Bitmap?) {
        bitmap = value
        resetMatrix()
        invalidate()
    }
    fun setWords(value: List<OcrWord>) {
        words = value
        clearSelection()
    }
    fun clearSelection() {
        selectionStart = -1
        selectionEnd = -1
        notifySelection()
        invalidate()
    }
    fun getSelectedText(): String =
        SelectionTextBuilder.build(words, selectionStart, selectionEnd)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetMatrix()
    }

    private fun resetMatrix() {
        val image = bitmap ?: return
        if (width <= 0 || height <= 0) return
        fitScale = min(width.toFloat() / image.width, height.toFloat() / image.height)
            .coerceAtLeast(0.0001f)
        imageMatrix.reset()
        imageMatrix.setScale(fitScale, fitScale)
        imageMatrix.postTranslate((width - image.width * fitScale) / 2f,
            (height - image.height * fitScale) / 2f)
    }
    private fun currentScale(): Float {
        imageMatrix.getValues(values)
        return values[Matrix.MSCALE_X].takeIf { it > 0f } ?: fitScale
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val image = bitmap ?: return
        canvas.drawBitmap(image, imageMatrix, bitmapPaint)
        if (selectionStart < 0 || selectionEnd < 0 || words.isEmpty()) return
        val first = min(selectionStart, selectionEnd).coerceIn(words.indices)
        val last = max(selectionStart, selectionEnd).coerceIn(words.indices)
        canvas.save()
        canvas.concat(imageMatrix)
        for (i in first..last) {
            val word = words[i]
            canvas.drawRoundRect(RectF(word.left, word.top, word.right, word.bottom),
                7f, 7f, highlightPaint)
        }
        canvas.restore()
        drawHandle(canvas, words[first], true)
        drawHandle(canvas, words[last], false)
    }

    private fun drawHandle(canvas: Canvas, word: OcrWord, start: Boolean) {
        val point = floatArrayOf(if (start) word.left else word.right, word.bottom)
        imageMatrix.mapPoints(point)
        canvas.drawCircle(point[0], point[1], 9f * density, handlePaint)
        canvas.drawCircle(point[0], point[1], 9f * density, outlinePaint)
    }

    private fun handleAt(x: Float, y: Float): Int {
        if (selectionStart < 0 || selectionEnd < 0 || words.isEmpty()) return 0
        val first = min(selectionStart, selectionEnd).coerceIn(words.indices)
        val last = max(selectionStart, selectionEnd).coerceIn(words.indices)
        val a = floatArrayOf(words[first].left, words[first].bottom)
        val b = floatArrayOf(words[last].right, words[last].bottom)
        imageMatrix.mapPoints(a)
        imageMatrix.mapPoints(b)
        val radius = 26f * density
        fun near(p: FloatArray) =
            (p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y) <= radius * radius
        return when { near(a) -> 1; near(b) -> 2; else -> 0 }
    }

    private fun nearestWord(x: Float, y: Float): Int {
        if (words.isEmpty() || !imageMatrix.invert(inverseMatrix)) return -1
        val point = floatArrayOf(x, y)
        inverseMatrix.mapPoints(point)
        val tolerance = (32f * density / currentScale()).coerceAtLeast(10f)
        var best = -1
        var bestDistance = Float.MAX_VALUE
        words.forEachIndexed { index, word ->
            val dx = when {
                point[0] < word.left -> word.left - point[0]
                point[0] > word.right -> point[0] - word.right
                else -> 0f
            }
            val dy = when {
                point[1] < word.top -> word.top - point[1]
                point[1] > word.bottom -> point[1] - word.bottom
                else -> 0f
            }
            val distance = sqrt(dx * dx + dy * dy)
            if (distance < bestDistance) { bestDistance = distance; best = index }
            if (distance == 0f) return index
        }
        return if (bestDistance <= tolerance) best else -1
    }

    private fun notifySelection() { onSelectionChanged?.invoke(selectionStart, selectionEnd) }
    private fun updateHandle(index: Int) {
        if (index < 0) return
        if (draggingHandle == 1) selectionStart = index else selectionEnd = index
        notifySelection()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.pointerCount > 1 || scaleDetector.isInProgress) {
            handler.removeCallbacks(longPress)
            moved = true
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                lastX = event.x; lastY = event.y
                moved = false; longPressed = false
                draggingHandle = handleAt(event.x, event.y)
                downWord = nearestWord(event.x, event.y)
                if (draggingHandle == 0 && downWord >= 0)
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (draggingHandle != 0) {
                    moved = true
                    updateHandle(nearestWord(event.x, event.y))
                    return true
                }
                if (longPressed) {
                    val index = nearestWord(event.x, event.y)
                    if (index >= 0) { selectionEnd = index; notifySelection(); invalidate() }
                    return true
                }
                val dx = event.x - downX; val dy = event.y - downY
                if (!moved && sqrt(dx * dx + dy * dy) > touchSlop) {
                    moved = true
                    handler.removeCallbacks(longPress)
                }
                if (moved) {
                    imageMatrix.postTranslate(event.x - lastX, event.y - lastY)
                    invalidate()
                }
                lastX = event.x; lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (draggingHandle == 0 && !moved && !longPressed && downWord >= 0) {
                    selectionStart = downWord; selectionEnd = downWord
                    notifySelection(); invalidate()
                }
                draggingHandle = 0; downWord = -1
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                draggingHandle = 0; downWord = -1; moved = false; longPressed = false
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
