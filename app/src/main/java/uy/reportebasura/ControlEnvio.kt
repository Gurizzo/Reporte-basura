package uy.reportebasura

/** Qué avisar antes de enviar. [ids]: las fotos con problemas, en el orden de envío. */
class AvisoEnvio(val ids: List<String>, val texto: String)

/** Decide si hay que pedir confirmación antes de mandar fotos, sin depender de Android. */
object ControlEnvio {
    /** Null si todas tienen una ubicación en la que se puede confiar. */
    fun aviso(fotos: List<Reporte>): AvisoEnvio? {
        val buscando = fotos.filter { it.sinUbicacion() && it.buscandoUbicacion }
        val sinDireccion = fotos.filter { it.sinUbicacion() && !it.buscandoUbicacion }
        val sinRevisar = fotos.filter { !it.sinUbicacion() && it.revisar }
        val ids = fotos.filter { it in buscando || it in sinDireccion || it in sinRevisar }.map { it.id }
        if (ids.isEmpty()) return null
        val motivos = listOfNotNull(
            motivo(buscando.size, "todavía está buscando la ubicación", "todavía están buscando la ubicación"),
            motivo(sinDireccion.size, "no tiene dirección", "no tienen dirección"),
            motivo(sinRevisar.size, "tiene la dirección sin revisar", "tienen la dirección sin revisar"),
        )
        return AvisoEnvio(ids, if (fotos.size == 1) motivos[0].replaceFirst("1 foto", "La foto") else motivos.joinToString("\n"))
    }

    private fun motivo(n: Int, una: String, varias: String): String? = when (n) {
        0 -> null
        1 -> "1 foto $una."
        else -> "$n fotos $varias."
    }
}
