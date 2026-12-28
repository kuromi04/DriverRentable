package com.driverrentable.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.driverrentable.app.calculator.ProfitabilityCalculator
import com.driverrentable.app.data.TargetsStore
import com.driverrentable.app.databinding.ActivityMainBinding
import com.driverrentable.app.model.DriverTargets
import com.driverrentable.app.model.RideApp
import com.driverrentable.app.model.TripOffer
import com.driverrentable.app.overlay.FloatingVerdictOverlay
import com.driverrentable.app.service.ScreenCaptureService
import com.driverrentable.app.service.TripAccessibilityService
import com.driverrentable.app.update.AppUpdateChecker

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var overlay: FloatingVerdictOverlay

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svc = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_DATA, result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
            Toast.makeText(this, "Lectura OCR iniciada", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Permiso de captura cancelado", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        overlay = FloatingVerdictOverlay(this)

        applyToInputs(TargetsStore.load(this))
        AppUpdateChecker.checkForUpdates(this)

        binding.btnEngineMoto.setOnClickListener {
            binding.etKmPerGallon.setText("90")
            Toast.makeText(this, "Moto/1.0L: ~90 km/galón", Toast.LENGTH_SHORT).show()
        }
        binding.btnEngineSedan.setOnClickListener {
            binding.etKmPerGallon.setText("45")
            Toast.makeText(this, "Motor 1.2-1.6L: ~45 km/galón", Toast.LENGTH_SHORT).show()
        }
        binding.btnEngineSuv.setOnClickListener {
            binding.etKmPerGallon.setText("30")
            Toast.makeText(this, "SUV/+1.6L: ~30 km/galón", Toast.LENGTH_SHORT).show()
        }

        binding.btnPresetEco.setOnClickListener {
            val current = readFromInputs()
            val t = current.copy(minPerKm = 1200.0, minPerHour = 20000.0, maxPickupKm = 3.5)
            TargetsStore.save(this, t)
            applyToInputs(t)
            Toast.makeText(this, "Perfil Económico aplicado", Toast.LENGTH_SHORT).show()
        }

        binding.btnPresetStandard.setOnClickListener {
            val current = readFromInputs()
            val t = current.copy(minPerKm = 1500.0, minPerHour = 25000.0, maxPickupKm = 3.0)
            TargetsStore.save(this, t)
            applyToInputs(t)
            Toast.makeText(this, "Perfil Estándar Colombia aplicado", Toast.LENGTH_SHORT).show()
        }

        binding.btnPresetPro.setOnClickListener {
            val current = readFromInputs()
            val t = current.copy(minPerKm = 2000.0, minPerHour = 32000.0, maxPickupKm = 2.0)
            TargetsStore.save(this, t)
            applyToInputs(t)
            Toast.makeText(this, "Perfil Exigente aplicado", Toast.LENGTH_SHORT).show()
        }

        binding.btnSaveTargets.setOnClickListener {
            animateBounce(it)
            val targets = readFromInputs()
            TargetsStore.save(this, targets)
            Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show()
        }

        binding.btnOverlayPermission.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } else {
                Toast.makeText(this, "Permiso de ventana flotante ya concedido", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnAccessibilitySettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnStartOcr.setOnClickListener {
            animateBounce(it)
            getSharedPreferences(TripAccessibilityService.PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(TripAccessibilityService.KEY_READING_ENABLED, true)
                .apply()
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projectionLauncher.launch(mgr.createScreenCaptureIntent())
        }

        binding.btnStopOcr.setOnClickListener {
            animateBounce(it)
            getSharedPreferences(TripAccessibilityService.PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(TripAccessibilityService.KEY_READING_ENABLED, false)
                .apply()
            TripAccessibilityService.hideOverlayIfRunning()
            stopService(Intent(this, ScreenCaptureService::class.java))
            Toast.makeText(this, "Lectura y semáforo detenidos", Toast.LENGTH_SHORT).show()
        }

        binding.btnTestOverlay.setOnClickListener {
            val sample = TripOffer(
                app = RideApp.DIDI,
                fare = 14500.0,
                totalDistanceKm = 6.5,
                totalDurationMin = 18,
                pickupDistanceKm = 1.2
            )
            val res = ProfitabilityCalculator.evaluate(sample, TargetsStore.load(this))
            overlay.show(res)
        }
    }

    override fun onResume() {
        super.onResume()
        val dbg = getSharedPreferences("driver_rentable_debug", MODE_PRIVATE)
        val pkg = dbg.getString("last_pkg", "-")
        val txt = dbg.getString("last_text", "(sin lectura aún)")
        binding.tvDebugLog.text = "Paquete: $pkg\nTexto:\n$txt"
    }

    private fun animateBounce(view: android.view.View) {
        view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
        }.start()
    }

    private fun readFromInputs(): DriverTargets = DriverTargets(
        minPerKm = binding.etMinKm.text.toString().toDoubleOrNull() ?: 1500.0,
        minPerHour = binding.etMinHour.text.toString().toDoubleOrNull() ?: 25000.0,
        maxPickupKm = binding.etMaxPickup.text.toString().toDoubleOrNull() ?: 3.0,
        kmPerGallon = binding.etKmPerGallon.text.toString().toDoubleOrNull() ?: 45.0,
        fuelPricePerGallon = binding.etFuelPrice.text.toString().toDoubleOrNull() ?: 15800.0,
        allowedZones = binding.etAllowedZones.text.toString().trim()
    )

    private fun applyToInputs(t: DriverTargets) {
        binding.etMinKm.setText(t.minPerKm.toInt().toString())
        binding.etMinHour.setText(t.minPerHour.toInt().toString())
        binding.etMaxPickup.setText(t.maxPickupKm.toString())
        binding.etKmPerGallon.setText(t.kmPerGallon.toInt().toString())
        binding.etFuelPrice.setText(t.fuelPricePerGallon.toInt().toString())
        binding.etAllowedZones.setText(t.allowedZones)
    }
}
