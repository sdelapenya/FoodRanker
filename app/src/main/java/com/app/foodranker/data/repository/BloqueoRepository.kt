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
 */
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
     * Esperas entre reintentos, en milisegundos. Su tamaño **es** el presupuesto: así no
     * pueden descuadrarse una constante de tope y una lista de esperas.
     *
     * Son cortas porque lo que se espera es que propague un token, no que vuelva la red:
     * medio segundo basta casi siempre y el total no llega a cuatro.
     */
    private val esperasMs = longArrayOf(500, 1_000, 2_000)

    /**
     * Todo lo de aquí abajo se toca **solo desde el hilo principal**, y eso es lo que hace
     * que no haga falta sincronizar nada: `addAuthStateListener` entrega ahí, los callbacks
     * de `addSnapshotListener` sin executor también, y [ambito] es `Dispatchers.Main`. Si
     * algún día alguno se mueve a otro hilo, estos cuatro campos pasan a ser una carrera.
     */
    private var generacion = 0
    private var intentos = 0
    private var reintentoProgramado = false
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
        if (!reintento) intentos = 0
        reintentoProgramado = false
        generacion++
        val miGeneracion = generacion

        escuchas.forEach { it.remove() }
        escuchas = mutableListOf()
        porMi.value = emptySet()
        contraMi.value = emptySet()
        recomputar()

        val uid = auth.currentUser?.uid ?: return
        escuchas += firestore.collection("users").document(uid).collection("bloqueados")
            .addSnapshotListener { snap, e ->
                if (e != null) { falloDeEscucha(e, "bloqueo: escuchar bloqueados", miGeneracion); return@addSnapshotListener }
                // Un snapshot que llega es la única prueba de que esto funciona: ahí se
                // devuelve el presupuesto, y no al enganchar, que es solo intentarlo.
                intentos = 0
                porMi.value = snap?.documents?.map { it.id }?.toSet() ?: emptySet()
                recomputar()
            }
        escuchas += firestore.collection("users").document(uid).collection("bloqueadoPor")
            .addSnapshotListener { snap, e ->
                if (e != null) { falloDeEscucha(e, "bloqueo: escuchar bloqueadoPor", miGeneracion); return@addSnapshotListener }
                intentos = 0
                contraMi.value = snap?.documents?.map { it.id }?.toSet() ?: emptySet()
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
        // La escucha hermana ya programó el reintento que nos vale a las dos.
        if (reintentoProgramado) return

        if (intentos >= esperasMs.size) {
            // Agotado el presupuesto. Ahora sí es un fallo de verdad y no la carrera del
            // login, así que se reporta: la etiqueta lo dice para poder distinguirlo en los
            // Registros del informe, porque Crashlytics agrupa por traza y la traza es la
            // misma. A partir de aquí el comportamiento es el de antes: la escucha queda
            // muerta hasta el siguiente cambio de sesión.
            Fallos.reportar(e, "$donde (tras ${esperasMs.size} reintentos)")
            return
        }

        val espera = esperasMs[intentos]
        intentos++
        reintentoProgramado = true
        ambito.launch {
            delay(espera)
            reintentoProgramado = false
            if (miGeneracion == generacion) enganchar(reintento = true)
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
