package com.driverrentable.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.driverrentable.app.calculator.ProfitabilityCalculator
import com.driverrentable.app.data.TargetsStore
import com.driverrentable.app.freemium.FreemiumManager
import com.driverrentable.app.model.RideApp
import com.driverrentable.app.overlay.FloatingVerdictOverlay
import com.driverrentable.app.parser.TripTextParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class TripAccessibilityService : AccessibilityService() {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private lateinit var overlay: FloatingVerdictOverlay
    private var lastSignature: String = ""
    private var isTakingScreenshot: Boolean = false
    private var lastScreenshotAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        overlay = FloatingVerdictOverlay(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!FreemiumManager.canUse(FreemiumManager.Feature.REALTIME_OVERLAY)) return
        val enabled = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getBoolean(KEY_READING_ENABLED, true)
        if (!enabled) {
            if (::overlay.isInitialized) overlay.hide()
            return
        }

        val roots = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { roots.add(it) }
        runCatching {
            windows?.forEach { w -> w.root?.let { roots.add(it) } }
        }
        if (roots.isEmpty()) return

        for (root in roots) {
            val pkg = root.packageName?.toString() ?: event?.packageName?.toString().orEmpty()
            val app = RideApp.fromPackage(pkg)
            if (app == RideApp.UNKNOWN) continue

            val collected = StringBuilder()
            collectText(root, collected)
            val text = collected.toString()

            getSharedPreferences("driver_rentable_debug", MODE_PRIVATE).edit()
                .putString("last_pkg", pkg)
                .putString("last_text", text.take(800))
                .apply()

            val offers = TripTextParser.parseAll(app, text)
            if (offers.isNotEmpty()) {
                handleOffers(app, offers)
                return
            }

            // Fallback estilo Ruta Rentable: si el árbol de accesibilidad no trae la tarifa,
            // usar takeScreenshot() (Android 11+) + ML Kit OCR sin pedir MediaProjection.
            if (FreemiumManager.canUse(FreemiumManager.Feature.OCR_FALLBACK)) {
                captureAndOcrFallback(app)
            }
            return
        }
    }

    private fun isReadingEnabled(): Boolean {
        return FreemiumManager.canUse(FreemiumManager.Feature.REALTIME_OVERLAY) &&
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(KEY_READING_ENABLED, true)
    }

    private fun handleOffers(app: RideApp, offers: List<com.driverrentable.app.model.TripOffer>) {
        if (!isReadingEnabled()) {
            if (::overlay.isInitialized) overlay.hide()
            return
        }
        val targets = TargetsStore.load(this)
        val offersSig = offers.joinToString("|") {
            "${app.name}:${it.fare}:${it.totalDistanceKm}:${it.totalDurationMin}:${it.pickupDistanceKm}"
        }
        val targetsSig =
            "${targets.minPerKm}:${targets.minPerHour}:${targets.maxPickupKm}:${targets.kmPerGallon}:${targets.fuelPricePerGallon}:${targets.allowedZones}"
        val signature = "$offersSig@$targetsSig"
        if (overlay.isVisible && signature == lastSignature) return
        lastSignature = signature

        val results = offers.map { ProfitabilityCalculator.evaluate(it, targets) }
        overlay.showList(results)
    }

    private fun captureAndOcrFallback(app: RideApp) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val now = System.currentTimeMillis()
        if (isTakingScreenshot || (now - lastScreenshotAt) < SCREENSHOT_COOLDOWN_MS) return

        isTakingScreenshot = true
        lastScreenshotAt = now

        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val rawBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                    val softBitmap = rawBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                    hardwareBuffer.close()
                    rawBitmap?.recycle()

                    if (softBitmap == null) {
                        isTakingScreenshot = false
                        return
                    }

                    val inputImage = InputImage.fromBitmap(softBitmap, 0)
                    recognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            if (!isReadingEnabled()) return@addOnSuccessListener
                            val ocrText = visionText.text
                            if (ocrText.isNotBlank()) {
                                getSharedPreferences("driver_rentable_debug", MODE_PRIVATE).edit()
                                    .putString("last_pkg", "${app.displayName} (A11y OCR)")
                                    .putString("last_text", ocrText.take(800))
                                    .apply()

                                val offers = TripTextParser.parseAll(app, ocrText)
                                if (offers.isNotEmpty()) {
                                    handleOffers(app, offers)
                                }
                            }
                        }
                        .addOnCompleteListener {
                            softBitmap.recycle()
                            isTakingScreenshot = false
                        }
                }

                override fun onFailure(errorCode: Int) {
                    isTakingScreenshot = false
                }
            }
        )
    }

    override fun onInterrupt() {
        if (::overlay.isInitialized) overlay.hide()
    }

    override fun onDestroy() {
        if (instance == this) instance = null
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder) {
        if (node == null || !node.isVisibleToUser) return
        node.text?.let {
            if (it.isNotBlank()) out.append(it).append('\n')
        }
        node.contentDescription?.let {
            if (it.isNotBlank()) out.append(it).append('\n')
        }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out)
        }
    }

    companion object {
        private const val SCREENSHOT_COOLDOWN_MS = 1800L
        const val PREFS_NAME = "driver_rentable_prefs"
        const val KEY_READING_ENABLED = "reading_enabled"
        @Volatile
        private var instance: TripAccessibilityService? = null

        fun hideOverlayIfRunning() {
            instance?.let { svc ->
                svc.lastSignature = ""
                if (svc::overlay.isInitialized) svc.overlay.hide()
            }
        }
    }
}
