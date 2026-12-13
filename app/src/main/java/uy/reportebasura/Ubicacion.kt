package uy.reportebasura

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import java.util.Locale

/**
 * Ubicación con el LocationManager del sistema (GPS + red), sin Google Play Services.
 * Se prende al tocar "Sacar foto". Junta todas las posiciones que llegan, cada una con su hora;
 * cuál le toca a la foto lo decide [EleccionUbicacion] cuando ya se sabe en qué momento se sacó.
 */
class Ubicador(ctx: Context) {
    private companion object {
        /** Unos 5 minutos de GPS y red a una posición por segundo. */
        const val MAX_POSICIONES = 600
    }

    private val app = ctx.applicationContext
    private val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var activo = false
    private val recibidas = ArrayDeque<Posicion>()

    /** Posiciones recibidas desde que se prendió. */
    val posiciones: List<Posicion> get() = recibidas

    /** Se llama (en el hilo principal) cada vez que llega una posición nueva. */
    var alCambiar: (() -> Unit)? = null

    private val oyente = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            sumar(l)
            alCambiar?.invoke()
        }

        // Antes de Android 11 estos métodos son abstractos: hay que implementarlos.
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Requerido antes de API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private fun sumar(l: Location) {
        if (recibidas.size >= MAX_POSICIONES) recibidas.removeFirst()
        recibidas += Posicion(
            l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else null, l.elapsedRealtimeNanos / 1_000_000L
        )
    }

    fun tienePermiso(): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun servicioPrendido(): Boolean = try {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    } catch (e: Exception) {
        false
    }

    fun iniciar() {
        if (activo || !tienePermiso()) return
        try {
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (!lm.isProviderEnabled(p)) continue
                lm.requestLocationUpdates(p, 1000L, 0f, oyente, Looper.getMainLooper())
                activo = true
            }
        } catch (e: SecurityException) {
        } catch (e: IllegalArgumentException) {
        }
    }

    /** Apaga el GPS y olvida todo: una posición no puede pasar de una foto a la siguiente. */
    fun detener() {
        alCambiar = null
        recibidas.clear()
        if (!activo) return
        try {
            lm.removeUpdates(oyente)
        } catch (e: Exception) {
        }
        activo = false
    }

    /**
     * Suma la última posición que conoce el sistema, con su hora real. Mientras la cámara está
     * adelante Android no le manda posiciones a esta app, pero la propia cámara puede haber pedido una.
     */
    fun sumarUltimasConocidas() {
        if (!tienePermiso()) return
        try {
            for (p in lm.getProviders(true)) lm.getLastKnownLocation(p)?.let { sumar(it) }
        } catch (e: SecurityException) {
        }
    }
}

/** Direcciones ↔ coordenadas con android.location.Geocoder (lo resuelve el sistema, sin permiso de Internet). */
object Direcciones {
    /** [cb] se llama en el hilo principal con la dirección, o null si no hay servicio o red. */
    fun buscar(ctx: Context, lat: Double, lon: Double, cb: (String?) -> Unit) {
        Simulacion.direccion(lat, lon)?.let { d -> Hilos.principal.post { cb(d) }; return }
        if (!Geocoder.isPresent()) {
            Hilos.principal.post { cb(null) }; return
        }
        val g = Geocoder(ctx.applicationContext, Locale.forLanguageTag("es-UY"))
        if (Build.VERSION.SDK_INT >= 33) {
            g.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(lista: MutableList<Address>) {
                    val d = formatear(lista.firstOrNull())
                    Hilos.principal.post { cb(d) }
                }

                override fun onError(mensaje: String?) {
                    Hilos.principal.post { cb(null) }
                }
            })
        } else {
            Hilos.fondo.execute {
                val d = try {
                    @Suppress("DEPRECATION")
                    formatear(g.getFromLocation(lat, lon, 1)?.firstOrNull())
                } catch (e: Exception) {
                    null
                }
                Hilos.principal.post { cb(d) }
            }
        }
    }

    /**
     * Coordenadas de una dirección escrita a mano, cerca de ([refLat], [refLon]) si se conocen.
     * [cb] se llama en el hilo principal con null si no hay red o ningún resultado es confiable.
     */
    fun ubicar(ctx: Context, texto: String, refLat: Double?, refLon: Double?, cb: (Pair<Double, Double>?) -> Unit) {
        if (Simulacion.ACTIVA) {
            Hilos.principal.post { cb(Simulacion.coordenadas(texto)) }; return
        }
        if (!Geocoder.isPresent()) {
            Hilos.principal.post { cb(null) }; return
        }
        fun responder(lista: List<Address>) {
            val c = BusquedaDireccion.elegir(texto, lista.map { candidata(it) }, refLat, refLon)
            Hilos.principal.post { cb(c?.let { it.lat to it.lon }) }
        }
        // Recuadro de búsqueda: unos 10 km alrededor de la foto o, si no se sabe dónde fue, todo Uruguay.
        val conRef = refLat != null && refLon != null
        val sur = if (conRef) refLat!! - 0.09 else -35.1
        val norte = if (conRef) refLat!! + 0.09 else -30.0
        val oeste = if (conRef) refLon!! - 0.11 else -58.5
        val este = if (conRef) refLon!! + 0.11 else -53.0
        val g = Geocoder(ctx.applicationContext, Locale.forLanguageTag("es-UY"))
        if (Build.VERSION.SDK_INT >= 33) {
            g.getFromLocationName(texto, MAX_CANDIDATAS, sur, oeste, norte, este, object : Geocoder.GeocodeListener {
                override fun onGeocode(lista: MutableList<Address>) = responder(lista)
                override fun onError(mensaje: String?) = responder(emptyList())
            })
        } else {
            Hilos.fondo.execute {
                responder(
                    try {
                        @Suppress("DEPRECATION")
                        g.getFromLocationName(texto, MAX_CANDIDATAS, sur, oeste, norte, este).orEmpty()
                    } catch (e: Exception) {
                        emptyList()
                    }
                )
            }
        }
    }

    private const val MAX_CANDIDATAS = 5

    private fun candidata(a: Address): Candidata {
        val zonas = setOf(a.subLocality, a.locality, a.subAdminArea, a.adminArea, a.countryName, a.postalCode)
        return Candidata(
            a.latitude, a.longitude, a.countryCode, a.thoroughfare, a.subThoroughfare,
            a.featureName?.takeIf { it.isNotBlank() && it !in zonas },
            listOfNotNull(a.locality, a.adminArea),
        )
    }

    /** Arma una dirección corta y legible: "Calle Ejemplo 1234, Barrio, Ciudad". */
    fun formatear(a: Address?): String? {
        a ?: return null
        val partes = mutableListOf<String>()
        val calle = a.thoroughfare
        if (!calle.isNullOrBlank()) {
            partes += listOfNotNull(calle, a.subThoroughfare?.takeIf { it.isNotBlank() }).joinToString(" ")
            a.subLocality?.takeIf { it.isNotBlank() }?.let { partes += it }
            a.locality?.takeIf { it.isNotBlank() && it !in partes }?.let { partes += it }
            return partes.joinToString(", ")
        }
        return a.getAddressLine(0)?.takeIf { it.isNotBlank() }
    }
}
