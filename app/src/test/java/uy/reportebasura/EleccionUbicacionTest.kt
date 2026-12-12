package uy.reportebasura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Coordenadas inventadas: A es el lugar de la primera foto y B el de la segunda. */
class EleccionUbicacionTest {
    private val latA = -34.10
    private val latB = -34.20
    private val momento = 1_000_000L
    private val captura = Captura(momento, true)
    private val limite = momento + 3_000 + EleccionUbicacion.ESPERA_MS

    private fun pos(lat: Double, segundos: Int, precision: Float? = 10f) =
        Posicion(lat, -56.0, precision, momento + segundos * 1000L)

    private fun exif(lat: Double, segundos: Int?) = UbicacionExif(lat, -56.0, segundos?.let { momento + it * 1000L })

    // ---------- El caso del reporte: segunda foto con la ubicación de la primera ----------

    @Test fun laPosicionDeLaFotoAnteriorNoSeUsaNunca() {
        // 10 minutos (respaldo viejo), 2 minutos (esBuena viejo), 59 s (esMejor viejo) y apenas fuera del margen.
        for (s in listOf(-600, -119, -59, -16)) {
            val viejas = listOf(pos(latA, s, 3f))
            assertNull("$s s, al volver", EleccionUbicacion.inmediata(viejas, null, captura))
            assertNull("$s s, esperando", EleccionUbicacion.enEspera(viejas, captura, limite))
            assertNull("$s s, al agotarse", EleccionUbicacion.alAgotarse(viejas, null, captura, limite))
        }
    }

    @Test fun unaPosicionNuevaMenosPrecisaLeGanaALaVieja() {
        val e = EleccionUbicacion.enEspera(listOf(pos(latA, -40, 3f), pos(latB, 5, 30f)), captura, limite)!!
        assertEquals(latB, e.lat, 0.0)
        assertFalse(e.revisar)
    }

    @Test fun siElTelefonoSeSuspendioEsperandoNoSeUsaLaPosicionDelLugarSiguiente() {
        val alDespertar = listOf(pos(latB, 1200))
        assertNull(EleccionUbicacion.enEspera(alDespertar, captura, limite))
        assertNull(EleccionUbicacion.alAgotarse(alDespertar, null, captura, limite))
    }

    // ---------- Orden de preferencia ----------

    @Test fun gpsDelMomentoAntesQueExif() {
        val e = EleccionUbicacion.inmediata(listOf(pos(latA, -5)), exif(latB, 0), captura)!!
        assertEquals(latA, e.lat, 0.0)
        assertFalse(e.revisar)
    }

    @Test fun exifConLaHoraDeLaFotoEvitaEsperar() {
        val e = EleccionUbicacion.inmediata(listOf(pos(latA, -300)), exif(latB, -4), captura)!!
        assertEquals(latB, e.lat, 0.0)
        assertFalse(e.revisar)
    }

    @Test fun exifConOtraHoraNoSeUsa() {
        assertNull(EleccionUbicacion.inmediata(emptyList(), exif(latA, -120), captura))
        assertNull(EleccionUbicacion.alAgotarse(emptyList(), exif(latA, -120), captura, limite))
    }

    @Test fun exifSinHoraSoloSiElGpsNoRespondeYMarcado() {
        assertNull(EleccionUbicacion.inmediata(emptyList(), exif(latA, null), captura))
        val sinGps = EleccionUbicacion.alAgotarse(emptyList(), exif(latA, null), captura, limite)!!
        assertEquals(latA, sinGps.lat, 0.0)
        assertTrue(sinGps.revisar)
        val conGps = EleccionUbicacion.alAgotarse(listOf(pos(latB, 12)), exif(latA, null), captura, limite)!!
        assertEquals(latB, conGps.lat, 0.0)
        assertFalse(conGps.revisar)
    }

    @Test fun posicionImprecisaHaceEsperarYQuedaMarcada() {
        val imprecisa = listOf(pos(latA, 0, 400f))
        assertNull(EleccionUbicacion.inmediata(imprecisa, null, captura))
        assertNull(EleccionUbicacion.enEspera(imprecisa, captura, limite))
        assertTrue(EleccionUbicacion.alAgotarse(imprecisa, null, captura, limite)!!.revisar)
    }

    @Test fun siSeTardoEnConfirmarLaFotoLaPosicionQuedaMarcada() {
        // Dos minutos en la pantalla de confirmar de la cámara: el GPS es de ahora, no de la foto.
        val limiteTardio = momento + 120_000 + EleccionUbicacion.ESPERA_MS
        assertTrue(EleccionUbicacion.enEspera(listOf(pos(latB, 125)), captura, limiteTardio)!!.revisar)
    }

    @Test fun entreVariasDelMomentoGanaLaDeMenorErrorEsperado() {
        val e = EleccionUbicacion.inmediata(listOf(pos(latA, -14, 8f), pos(latB, 0, 12f)), null, captura)!!
        assertEquals(latB, e.lat, 0.0)
    }

    @Test fun sinNadaQuedaSinUbicacion() {
        assertNull(EleccionUbicacion.alAgotarse(emptyList(), null, captura, limite))
    }

    @Test fun bordesDelMargen() {
        assertNotNull(EleccionUbicacion.inmediata(listOf(pos(latA, -15)), null, captura))
        assertNotNull(EleccionUbicacion.inmediata(listOf(pos(latA, 15)), null, captura))
        assertNull(EleccionUbicacion.inmediata(listOf(pos(latA, 16)), null, captura))
    }

    // ---------- Fechas del EXIF ----------

    private val montevideo = TimeZone.getTimeZone("America/Montevideo")

    @Test fun horaDelGpsEnUtcYHoraLocalCoinciden() {
        val gps = FechasExif.gps("2026:01:31", "15:04:05")
        assertEquals(1769871845000L, gps)
        assertEquals(gps, FechasExif.gps("2026:01:31", "15/1,4/1,5/1"))
        assertEquals(gps, FechasExif.local("2026:01:31 12:04:05", null, montevideo))
        assertEquals(gps, FechasExif.local("2026:01:31 17:04:05", "+02:00", montevideo))
    }

    @Test fun fechasFaltantesORotas() {
        assertNull(FechasExif.gps(null, "15:04:05"))
        assertNull(FechasExif.gps("2026:01:31", null))
        assertNull(FechasExif.gps("2026:01:31", "15/0,4/1,5/1"))
        assertNull(FechasExif.gps("hoy", "15:04:05"))
        assertNull(FechasExif.gps("2026:01:31", "x"))
        assertNull(FechasExif.local("0000:00:00 00:00:00", null, montevideo))
        assertNull(FechasExif.local("", null, montevideo))
    }

    private fun verificar(esperado: Long, confiable: Boolean, c: Captura) {
        assertEquals(esperado, c.momento)
        assertEquals(confiable, c.confiable)
    }

    @Test fun momentoDeLaCaptura() {
        verificar(5_000L, true, FechasExif.captura(5_000L, 4_000L, 60_000L))
        verificar(60_000L, true, FechasExif.captura(61_000L, 4_000L, 60_000L)) // nunca después de volver
        verificar(60_000L, false, FechasExif.captura(null, 4_000L, 60_000L)) // sin hora
        verificar(60_000L, false, FechasExif.captura(10_800_000L, 4_000L, 60_000L)) // hora de otra zona
        verificar(19_000L, true, FechasExif.captura(null, 4_000L, 19_000L)) // sin hora, pero fue rápido
        verificar(1_000L, false, FechasExif.captura(null, 4_000L, 1_000L)) // se cambió la hora del teléfono
    }

    // ---------- Observaciones de la auditoría ----------

    @Test fun siNoSeSabeCuandoFueLaFotoElGpsQuedaMarcado() {
        // Cámara abierta un rato y sin hora en el EXIF: "ahora" puede ser a la vuelta de la esquina.
        val dudosa = Captura(momento, false)
        assertTrue(EleccionUbicacion.inmediata(listOf(pos(latB, 0)), null, dudosa)!!.revisar)
        assertTrue(EleccionUbicacion.enEspera(listOf(pos(latB, 3)), dudosa, limite)!!.revisar)
        val conExif = EleccionUbicacion.inmediata(listOf(pos(latB, 0)), exif(latA, -4), dudosa)!!
        assertEquals("el EXIF con hora es más confiable", latA, conExif.lat, 0.0)
        assertFalse(conExif.revisar)
    }

    @Test fun laPosicionQueLlegaPasadoElMargenQuedaMarcada() {
        assertFalse(EleccionUbicacion.enEspera(listOf(pos(latB, 15)), captura, limite)!!.revisar)
        assertTrue(EleccionUbicacion.enEspera(listOf(pos(latB, 16)), captura, limite)!!.revisar)
        assertTrue(EleccionUbicacion.alAgotarse(listOf(pos(latB, 27)), null, captura, limite)!!.revisar)
    }
}
