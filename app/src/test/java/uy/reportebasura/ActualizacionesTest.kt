package uy.reportebasura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActualizacionesTest {
    private val paginas = Actualizaciones.PREFIJO_PAGINA

    private fun release(etiqueta: String, vararg archivos: String, extra: String = "", pagina: String = paginas + etiqueta) =
        """{"tag_name":"$etiqueta","html_url":"$pagina"$extra,"assets":[${archivos.joinToString(",") { """{"name":"$it"}""" }}]}"""

    private fun elegir(demo: Boolean, vararg releases: String) = Actualizaciones.elegir("[${releases.joinToString(",")}]", demo)

    @Test fun comparaPorNumero() {
        fun mayor(a: String, b: String) = Actualizaciones.comparar(a, b) > 0
        assertTrue(mayor("1.10", "1.9"))
        assertTrue(mayor("v1.2.1", "1.2"))
        assertTrue(mayor("2.0", "1.99.99"))
        assertFalse(mayor("1.9", "1.10"))
        assertEquals(0, Actualizaciones.comparar("v1.2", "1.2.0"))
        assertEquals(0, Actualizaciones.comparar("1.2.1-demo", "1.2.1"))
    }

    /** Los Releases como están hoy: el último es el de la demo. */
    @Test fun cadaVarianteVeSoloSuApk() {
        val hoy = arrayOf(
            release("v1.1-demo", "demo.gif", "reporte-basura-demo-1.1.apk"),
            release("v1.1", "ReporteBasura-v1.1.apk"),
        )
        assertEquals(paginas + "v1.1", elegir(false, *hoy)!!.pagina)
        assertEquals(paginas + "v1.1-demo", elegir(true, *hoy)!!.pagina)
        assertEquals("1.1", elegir(true, *hoy)!!.version)
        assertNull("solo hay demo", elegir(false, release("v2.0-demo", "app-demo.apk")))
        assertNull("sin APK normal", elegir(false, release("v2.0", "app-demo.apk")))
        assertNull("sin APK", elegir(false, release("v2.0", "notas.txt")))
    }

    @Test fun unMismoReleasePuedeTraerLasDos() {
        val r = release("v1.3", "ReporteBasura-v1.3.apk", "ReporteBasura-demo-v1.3.apk")
        assertEquals("1.3", elegir(false, r)!!.version)
        assertEquals("1.3", elegir(true, r)!!.version)
    }

    @Test fun eligeLaMasAltaSinImportarElOrden() {
        assertEquals("1.10", elegir(false, release("v1.9", "a.apk"), release("v1.10", "a.apk"), release("v1.2.1", "a.apk"))!!.version)
    }

    @Test fun ignoraBorradoresPreviasYEtiquetasRaras() {
        assertNull(elegir(false, release("v2.0", "a.apk", extra = ""","draft":true""")))
        assertNull(elegir(false, release("v2.0", "a.apk", extra = ""","prerelease":true""")))
        for (t in listOf("v2.0-beta", "prueba", "v2", "", "v2.0.0.0.0", "v999999.0")) assertNull(t, elegir(false, release(t, "a.apk")))
    }

    @Test fun laPaginaSeArmaConLaEtiquetaYNoConLaRespuesta() {
        for (p in listOf(
            "https://otro.sitio/x", "http://github.com/Gurizzo/Reporte-basura/releases/tag/v2.0", "javascript:alert(1)",
            "https://github.com/Gurizzo/Reporte-basura/releases/../../../Otro/x",
        )) assertEquals(p, paginas + "v2.0", elegir(false, release("v2.0", "a.apk", pagina = p))!!.pagina)
    }

    @Test fun soloAbrePaginasDeReleasesDeEsteRepo() {
        assertTrue(Actualizaciones.esPaginaPermitida(paginas + "v1.3"))
        assertTrue(Actualizaciones.esPaginaPermitida(paginas + "v1.1-demo"))
        for (p in listOf(
            "https://otro.sitio/x", "http://github.com/Gurizzo/Reporte-basura/releases/tag/v2.0", "javascript:alert(1)",
            "https://github.com/Otro/Reporte-basura/releases/tag/v2.0", "https://github.com.otro.sitio/Gurizzo/Reporte-basura/releases/tag/v2.0",
            paginas + "../../../Otro/x", "https://github.com/Gurizzo/Reporte-basura/releases/../../../Otro/x",
            paginas + "%2e%2e/x", paginas + "v2.0/../../x", "https://github.com/Gurizzo/Reporte-basura/releases/download/v2.0/a.apk",
            paginas + "v2.0#＠otro", paginas + "v2.0?x=1", paginas + "v2.0\\x", paginas + "v2.0 ", paginas, paginas + "v2.0-beta",
        )) assertFalse(p, Actualizaciones.esPaginaPermitida(p))
    }

    @Test fun cortaLaLecturaAlPasarElTiempo() {
        var reloj = 0L
        val lenta = object : java.io.InputStream() {
            override fun read() = 'a'.code
            override fun read(b: ByteArray, off: Int, len: Int): Int { reloj += 1_000; b[off] = 'a'.code.toByte(); return 1 }
        }
        assertNull(Actualizaciones.leerAcotado(lenta, limite = 15_000, ahora = { reloj }))
    }

    @Test fun respuestasRotas() {
        for (j in listOf("", "no es json", "{}", """{"message":"API rate limit exceeded"}""", "[]", "[1,null,{}]", """[{"tag_name":"v2.0"}]"""))
            assertNull(j, Actualizaciones.elegir(j, false))
    }

    @Test fun unaRespuestaEnormeSeDescarta() {
        assertEquals("hola", Actualizaciones.leerAcotado("hola".byteInputStream(), 4))
        assertNull(Actualizaciones.leerAcotado("hola!".byteInputStream(), 4))
        val infinita = object : java.io.InputStream() { override fun read() = 'a'.code }
        assertNull(Actualizaciones.leerAcotado(infinita))
    }

    @Test fun cuandoConsultarYAvisar() {
        assertTrue(Actualizaciones.tocaConsultar("2026-12-12", null))
        assertFalse(Actualizaciones.tocaConsultar("2026-12-12", "2026-12-12"))
        assertTrue(Actualizaciones.tocaConsultar("2026-12-13", "2026-12-12"))
        assertTrue(Actualizaciones.hayQueAvisar("1.4", "1.3", null))
        assertFalse(Actualizaciones.hayQueAvisar("1.3", "1.3", null))
        assertFalse(Actualizaciones.hayQueAvisar("1.1", "1.3-demo", null))
        assertFalse("se tocó «Ahora no»", Actualizaciones.hayQueAvisar("1.4", "1.3", "1.4"))
        assertTrue("pero salió otra", Actualizaciones.hayQueAvisar("1.5", "1.3", "1.4"))
    }

    @Test fun sinConexionDevuelveNull() {
        assertNull(Actualizaciones.consultar(false, "http://127.0.0.1:1/"))
        assertNull(Actualizaciones.consultar(false, "no es una url"))
    }
}
