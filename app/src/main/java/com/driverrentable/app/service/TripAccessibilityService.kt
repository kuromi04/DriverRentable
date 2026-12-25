package com.driverrentable.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.driverrentable.app.calculator.ProfitabilityCalculator
import com.driverrentable.app.data.TargetsStore
import com.driverrentable.app.freemium.FreemiumManager
import com.driverrentable.app.model.RideApp
import com.driverrentable.app.overlay.FloatingVerdictOverlay
import com.driverrentable.app.parser.TripTextParser

class TripAccessibilityService : AccessibilityService() {

    private lateinit var overlay: FloatingVerdictOverlay
    private var lastSignature: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = FloatingVerdictOverlay(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!FreemiumManager.canUse(FreemiumManager.Feature.REALTIME_OVERLAY)) return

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
            if (offers.isEmpty()) continue

            val signature = offers.joinToString("|") {
                "${app.name}:${it.fare}:${it.totalDistanceKm}:${it.totalDurationMin}"
            }
            if (signature == lastSignature) return
            lastSignature = signature

            val targets = TargetsStore.load(this)
            val results = offers.map { ProfitabilityCalculator.evaluate(it, targets) }
            overlay.showList(results)
            return
        }
    }

    override fun onInterrupt() {
        if (::overlay.isInitialized) overlay.hide()
    }

    override fun onDestroy() {
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder) {
        if (node == null) return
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
}
