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
        pais: String? = "UY", nombre: String? = null, zonas: List<String> = listOf("Villa Ejemplo", "Departamento de Prueba"),
    ) = Candidata(lat, lon, pais, calle, numero, nombre, zonas)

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

    @Test fun borrarLaDireccionManualVuelveALaUbicacionDeLaFoto() {
        val r = reporte()
        r.corregirDireccion("Calle Ejemplo 1234")
        r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2)
        assertFalse(r.corregirDireccion(" "))
        assertNull(r.direccion)
        assertFalse(r.direccionManual)
        assertEquals(-34.1, r.lat!!, 0.0)
        assertEquals(-56.1, r.lon!!, 0.0)
        assertTrue(r.revisar)
        assertFalse("respuesta atrasada", r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2))
        assertTrue(r.direccionDeCoordenadas(-34.1, -56.1, null, "Calle Vieja 10"))
        assertTrue("sigue para revisar", r.revisar)
    }

    @Test fun borrarLaDireccionManualDeUnaFotoSinUbicacionLaDejaSinUbicacion() {
        val r = Reporte("R1", 1L)
        r.corregirDireccion("Calle Ejemplo 1234")
        r.coordenadasDeDireccion("Calle Ejemplo 1234", -34.2, -56.2)
        r.corregirDireccion("")
        assertTrue(r.sinUbicacion())
        assertFalse(r.revisar)
        assertNull(EnlaceMapa.web(r))
    }

    @Test fun borrarLaDireccionAutomaticaNoTocaLasCoordenadas() {
        val r = Reporte("R1", 1L, -34.1, -56.1, 8f, "Calle Vieja 10")
        r.corregirDireccion("")
        assertEquals(-34.1, r.lat!!, 0.0)
        assertFalse(r.revisar)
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

    @Test fun descartaLaMismaCalleDeUnaCiudadVecina() {
        val vecina = candidata(-34.1, -56.31) // a unos 19 km
        assertNull(BusquedaDireccion.elegir("Calle Ejemplo 1234", listOf(vecina), -34.1, -56.1))
    }

    @Test fun sinReferenciaLaCiudadTieneQueEstarEscrita() {
        fun elegir(t: String, vararg c: Candidata) = BusquedaDireccion.elegir(t, c.toList(), null, null)
        assertNull(elegir("Calle Ejemplo 1234", candidata(-34.1)))
        assertNull(elegir("Calle Ejemplo 1234, Otra Ciudad", candidata(-34.1)))
        assertNull("la calle no cuenta como ciudad", elegir("Villa Ejemplo 1234", candidata(-34.1, calle = "Villa Ejemplo")))
        assertEquals(-34.1, elegir("Calle Ejemplo 1234, Villa Ejemplo", candidata(-34.1))!!.lat, 0.0)
        assertEquals(-34.1, elegir("Calle Ejemplo 1234 villa ejemplo", candidata(-34.1))!!.lat, 0.0)
        assertEquals(-34.1, elegir("Calle Ejemplo 1234, Barrio, Prueba", candidata(-34.1))!!.lat, 0.0)
        assertNull("homónimas lejos entre sí", elegir("Calle Ejemplo 1234, Prueba", candidata(-34.1), candidata(-32.0)))
    }

    /** Resultado de buscar [texto] cuando el geocodificador devuelve solo [c]. */
    private fun acepta(texto: String, c: Candidata) = BusquedaDireccion.elegir(texto, listOf(c), -34.1, -56.1) != null

    private fun puerta(calle: String, numero: String? = "1234") = candidata(-34.1, calle = calle, numero = numero)

    private fun lugar(nombre: String, calle: String? = null) = candidata(-34.1, calle = calle, numero = null, nombre = nombre)

    @Test fun exigeElNumeroYLaCallePedidos() {
        assertFalse("sin número: es el medio de la calle", acepta("Ejemplo 1234", puerta("Ejemplo", null)))
        assertFalse("otro número", acepta("Ejemplo 1234, Barrio", puerta("Ejemplo", "12")))
        assertFalse("otra calle", acepta("Ejemplo 1234", puerta("Avenida Distinta")))
        assertFalse("solo la ciudad", acepta("Ejemplo 1234", candidata(-34.1, calle = null, numero = null)))
        assertFalse("otro número, con la ciudad sin coma", acepta("Ejemplo 1234 Ciudad", puerta("Ejemplo", null)))
        assertTrue(acepta("ejémplo 1234", puerta("Calle Ejemplo")))
        assertTrue(acepta("Ejemplo 1234 Ciudad", puerta("Ejemplo")))
        assertTrue(acepta("Ejemplo 1234 apto 5, Barrio", puerta("Ejemplo")))
        assertTrue(acepta("3 de Ejemplo 1234", puerta("Avenida 3 de Ejemplo")))
        assertFalse(acepta("3 de Ejemplo 1234", puerta("Avenida 4 de Ejemplo")))
    }

    @Test fun exigeTodasLasPalabrasDeLaCalle() {
        assertFalse(acepta("Jose Ejemplo Uno 3000", puerta("José Otra Persona", "3000")))
        assertFalse(acepta("Ana Ejemplo 1234", puerta("José Ejemplo")))
        assertTrue(acepta("Jose Ejemplo Uno 3000", puerta("José Ejemplo Uno", "3000")))
        assertTrue("se escribió solo el apellido", acepta("Ejemplo 1234", puerta("José Ejemplo")))
    }

    @Test fun losNombresCortosTambienCuentan() {
        assertFalse(acepta("Yi 1234", puerta("Ejemplo")))
        assertTrue(acepta("Yi 1234", puerta("Yi")))
        assertFalse(acepta("Uruguay 1234", puerta("Ejemplo")))
        assertTrue(acepta("Uruguay 1234", puerta("Uruguay")))
        assertFalse("no hay nada para comparar", acepta("Calle 1234", puerta("Ejemplo")))
        assertFalse("no hay nada para comparar", acepta("Av. Gral. 1234", puerta("Avenida General Ejemplo")))
    }

    @Test fun aceptaAbreviaturasPeroNoOtroTipoOTitulo() {
        assertTrue(acepta("Av. Gral. Ejemplo 1234", puerta("Avenida General Ejemplo")))
        assertTrue(acepta("Avda Ejemplo 1234", puerta("Ejemplo")))
        assertTrue(acepta("Ejemplo 1234", puerta("Avenida Doctor Ejemplo")))
        assertTrue(acepta("Dr. J. Ejemplo 1234", puerta("Doctor José Ejemplo")))
        assertTrue(acepta("Sta. Ejemplo 1234", puerta("Santa Ejemplo")))
        assertFalse(acepta("Gral. Ejemplo 1234", puerta("Doctor Ejemplo")))
        assertFalse(acepta("Camino Ejemplo 1234", puerta("Avenida Ejemplo")))
    }

    @Test fun laEsquinaExigeLasDosCalles() {
        for (t in listOf("Ejemplo esquina Prueba", "Ejemplo esq. Prueba", "Ejemplo y Prueba", "Prueba & Ejemplo, Barrio", "Ejemplo casi Prueba")) {
            assertTrue(t, acepta(t, lugar("Ejemplo & Prueba", "Ejemplo")))
            assertTrue(t, acepta(t, lugar("Ejemplo y José Prueba")))
            assertFalse(t, acepta(t, lugar("Ejemplo", "Ejemplo")))
            assertFalse(t, acepta(t, puerta("Ejemplo", null)))
            assertFalse(t, acepta(t, lugar("Ejemplo & Otra", "Ejemplo")))
        }
        assertTrue("con número, la «y» es del nombre", acepta("Ejemplo y Prueba 1234", puerta("Avenida Ejemplo y Prueba")))
        assertFalse("es una sola calle", acepta("Ejemplo y Prueba", puerta("Ejemplo y Prueba", null)))
        // El geocodificador suele poner el nombre de la calle también como nombre del lugar.
        assertFalse("es una sola calle", acepta("Ejemplo y Prueba", lugar("Ejemplo y Prueba", "Ejemplo y Prueba")))
        assertFalse("es una sola calle", acepta("Ejemplo y Prueba, Barrio", lugar("Avenida Ejemplo y Prueba", "Avenida Ejemplo y Prueba")))
    }

    @Test fun sinNumeroNiEsquinaSoloValeUnLugarConNombre() {
        assertFalse(acepta("Ejemplo", lugar("Ejemplo", "Calle Ejemplo")))
        assertFalse(acepta("3 de Ejemplo", puerta("3 de Ejemplo", null)))
        assertTrue(acepta("Plaza Ejemplo", lugar("Plaza Ejemplo", "Otra Calle")))
        assertFalse(acepta("Plaza Ejemplo", lugar("Ejemplo")))
    }

    @Test fun ignoraLaAbreviaturaDeNumeroYAceptaSetiembreOSeptiembre() {
        for (t in listOf("Ejemplo nº 1234", "Ejemplo n° 1234", "Ejemplo N. 1234", "Ejemplo nro 1234", "Ejemplo Número 1234", "Ejemplo nro. 1234"))
            assertTrue(t, acepta(t, puerta("Ejemplo")))
        assertFalse(acepta("Otra nº 1234", puerta("Ejemplo")))
        assertFalse("la «n» sin símbolo puede ser parte del nombre", acepta("Ejemplo N 1234", puerta("Ejemplo Sur")))
        assertTrue(acepta("Ejemplo N 1234", puerta("Ejemplo Norte")))
        assertTrue(acepta("25 de Septiembre 1234", puerta("25 de Setiembre")))
        assertTrue(acepta("25 de Setiembre 1234", puerta("Avenida 25 de Septiembre")))
    }

    @Test fun entreCallesDistintasConElMismoApellidoNoAdivina() {
        fun elegir(vararg calles: String) = BusquedaDireccion.elegir(
            "Ejemplo 1234", calles.mapIndexed { i, c -> candidata(-34.1 - i * 0.01, calle = c) }, -34.1, -56.1
        )
        assertNull(elegir("José Ejemplo", "Ana Ejemplo"))
        assertEquals("la de nombre exacto", -34.11, elegir("José Ejemplo", "Ejemplo")!!.lat, 1e-9)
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
