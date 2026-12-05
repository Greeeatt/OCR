package com.greeeatt.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.util.concurrent.Executors

class EditorActivity : AppCompatActivity() {
    companion object { const val EXTRA_IMAGE_URI = "image_uri" }

    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var photoView: PhotoSelectionView
    private lateinit var status: TextView
    private lateinit var selectedPreview: TextView
    private lateinit var progress: ProgressBar
    private var imageUri: Uri? = null
    private var imageBitmap: android.graphics.Bitmap? = null
    private var words: List<OcrWord> = emptyList()
    private var fullText = ""
    private var editedSelection: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)
        photoView = findViewById(R.id.photoSelectionView)
        status = findViewById(R.id.editorStatus)
        selectedPreview = findViewById(R.id.selectedPreview)
        progress = findViewById(R.id.editorProgress)
        imageUri = intent.getStringExtra(EXTRA_IMAGE_URI)?.let(Uri::parse)
        if (imageUri == null) { finish(); return }

        findViewById<MaterialButton>(R.id.editorBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.editorClear).setOnClickListener {
            photoView.clearSelection(); editedSelection = null
        }
        findViewById<MaterialButton>(R.id.buttonCopySelected).setOnClickListener { copySelected() }
        findViewById<MaterialButton>(R.id.buttonShareSelected).setOnClickListener { shareSelected() }
        findViewById<MaterialButton>(R.id.buttonCopyAll).setOnClickListener { copyText(fullText) }
        findViewById<MaterialButton>(R.id.buttonShareAll).setOnClickListener { shareText(fullText) }
        findViewById<MaterialButton>(R.id.buttonEdit).setOnClickListener { editText() }
        findViewById<MaterialButton>(R.id.buttonRetry).setOnClickListener { recognizeAgain() }

        photoView.onSelectionChanged = { start, end ->
            editedSelection = null
            val text = SelectionTextBuilder.build(words, start, end)
            selectedPreview.text = if (text.isBlank())
                "Коснитесь слова; удерживайте палец, чтобы выделить диапазон" else text
        }
        loadAndRecognize()
    }

    private fun loadAndRecognize() {
        progress.visibility = View.VISIBLE
        status.text = "Открываем изображение и распознаём текст…"
        worker.execute {
            try {
                val bitmap = imageBitmap ?: ImageLoader.decode(this, requireNotNull(imageUri), 2200)
                imageBitmap = bitmap
                val result = OcrEngine(this).recognize(bitmap)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    progress.visibility = View.GONE
                    photoView.setBitmap(bitmap)
                    words = result.words
                    fullText = result.text
                    photoView.setWords(words)
                    status.text = if (fullText.isBlank())
                        "Текст не найден. Попробуйте другое фото или повторите OCR."
                    else "Найдено слов: " + words.size + " · Уверенность: " + result.meanConfidence + "%"
                    selectedPreview.text = if (words.isEmpty())
                        "На этом изображении не обнаружены слова"
                    else "Коснитесь слова; удерживайте палец, чтобы выделить диапазон"
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    progress.visibility = View.GONE
                    status.text = "Не удалось распознать изображение"
                    Toast.makeText(this, error.message ?: "Ошибка обработки", Toast.LENGTH_LONG).show()
                }
            } catch (memory: OutOfMemoryError) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    progress.visibility = View.GONE
                    status.text = "Недостаточно памяти. Попробуйте фото меньшего размера."
                }
            }
        }
    }

    private fun recognizeAgain() {
        words = emptyList(); fullText = ""; editedSelection = null
        photoView.setWords(emptyList())
        loadAndRecognize()
    }
    private fun selectedText(): String = editedSelection ?: photoView.getSelectedText()
    private fun copySelected() {
        val text = selectedText()
        if (text.isBlank()) toast("Сначала выделите текст на фотографии") else copyText(text)
    }
    private fun shareSelected() {
        val text = selectedText()
        if (text.isBlank()) toast("Сначала выделите текст на фотографии") else shareText(text)
    }
    private fun copyText(text: String) {
        if (text.isBlank()) { toast("Нет текста для копирования"); return }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("LensText", text))
        toast("Текст скопирован")
    }
    private fun shareText(text: String) {
        if (text.isBlank()) { toast("Нет текста для отправки"); return }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, "Поделиться текстом"))
    }
    private fun editText() {
        val selected = photoView.getSelectedText()
        val editingSelection = selected.isNotBlank()
        val initial = if (editingSelection) selected else fullText
        if (initial.isBlank()) { toast("Сначала распознайте текст"); return }
        val input = EditText(this).apply {
            setText(initial); minLines = 4; maxLines = 12; gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setSelection(text.length)
        }
        AlertDialog.Builder(this).setTitle("Изменить текст").setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val updated = input.text.toString().trim()
                if (editingSelection) {
                    editedSelection = updated; selectedPreview.text = updated
                } else {
                    fullText = updated; status.text = "Текст отредактирован"
                }
            }.show()
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        worker.shutdownNow()
        photoView.setBitmap(null)
        imageBitmap?.recycle()
        imageBitmap = null
        super.onDestroy()
    }
}
