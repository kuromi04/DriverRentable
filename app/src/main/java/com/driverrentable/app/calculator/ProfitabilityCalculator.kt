package com.driverrentable.app.calculator

import com.driverrentable.app.model.DriverTargets
import com.driverrentable.app.model.EvaluationResult
import com.driverrentable.app.model.TripOffer
import com.driverrentable.app.model.Verdict

object ProfitabilityCalculator {

    fun evaluate(offer: TripOffer, targets: DriverTargets): EvaluationResult {
        val safeKm = offer.totalDistanceKm.coerceAtLeast(0.1)
        val safeHours = (offer.totalDurationMin.coerceAtLeast(1)) / 60.0
        val safeKmPerGal = targets.kmPerGallon.coerceAtLeast(5.0)

        val fuelCost = (safeKm / safeKmPerGal) * targets.fuelPricePerGallon
        val netFare = (offer.fare - fuelCost).coerceAtLeast(0.0)

        val perKm = netFare / safeKm
        val perHour = netFare / safeHours

        val isProfitable = perKm >= targets.minPerKm &&
            perHour >= targets.minPerHour &&
            offer.pickupDistanceKm <= targets.maxPickupKm

        val verdict = if (isProfitable) Verdict.GREEN else Verdict.RED
        val label = if (isProfitable) "ACEPTAR" else "RECHAZAR"

        return EvaluationResult(
            offer = offer,
            perKm = perKm,
            perHour = perHour,
            fuelCost = fuelCost,
            netFare = netFare,
            verdict = verdict,
            summary = "$label • ${"%.0f".format(perKm)}/km • ${"%.0f".format(perHour)}/h"
        )
    }
}
