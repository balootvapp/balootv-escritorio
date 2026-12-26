package app.balootv.escritorio.inicio

import app.balootv.escritorio.datos.FicheroJson
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.time.Instant

/**
 * Lo que ofrece el menú de un cartel en Windows (clic derecho o la tecla de menú), con los nombres de la tele
 * (`OpcionesTitulo` de la app de Android TV). Lo que Windows aún no sabe hacer (marcar como no vista, la serie entera, el
 * primer episodio sin ver de una serie fuera de Seguir viendo) no sale.
 */
enum class AccionCartel(val icono: String) {
    IR_A_FICHA("info"),
    QUITAR_DE_SEGUIR("close"),
    MARCAR_VISTA("check"),
    ANADIR_A_LISTA("bookmark_add"),
    QUITAR_DE_LISTA("bookmark_added"),
}

/**
 * En qué estado está el título del cartel. [enSeguir]: la tarjeta de Seguir viendo, si se abrió desde ella (con su
 * episodio). [vista]: la película ya vista (en la cuenta o en este PC). [enLista]: en Mi lista (la de la cuenta o, sin
 * cuenta, la de este PC).
 */
data class SituacionCartel(
    val serie: Boolean,
    val tmdb: Int?,
    val imdb: String?,
    val enSeguir: EnSeguir? = null,
    val vista: Boolean = false,
    val enLista: Boolean = false,
)

object OpcionesCartel {

    /**
     * En el orden de la tele: ir a la ficha y quitar, solo en Seguir viendo (allí el clic reproduce); marcar como vista
     * la película que no lo está o, en una serie, el episodio de su tarjeta de Seguir viendo; la lista, según esté. Sin id
     * de TMDB no se puede marcar (lo visto va por él); sin ningún id, tampoco apuntar.
     */
    fun de(s: SituacionCartel): List<AccionCartel> = buildList {
        if (s.enSeguir != null) {
            add(AccionCartel.IR_A_FICHA)
            add(AccionCartel.QUITAR_DE_SEGUIR)
        }
        if (s.tmdb != null) {
            if (!s.serie && !s.vista) add(AccionCartel.MARCAR_VISTA)
            if (s.serie && s.enSeguir?.temporada != null && s.enSeguir.episodio != null) add(AccionCartel.MARCAR_VISTA)
        }
        if (s.tmdb != null || !s.imdb.isNullOrBlank()) add(if (s.enLista) AccionCartel.QUITAR_DE_LISTA else AccionCartel.ANADIR_A_LISTA)
    }

    /** El texto de cada opción, el de la tele; en una serie, con el episodio que marca. */
    fun texto(a: AccionCartel, s: SituacionCartel): String = when (a) {
        AccionCartel.IR_A_FICHA -> if (s.serie) "Ir a la ficha de la serie" else "Ir a la ficha de la película"
        AccionCartel.QUITAR_DE_SEGUIR -> "Quitar de Seguir viendo"
        AccionCartel.MARCAR_VISTA -> {
            val e = s.enSeguir
            if (s.serie && e?.temporada != null && e.episodio != null) "Marcar T${e.temporada} · E${e.episodio} como visto" else "Marcar como vista"
        }
        AccionCartel.ANADIR_A_LISTA -> "Añadir a Mi lista"
        AccionCartel.QUITAR_DE_LISTA -> "Quitar de Mi lista"
    }

    /** ¿Está en Mi lista? Por TMDB o, si no lo hay, por IMDb; la película y la serie con el mismo id son distintas. */
    fun enLista(serie: Boolean, tmdb: Int?, imdb: String?, lista: List<Apuntado>): Boolean = lista.any { a ->
        a.serie == serie && ((tmdb != null && a.tmdb == tmdb) || (!imdb.isNullOrBlank() && a.imdb == imdb))
    }

    /**
     * ¿Está vista la película? Lo visto de la cuenta que guarda el Inicio ([deLaCuenta]; sin cuenta, lo de este PC) o
     * lo visto en este PC ([locales]), que llega antes que la cuenta. Una serie nunca cuenta como vista entera.
     */
    fun vista(serie: Boolean, tmdb: Int?, imdb: String?, deLaCuenta: List<Marca>, locales: List<RegistroVisto>): Boolean {
        if (serie) return false
        return locales.any { !it.serie && (it.tmdb == tmdb || (!imdb.isNullOrBlank() && it.imdb == imdb)) } ||
            deLaCuenta.any { m -> m.tipo == Tipo.PELICULA && ((tmdb != null && m.ids.tmdb == tmdb) || (!imdb.isNullOrBlank() && m.ids.imdb == imdb)) }
    }
}

/**
 * Lo quitado de Seguir viendo en este PC (`seguir-quitados.json`): la clave de la tarjeta y cuándo. Una serie se quita
 * entera (todos sus episodios). Vuelve a salir si después hay algo más reciente (se retoma o se ve otro episodio), como
 * lo que pasa en la tele al volver a verla. Con cuenta, además se borra allí; esto es lo que lo quita al momento y lo
 * que vale sin cuenta o sin red.
 */
class QuitadosSeguir(carpeta: File) {
    private val f = FicheroJson(File(carpeta, "seguir-quitados.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }

    fun quitar(e: EnSeguir, ahora: Instant) {
        f.cambiar { it + (clave(e) to ahora.toEpochMilli()) }
    }

    /** [lista] sin lo quitado después de su última actividad. */
    fun filtrar(lista: List<EnSeguir>): List<EnSeguir> {
        val quitados = f.leer().takeIf { it.isNotEmpty() } ?: return lista
        return lista.filter { e -> quitados[clave(e)]?.let { e.cuando.toEpochMilli() > it } ?: true }
    }

    companion object {
        /** Una película por su id; una serie entera, por el suyo. */
        fun clave(e: EnSeguir): String = if (e.serie) "S:${e.id}" else "P:${e.id}"
    }
}
