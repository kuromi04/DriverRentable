package com.driverrentable.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import com.driverrentable.app.R
import com.driverrentable.app.calculator.ProfitabilityCalculator
import com.driverrentable.app.data.TargetsStore
import com.driverrentable.app.freemium.FreemiumManager
import com.driverrentable.app.model.RideApp
import com.driverrentable.app.overlay.FloatingVerdictOverlay
import com.driverrentable.app.parser.TripTextParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class ScreenCaptureService : Service() {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private lateinit var overlay: FloatingVerdictOverlay
    private val handler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var isProcessing = false
    private var isActive = false
    private var lastSignature = ""

    private val scanRunnable = object : Runnable {
        override fun run() {
            captureAndRecognize()
            handler.postDelayed(this, 1500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        overlay = FloatingVerdictOverlay(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (resultCode == Activity.RESULT_OK && data != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    101,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(101, buildNotification())
            }
            try {
                startProjection(resultCode, data)
            } catch (e: Exception) {
                getSharedPreferences("driver_rentable_debug", MODE_PRIVATE).edit()
                    .putString("last_pkg", "ERROR OCR")
                    .putString("last_text", "${e.javaClass.simpleName}: ${e.message}")
                    .apply()
            }
        } else {
            stopSelf()
        }
        return START_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        stopProjection()
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = mgr.getMediaProjection(resultCode, data)
        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopProjection()
            }
        }, handler)

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)

        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "DriverRentableCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            handler
        )

        handler.removeCallbacks(scanRunnable)
        isActive = true
        handler.postDelayed(scanRunnable, 1000L)
    }

    private fun isReadingEnabled(): Boolean {
        return isActive &&
            FreemiumManager.canUse(FreemiumManager.Feature.OCR_FALLBACK) &&
            getSharedPreferences(TripAccessibilityService.PREFS_NAME, MODE_PRIVATE)
                .getBoolean(TripAccessibilityService.KEY_READING_ENABLED, true)
    }

    private fun captureAndRecognize() {
        if (isProcessing || !isReadingEnabled()) return
        val image = imageReader?.acquireLatestImage() ?: return
        isProcessing = true

        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val bitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
            bitmap.recycle()

            val inputImage = InputImage.fromBitmap(cropped, 0)
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (!isReadingEnabled()) {
                        overlay.hide()
                        return@addOnSuccessListener
                    }
                    val text = visionText.text
                    if (text.isNotBlank()) {
                        getSharedPreferences("driver_rentable_debug", MODE_PRIVATE).edit()
                            .putString("last_pkg", "OCR (Pantalla)")
                            .putString("last_text", text.take(800))
                            .apply()

                        val offers = TripTextParser.parseAll(RideApp.DIDI, text)
                        if (offers.isNotEmpty()) {
                            val targets = TargetsStore.load(this)
                            val offersSig = offers.joinToString("|") {
                                "${it.fare}:${it.totalDistanceKm}:${it.totalDurationMin}:${it.pickupDistanceKm}"
                            }
                            val targetsSig =
                                "${targets.minPerKm}:${targets.minPerHour}:${targets.maxPickupKm}:${targets.kmPerGallon}:${targets.fuelPricePerGallon}:${targets.allowedZones}"
                            val sig = "$offersSig@$targetsSig"
                            if (!overlay.isVisible || sig != lastSignature) {
                                lastSignature = sig
                                val results = offers.map { ProfitabilityCalculator.evaluate(it, targets) }
                                overlay.showList(results)
                            }
                        }
                    }
                }
                .addOnCompleteListener {
                    cropped.recycle()
                    isProcessing = false
                }
        } catch (_: Exception) {
            isProcessing = false
        } finally {
            image.close()
        }
    }

    private fun stopProjection() {
        isActive = false
        handler.removeCallbacks(scanRunnable)
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
    }

    override fun onDestroy() {
        stopProjection()
        overlay.hide()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "DriverRentable OCR",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Leyendo ofertas en pantalla (OCR activo)")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"
        private const val CHANNEL_ID = "driver_rentable_monitor"
    }
}
