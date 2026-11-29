package com.app.foodranker.utils

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview

/**
 * Pide una reseña en Play, dentro de la app y en el momento adecuado.
 *
 * ## Por que existe
 *
 * El 2026-11-29, mirando las estadisticas de Play: **cero reseñas**, y la app **no las
 * pedia nunca** — no habia ni API integrada ni un enlace. Eso penaliza dos veces: las
 * valoraciones son de los pocos factores de posicionamiento que nadie discute, y quien
 * llega a una ficha sin ninguna reseña desconfia y no instala.
 *
 * Con ~11 personas con la app puesta, que cinco dejen una reseña cambia la ficha de "sin
 * valoraciones" a tener nota. Es lo mas barato que se puede hacer por la visibilidad.
 *
 * ## Por que la API de Play y no un enlace a la ficha
 *
 * Porque **las politicas de Play lo exigen**. En concreto prohiben:
 *
 *   - Preguntar antes ("¿te gusta la app?") para enseñar el dialogo solo a quien diga
 *     que si. Eso es filtrar opiniones y es motivo de retirada.
 *   - Un boton de "Valoranos" que dispare este flujo. El dialogo lo decide Google.
 *   - Insistir o premiar por valorar.
 *
 * Asi que esto se llama solo, tras un buen momento, y nunca se le ofrece al usuario como
 * una accion que pueda pulsar.
 *
 * ## Lo que NO hay que esperar de esto
 *
 * ⚠️ **El dialogo puede no salir, y es normal.** Google tiene su propia cuota y decide:
 * si ya valoraste, si lo ha enseñado hace poco, o sin motivo aparente. **La API no dice
 * si se mostro ni si el usuario valoro**, a proposito. Asi que:
 *
 *   - No se puede medir desde aqui. Lo unico que lo dice es el numero de reseñas en Play.
 *   - La app NO debe cambiar su comportamiento segun el resultado, y no lo hace: pase lo
 *     que pase, este codigo no toca nada mas.
 *   - Cualquier fallo se traga en silencio. Un error pidiendo una reseña jamas debe
 *     estropearle nada a quien acaba de publicar un plato.
 */
object GestorDeResenas {

    private const val TAG = "GestorDeResenas"
    private const val PREFS = "foodranker_prefs"
    private const val KEY_PLATOS = "resena_platos_publicados"
    private const val KEY_ULTIMA = "resena_ultima_peticion"

    /**
     * Platos que hay que publicar antes de pedir nada.
     *
     * No es al primero a proposito: alguien que acaba de subir su primer plato todavia no
     * sabe si la app le sirve, y la opinion de quien no ha vuelto no es la que interesa.
     */
    private const val PLATOS_MINIMO = 2

    /** Margen entre peticiones. Google ya limita por su cuenta; esto es por educacion. */
    private const val DIAS_ENTRE_PETICIONES = 60L
    private const val MS_POR_DIA = 24L * 60 * 60 * 1000

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * La Activity que hay debajo de un Context de Compose.
     *
     * ⚠️ `LocalContext.current` **no siempre es la Activity**: puede venir envuelto en uno
     * o varios `ContextWrapper`. Un `as? Activity` a pelo devolveria null, y como aqui
     * todo falla en silencio por diseño, no se pediria una reseña jamas y nadie se
     * enteraria. Por eso se desenvuelve.
     */
    private fun activityDe(context: Context): Activity? {
        var c = context
        while (c is android.content.ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    /**
     * Punto de entrada desde Compose. **No suspende y no bloquea nada.**
     *
     * ⚠️ Tiene que ser asi por donde se llama: justo al publicar un plato, en el mismo
     * `LaunchedEffect` que acto seguido navega al feed. Las dos formas evidentes fallan:
     *
     *   - `await` antes de navegar -> una llamada lenta a Play **retrasa la navegacion**,
     *     y el usuario se queda mirando la pantalla de subir despues de publicar. Eso es
     *     castigar la accion mas valiosa de la app, justo lo que ya se evito al quitar el
     *     interstitial de ahi.
     *   - lanzarlo despues de navegar -> la composicion se destruye, la corrutina del
     *     `LaunchedEffect` **se cancela** y no se pide nunca.
     *
     * Por eso va al `lifecycleScope` de la Activity, que sobrevive al cambio de pantalla
     * y muere con ella.
     */
    fun pideSiProcedeDesde(context: Context) {
        val activity = activityDe(context) ?: return
        val owner = activity as? androidx.lifecycle.LifecycleOwner ?: return
        owner.lifecycleScope.launch { pideSiProcede(activity) }
    }

    /** Se llama al publicar un plato con exito. Solo cuenta; no enseña nada. */
    fun registraPlatoPublicado(context: Context) {
        val p = prefs(context)
        p.edit().putInt(KEY_PLATOS, p.getInt(KEY_PLATOS, 0) + 1).apply()
    }

    /**
     * La decision, aparte y sin Android, para poder probarla de verdad.
     *
     * Lo unico que puede fallar aqui es el criterio, porque el dialogo lo pinta Google y
     * no hay forma de comprobarlo desde una prueba. Separarlo deja lo comprobable en una
     * funcion que solo depende de sus tres argumentos.
     *
     * @param ultimaMs 0 si no se ha pedido nunca.
     */
    internal fun debePedirse(platosPublicados: Int, ultimaMs: Long, ahoraMs: Long): Boolean {
        if (platosPublicados < PLATOS_MINIMO) return false
        if (ultimaMs <= 0L) return true
        return ahoraMs - ultimaMs >= DIAS_ENTRE_PETICIONES * MS_POR_DIA
    }

    private fun toca(context: Context): Boolean {
        val p = prefs(context)
        return debePedirse(
            platosPublicados = p.getInt(KEY_PLATOS, 0),
            ultimaMs = p.getLong(KEY_ULTIMA, 0L),
            ahoraMs = System.currentTimeMillis()
        )
    }

    /**
     * Lanza el flujo de reseña si procede. Suspende, y **nunca lanza**.
     *
     * La marca de tiempo se guarda ANTES de enseñar nada, y a proposito: si se guardara
     * despues, un fallo a mitad dejaria el contador sin tocar y volveria a intentarlo en
     * cada publicacion. Mas vale perder una peticion que resultar pesado.
     */
    suspend fun pideSiProcede(activity: Activity) {
        if (!toca(activity)) return
        prefs(activity).edit().putLong(KEY_ULTIMA, System.currentTimeMillis()).apply()
        try {
            val manager = ReviewManagerFactory.create(activity)
            val info = manager.requestReview()
            manager.launchReview(activity, info)
        } catch (e: Exception) {
            // Sin Play Services, sin red, cuota agotada... da igual: no se le dice nada al
            // usuario ni se reintenta. Solo queda constancia para quien mire el log.
            Log.d(TAG, "No se pudo pedir la reseña (${e.javaClass.simpleName}): ${e.message}")
        }
    }
}
