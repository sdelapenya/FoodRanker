package com.app.foodranker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.foodranker.data.model.Terminos
import com.app.foodranker.utils.Fallos
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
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
 */
@HiltViewModel
class TerminosViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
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
                firestore.collection("users").document(uid).update(
                    mapOf(
                        Terminos.CAMPO_VERSION to Terminos.VERSION_ACTUAL,
                        Terminos.CAMPO_FECHA to System.currentTimeMillis()
                    )
                ).await()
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
}
