package uy.reportebasura

import java.text.Normalizer
import java.util.Locale

/** Un resultado del geocodificador para una dirección escrita. */
class Candidata(
    val lat: Double,
    val lon: Double,
    val pais: String?,
    val calle: String?,
    val numero: String?,
    /** Nombre del lugar (p. ej. una esquina). Null si el resultado es solo un barrio, ciudad o país. */
    val nombre: String?,
)

/**
 * Elige las coordenadas de una dirección escrita a mano. Ante la duda devuelve null: el enlace
 * busca entonces el texto, que es preferible a marcar un punto equivocado.
 */
object BusquedaDireccion {
    /** Alcanza para toda el área de Montevideo y deja afuera calles con el mismo nombre de otras ciudades. */
    const val RADIO_M = 30_000.0

    private val GENERICAS = setOf(
        "calle", "avenida", "bulevar", "boulevard", "camino", "pasaje", "ruta", "esquina", "casi", "entre",
        "frente", "general", "doctor", "doctora", "plaza", "uruguay", "montevideo",
    )

    fun elegir(texto: String, candidatas: List<Candidata>, refLat: Double?, refLon: Double?): Candidata? {
        val validas = candidatas.filter { it.pais.equals("UY", ignoreCase = true) && coincide(texto, it) }
        if (refLat != null && refLon != null) {
            return validas.minByOrNull { distancia(refLat, refLon, it.lat, it.lon) }
                ?.takeIf { distancia(refLat, refLon, it.lat, it.lon) <= RADIO_M }
        }
        // Sin posición de referencia, si hay homónimas lejos entre sí no se puede saber cuál es.
        val primera = validas.firstOrNull() ?: return null
        return primera.takeIf { p -> validas.all { distancia(p.lat, p.lon, it.lat, it.lon) <= RADIO_M } }
    }

    /** El resultado es esa calle y ese número, no el medio de la calle, la ciudad u otra calle parecida. */
    private fun coincide(texto: String, c: Candidata): Boolean {
        val encontrada = listOfNotNull(c.calle, c.nombre).joinToString(" ")
        if (encontrada.isBlank()) return false
        val pedida = texto.substringBefore(',').trim()
        val puerta = Regex("\\D\\s*(\\d{1,5})$").find(pedida)?.groupValues?.get(1)
        if (puerta != null && Regex("\\d+").findAll(c.numero ?: "").none { it.value == puerta }) return false
        val palabras = palabras(pedida)
        return palabras.isEmpty() || palabras(encontrada).any { it in palabras }
    }

    private fun palabras(t: String): Set<String> =
        Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "").lowercase(Locale.ROOT)
            .split(Regex("[^a-z]+")).filterTo(HashSet()) { it.length >= 4 && it !in GENERICAS }

    /** Distancia en metros (haversine). */
    fun distancia(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * 6_371_000.0 * Math.asin(Math.sqrt(a.coerceAtMost(1.0)))
    }
}
