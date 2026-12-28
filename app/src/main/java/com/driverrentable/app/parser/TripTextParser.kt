package com.driverrentable.app.parser

import com.driverrentable.app.model.RideApp
import com.driverrentable.app.model.TripOffer

object TripTextParser {

    // Soporta formatos COP prefijo ($12.500, COP 15.000, COL$15.000) y sufijo de inDrive (11.350 COL$, 25.000 COP)
    private val fareRegex = Regex(
        """(?:COL\s*\$|\$|COP)\s*([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{3,7})|([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{4,7})\s*(?:COL\s*\$|COP|\$)""",
        RegexOption.IGNORE_CASE
    )
    private val kmRegex = Regex("""~?\s*([0-9]+(?:[.,][0-9]+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val mRegex = Regex("""~?\s*([0-9]+)\s*(?:metros?|m)\b""", RegexOption.IGNORE_CASE)
    private val minRegex = Regex("""~?\s*([0-9]+)\s*(?:min|mins|m\.)\b""", RegexOption.IGNORE_CASE)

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
            val prevEnd = if (i > 0) fareMatches[i - 1].range.last + 1 else 0
            val start = current.range.first
            val end = if (i + 1 < fareMatches.size) fareMatches[i + 1].range.first else cleanText.length

            // En inDrive la distancia (~613 metro / ~1,7 km) aparece justo ANTES de la tarifa
            val beforeChunk = cleanText.substring(prevEnd, start).takeLast(60)
            val afterChunk = cleanText.substring(start, end)

            val rawFare = (current.groupValues[1].ifEmpty { current.groupValues[2] })
                .replace(".", "")
                .replace(",", "")
            val fare = rawFare.toDoubleOrNull() ?: continue
            if (fare < 3000.0) continue

            val kmAfter = extractDistancesKm(afterChunk)
            val kmBefore = extractDistancesKm(beforeChunk)
            val kmList = if (kmAfter.isNotEmpty()) kmAfter else kmBefore

            if (kmList.isEmpty()) continue

            val pickupKm = if (kmList.size >= 2) kmList.first() else 0.0
            val totalKm = if (kmList.size >= 2) kmList.sum() else kmList.first()

            val minValues = minRegex.findAll(afterChunk)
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
                    rawText = "$beforeChunk\n$afterChunk"
                )
            )
        }
        return offers
    }

    private fun extractDistancesKm(chunk: String): List<Double> {
        val list = kmRegex.findAll(chunk)
            .mapNotNull { it.groupValues[1].replace(",", ".").toDoubleOrNull() }
            .toMutableList()
        mRegex.findAll(chunk)
            .mapNotNull { it.groupValues[1].toDoubleOrNull()?.div(1000.0) }
            .forEach { list.add(it) }
        return list
    }
}
