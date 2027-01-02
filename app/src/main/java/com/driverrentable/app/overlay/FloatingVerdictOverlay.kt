package com.driverrentable.app.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.driverrentable.app.model.EvaluationResult
import com.driverrentable.app.model.Verdict
import java.text.NumberFormat
import java.util.Locale

class FloatingVerdictOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val copFormat = NumberFormat.getIntegerInstance(Locale("es", "CO"))
    private var cardView: LinearLayout? = null
    private var titleView: TextView? = null
    private var metricsView: TextView? = null
    private var detailsView: TextView? = null
    private val hideRunnable = Runnable { hide() }

    val isVisible: Boolean
        get() = cardView != null

    fun show(result: EvaluationResult) {
        showList(listOf(result))
    }

    fun showList(results: List<EvaluationResult>) {
        if (results.isEmpty() || !Settings.canDrawOverlays(context)) return

        mainHandler.post {
            mainHandler.removeCallbacks(hideRunnable)
            val card = cardView ?: createCardView().also {
                cardView = it
                windowManager.addView(it, createLayoutParams())
            }

            val top = results.first()
            val (bgColor, label) = when (top.verdict) {
                Verdict.GREEN -> Color.parseColor("#1B8A3E") to "ACEPTAR"
                Verdict.RED -> Color.parseColor("#C62828") to "RECHAZAR"
            }

            card.background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 32f
                setStroke(3, Color.WHITE)
            }

            if (results.size == 1) {
                titleView?.text = "$label • ${top.offer.app.displayName}"
                metricsView?.text = "$${copFormat.format(top.perKm.toLong())}/km   |   $${copFormat.format(top.perHour.toLong())}/h (Neto)"
                val pickupPart = if (top.offer.pickupDistanceKm > 0.0) {
                    " • Recogida: ${"%.1f".format(top.offer.pickupDistanceKm)} km"
                } else {
                    ""
                }
                detailsView?.text =
                    "Tarifa: $${copFormat.format(top.offer.fare.toLong())} • Gasolina: -$${copFormat.format(top.fuelCost.toLong())} • ${"%.1f".format(top.offer.totalDistanceKm)} km$pickupPart"
            } else {
                titleView?.text = "${top.offer.app.displayName} • ${results.size} servicios en lista"
                metricsView?.text = "$label: $${copFormat.format(top.perKm.toLong())}/km | $${copFormat.format(top.perHour.toLong())}/h"
                detailsView?.text = results.take(3).joinToString("\n") { r ->
                    val tag = if (r.verdict == Verdict.GREEN) "ACEPTAR" else "RECHAZAR"
                    "[$tag] $${copFormat.format(r.offer.fare.toLong())} • Neto $${copFormat.format(r.perKm.toLong())}/km"
                }
            }

            mainHandler.postDelayed(hideRunnable, 9000L)
        }
    }

    fun hide() {
        mainHandler.post {
            cardView?.let {
                runCatching { windowManager.removeView(it) }
            }
            cardView = null
            titleView = null
            metricsView = null
            detailsView = null
        }
    }

    private fun createCardView(): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 28, 40, 28)
            setOnClickListener { hide() }
        }

        val title = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        }
        val metrics = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 6)
        }
        val details = TextView(context).apply {
            setTextColor(Color.parseColor("#F0F0F0"))
            textSize = 13f
        }

        titleView = title
        metricsView = metrics
        detailsView = details

        container.addView(title)
        container.addView(metrics)
        container.addView(details)
        return container
    }

    private fun createLayoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
        }
    }
}
