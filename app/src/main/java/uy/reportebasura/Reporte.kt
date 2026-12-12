package uy.reportebasura

import org.json.JSONObject
import java.util.Locale

/** Un reporte = una foto + dónde se sacó + si ya se mandó. */
class Reporte(
    val id: String,
    val creado: Long,
    var lat: Double? = null,
    var lon: Double? = null,
    var precision: Float? = null,
    var direccion: String? = null,
    var enviado: Boolean = false,
    var enviadoEn: Long? = null,
    /** La ubicación puede no ser exacta: se muestra "Revisá la dirección" hasta que el usuario la confirme. */
    var revisar: Boolean = false,
    /** La dirección la escribió el usuario: ni el GPS ni el geocodificado automático la pueden pisar. */
    var direccionManual: Boolean = false,
    /** Posición original de la foto, guardada al corregir la dirección: solo sirve para buscar cerca. */
    var latFoto: Double? = null,
    var lonFoto: Double? = null,
) {
    /** Solo en memoria (no se guarda): mientras se espera el GPS después de sacar la foto. */
    var buscandoUbicacion = false

    /** Momento en que la foto y su registro se borran solos ([Repo.RETENCION_MS] después de sacarla). */
    fun venceEn(): Long = creado + Repo.RETENCION_MS

    fun tieneCoordenadas() = lat != null && lon != null

    fun coordenadas(): String? =
        if (tieneCoordenadas()) String.format(Locale.US, "%.6f, %.6f", lat, lon) else null

    fun sinUbicacion() = !tieneCoordenadas() && direccion.isNullOrBlank()

    /** Texto para mostrar/enviar como dirección. */
    fun lugar(): String = when {
        !direccion.isNullOrBlank() -> direccion!!
        tieneCoordenadas() -> coordenadas()!!
        else -> "ubicación desconocida"
    }

    /** Guarda la ubicación de la foto. Si mientras tanto el usuario escribió la dirección, manda la suya. */
    fun fijarUbicacion(e: Eleccion) {
        if (direccionManual) {
            latFoto = e.lat; lonFoto = e.lon
            return
        }
        lat = e.lat; lon = e.lon; precision = e.precision; revisar = e.revisar
    }

    /**
     * El usuario guardó [texto] como dirección. Devuelve true si cambió y hay que buscarle coordenadas:
     * las viejas ya se descartaron, así que hasta que lleguen las nuevas el enlace busca el texto.
     */
    fun corregirDireccion(texto: String): Boolean {
        val nueva = texto.trim()
        if (nueva.isEmpty()) {
            // Borrarla vuelve a la ubicación de la foto: las coordenadas actuales eran de la dirección escrita.
            if (direccionManual || latFoto != null) {
                lat = latFoto; lon = lonFoto; precision = null
                latFoto = null; lonFoto = null
                revisar = tieneCoordenadas() // si la había corregido, por algo era
            }
            direccion = null; direccionManual = false
            return false
        }
        revisar = false // la miró y la guardó: queda confirmada
        if (nueva == direccion) return false
        if (latFoto == null && !direccionManual) { latFoto = lat; lonFoto = lon }
        direccion = nueva; direccionManual = true
        lat = null; lon = null; precision = null
        return true
    }

    /** Llegaron las coordenadas de [texto]. Se ignoran si ya se escribió otra dirección. */
    fun coordenadasDeDireccion(texto: String, nuevaLat: Double, nuevaLon: Double): Boolean {
        if (!direccionManual || direccion != texto) return false
        lat = nuevaLat; lon = nuevaLon; precision = null
        return true
    }

    /**
     * Llegó la dirección de unas coordenadas. Se ignora si en el medio cambiaron las coordenadas o el
     * texto respecto de [direccionAntes] (la que había al pedirla).
     */
    fun direccionDeCoordenadas(deLat: Double, deLon: Double, direccionAntes: String?, nueva: String): Boolean {
        if (lat != deLat || lon != deLon || direccion != direccionAntes) return false
        direccion = nueva; direccionManual = false
        return true
    }

    fun aJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("creado", creado)
        lat?.let { o.put("lat", it) }
        lon?.let { o.put("lon", it) }
        precision?.let { o.put("precision", it.toDouble()) }
        direccion?.let { o.put("direccion", it) }
        o.put("enviado", enviado)
        enviadoEn?.let { o.put("enviadoEn", it) }
        if (revisar) o.put("revisar", true)
        if (direccionManual) o.put("direccionManual", true)
        latFoto?.let { o.put("latFoto", it) }
        lonFoto?.let { o.put("lonFoto", it) }
        return o
    }

    companion object {
        /** Los campos que no estén (registros de versiones anteriores) quedan en su valor por defecto. */
        fun deJson(o: JSONObject) = Reporte(
            id = o.getString("id"),
            creado = o.getLong("creado"),
            lat = if (o.has("lat")) o.getDouble("lat") else null,
            lon = if (o.has("lon")) o.getDouble("lon") else null,
            precision = if (o.has("precision")) o.getDouble("precision").toFloat() else null,
            direccion = if (o.has("direccion")) o.getString("direccion") else null,
            enviado = o.optBoolean("enviado"),
            enviadoEn = if (o.has("enviadoEn")) o.getLong("enviadoEn") else null,
            revisar = o.optBoolean("revisar"),
            direccionManual = o.optBoolean("direccionManual"),
            latFoto = if (o.has("latFoto")) o.getDouble("latFoto") else null,
            lonFoto = if (o.has("lonFoto")) o.getDouble("lonFoto") else null,
        )
    }
}
