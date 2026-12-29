package com.example.lupa

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var frozenView: ImageView
    private lateinit var zoomSlider: SeekBar
    private lateinit var zoomLabel: TextView
    private lateinit var freezeButton: Button
    private lateinit var flashButton: Button

    private var camera: Camera? = null
    private var isFlashOn = false
    private var isFrozen = false

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else Toast.makeText(this, "Brak uprawnień do aparatu", Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        frozenView = findViewById(R.id.frozenView)
        zoomSlider = findViewById(R.id.zoomSlider)
        zoomLabel = findViewById(R.id.zoomLabel)
        freezeButton = findViewById(R.id.freezeButton)
        flashButton = findViewById(R.id.flashButton)

        zoomSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val linearZoom = progress / 100f
                camera?.cameraControl?.setLinearZoom(linearZoom)

                val currentZoomRatio = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1.0f
                zoomLabel.text = String.format("%.1fx", currentZoomRatio)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        freezeButton.setOnClickListener {
            if (!isFrozen) {
                val bitmap = previewView.bitmap
                if (bitmap == null) {
                    Toast.makeText(this, "Brak gotowego kadru", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                frozenView.setImageBitmap(bitmap)
                frozenView.visibility = View.VISIBLE
                previewView.visibility = View.INVISIBLE
                isFrozen = true
                freezeButton.text = "LIVE"
                freezeButton.setBackgroundColor(Color.parseColor("#FFEB3B"))

                if (isFlashOn) {
                    isFlashOn = false
                    camera?.cameraControl?.enableTorch(false)
                    updateFlashButtonUI()
                }
            } else {
                frozenView.setImageDrawable(null)
                frozenView.visibility = View.GONE
                previewView.visibility = View.VISIBLE
                isFrozen = false
                freezeButton.text = "PAUZA"
                freezeButton.setBackgroundColor(Color.WHITE)
            }
        }

        flashButton.setOnClickListener {
            val cam = camera ?: return@setOnClickListener
            if (!cam.cameraInfo.hasFlashUnit()) {
                Toast.makeText(this, "Brak lampy błyskowej", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isFlashOn = !isFlashOn
            cam.cameraControl.enableTorch(isFlashOn)
            updateFlashButtonUI()
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview
                )
                camera?.cameraControl?.setLinearZoom(zoomSlider.progress / 100f)
            } catch (exc: Exception) {
                Toast.makeText(this, "Błąd aparatu: ${exc.message}", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun updateFlashButtonUI() {
        if (isFlashOn) {
            flashButton.text = "ON"
            flashButton.setBackgroundColor(Color.parseColor("#FFEB3B"))
            flashButton.setTextColor(Color.BLACK)
        } else {
            flashButton.text = "OFF"
            flashButton.setBackgroundColor(Color.WHITE)
            flashButton.setTextColor(Color.BLACK)
        }
    }
}
