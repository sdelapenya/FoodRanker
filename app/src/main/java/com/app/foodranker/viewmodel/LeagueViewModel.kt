package com.app.foodranker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.app.foodranker.data.model.LeagueEntry
import com.app.foodranker.utils.ErrorMapper
import com.app.foodranker.utils.Fallos
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import javax.inject.Inject

data class LeagueUiState(
    val entries: List<LeagueEntry> = emptyList(),
    val currentUserEntry: LeagueEntry? = null,
    val currentUserRank: Int = 0,
    // true cuando el usuario no aparece en el top cargado (limit 20)
    val userOutsideTop: Boolean = false,
    val city: String = "",
    /** La liga es una sola para todos, no por ciudad. Lo decide el servidor (LEAGUE_SCOPE). */
    val isGlobalLeague: Boolean = false,
    // Arranca con la semana calculada aqui, no vacia. El titulo de la cabecera lleva el
    // " · " DENTRO del propio string (lg_title_city / lg_title_global), asi que con
    // weekKey vacia la pantalla pone "Liga Local ·" con el separador colgando y nada
    // detras. Y no es un parpadeo: el catch de load() hace copy() sin tocar weekKey, y la
    // cabecera se pinta ANTES del return de la rama loadFailed, asi que si falla la carga
    // ese titulo roto se queda fijo encima del mensaje de error.
    //
    // currentWeekKey() se escribio para esto -- lo dice su comentario -- y no la llamaba
    // nadie. El valor real lo sobrescribe el servidor en cuanto responde getLeagueId; este
    // solo tapa el hueco de antes. Los dos calculan la misma semana ISO en UTC.
    val weekKey: String = LeagueViewModel.currentWeekKey(),
    val isLoading: Boolean = false,
    val error: String? = null,
    // Distingue "no tienes ciudad" de "la carga falló": sin esto, cualquier error deja
    // city vacío y la pantalla acusa al usuario de no tener ciudad aunque la tenga.
    // `error` no sirve para eso porque se limpia en cuanto el snackbar lo muestra.
    val loadFailed: Boolean = false
)

@HiltViewModel
class LeagueViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions
) : ViewModel() {

    private val _uiState = MutableStateFlow(LeagueUiState())
    val uiState: StateFlow<LeagueUiState> = _uiState

    val currentUserId: String get() = auth.currentUser?.uid ?: ""

    fun load() {
        val userId = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, loadFailed = false)
            try {
                val userSnap = firestore.collection("users").document(userId).get().await()
                val city = userSnap.getString("city") ?: ""

                // Ya no se corta por no tener ciudad: el ámbito lo decide el servidor
                // (LEAGUE_SCOPE). Mientras la liga sea global participa todo el mundo, y si
                // algún día vuelve a ser por ciudad, el servidor responde con el error.
                // El leagueId lo calcula siempre él: evita que Kotlin y Cloud Functions
                // reimplementen la misma lógica y diverjan (causa del bug de "liga vacía").
                val result = functions.getHttpsCallable("getLeagueId")
                    .call(mapOf("city" to city))
                    .await()
                @Suppress("UNCHECKED_CAST")
                val data = result.data as Map<String, Any>
                val leagueId = data["leagueId"] as String
                val weekKey = data["weekKey"] as String
                val isGlobal = (data["scope"] as? String) == "global"

                val snap = firestore.collection("leagues")
                    .document(leagueId)
                    .collection("entries")
                    .orderBy("xp", Query.Direction.DESCENDING)
                    .limit(20)
                    .get().await()

                // bloqueo-ok: la liga va entera a propósito. LeagueScreen pinta el puesto
                // con index + 1, así que quitar una fila renumeraría a los de abajo y dos
                // usuarios verían clasificaciones distintas. Ver el KDoc de Bloqueo.kt.
                val entries = snap.documents.mapNotNull { it.toObject(LeagueEntry::class.java) }
                val rankIndex = entries.indexOfFirst { it.userId == userId }
                val userRank = if (rankIndex >= 0) rankIndex + 1 else 0
                val userEntry = entries.firstOrNull { it.userId == userId }

                _uiState.value = _uiState.value.copy(
                    entries = entries,
                    currentUserEntry = userEntry,
                    currentUserRank = userRank,
                    userOutsideTop = userEntry == null && entries.isNotEmpty(),
                    city = city,
                    isGlobalLeague = isGlobal,
                    weekKey = weekKey,
                    isLoading = false
                )
            } catch (e: Exception) {
                Fallos.reportar(e, "liga: cargar")
                // Sin este log, cualquier fallo aquí sale como "Algo salió mal" y además
                // deja city vacío, así que la pantalla dice "añade tu ciudad" aunque la
                // tengas: dos síntomas que despistan sobre la causa real.
                android.util.Log.w("LeagueVM", "load() falló", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = ErrorMapper.toUserMessage(e),
                    loadFailed = true
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    companion object {
        /**
         * Solo para mostrar la semana en la pantalla "añade tu ciudad" (sin liga
         * todavía que consultar). El leagueId real siempre lo calcula el servidor
         * vía la CF getLeagueId — ver [load].
         *
         * ⚠️ Tiene que dar **exactamente lo mismo** que `currentWeekKey()` de
         * `functions/`, que calcula la semana ISO con el truco del jueves sobre la hora
         * del proceso (UTC en Cloud Functions). Si los dos se separan aunque sea un día,
         * la pantalla dice una semana y el servidor reparte el XP en otra.
         *
         * El parámetro existe **solo para poder probarlo**: sin él habría que creerse el
         * cálculo, porque `Calendar.getInstance()` siempre es "ahora".
         */
        @JvmOverloads
        fun currentWeekKey(ahora: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), java.util.Locale.GERMANY)
            cal.timeInMillis = ahora
            val year = cal.getWeekYear()
            val week = cal.get(Calendar.WEEK_OF_YEAR)
            return "$year-W${week.toString().padStart(2, '0')}"
        }

        /**
         * Lo que falta para el lunes a las 00:00 UTC, que es cuando se cierra la liga.
         *
         * Nunca devuelve 0 con un reloj sano: `daysUntil` es como mínimo 1, así que el
         * objetivo siempre es una medianoche futura. El `maxOf` es un seguro por si el
         * reloj del móvil da un salto hacia delante. Aun devolviendo 0 el reloj de la
         * pantalla no se dispararía: su bucle **espera antes** de recalcular, mínimo un
         * segundo.
         *
         * El parámetro existe solo para poder probarlo, igual que en [currentWeekKey].
         */
        @JvmOverloads
        fun millisUntilNextMonday(ahora: Long = System.currentTimeMillis()): Long {
            // UTC obligatorio: debe ser coherente con currentWeekKey(), que también usa UTC.
            val utc = java.util.TimeZone.getTimeZone("UTC")
            val now = Calendar.getInstance(utc).apply { timeInMillis = ahora }
            val next = Calendar.getInstance(utc).apply {
                timeInMillis = ahora
                val today = get(Calendar.DAY_OF_WEEK)
                val daysUntil = ((Calendar.MONDAY - today + 7) % 7).let { if (it == 0) 7 else it }
                add(Calendar.DAY_OF_YEAR, daysUntil)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return maxOf(0L, next.timeInMillis - now.timeInMillis)
        }
    }
}
