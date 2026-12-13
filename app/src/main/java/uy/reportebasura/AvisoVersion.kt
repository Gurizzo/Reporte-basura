package uy.reportebasura

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Franja «Hay una versión nueva» de la pantalla principal. Las decisiones están en [Actualizaciones]. */
class AvisoVersion(private val a: Activity) {
    private val prefs = a.getSharedPreferences("version", Activity.MODE_PRIVATE)
    private val franja: View = a.findViewById(R.id.aviso_version)

    /** Muestra lo último que se supo y, si hoy todavía no se consultó, pregunta en segundo plano. */
    fun revisar() {
        mostrar()
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (!Actualizaciones.tocaConsultar(hoy, prefs.getString("consultada", null))) return
        prefs.edit().putString("consultada", hoy).apply()
        Thread { // hilo propio: una red lenta no frena las fotos
            val v = Actualizaciones.consultar(Simulacion.ACTIVA) ?: return@Thread
            prefs.edit().putString("version", v.version).putString("pagina", v.pagina).apply()
            Hilos.principal.post { if (!a.isDestroyed) mostrar() }
        }.start()
    }

    private fun mostrar() {
        val version = prefs.getString("version", null)
        val pagina = prefs.getString("pagina", null)
        val instalada = a.packageManager.getPackageInfo(a.packageName, 0).versionName.orEmpty()
        if (version == null || pagina == null || !Actualizaciones.esPaginaPermitida(pagina) ||
            !Actualizaciones.hayQueAvisar(version, instalada, prefs.getString("descartada", null))
        ) {
            franja.visibility = View.GONE
            return
        }
        a.findViewById<TextView>(R.id.texto_version).text = "Hay una versión nueva: $version"
        a.findViewById<View>(R.id.btn_version_ver).setOnClickListener {
            try {
                a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pagina)))
            } catch (e: ActivityNotFoundException) {
            }
        }
        a.findViewById<View>(R.id.btn_version_no).setOnClickListener {
            prefs.edit().putString("descartada", version).apply()
            franja.visibility = View.GONE
        }
        franja.visibility = View.VISIBLE
    }
}
