package com.driverrentable.app.freemium

/**
 * Arquitectura freemium lista para habilitar límites o planes Pro en el futuro.
 * Por ahora todas las funciones están desbloqueadas gratuitamente.
 */
object FreemiumManager {

    enum class Feature {
        REALTIME_OVERLAY,
        OCR_FALLBACK,
        UNLIMITED_DAILY_SCANS,
        MULTI_APP_SUPPORT
    }

    // Cambiar a false cuando se integre facturación / límites diarios
    var allFeaturesUnlocked: Boolean = true

    fun canUse(feature: Feature): Boolean {
        return allFeaturesUnlocked
    }
}
