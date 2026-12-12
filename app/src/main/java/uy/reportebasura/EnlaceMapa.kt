package uy.reportebasura

import java.net.URLEncoder
import java.util.Locale

/** Enlaces al mapa: por coordenadas si las hay y, si no, buscando la dirección escrita. */
object EnlaceMapa {
    /** Para el mensaje de WhatsApp. Null si la foto no tiene ninguna ubicación. */
    fun web(r: Reporte): String? = consulta(r)?.let { "https://maps.google.com/?q=$it" }

    /** Para abrir la app de mapas del teléfono. */
    fun geo(r: Reporte): String? {
        val c = consulta(r) ?: return null
        return if (r.tieneCoordenadas()) "geo:$c?q=$c(Basura)" else "geo:0,0?q=$c"
    }

    private fun consulta(r: Reporte): String? = when {
        r.tieneCoordenadas() -> String.format(Locale.US, "%.6f,%.6f", r.lat, r.lon)
        // %20 en lugar de "+": lo entienden igual la web y los enlaces geo:
        !r.direccion.isNullOrBlank() -> URLEncoder.encode(r.direccion!!.trim(), "UTF-8").replace("+", "%20")
        else -> null
    }
}
