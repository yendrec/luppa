package com.example.lupa

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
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
    private lateinit var flashButton: ImageButton

    private var camera: Camera? = null
    private var isFlashOn = false
    private var isFrozen = false

    private var frozenScale = 1.0f
    private var panX = 0f
    private var panY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else Toast.makeText(this, "Brak uprawnień do aparatu", Toast.LENGTH_LONG).show()
        }

    @SuppressLint("ClickableViewAccessibility")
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

        updateFlashButtonUI()

        zoomSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val fraction = progress / 100f
                if (!isFrozen) {
                    camera?.cameraControl?.setLinearZoom(fraction)
                    val currentZoomRatio = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1.0f
                    zoomLabel.text = String.format("%.1fx", currentZoomRatio)
                } else {
                    frozenScale = 1.0f + fraction * 3.0f
                    applyFrozenTransform()
                    zoomLabel.text = String.format("%.1fx", frozenScale)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        frozenView.setOnTouchListener { _, event ->
            if (!isFrozen) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    panX += dx
                    panY += dy
                    lastTouchX = event.x
                    lastTouchY = event.y
                    applyFrozenTransform()
                    true
                }
                else -> false
            }
        }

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

                panX = 0f
                panY = 0f
                frozenScale = 1.0f
                zoomSlider.progress = 0
                applyFrozenTransform()
                zoomLabel.text = "1.0x"

                freezeButton.text = "▶"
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

                zoomSlider.progress = 0
                camera?.cameraControl?.setLinearZoom(0f)
                zoomLabel.text = "1.0x"

                freezeButton.text = "❚❚"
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

    private fun applyFrozenTransform() {
        val maxPanX = (frozenView.width * (frozenScale - 1f)) / 2f
        val maxPanY = (frozenView.height * (frozenScale - 1f)) / 2f
        panX = panX.coerceIn(-maxPanX, maxPanX)
        panY = panY.coerceIn(-maxPanY, maxPanY)

        frozenView.scaleX = frozenScale
        frozenView.scaleY = frozenScale
        frozenView.translationX = panX
        frozenView.translationY = panY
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
            flashButton.setImageResource(R.drawable.ic_bulb_on)
            flashButton.setBackgroundColor(Color.parseColor("#FFEB3B"))
        } else {
            flashButton.setImageResource(R.drawable.ic_bulb_off)
            flashButton.setBackgroundColor(Color.WHITE)
        }
    }
}
