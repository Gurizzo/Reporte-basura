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
    /** Nombre del lugar (p. ej. una esquina o una plaza). Null si el resultado es solo un barrio, ciudad o país. */
    val nombre: String?,
    /** Ciudad y departamento. */
    val zonas: List<String> = emptyList(),
)

/**
 * Elige las coordenadas de una dirección escrita a mano. Ante la duda devuelve null: el enlace
 * busca entonces el texto, que es preferible a marcar un punto equivocado.
 */
object BusquedaDireccion {
    /**
     * Alcanza para corregir una foto que quedó con la ubicación de otra del mismo recorrido. Más lejos empiezan
     * las calles con el mismo nombre de otras ciudades (en el área de Montevideo, a menos de 20 km).
     */
    const val RADIO_M = 10_000.0

    /** Palabras que no distinguen una calle de otra. */
    private val VACIAS = setOf("calle", "de", "del", "la", "las", "los", "el", "y", "e")

    /** Se suelen abreviar u omitir: no son obligatorias, pero si están de los dos lados tienen que coincidir. */
    private val TIPOS = abreviaturas(
        "avenida av avda ave", "bulevar boulevard bvar bv br blvr blvd", "camino cno cmno", "pasaje pje psje", "rambla rbla", "ruta rta",
    )
    private val TITULOS = abreviaturas(
        "general gral", "doctor dr", "doctora dra", "ingeniero ing", "arquitecto arq", "coronel cnel", "teniente tte",
        "capitan cap", "almirante alte", "comandante cmte cte", "presidente pte", "profesor prof", "brigadier brig", "sargento sgto",
    )
    /** Formas equivalentes de una misma palabra. */
    private val SINONIMOS = abreviaturas("santo sto", "santa sta", "setiembre septiembre")

    /** Separan las dos calles de una esquina. */
    private val UNION = Regex("\\s*&\\s*|\\s+(?:y|e|esquina|esq|casi)\\b\\.?\\s*")

    fun elegir(texto: String, candidatas: List<Candidata>, refLat: Double?, refLon: Double?): Candidata? {
        val pedida = limpiar(texto.substringBefore(','))
        val cercanas = candidatas.filter {
            it.pais.equals("UY", ignoreCase = true) &&
                (refLat == null || refLon == null || distancia(refLat, refLon, it.lat, it.lon) <= RADIO_M)
        }
        // Cada resultado válido, con la calle o el lugar que coincidió.
        val validas = cercanas.mapNotNull { c -> coincidencia(pedida, c)?.let { c to it } }
        val exactas = validas.filter { it.second.exacta }.ifEmpty { validas }
        // "Ejemplo 100" puede ser "José Ejemplo 100" o "Ana Ejemplo 100": no se adivina.
        if (exactas.mapTo(HashSet()) { it.second.lugar }.size != 1) return null
        val elegibles = exactas.map { it.first }
        if (refLat != null && refLon != null) return elegibles.minByOrNull { distancia(refLat, refLon, it.lat, it.lon) }
        // Sin posición de referencia la ciudad tiene que estar escrita: hay calles con el mismo nombre en todo el país.
        if (!elegibles.all { nombraLaZona(texto, it) }) return null
        val primera = elegibles.first()
        return primera.takeIf { p -> elegibles.all { distancia(p.lat, p.lon, it.lat, it.lon) <= RADIO_M } }
    }

    /** [lugar]: palabras que identifican la calle encontrada. [exacta]: son las mismas que se pidieron. */
    private class Coincidencia(val lugar: Set<String>, val exacta: Boolean)

    /** El resultado es esa calle y ese número, esa esquina o ese lugar; no el medio de una calle ni otra parecida. */
    private fun coincidencia(pedida: String, c: Candidata): Coincidencia? {
        val puerta = puerta(pedida)
        if (puerta != null) {
            if (Regex("\\d+").findAll(c.numero ?: "").none { it.value == puerta.value }) return null
            // "Ejemplo nº 1234": la abreviatura de número no es parte del nombre. La "n" sola necesita el símbolo:
            // sin él puede ser la inicial de "Norte" o de un nombre.
            val calle = pedida.substring(0, puerta.range.first)
                .replace(Regex("\\s(?:n\\s*[º°.]|(?:nro|numero)\\s*[º°.]?)\\s*$"), " ")
            return comparar(calle, limpiar(c.calle ?: return null))
        }
        val nombre = limpiar(c.nombre ?: return null)
        // Sin número vale una esquina o un lugar con nombre (una plaza), pero no un punto cualquiera de una calle,
        // aunque tenga una «y» en el nombre («Ejemplo y Prueba» puede ser una sola calle).
        if (c.calle != null && palabras(nombre) == palabras(limpiar(c.calle))) return null
        val calles = pedida.split(UNION)
        if (calles.size == 2) {
            val lados = nombre.split(UNION)
            if (lados.size != 2) return null
            return esquina(calles, lados) ?: esquina(calles, lados.reversed())
        }
        return comparar(pedida, nombre)
    }

    private fun esquina(calles: List<String>, lados: List<String>): Coincidencia? {
        val a = comparar(calles[0], lados[0]) ?: return null
        val b = comparar(calles[1], lados[1]) ?: return null
        return Coincidencia(a.lugar + b.lugar, a.exacta && b.exacta)
    }

    /** Todas las palabras pedidas tienen que estar en la encontrada, que puede tener más ("Ejemplo" por "José Ejemplo"). */
    private fun comparar(pedida: String, encontrada: String): Coincidencia? {
        val a = palabras(pedida)
        val b = palabras(encontrada)
        if (a.isEmpty() || !a.all { p -> b.any { iguales(p, it) } }) return null
        for (clase in listOf(TIPOS, TITULOS)) {
            val deA = clase(pedida, clase)
            val deB = clase(encontrada, clase)
            if (deA.isNotEmpty() && deB.isNotEmpty() && deA.none { it in deB }) return null
        }
        return Coincidencia(b, a.size == b.size)
    }

    /** Iguales, o una es la inicial de la otra ("J. Ejemplo" por "José Ejemplo"). */
    private fun iguales(a: String, b: String) =
        a == b || (a.length == 1 || b.length == 1) && a[0].isLetter() && a[0] == b[0]

    /** El número de puerta: el primero que no forma parte del nombre ("18 de Julio", "Bulevar 26 de Marzo"). */
    private fun puerta(t: String): MatchResult? =
        Regex("\\b\\d{1,5}(?=\\D|$)").findAll(t).firstOrNull {
            t.substring(0, it.range.first).isNotBlank() && !t.substring(it.range.last + 1).trimStart().startsWith("de ")
        }

    private fun fichas(t: String) = Regex("\\d+|[a-z]+").findAll(t).map { it.value }

    private fun palabras(t: String): Set<String> =
        fichas(t).filter { it !in VACIAS && it !in TIPOS && it !in TITULOS }.mapTo(HashSet()) { SINONIMOS[it] ?: it }

    private fun clase(t: String, abreviaturas: Map<String, String>): Set<String> =
        fichas(t).mapNotNullTo(HashSet()) { abreviaturas[it] }

    /** La ciudad o el departamento del resultado aparece después de la calle: tras la coma o tras el número. */
    private fun nombraLaZona(texto: String, c: Candidata): Boolean {
        val calle = limpiar(texto.substringBefore(','))
        val resto = fichas(limpiar(texto.substringAfter(',', "")) + " " + (puerta(calle)?.let { calle.substring(it.range.last + 1) } ?: "")).toSet()
        return c.zonas.any { z ->
            val palabras = fichas(limpiar(z)).filter { it !in VACIAS && it != "departamento" }.toList()
            palabras.isNotEmpty() && palabras.all { it in resto }
        }
    }

    /** Minúsculas y sin tildes. */
    private fun limpiar(t: String) =
        Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "").lowercase(Locale.ROOT).trim()

    /** "general gral" → general: general, gral: general. */
    private fun abreviaturas(vararg grupos: String): Map<String, String> =
        grupos.flatMap { g -> g.split(' ').let { formas -> formas.map { it to formas[0] } } }.toMap()

    /** Distancia en metros (haversine). */
    fun distancia(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * 6_371_000.0 * Math.asin(Math.sqrt(a.coerceAtMost(1.0)))
    }
}
