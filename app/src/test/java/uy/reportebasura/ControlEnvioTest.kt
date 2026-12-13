package uy.reportebasura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControlEnvioTest {
    private fun buena(id: String) = Reporte(id, 1L, -34.1, -56.1, direccion = "Calle Ejemplo 1234")
    private fun sinRevisar(id: String) = buena(id).apply { revisar = true }
    private fun vacia(id: String) = Reporte(id, 1L)
    private fun buscando(id: String) = vacia(id).apply { buscandoUbicacion = true }

    @Test fun siEstanTodasBienNoPregunta() {
        assertNull(ControlEnvio.aviso(listOf(buena("a"), buena("b"))))
        assertNull(ControlEnvio.aviso(emptyList()))
        assertNull("sin red: van las coordenadas", ControlEnvio.aviso(listOf(Reporte("a", 1L, -34.1, -56.1))))
    }

    @Test fun unaSolaFoto() {
        assertEquals("La foto no tiene dirección.", ControlEnvio.aviso(listOf(vacia("a")))!!.texto)
        assertEquals("La foto todavía está buscando la ubicación.", ControlEnvio.aviso(listOf(buscando("a")))!!.texto)
        assertEquals("La foto tiene la dirección sin revisar.", ControlEnvio.aviso(listOf(sinRevisar("a")))!!.texto)
    }

    @Test fun variasFotosCuentaCadaMotivoYRespetaElOrden() {
        val a = ControlEnvio.aviso(listOf(buena("a"), sinRevisar("b"), vacia("c"), buscando("d"), sinRevisar("e")))!!
        assertEquals(
            "1 foto todavía está buscando la ubicación.\n1 foto no tiene dirección.\n2 fotos tienen la dirección sin revisar.",
            a.texto
        )
        assertEquals(listOf("b", "c", "d", "e"), a.ids)
        assertEquals("1 foto no tiene dirección.", ControlEnvio.aviso(listOf(buena("a"), vacia("b")))!!.texto)
    }

    @Test fun laDireccionEscritaAManoYaEstaConfirmada() {
        val r = sinRevisar("a").apply { corregirDireccion("Calle Ejemplo 999") }
        val sinGps = buscando("b").apply { corregirDireccion("Calle Ejemplo 999") }
        assertNull(ControlEnvio.aviso(listOf(r, sinGps)))
    }
}
