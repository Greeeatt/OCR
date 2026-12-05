package com.greeeatt.ocr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.Surface
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.io.File
import java.util.concurrent.TimeUnit

class CameraActivity : AppCompatActivity() {
    companion object { const val EXTRA_CAPTURED_URI = "captured_image_uri" }
    private lateinit var previewView: PreviewView
    private lateinit var shutter: MaterialButton
    private lateinit var flash: MaterialButton
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var flashMode = ImageCapture.FLASH_MODE_AUTO
    private var hasFlash = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera)
        previewView = findViewById(R.id.cameraPreview)
        shutter = findViewById(R.id.cameraShutter)
        flash = findViewById(R.id.cameraFlash)
        findViewById<MaterialButton>(R.id.cameraClose).setOnClickListener { finish() }
        shutter.setOnClickListener { takePhoto() }
        flash.setOnClickListener { cycleFlash() }
        previewView.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(e.x, e.y)
                val action = FocusMeteringAction.Builder(point).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                camera?.cameraControl?.startFocusAndMetering(action)
            }
            true
        }
        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val preview = Preview.Builder().setTargetRotation(rotation).build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(rotation)
                    .setFlashMode(flashMode)
                    .build()
                capture = imageCapture
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
                flash.isEnabled = hasFlash
                updateFlashLabel()
            } catch (e: Exception) {
                Toast.makeText(this, "Не удалось открыть камеру: " + e.message, Toast.LENGTH_LONG).show()
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun cycleFlash() {
        if (!hasFlash) return
        flashMode = when (flashMode) {
            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
            else -> ImageCapture.FLASH_MODE_AUTO
        }
        capture?.flashMode = flashMode
        updateFlashLabel()
    }

    private fun updateFlashLabel() {
        flash.text = when (flashMode) {
            ImageCapture.FLASH_MODE_AUTO -> getString(R.string.flash_auto)
            ImageCapture.FLASH_MODE_ON -> getString(R.string.flash_on)
            else -> getString(R.string.flash_off)
        }
        if (!hasFlash) flash.text = "Вспышка недоступна"
    }

    private fun takePhoto() {
        val imageCapture = capture ?: return
        shutter.isEnabled = false
        val file = File(cacheDir, "lens-text-" + System.currentTimeMillis() + ".jpg")
        imageCapture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    setResult(RESULT_OK, Intent().putExtra(EXTRA_CAPTURED_URI, Uri.fromFile(file).toString()))
                    finish()
                }
                override fun onError(error: ImageCaptureException) {
                    shutter.isEnabled = true
                    Toast.makeText(this@CameraActivity, "Ошибка снимка: " + error.message, Toast.LENGTH_LONG).show()
                }
            })
    }
}
