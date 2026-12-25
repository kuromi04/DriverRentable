package com.driverrentable.app.model

enum class Verdict {
    GREEN,
    RED
}

enum class RideApp(val displayName: String) {
    UBER("Uber"),
    DIDI("DiDi"),
    INDRIVE("inDrive"),
    CABIFY("Cabify"),
    UNKNOWN("Desconocida");

    companion object {
        fun fromPackage(pkg: String): RideApp {
            val p = pkg.lowercase()
            return when {
                p.contains("uber") -> UBER
                p.contains("didi") || p.contains("xiaojukeji") || p.contains("digitalglobal") -> DIDI
                p.contains("indriver") -> INDRIVE
                p.contains("cabify") -> CABIFY
                else -> UNKNOWN
            }
        }
    }
}

data class TripOffer(
    val app: RideApp,
    val fare: Double,
    val totalDistanceKm: Double,
    val totalDurationMin: Int,
    val pickupDistanceKm: Double = 0.0,
    val rawText: String = ""
)

data class DriverTargets(
    val minPerKm: Double = 1500.0,
    val minPerHour: Double = 25000.0,
    val maxPickupKm: Double = 3.0,
    val kmPerGallon: Double = 45.0,
    val fuelPricePerGallon: Double = 15800.0
)

data class EvaluationResult(
    val offer: TripOffer,
    val perKm: Double,
    val perHour: Double,
    val fuelCost: Double,
    val netFare: Double,
    val verdict: Verdict,
    val summary: String
)
