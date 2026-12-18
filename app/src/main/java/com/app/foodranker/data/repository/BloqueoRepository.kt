package com.app.foodranker.data.repository

import com.app.foodranker.utils.Fallos
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Quién está bloqueado, en los dos sentidos, y siempre en memoria.
 *
 * ## Por qué un único conjunto y no dos
 *
 * A la hora de pintar da igual quién bloqueó a quién: si hay bloqueo de por medio, ese
 * usuario no sale. Las pantallas no deberían tener que preguntarse en qué dirección va,
 * porque esa es justo la pregunta que alguien contesta mal una vez. Así que [ocultos] es
 * la unión de las dos listas y lo único que las pantallas consultan.
 *
 * ## De dónde sale cada mitad
 *
 *  - `users/{yo}/bloqueados` — a quién he bloqueado yo. La escribe la app.
 *  - `users/{yo}/bloqueadoPor` — quién me ha bloqueado a mí. La escribe SOLO el servidor
 *    (trigger `onBloqueoEscrito`), porque las reglas no me dejan leer la lista del otro:
 *    la lista de a quién has bloqueado es tuya y nadie puede enumerarla.
 *
 * ## Por qué es un Singleton con escuchas vivas
 *
 * El filtro se aplica en una docena larga de sitios. Si cada uno tuviera que leer la
 * lista, serían una docena de consultas por pantalla y, lo que es peor, una docena de
 * sitios donde olvidarse de esperar a que llegue. Con una escucha viva el conjunto ya
 * está en memoria cuando la pantalla lo pide, y una llamada a [bloquear] se refleja en
 * toda la app sin recargar nada.
 *
 * ⚠️ El conjunto empieza VACÍO mientras llega el primer snapshot. Eso quiere decir que
 * en el primer instante tras abrir la app puede colarse contenido de alguien bloqueado.
 * Se asume a propósito: la alternativa es bloquear el arranque de todas las pantallas
 * contra una lectura de red, y el servidor ya impide cualquier interacción. Es un
 * parpadeo, no un agujero.
 *
 * ## Por qué hay reintento, y por qué el parpadeo era un agujero sin él
 *
 * Firestore **termina** la suscripción cuando entrega un error. Antes, el `onError` solo
 * reportaba y hacía `return`: la escucha quedaba muerta y **nada** la revivía, porque a
 * [enganchar] solo lo llama el cambio de sesión, que ya había ocurrido. Y como [enganchar]
 * vacía los conjuntos ANTES de suscribirse, el resultado era que `ocultos` se quedaba vacío
 * **el resto de la sesión**: `sinBloqueados()` dejaba de filtrar y el contenido de la gente
 * bloqueada volvía a verse. Eso ya no es un parpadeo.
 *
 * Y no es hipotético. El rechazo pasa **en el instante del login**, porque la escucha se
 * suscribe antes de que el token de Firestore haya propagado y las reglas de estas dos
 * rutas son `allow read: if isOwner(userId)`. `NotificationRepository` documenta el mismo
 * caso, visto el 20 de noviembre de 2026 sobre `notifications/{uid}/items`, y allí se
 * arregló; aquí no se había arreglado. Lo delató un `PERMISSION_DENIED` de Crashlytics cuya
 * pila pasaba por `SyncEngine.handleRejectedListen`, que es una ESCUCHA rechazada y no una
 * lectura suelta.
 *
 * ⚠️ El reintento está **acotado** a propósito. Si la denegación fuera permanente —una regla
 * mal puesta, no la carrera del login— reintentar sin tope sería un bucle de
 * suscripción-rechazo contra Firestore, que cuesta dinero y llena Crashlytics. Agotado el
 * presupuesto se reporta y se para, que es exactamente el comportamiento de antes.
 *
 * Y el tope no se cumple solo: la primera versión lo tenía escrito y aun así giraba sin fin,
 * porque devolvía el presupuesto con cualquier snapshot y el de la caché llega siempre antes
 * del rechazo. El porqué, y los tests que lo fijan, en [PresupuestoDeReenganche].
 */
/**
 * El presupuesto de reenganches de las escuchas de bloqueo.
 *
 * Está fuera de [BloqueoRepository] a propósito, igual que `GuardiaDeAvisos` lo está de
 * `NotificationRepository`: así se puede probar **sin montar un Firestore**. Y hacía falta,
 * porque la primera versión de esta lógica repitió el mismo fallo que aquella arregló.
 *
 * **El fallo que arregla.** El presupuesto se devolvía en cuanto llegaba un snapshot, con el
 * razonamiento de que "un snapshot que llega es la única prueba de que esto funciona". Es
 * falso: la caché persistente está encendida (50 MB, ver `FirestoreCache`), así que al
 * engancharse el listener dispara **dos veces**, primero con la caché y después con el
 * servidor. El de la caché devolvía el presupuesto entero y el rechazo del servidor llegaba
 * después, así que la cuenta **nunca se agotaba**: reenganche, caché, rechazo, reenganche…
 * un bucle de suscripción-rechazo contra Firestore sin fin, que es justo lo que el tope
 * existía para impedir. `GuardiaDeAvisos` cuenta el mismo tropiezo con otras palabras: "el
 * flag se lo comía la llamada de la caché".
 *
 * **La regla correcta.** Solo un snapshot **del servidor** prueba que la suscripción está
 * viva, así que solo ese devuelve el presupuesto.
 */
internal class PresupuestoDeReenganche(
    private val esperasMs: LongArray = longArrayOf(500, 1_000, 2_000)
) {

    private var intentos = 0
    private var reintentoProgramado = false

    /** Cuántos reenganches caben. El tamaño de [esperasMs] **es** el tope. */
    val tope: Int get() = esperasMs.size

    /**
     * Se acaba de enganchar.
     *
     * @param esReintento `true` conserva lo ya gastado; `false` (sesión nueva) lo reinicia.
     */
    fun enganche(esReintento: Boolean) {
        if (!esReintento) intentos = 0
        reintentoProgramado = false
    }

    /** Ha llegado un snapshot. **Solo los del servidor** devuelven el presupuesto. */
    fun snapshot(vieneDeLaCache: Boolean) {
        if (!vieneDeLaCache) intentos = 0
    }

    /** Qué hacer ante el error de una escucha. */
    fun anteUnFallo(): Reaccion {
        // La escucha hermana ya programó el reintento que vale para las dos: fallan casi
        // siempre a la vez, porque comparten la causa.
        if (reintentoProgramado) return Reaccion.Nada
        if (intentos >= esperasMs.size) return Reaccion.Rendirse
        val ms = esperasMs[intentos]
        intentos++
        reintentoProgramado = true
        return Reaccion.Esperar(ms)
    }

    /** La espera terminó y se va a reenganchar de verdad. */
    fun esperaCumplida() {
        reintentoProgramado = false
    }

    sealed interface Reaccion {
        /** Nada que hacer: ya hay un reintento en camino. */
        data object Nada : Reaccion

        /** Reenganchar dentro de [ms]. */
        data class Esperar(val ms: Long) : Reaccion

        /** Presupuesto agotado: reportar y parar. */
        data object Rendirse : Reaccion
    }
}

@Singleton
class BloqueoRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {

    private val _ocultos = MutableStateFlow<Set<String>>(emptySet())

    /** Uids que no deben aparecer en ninguna pantalla. Unión de las dos direcciones. */
    val ocultos: StateFlow<Set<String>> = _ocultos.asStateFlow()

    /** A quién he bloqueado YO: lo único que se puede deshacer desde la app. */
    private val _bloqueadosPorMi = MutableStateFlow<Set<String>>(emptySet())
    val bloqueadosPorMi: StateFlow<Set<String>> = _bloqueadosPorMi.asStateFlow()

    private val porMi = MutableStateFlow<Set<String>>(emptySet())
    private val contraMi = MutableStateFlow<Set<String>>(emptySet())

    private var escuchas = mutableListOf<ListenerRegistration>()

    /**
     * Las esperas por defecto son cortas porque lo que se espera es que propague un token,
     * no que vuelva la red: medio segundo basta casi siempre y el total no llega a cuatro.
     */
    private val presupuesto = PresupuestoDeReenganche()

    /**
     * Todo lo de aquí abajo —y el estado de [presupuesto]— se toca **solo desde el hilo
     * principal**, y eso es lo que hace que no haga falta sincronizar nada:
     * `addAuthStateListener` entrega ahí, los callbacks de `addSnapshotListener` sin executor
     * también, y [ambito] es `Dispatchers.Main`. Si algún día alguno se mueve a otro hilo,
     * esto pasa a ser una carrera.
     */
    private var generacion = 0
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    init {
        // Al cambiar de cuenta hay que volver a empezar: las listas son de quien entra.
        // Sin esto, cerrar sesión dejaría los bloqueos del anterior aplicados al
        // siguiente, que es el fallo clásico de un singleton con datos de usuario.
        // `addAuthStateListener` ya dispara al registrarse, así que esto cubre también
        // el arranque: no hace falta una llamada suelta aquí.
        auth.addAuthStateListener { enganchar() }
    }

    /** @param reintento si viene de [falloDeEscucha]; si no, el presupuesto se reinicia. */
    private fun enganchar(reintento: Boolean = false) {
        presupuesto.enganche(esReintento = reintento)
        generacion++
        val miGeneracion = generacion

        escuchas.forEach { it.remove() }
        escuchas = mutableListOf()
        // ⚠️ En un reintento NO se vacían los conjuntos. Es el mismo usuario —la guarda de
        // generación lo garantiza: cualquier cambio de sesión invalida el reintento
        // pendiente— y tirar lo que ya se sabe reabriría el parpadeo sin filtro en CADA
        // intento. Vaciarlo también aquí convertía un parpadeo en cuatro.
        if (!reintento) {
            porMi.value = emptySet()
            contraMi.value = emptySet()
            recomputar()
        }

        val uid = auth.currentUser?.uid ?: return
        escuchas += firestore.collection("users").document(uid).collection("bloqueados")
            .addSnapshotListener { snap, e ->
                if (e != null) { falloDeEscucha(e, "bloqueo: escuchar bloqueados", miGeneracion); return@addSnapshotListener }
                if (snap == null) return@addSnapshotListener
                presupuesto.snapshot(snap.metadata.isFromCache)
                porMi.value = snap.documents.map { it.id }.toSet()
                recomputar()
            }
        escuchas += firestore.collection("users").document(uid).collection("bloqueadoPor")
            .addSnapshotListener { snap, e ->
                if (e != null) { falloDeEscucha(e, "bloqueo: escuchar bloqueadoPor", miGeneracion); return@addSnapshotListener }
                if (snap == null) return@addSnapshotListener
                presupuesto.snapshot(snap.metadata.isFromCache)
                contraMi.value = snap.documents.map { it.id }.toSet()
                recomputar()
            }
    }

    /**
     * Una escucha ha muerto: volver a engancharla, o rendirse y reportar.
     *
     * Las dos guardas del principio no son celo: **las dos escuchas fallan casi siempre a
     * la vez**, porque comparten la causa. Sin ellas, cada una programaría su propio
     * reintento y se gastaría el presupuesto al doble de velocidad, reenganchando dos veces
     * lo mismo.
     */
    private fun falloDeEscucha(e: Exception, donde: String, miGeneracion: Int) {
        // De un enganche ya sustituido (cambió la sesión, o ya hubo reintento). No interesa.
        if (miGeneracion != generacion) return

        when (val reaccion = presupuesto.anteUnFallo()) {
            PresupuestoDeReenganche.Reaccion.Nada -> return

            // Agotado el presupuesto. Ahora sí es un fallo de verdad y no la carrera del
            // login, así que se reporta: la etiqueta lo dice para poder distinguirlo en los
            // Registros del informe, porque Crashlytics agrupa por traza y la traza es la
            // misma. A partir de aquí el comportamiento es el de antes: la escucha queda
            // muerta hasta el siguiente cambio de sesión.
            PresupuestoDeReenganche.Reaccion.Rendirse ->
                Fallos.reportar(e, "$donde (tras ${presupuesto.tope} reintentos)")

            is PresupuestoDeReenganche.Reaccion.Esperar -> ambito.launch {
                delay(reaccion.ms)
                presupuesto.esperaCumplida()
                if (miGeneracion == generacion) enganchar(reintento = true)
            }
        }
    }

    private fun recomputar() {
        _bloqueadosPorMi.value = porMi.value
        _ocultos.value = porMi.value + contraMi.value
    }

    /** ¿Hay bloqueo con este usuario, en cualquier dirección? */
    fun estaOculto(uid: String): Boolean = uid.isNotBlank() && uid in _ocultos.value

    /**
     * Bloquear a alguien.
     *
     * Solo escribe el documento. Deshacer los seguimientos —los DOS, también el que esa
     * persona tiene hacia mí, que desde aquí no se puede borrar— y escribir el espejo
     * `bloqueadoPor` es cosa del trigger `onBloqueoEscrito`.
     */
    suspend fun bloquear(otroUid: String): Result<Unit> = try {
        val yo = auth.currentUser?.uid ?: error("sin sesión")
        require(otroUid.isNotBlank() && otroUid != yo) { "uid inválido" }
        firestore.collection("users").document(yo)
            .collection("bloqueados").document(otroUid)
            .set(mapOf("creadoEn" to System.currentTimeMillis())).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Fallos.reportar(e, "bloqueo: bloquear")
        Fallos.fallo(e)
    }

    /**
     * Desbloquear. No restaura los seguimientos que se deshicieron: volver a seguir es
     * una decisión, no algo que deba pasar solo.
     */
    suspend fun desbloquear(otroUid: String): Result<Unit> = try {
        val yo = auth.currentUser?.uid ?: error("sin sesión")
        firestore.collection("users").document(yo)
            .collection("bloqueados").document(otroUid).delete().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Fallos.reportar(e, "bloqueo: desbloquear")
        Fallos.fallo(e)
    }
}
