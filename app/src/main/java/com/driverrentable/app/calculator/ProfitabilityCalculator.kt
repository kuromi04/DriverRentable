package com.driverrentable.app.calculator

import com.driverrentable.app.model.DriverTargets
import com.driverrentable.app.model.EvaluationResult
import com.driverrentable.app.model.TripOffer
import com.driverrentable.app.model.Verdict
import java.text.Normalizer

object ProfitabilityCalculator {

    private fun normalize(text: String): String {
        val nfd = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun isInsideAllowedZones(rawText: String, allowedZones: String): Boolean {
        val zones = allowedZones.split(",", ";", "\n")
            .map { normalize(it.trim()) }
            .filter { it.isNotEmpty() }
        if (zones.isEmpty()) return true
        val normalizedOffer = normalize(rawText)
        return zones.any { zone -> normalizedOffer.contains(zone) }
    }

    fun evaluate(offer: TripOffer, targets: DriverTargets): EvaluationResult {
        val safeKm = offer.totalDistanceKm.coerceAtLeast(0.1)
        val safeHours = (offer.totalDurationMin.coerceAtLeast(1)) / 60.0
        val safeKmPerGal = targets.kmPerGallon.coerceAtLeast(5.0)

        val fuelCost = (safeKm / safeKmPerGal) * targets.fuelPricePerGallon
        val netFare = (offer.fare - fuelCost).coerceAtLeast(0.0)

        val perKm = netFare / safeKm
        val perHour = netFare / safeHours

        val insideZone = isInsideAllowedZones(offer.rawText, targets.allowedZones)
        val isProfitable = insideZone &&
            perKm >= targets.minPerKm &&
            perHour >= targets.minPerHour &&
            offer.pickupDistanceKm <= targets.maxPickupKm

        val verdict = if (isProfitable) Verdict.GREEN else Verdict.RED
        val label = when {
            !insideZone -> "RECHAZAR (Zona)"
            isProfitable -> "ACEPTAR"
            else -> "RECHAZAR"
        }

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
