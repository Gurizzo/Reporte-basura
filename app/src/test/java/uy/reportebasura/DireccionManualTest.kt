package uy.reportebasura

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Todas las direcciones y coordenadas son inventadas. */
class DireccionManualTest {
    private fun reporte() = Reporte("R1", 1L, -34.1, -56.1, 8f, "Calle Vieja 10, Montevideo", revisar = true)

    private fun candidata(
        lat: Double, lon: Double = -56.1, numero: String? = "1234", calle: String? = "Calle Ejemplo",
        pais: String? = "UY", nombre: String? = null,
    ) = Candidata(lat, lon, pais, calle, numero, nombre)

    // ---------- Enlace ----------

    @Test fun enlacePorCoordenadas() {
        val r = reporte()
        assertEquals("https://maps.google.com/?q=-34.100000,-56.100000", EnlaceMapa.web(r))
        assertEquals("geo:-34.100000,-56.100000?q=-34.100000,-56.100000(Basura)", EnlaceMapa.geo(r))
    }

    /** El error reportado: corregir la dirección dejaba el enlace en las coordenadas viejas. */
    @Test fun alCorregirLaDireccionElEnlaceDejaLasCoordenadasViejas() {
        val r = reporte()
        assertTrue(r.corregirDireccion("  Ñandú y Colón 1234 & 5, Montevideo "))
        assertFalse(r.tieneCoordenadas())
        assertFalse(r.revisar)
        val q = "%C3%91and%C3%BA%20y%20Col%C3%B3n%201234%20%26%205%2C%20Montevideo"
        assertEquals("https://maps.google.com/?q=$q", EnlaceMapa.web(r))
        assertEquals("geo:0,0?q=$q", EnlaceMapa.geo(r))

        assertTrue(r.coordenadasDeDireccion("Ñandú y Colón 1234 & 5, Montevideo", -34.2, -56.2))
        assertEquals("https://maps.google.com/?q=-34.200000,-56.200000", EnlaceMapa.web(r))
    }

    @Test fun sinUbicacionNoHayEnlace() {
        val r = Reporte("R1", 1L)
        assertNull(EnlaceMapa.web(r))
        assertNull(EnlaceMapa.geo(r))
        assertTrue(r.sinUbicacion())
    }

    // ---------- Respuestas que llegan tarde ----------

    @Test fun laRespuestaDeUnaDireccionYaCambiadaSeIgnora() {
        val r = reporte()
        r.corregirDireccion("Calle Ejemplo 1234")
        r.corregirDireccion("Calle Ejemplo 999")
        assertFalse(r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2))
        assertFalse(r.tieneCoordenadas())
        assertTrue(r.coordenadasDeDireccion("Calle Ejemplo 999", -34.3, -56.3))
        assertEquals(-34.3, r.lat!!, 0.0)
    }

    @Test fun elGeocodificadoAutomaticoNoPisaLaDireccionManual() {
        val r = Reporte("R1", 1L, -34.1, -56.1)
        r.corregirDireccion("Calle Ejemplo 1234") // mientras se buscaba la dirección automática
        assertFalse(r.direccionDeCoordenadas(-34.1, -56.1, null, "Calle Vieja 10"))
        assertEquals("Calle Ejemplo 1234", r.direccion)
    }

    @Test fun elGpsQueLlegaDespuesNoPisaLaDireccionManual() {
        val r = Reporte("R1", 1L)
        r.corregirDireccion("Calle Ejemplo 1234")
        r.fijarUbicacion(Eleccion(-34.5, -56.5, 9f, true))
        assertFalse(r.tieneCoordenadas())
        assertFalse(r.revisar)
        assertEquals("queda como referencia", -34.5, r.latFoto!!, 0.0)
    }

    @Test fun buscarDireccionDeNuevoUsaLasCoordenadasActuales() {
        val r = reporte()
        r.corregirDireccion("Calle Ejemplo 1234")
        r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2)
        assertFalse("coordenadas viejas", r.direccionDeCoordenadas(-34.1, -56.1, "Calle Ejemplo 1234", "Calle Vieja 10"))
        assertTrue(r.direccionDeCoordenadas(-34.2, -56.2, "Calle Ejemplo 1234", "Calle Ejemplo 1234, Montevideo"))
        assertFalse(r.direccionManual)
    }

    @Test fun guardarLaMismaDireccionLaConfirmaSinTocarLasCoordenadas() {
        val r = reporte()
        assertFalse(r.corregirDireccion("Calle Vieja 10, Montevideo"))
        assertFalse(r.revisar)
        assertTrue(r.tieneCoordenadas())
    }

    @Test fun laPosicionOriginalSeConservaEntreCorrecciones() {
        val r = reporte()
        r.corregirDireccion("Calle Ejemplo 1234")
        r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2)
        r.corregirDireccion("Calle Ejemplo 999")
        assertEquals(-34.1, r.latFoto!!, 0.0)
    }

    // ---------- Elección del resultado del geocodificador ----------

    @Test fun eligeLaMasCercanaYDescartaHomonimasLejanas() {
        val cerca = candidata(-34.11)
        val lejos = candidata(-32.0)
        assertEquals(cerca, BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(lejos, cerca), -34.1, -56.1))
        assertNull(BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(lejos), -34.1, -56.1))
    }

    @Test fun descartaOtrosPaises() {
        assertNull(BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(candidata(-34.1, pais = "AR")), null, null))
        assertNull(BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(candidata(-34.1, pais = null)), null, null))
    }

    @Test fun sinReferenciaYConHomonimasNoAdivina() {
        assertNull(BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(candidata(-34.1), candidata(-32.0)), null, null))
        assertEquals(-34.1, BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(candidata(-34.1)), null, null)!!.lat, 0.0)
    }

    @Test fun exigeElNumeroYLaCallePedidos() {
        fun elegir(t: String, c: Candidata) = BusquedaDireccion.elegir(t, listOf(c), -34.1, -56.1)
        assertNull("sin número: es el medio de la calle", elegir("Ejemplo 1234", candidata(-34.1, numero = null)))
        assertNull("otro número", elegir("Ejemplo 1234, Barrio", candidata(-34.1, numero = "12")))
        assertNull("otra calle", elegir("Ejemplo 1234", candidata(-34.1, calle = "Avenida Distinta")))
        assertNull("solo la ciudad", elegir("Ejemplo 1234", candidata(-34.1, calle = null, numero = null)))
        assertEquals(-34.1, elegir("ejémplo 1234", candidata(-34.1))!!.lat, 0.0)
        assertEquals(-34.1, elegir("Ejemplo y Prueba", candidata(-34.1, calle = null, numero = null, nombre = "Ejemplo & Prueba"))!!.lat, 0.0)
        assertEquals(-34.1, elegir("3 de Ejemplo", candidata(-34.1, calle = "3 de Ejemplo", numero = null))!!.lat, 0.0)
    }

    // ---------- reportes.json ----------

    @Test fun leeRegistrosDeLaVersionAnterior() {
        val r = Reporte.deJson(JSONObject("""{"id":"R1","creado":5,"lat":-34.1,"lon":-56.1,"precision":8,"direccion":"Calle Ejemplo 1234","enviado":true,"enviadoEn":9}"""))
        assertEquals(-34.1, r.lat!!, 0.0)
        assertTrue(r.enviado)
        assertFalse(r.revisar)
        assertFalse(r.direccionManual)
        assertNull(r.latFoto)
    }

    @Test fun guardaYLeeLosCamposNuevos() {
        val r = reporte()
        assertTrue(Reporte.deJson(JSONObject(r.aJson().toString())).revisar)
        r.corregirDireccion("Calle Ejemplo 1234")
        val leido = Reporte.deJson(JSONObject(r.aJson().toString()))
        assertTrue(leido.direccionManual)
        assertFalse(leido.tieneCoordenadas())
        assertEquals(-34.1, leido.latFoto!!, 0.0)
        assertEquals(-56.1, leido.lonFoto!!, 0.0)
    }
}
