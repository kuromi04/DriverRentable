package com.driverrentable.app.data

import android.content.Context
import com.driverrentable.app.model.DriverTargets

object TargetsStore {
    private const val PREFS = "driver_rentable_prefs_cop"
    private const val KEY_MIN_KM = "min_per_km"
    private const val KEY_MIN_HOUR = "min_per_hour"
    private const val KEY_MAX_PICKUP = "max_pickup_km"
    private const val KEY_KM_PER_GAL = "km_per_gallon"
    private const val KEY_FUEL_PRICE = "fuel_price_per_gallon"
    private const val KEY_ALLOWED_ZONES = "allowed_zones"

    fun load(context: Context): DriverTargets {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return DriverTargets(
            minPerKm = p.getFloat(KEY_MIN_KM, 1500f).toDouble(),
            minPerHour = p.getFloat(KEY_MIN_HOUR, 25000f).toDouble(),
            maxPickupKm = p.getFloat(KEY_MAX_PICKUP, 3.0f).toDouble(),
            kmPerGallon = p.getFloat(KEY_KM_PER_GAL, 45.0f).toDouble(),
            fuelPricePerGallon = p.getFloat(KEY_FUEL_PRICE, 15800.0f).toDouble(),
            allowedZones = p.getString(KEY_ALLOWED_ZONES, "").orEmpty()
        )
    }

    fun save(context: Context, targets: DriverTargets) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_MIN_KM, targets.minPerKm.toFloat())
            .putFloat(KEY_MIN_HOUR, targets.minPerHour.toFloat())
            .putFloat(KEY_MAX_PICKUP, targets.maxPickupKm.toFloat())
            .putFloat(KEY_KM_PER_GAL, targets.kmPerGallon.toFloat())
            .putFloat(KEY_FUEL_PRICE, targets.fuelPricePerGallon.toFloat())
            .putString(KEY_ALLOWED_ZONES, targets.allowedZones.trim())
            .apply()
    }
}
