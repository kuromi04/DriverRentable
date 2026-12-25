package com.driverrentable.app.parser

import com.driverrentable.app.model.RideApp
import com.driverrentable.app.model.TripOffer

object TripTextParser {

    // Soporta formatos COP como: $12.500, $ 12,500, COP 15.000, $8500
    private val fareRegex = Regex("""(?:\$|COP)\s*([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{3,7})""", RegexOption.IGNORE_CASE)
    private val kmRegex = Regex("""([0-9]+(?:[.,][0-9]+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val mRegex = Regex("""([0-9]+)\s*m\b""", RegexOption.IGNORE_CASE)
    private val minRegex = Regex("""([0-9]+)\s*min\b""", RegexOption.IGNORE_CASE)

    fun parse(app: RideApp, text: String): TripOffer? = parseAll(app, text).firstOrNull()

    /**
     * Extrae todas las ofertas visibles en pantalla (útil tanto para popups individuales
     * como para listas tipo "Centro de atención / Arrendamientos nuevos" en DiDi o listas de inDrive).
     */
    fun parseAll(app: RideApp, text: String): List<TripOffer> {
        if (text.isBlank()) return emptyList()

        // Ignorar texto del propio semáforo flotante para no re-leerlo en OCR
        val cleanText = text.lines()
            .filterNot { line ->
                line.contains("Gasolina:", ignoreCase = true) ||
                    line.contains("ACEPTAR •", ignoreCase = true) ||
                    line.contains("RECHAZAR •", ignoreCase = true) ||
                    line.contains("servicios en lista", ignoreCase = true) ||
                    line.contains("(Neto)", ignoreCase = true)
            }
            .joinToString("\n")

        val fareMatches = fareRegex.findAll(cleanText).toList()
        if (fareMatches.isEmpty()) return emptyList()

        val offers = mutableListOf<TripOffer>()
        for (i in fareMatches.indices) {
            val current = fareMatches[i]
            val start = current.range.first
            val end = if (i + 1 < fareMatches.size) fareMatches[i + 1].range.first else cleanText.length
            val chunk = cleanText.substring(start, end)

            val rawFare = current.groupValues[1].replace(".", "").replace(",", "")
            val fare = rawFare.toDoubleOrNull() ?: continue
            if (fare < 3000.0) continue

            val kmList = kmRegex.findAll(chunk)
                .mapNotNull { it.groupValues[1].replace(",", ".").toDoubleOrNull() }
                .toMutableList()

            // Incluir metros (ej. 527 m de recogida) aunque también haya km
            mRegex.findAll(chunk)
                .mapNotNull { it.groupValues[1].toDoubleOrNull()?.div(1000.0) }
                .forEach { kmList.add(it) }

            if (kmList.isEmpty()) continue

            val pickupKm = if (kmList.size >= 2) kmList.first() else 0.0
            val totalKm = if (kmList.size >= 2) kmList.sum() else kmList.first()

            val minValues = minRegex.findAll(chunk)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .toList()
            val totalMin = minValues.sum().takeIf { it > 0 } ?: 12

            offers.add(
                TripOffer(
                    app = app,
                    fare = fare,
                    totalDistanceKm = totalKm,
                    totalDurationMin = totalMin,
                    pickupDistanceKm = pickupKm,
                    rawText = chunk
                )
            )
        }
        return offers
    }
}
