package uy.reportebasura

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import android.widget.Toast

/** Versión, autor, enlaces y qué pasa con los datos. Los enlaces los abre el navegador. */
class AcercaActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_acerca)
        Barra.conVolver(this, getString(R.string.acerca))
        // Del paquete instalado, para que siempre sea la versión que está corriendo.
        findViewById<TextView>(R.id.version).text = "Versión ${packageManager.getPackageInfo(packageName, 0).versionName}"
        findViewById<View>(R.id.btn_repo).setOnClickListener { abrir("https://github.com/Gurizzo/Reporte-basura") }
        findViewById<View>(R.id.btn_portfolio).setOnClickListener { abrir("https://gurizzo.github.io/Portfolio/") }
    }

    private fun abrir(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No hay navegador para abrir $url", Toast.LENGTH_LONG).show()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish(); return true
        }
        return super.onOptionsItemSelected(item)
    }
}
