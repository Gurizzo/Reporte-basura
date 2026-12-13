package uy.reportebasura

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Detalle de una foto: dirección, estado y acciones. */
class FotoActivity : Activity() {
    companion object {
        private const val REQ_ENVIO = 10
    }

    private lateinit var id: String
    private lateinit var dir: TextView
    private lateinit var datos: TextView
    private lateinit var aviso: TextView
    private lateinit var estado: TextView
    private lateinit var btnEstado: Button
    private lateinit var btnRegeo: Button
    private lateinit var btnMapa: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        id = intent.getStringExtra("id") ?: return finish()
        if (Repo.get(id) == null) return finish()
        setContentView(R.layout.activity_foto)
        Barra.conVolver(this, "Foto")

        dir = findViewById(R.id.dir)
        datos = findViewById(R.id.datos)
        aviso = findViewById(R.id.aviso)
        estado = findViewById(R.id.estado)
        btnEstado = findViewById(R.id.btn_estado)
        btnRegeo = findViewById(R.id.btn_regeo)
        btnMapa = findViewById(R.id.btn_mapa)

        val img = findViewById<ImageView>(R.id.img)
        val ancho = resources.displayMetrics.widthPixels
        Hilos.fondo.execute {
            val b = Imagenes.decodificar(Repo.foto(id), ancho.coerceAtMost(Imagenes.LADO_FOTO))
            Hilos.principal.post { if (!isDestroyed) img.setImageBitmap(b) }
        }

        findViewById<View>(R.id.btn_enviar).setOnClickListener { enviar() }
        btnEstado.setOnClickListener {
            Repo.actualizar(id) {
                it.enviado = !it.enviado
                it.enviadoEn = if (it.enviado) System.currentTimeMillis() else null
            }
            mostrar()
        }
        findViewById<View>(R.id.btn_editar).setOnClickListener { editarDireccion() }
        btnRegeo.setOnClickListener { buscarDireccion() }
        btnMapa.setOnClickListener { abrirMapa() }
        findViewById<View>(R.id.btn_borrar).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("¿Borrar esta foto? No se puede deshacer.")
                .setPositiveButton("Borrar") { _, _ -> Repo.borrar(listOf(id)); finish() }
                .setNegativeButton("Cancelar", null)
                .show()
        }
        mostrar()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish(); return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun mostrar() {
        val r = Repo.get(id) ?: return finish()
        Estado.pintar(estado, r)
        dir.text = if (r.direccion.isNullOrBlank()) "(sin dirección)" else r.direccion
        val textoAviso = when {
            r.buscandoUbicacion -> null
            r.sinUbicacion() -> "⚠ No se pudo obtener la ubicación. Escribí la dirección con «Editar dirección»."
            r.revisar -> "⚠ Revisá la dirección: la ubicación puede no ser exacta. Corregila con «Editar dirección» o, si está bien, guardala igual."
            else -> null
        }
        aviso.text = textoAviso
        aviso.visibility = if (textoAviso != null) View.VISIBLE else View.GONE
        val f = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-UY"))
        val lineas = mutableListOf("Sacada el ${f.format(Date(r.creado))}")
        r.coordenadas()?.let { c ->
            lineas += "Coordenadas: $c" + when {
                r.direccionManual -> " (de la dirección escrita)"
                r.precision != null -> " (±${r.precision!!.toInt()} m)"
                else -> ""
            }
        } ?: run {
            lineas += if (r.direccion.isNullOrBlank()) "Sin coordenadas GPS" else "Sin coordenadas: el mapa busca la dirección escrita"
        }
        r.enviadoEn?.let { lineas += "Enviada el ${f.format(Date(it))}" }
        lineas += "Se borra sola el ${f.format(Date(r.venceEn()))}"
        datos.text = lineas.joinToString("\n")
        btnEstado.text = if (r.enviado) "Marcar como pendiente" else "Marcar como enviada"
        btnRegeo.visibility = if (r.tieneCoordenadas()) View.VISIBLE else View.GONE
        btnMapa.visibility = if (!r.sinUbicacion()) View.VISIBLE else View.GONE
    }

    private fun enviar() {
        val r = Repo.get(id) ?: return
        if (Ajustes.internacional(Ajustes.numero(this)) == null) {
            Toast.makeText(this, "Configurá primero el número en Ajustes", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, AjustesActivity::class.java))
            return
        }
        val aviso = ControlEnvio.aviso(listOf(r)) ?: return abrirWhatsApp(r)
        AlertDialog.Builder(this)
            .setMessage("⚠ " + aviso.texto)
            .setPositiveButton("Enviar igual") { _, _ -> abrirWhatsApp(r) }
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Revisar") { _, _ -> editarDireccion() }
            .show()
    }

    private fun abrirWhatsApp(r: Reporte) {
        try {
            startActivityForResult(WhatsApp.intent(this, r), REQ_ENVIO)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No hay ninguna app para compartir la foto", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_ENVIO) return super.onActivityResult(requestCode, resultCode, data)
        // WhatsApp no informa si se envió: se marca y se puede volver a "pendiente" con el botón.
        Repo.actualizar(id) { it.enviado = true; it.enviadoEn = System.currentTimeMillis() }
        mostrar()
        Toast.makeText(this, "Marcada como enviada. Si no se mandó, tocá «Marcar como pendiente».", Toast.LENGTH_LONG).show()
    }

    private fun editarDireccion() {
        val r = Repo.get(id) ?: return
        val campo = EditText(this).apply {
            setText(r.direccion ?: "")
            setSelection(text.length)
            hint = "Calle y número, esquina…"
        }
        val margen = (20 * resources.displayMetrics.density).toInt()
        val marco = android.widget.FrameLayout(this).apply {
            setPadding(margen, margen / 2, margen, 0)
            addView(campo)
        }
        AlertDialog.Builder(this)
            .setTitle("Dirección")
            .setView(marco)
            .setPositiveButton("Guardar") { _, _ ->
                guardarDireccion(campo.text.toString().trim())
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /**
     * Las coordenadas anteriores se descartan ya mismo y se buscan las de la dirección escrita. Mientras
     * no lleguen (o si no se encuentran) el enlace y el mapa buscan el texto.
     */
    private fun guardarDireccion(texto: String) {
        var buscar = false
        Repo.actualizar(id) { buscar = it.corregirDireccion(texto) }
        mostrar()
        val r = Repo.get(id) ?: return
        if (r.direccion.isNullOrBlank() && r.tieneCoordenadas()) return buscarDireccion()
        if (!buscar) return
        Direcciones.ubicar(this, texto, r.latFoto, r.lonFoto) { c ->
            if (c != null) Repo.actualizar(id) { it.coordenadasDeDireccion(texto, c.first, c.second) }
            if (!isDestroyed) mostrar()
        }
    }

    private fun buscarDireccion() {
        val r = Repo.get(id) ?: return
        val lat = r.lat ?: return
        val lon = r.lon ?: return
        val antes = r.direccion
        btnRegeo.isEnabled = false
        Direcciones.buscar(this, lat, lon) { d ->
            if (isDestroyed) return@buscar
            btnRegeo.isEnabled = true
            if (d == null) {
                Toast.makeText(this, "No se pudo obtener la dirección (¿sin internet?)", Toast.LENGTH_LONG).show()
            } else {
                Repo.actualizar(id) { it.direccionDeCoordenadas(lat, lon, antes, d) }
                mostrar()
            }
        }
    }

    private fun abrirMapa() {
        val r = Repo.get(id) ?: return
        if (Simulacion.ACTIVA) {
            Toast.makeText(this, "Demo: la ubicación es inventada, no se abre el mapa", Toast.LENGTH_LONG).show(); return
        }
        val geo = EnlaceMapa.geo(r) ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geo)))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(EnlaceMapa.web(r))))
        }
    }
}
