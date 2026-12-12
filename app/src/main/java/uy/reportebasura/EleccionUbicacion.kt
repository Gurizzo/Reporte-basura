package uy.reportebasura

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Posición del teléfono. [momento]: milisegundos del reloj monótono (elapsedRealtime). */
class Posicion(val lat: Double, val lon: Double, val precision: Float?, val momento: Long)

/** Coordenadas grabadas por la cámara en la foto. [momento] (mismo reloj que [Posicion]) es null si no trae hora. */
class UbicacionExif(val lat: Double, val lon: Double, val momento: Long?)

/** Ubicación elegida para una foto. [revisar]: puede no ser exacta, hay que avisarle al usuario. */
class Eleccion(val lat: Double, val lon: Double, val precision: Float?, val revisar: Boolean)

/**
 * Decide qué ubicación le corresponde a una foto, sin depender de Android (se prueba en la PC).
 * Regla de oro: todo se compara con el momento de la captura, nunca con "ahora", y una
 * posición anterior a la foto por más de [MARGEN_MS] no se usa jamás.
 */
object EleccionUbicacion {
    /**
     * Diferencia máxima con la captura para decir que es "del momento de la foto". Caminando
     * (~1,5 m/s) son unos 20 m, más o menos el error normal del GPS entre edificios.
     */
    const val MARGEN_MS = 15_000L

    /** Cuánto se espera el GPS al volver de la cámara. */
    const val ESPERA_MS = 25_000L

    /** Una posición posterior a esto se usa, pero marcada para revisar: el usuario ya pudo haberse ido. */
    const val POSTERIOR_CONFIABLE_MS = MARGEN_MS + ESPERA_MS

    /** Error máximo (metros) para confiar en la posición: más que eso puede dar otra cuadra. */
    const val PRECISION_BUENA_M = 50f

    private const val METROS_POR_SEGUNDO = 1.5

    /** Apenas vuelve la cámara: GPS del momento de la foto o, si no, EXIF con la hora de la foto. Null: hay que esperar. */
    fun inmediata(posiciones: List<Posicion>, exif: UbicacionExif?, captura: Long): Eleccion? =
        mejor(posiciones.filter { esPrecisa(it) }, captura, captura + MARGEN_MS)?.let { elegir(it, captura) }
            ?: exif?.takeIf { it.momento != null && it.momento in captura - MARGEN_MS..captura + MARGEN_MS }
                ?.let { Eleccion(it.lat, it.lon, null, false) }

    /** Mientras se espera: la primera posición precisa que llegue antes de [limite]. */
    fun enEspera(posiciones: List<Posicion>, captura: Long, limite: Long): Eleccion? =
        mejor(posiciones.filter { esPrecisa(it) }, captura, limite)?.let { elegir(it, captura) }

    /** Se agotó la espera: lo que haya, marcado para revisar si no es confiable. Null: queda sin ubicación. */
    fun alAgotarse(posiciones: List<Posicion>, exif: UbicacionExif?, captura: Long, limite: Long): Eleccion? =
        inmediata(posiciones, exif, captura)
            ?: enEspera(posiciones, captura, limite)
            ?: mejor(posiciones, captura, limite)?.let { elegir(it, captura) }
            // Con hora distinta a la de la foto es una posición vieja de la cámara: no se usa.
            ?: exif?.takeIf { it.momento == null }?.let { Eleccion(it.lat, it.lon, null, true) }

    private fun esPrecisa(p: Posicion) = p.precision == null || p.precision <= PRECISION_BUENA_M

    private fun elegir(p: Posicion, captura: Long) =
        Eleccion(p.lat, p.lon, p.precision, !esPrecisa(p) || p.momento > captura + POSTERIOR_CONFIABLE_MS)

    /** La de menor error esperado: el del GPS más lo que se pudo caminar entre la posición y la foto. */
    private fun mejor(posiciones: List<Posicion>, captura: Long, hasta: Long): Posicion? =
        posiciones.filter { it.momento in captura - MARGEN_MS..hasta }.minByOrNull {
            (it.precision ?: PRECISION_BUENA_M) + Math.abs(it.momento - captura) / 1000.0 * METROS_POR_SEGUNDO
        }
}

/** Fechas del EXIF (texto) en milisegundos de época. */
object FechasExif {
    /** Tolerancia por los segundos truncados del EXIF. */
    private const val TOLERANCIA_MS = 2_000L

    /** GPSDateStamp "2026:01:31" + GPSTimeStamp "15:04:05" (o en fracciones "15/1,4/1,5/1"), en UTC. */
    fun gps(fecha: String?, hora: String?): Long? {
        if (fecha.isNullOrBlank() || hora.isNullOrBlank()) return null
        val partes = hora.trim().split(':', ',').map { parte ->
            val n = parte.trim().split('/')
            val arriba = n[0].toDoubleOrNull() ?: return null
            val abajo = if (n.size > 1) n[1].toDoubleOrNull() ?: return null else 1.0
            if (abajo == 0.0) return null
            (arriba / abajo).toInt()
        }
        if (partes.size != 3) return null
        val texto = String.format(Locale.US, "%s %02d:%02d:%02d", fecha.trim().replace('-', ':'), partes[0], partes[1], partes[2])
        return leer(texto, TimeZone.getTimeZone("UTC"))
    }

    /** DateTimeOriginal "2026:01:31 12:04:05", en hora local salvo que venga OffsetTimeOriginal ("-03:00"). */
    fun local(fechaHora: String?, desfase: String?, zona: TimeZone): Long? {
        if (fechaHora.isNullOrBlank()) return null
        val conDesfase = desfase?.trim()?.takeIf { Regex("[+-]\\d\\d:\\d\\d").matches(it) }
        return leer(fechaHora.trim(), if (conDesfase != null) TimeZone.getTimeZone("GMT$conDesfase") else zona)
    }

    /**
     * Momento en que se sacó la foto. La hora del EXIF vale si cae mientras la cámara estuvo abierta;
     * si no hay o no cierra, se usa el momento en que volvió la cámara.
     */
    fun captura(exif: Long?, abierta: Long, volvio: Long): Long =
        if (exif != null && exif in abierta - TOLERANCIA_MS..volvio + TOLERANCIA_MS) minOf(exif, volvio) else volvio

    private fun leer(texto: String, zona: TimeZone): Long? {
        val formato = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = zona; isLenient = false }
        return formato.parse(texto, ParsePosition(0))?.time
    }
}
