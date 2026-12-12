package uy.reportebasura

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Versión publicada en GitHub ("1.3") y la página de su Release, donde está la APK. */
class VersionPublicada(val version: String, val pagina: String)

/**
 * Aviso de versión nueva: lee la lista pública de Releases del repo en GitHub, sin claves y sin
 * mandar ningún dato de la app ni del usuario. Nunca descarga ni instala nada.
 */
object Actualizaciones {
    /** La lista y no "latest": el último Release puede ser el de la otra variante (normal o demo). */
    const val URL_RELEASES = "https://api.github.com/repos/Gurizzo/Reporte-basura/releases?per_page=30"

    /** Solo se abren páginas de Releases de este repo. */
    const val PREFIJO_PAGINA = "https://github.com/Gurizzo/Reporte-basura/releases/"

    /** La respuesta real pesa unos pocos KB: algo mucho más grande se descarta sin leerlo entero. */
    const val TAMANIO_MAXIMO_BYTES = 512 * 1024
    private const val ESPERA_MAXIMA_MS = 5_000

    /** "v1.3" o "v1.3-demo". Cualquier otra etiqueta (betas, pruebas) no es una versión para ofrecer. */
    private val ETIQUETA = Regex("v?(\\d{1,5}(?:\\.\\d{1,5}){1,3})(-demo)?")

    /** Compara por número: "1.10" es mayor que "1.9" y "1.2" es igual a "1.2.0". Ignora sufijos como "-demo". */
    fun comparar(a: String, b: String): Int {
        val partesA = partes(a)
        val partesB = partes(b)
        for (i in 0 until maxOf(partesA.size, partesB.size)) {
            val diferencia = partesA.getOrElse(i) { 0 }.compareTo(partesB.getOrElse(i) { 0 })
            if (diferencia != 0) return diferencia
        }
        return 0
    }

    private fun partes(version: String): List<Int> =
        version.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    /** Como mucho una consulta por día. Las fechas son textos: si cambió, toca. */
    fun tocaConsultar(hoy: String, ultimaConsulta: String?) = hoy != ultimaConsulta

    /** Se avisa si es más nueva que la instalada y no se tocó «Ahora no» para esa misma versión. */
    fun hayQueAvisar(publicada: String, instalada: String, descartada: String?): Boolean =
        comparar(publicada, instalada) > 0 && (descartada == null || comparar(publicada, descartada) != 0)

    /**
     * La versión más alta que tiene una APK para esta variante, o null. Ignora borradores, versiones previas,
     * etiquetas que no son de versión y los Releases que solo traen la APK de la otra variante.
     */
    fun elegir(json: String, demo: Boolean): VersionPublicada? {
        val lista = try { JSONArray(json) } catch (e: Exception) { return null }
        return (0 until lista.length()).mapNotNull { i -> lista.optJSONObject(i)?.let { leer(it, demo) } }
            .maxWithOrNull { a, b -> comparar(a.version, b.version) }
    }

    private fun leer(r: JSONObject, demo: Boolean): VersionPublicada? {
        if (r.optBoolean("draft") || r.optBoolean("prerelease")) return null
        val etiqueta = ETIQUETA.matchEntire(r.optString("tag_name").trim()) ?: return null
        if (etiqueta.groupValues[2].isNotEmpty() && !demo) return null
        val archivos = r.optJSONArray("assets") ?: return null
        val tieneApk = (0 until archivos.length()).any { i ->
            val nombre = archivos.optJSONObject(i)?.optString("name").orEmpty().lowercase()
            nombre.endsWith(".apk") && nombre.contains("demo") == demo
        }
        val pagina = r.optString("html_url")
        return if (tieneApk && esPaginaPermitida(pagina)) VersionPublicada(etiqueta.groupValues[1], pagina) else null
    }

    fun esPaginaPermitida(direccion: String) =
        direccion.startsWith(PREFIJO_PAGINA) && direccion.none { it.isWhitespace() }

    /** Lee como mucho [maximo] bytes; si hay más devuelve null. */
    fun leerAcotado(entrada: InputStream, maximo: Int = TAMANIO_MAXIMO_BYTES): String? {
        val salida = java.io.ByteArrayOutputStream()
        val bufer = ByteArray(8 * 1024)
        while (true) {
            val n = entrada.read(bufer)
            if (n < 0) return String(salida.toByteArray(), Charsets.UTF_8)
            salida.write(bufer, 0, n)
            if (salida.size() > maximo) return null
        }
    }

    /** Bloquea: llamarla fuera del hilo principal. Sin conexión o ante cualquier problema devuelve null. */
    fun consultar(demo: Boolean, direccion: String = URL_RELEASES): VersionPublicada? = try {
        val conexion = URL(direccion).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = ESPERA_MAXIMA_MS
            conexion.readTimeout = ESPERA_MAXIMA_MS
            conexion.setRequestProperty("Accept", "application/vnd.github+json")
            conexion.setRequestProperty("User-Agent", "ReporteBasura") // GitHub exige uno: sin versión ni modelo
            if (conexion.responseCode != HttpURLConnection.HTTP_OK) null
            else conexion.inputStream.use { leerAcotado(it) }?.let { elegir(it, demo) }
        } finally {
            conexion.disconnect()
        }
    } catch (e: Exception) {
        null // es opcional: nunca molesta ni rompe la app
    }
}
