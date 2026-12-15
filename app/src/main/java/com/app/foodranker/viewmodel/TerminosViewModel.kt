package com.app.foodranker.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.foodranker.R
import com.app.foodranker.data.model.Terminos
import com.app.foodranker.data.model.User
import com.app.foodranker.utils.Fallos
import com.app.foodranker.utils.InputLimits
import com.app.foodranker.utils.InputLimits.sanitized
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Lee y escribe la aceptación de los términos. Ver [Terminos] para el porqué del diseño.
 *
 * ⚠️ **Una lectura que falle NO debe dejar a nadie fuera de la app.** Si Firestore no
 * contesta —sin red, en un avión, con el servicio caído— lo que NO se puede hacer es
 * plantar una pantalla de términos que tampoco se va a poder guardar: eso convierte un
 * fallo de red en una app inservible. Ante la duda se deja pasar, y se vuelve a preguntar
 * la próxima vez. El coste de dejar pasar una sesión es cero; el de bloquear la app a
 * quien no tiene cobertura, no.
 *
 * ## Por qué aquí se puede dar por hecho que `users/{uid}` existe
 *
 * Porque **entrar sin ficha no es posible**: `AuthRepository.completeSignIn` y
 * `signUpWithEmail` llaman a `syncUserDocument` *dentro de su propio `try`*, así que si la
 * escritura de la ficha falla, el login entero devuelve `Result.failure` y nunca se llega a
 * `onNavigateToHome`, que es donde `MainActivity` pregunta por los términos. Cuando esta
 * clase se ejecuta, o hay ficha o no hay sesión.
 *
 * Queda escrito porque **no se ve leyendo este fichero**, y dar por supuesto lo contrario
 * lleva a diagnósticos falsos: la creación de la ficha está en una variable intermedia
 * (`val userRef = ...; userRef.set(...)`), de modo que buscarla por el nombre de la
 * colección no la encuentra.
 *
 * Aun así `aceptar()` lleva un seguro contra `NOT_FOUND`. No arregla ningún fallo vivo: es
 * por la clase de avería que sería si la premisa de arriba dejase de cumplirse algún día.
 * Quien llegase a esta pantalla sin ficha quedaría **encerrado de forma permanente** —el
 * `update` fallaría siempre y la única salida sería cerrar sesión— y la comprobación está
 * puesta a propósito tanto en el arranque como en el login para que no se pueda esquivar
 * saliendo y volviendo a entrar.
 */
@HiltViewModel
class TerminosViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    /** null mientras no se sabe; luego true/false. */
    private val _aceptado = MutableStateFlow<Boolean?>(null)
    val aceptado: StateFlow<Boolean?> = _aceptado

    private val _guardando = MutableStateFlow(false)
    val guardando: StateFlow<Boolean> = _guardando

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    /**
     * ¿Hay que enseñarle la pantalla de términos?
     *
     * Suspende porque la respuesta decide a qué pantalla va el arranque, y adivinarla
     * produciría un parpadeo: se vería el feed un instante antes de taparlo.
     */
    suspend fun debeAceptar(): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            val snap = firestore.collection("users").document(uid).get().await()
            Terminos.debeAceptar(snap.getString(Terminos.CAMPO_VERSION))
        } catch (e: Exception) {
            // Ver el aviso de la cabecera: ante la duda, se deja pasar.
            Fallos.reportar(e, "términos: leer aceptación")
            false
        }
    }

    /**
     * Guarda la aceptación. [alTerminar] solo se llama si se escribió de verdad.
     *
     * ⚠️ La fecha va con el reloj del móvil y no con `serverTimestamp()` porque todas las
     * fechas del proyecto son `Long` en milisegundos. Lo que impide falsearla es la regla
     * de Firestore, que exige que el valor esté a menos de un minuto de `request.time`:
     * un reloj muy desajustado hará fallar la escritura, y eso es correcto — mejor eso que
     * una constancia con fecha inventada.
     */
    fun aceptar(alTerminar: () -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        if (_guardando.value) return
        _guardando.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                val ref = firestore.collection("users").document(uid)
                try {
                    ref.update(camposDeAceptacion()).await()
                } catch (e: FirebaseFirestoreException) {
                    // ⚠️ La condición NO mira el código de error, y es a propósito.
                    //
                    // Las reglas se evalúan ANTES que la precondición de existencia, así
                    // que un `update` sobre una ficha que no está no llega como NOT_FOUND:
                    // llega como PERMISSION_DENIED, porque `resource.data` es null y la
                    // regla de `update` no puede evaluarse. Comprobado contra el
                    // `firestore.rules` de verdad en el emulador: 403, no 404. (Con el
                    // Admin SDK sí sale NOT_FOUND, porque se salta las reglas — medirlo
                    // ahí y creerse el código habría dejado este seguro muerto.)
                    //
                    // Preguntar si la ficha existe es la pregunta de verdad, y además
                    // evita confundir esto con una denegación legítima: si la ficha está,
                    // el error es otra cosa y se propaga tal cual.
                    if (ref.get().await().exists()) throw e
                    // Seguro, no arreglo de un fallo vivo: hoy no se puede llegar aquí.
                    // Ver la nota de la cabecera de la clase.
                    Fallos.reportar(e, "términos: no había ficha de usuario, se crea")
                    ref.set(fichaDeRespaldo(uid)).await()
                    ref.update(camposDeAceptacion()).await()
                }
                _aceptado.value = true
                alTerminar()
            } catch (e: Exception) {
                Fallos.reportar(e, "términos: guardar aceptación")
                _error.value = com.app.foodranker.utils.ErrorMapper.toUserMessage(e)
            } finally {
                _guardando.value = false
            }
        }
    }

    /**
     * La fecha se calcula en cada intento, no una vez. La regla de Firestore exige que esté
     * a menos de un minuto de `request.time`, y entre la creación de la ficha y el segundo
     * intento hay dos viajes de red: reutilizar una fecha vieja es pedir que el seguro falle
     * justo cuando hace falta.
     */
    private fun camposDeAceptacion() = mapOf(
        Terminos.CAMPO_VERSION to Terminos.VERSION_ACTUAL,
        Terminos.CAMPO_FECHA to System.currentTimeMillis()
    )

    /**
     * Ficha mínima para quien llegase aquí sin ella. **No duplica el alta**: no toca Auth,
     * no refresca nada y solo se ejecuta cuando se ha comprobado que la ficha NO existe.
     * ⚠️ NO se dispara por un `NOT_FOUND`: desde el cliente ese caso llega como
     * `PERMISSION_DENIED`. Está explicado en la llamada, en `aceptar()`. La de verdad la escribe
     * `AuthRepository.syncUserDocument`, que es quien tiene los datos crudos del proveedor.
     *
     * Va con los términos **vacíos** a propósito: la regla `allow create` de `users` los
     * exige así, y la aceptación se escribe después con un `update`. Por eso son dos
     * escrituras y no una.
     */
    private fun fichaDeRespaldo(uid: String): User {
        val nombre = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.user_fallback_name))
            .sanitized(InputLimits.USER_NAME)
        return User(
            id = uid,
            name = nombre,
            // F13: `nameLower` va SIEMPRE pegado a `name`, aqui tambien. El default del
            // modelo es "" y la regla `allow create` no lo valida contra `name.lower()`,
            // asi que una ficha escrita sin el se crea tan campante y queda invisible
            // para la busqueda de personas, que consulta por este campo y no por `name`.
            nameLower = nombre.lowercase(),
            photoUrl = auth.currentUser?.photoUrl?.toString().orEmpty(),
            createdAt = System.currentTimeMillis()
        )
    }
}
