package com.driverrentable.app.parser

import com.driverrentable.app.model.RideApp
import com.driverrentable.app.model.TripOffer

object TripTextParser {

    private val fareRegex = Regex(
        """(?<!\+)(?:COL\s*\$|\$|COP)\s*([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{3,7})|([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{4,7})\s*(?:COL\s*\$|COP|\$)""",
        RegexOption.IGNORE_CASE
    )
    private val distRegex = Regex(
        """~?\s*([0-9]+(?:[.,][0-9]+)?)\s*(km|metros?|m)\b""",
        RegexOption.IGNORE_CASE
    )
    private val minRegex = Regex("""~?\s*([0-9]+)\s*(?:min|mins)\b""", RegexOption.IGNORE_CASE)
    private val pickupOnlyHintRegex = Regex(
        """(?:\ba\s+[0-9]+(?:[.,][0-9]+)?\s*(?:km|metros?|m)\s+de\s+ti\b|\brecogida\b|\bhacia\s+el\s+pasajero\b|\bpunto\s+de\s+encuentro\b)""",
        RegexOption.IGNORE_CASE
    )

    fun parse(app: RideApp, text: String): TripOffer? = parseAll(app, text).firstOrNull()

    /**
     * Extrae todas las ofertas visibles en pantalla (útil tanto para popups individuales
     * como para listas tipo "Centro de atención / Arrendamientos nuevos" en DiDi o listas de inDrive).
     */
    fun parseAll(app: RideApp, text: String): List<TripOffer> {
        if (text.isBlank()) return emptyList()

        // Ignorar texto del propio semáforo flotante, premios y botones de contraoferta
        val cleanText = text.lines()
            .filterNot { line ->
                line.contains("Gasolina:", ignoreCase = true) ||
                    line.contains("ACEPTAR •", ignoreCase = true) ||
                    line.contains("RECHAZAR •", ignoreCase = true) ||
                    line.contains("servicios en lista", ignoreCase = true) ||
                    line.contains("(Neto)", ignoreCase = true) ||
                    line.contains("por renta", ignoreCase = true) ||
                    line.contains("Premio (", ignoreCase = true) ||
                    line.contains("zona válida", ignoreCase = true) ||
                    line.trim().startsWith("+$") ||
                    line.trim().startsWith("Aceptar $", ignoreCase = true) ||
                    line.trim().startsWith("Aceptar COP", ignoreCase = true)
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

            // En inDrive la distancia (~613 metro / ~1,7 km) aparece justo ANTES de la tarifa.
            // Si hay otra tarifa después (i + 1 < fareMatches.size), los últimos 60 caracteres
            // antes de la siguiente tarifa pertenecen al encabezado de la siguiente tarjeta,
            // por lo que los excluimos de afterChunk para no robarle sus distancias.
            val beforeChunk = cleanText.substring(prevEnd, start).takeLast(60)
            val safeAfterEnd = if (i + 1 < fareMatches.size) {
                (end - 60).coerceAtLeast(current.range.last + 1)
            } else {
                end
            }
            val afterChunk = cleanText.substring(current.range.last + 1, safeAfterEnd)

            val rawFare = (current.groupValues[1].ifEmpty { current.groupValues[2] })
                .replace(".", "")
                .replace(",", "")
            val fare = rawFare.toDoubleOrNull() ?: continue
            if (fare < 3000.0) continue

            val kmAfter = extractDistancesKm(afterChunk)
            val kmBefore = extractDistancesKm(beforeChunk)
            val preferBefore = app == RideApp.INDRIVE && kmBefore.isNotEmpty()
            val kmList = when {
                preferBefore -> kmBefore
                kmAfter.isNotEmpty() -> kmAfter
                else -> kmBefore
            }

            if (kmList.isEmpty()) continue

            val offerContext = if (preferBefore) beforeChunk else "$beforeChunk\n$afterChunk"
            val pickupKm = when {
                kmList.size >= 2 -> kmList[0]
                pickupOnlyHintRegex.containsMatchIn(offerContext) -> kmList[0]
                else -> 0.0
            }
            val totalKm = if (kmList.size >= 2) kmList[0] + kmList[1] else kmList[0]

            val minValues = minRegex.findAll(afterChunk)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .take(2)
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
        return offers.distinctBy { "${it.fare}:${"%.1f".format(it.pickupDistanceKm)}:${"%.1f".format(it.totalDistanceKm)}" }
    }

    private fun extractDistancesKm(chunk: String): List<Double> {
        return distRegex.findAll(chunk).mapNotNull { match ->
            val value = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return@mapNotNull null
            val unit = match.groupValues[2].lowercase()
            if (unit == "km") value else value / 1000.0
        }.toList()
    }
}
