package com.app.foodranker.viewmodel

import com.app.foodranker.data.model.soloPublicos
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.foodranker.data.model.Plate
import com.app.foodranker.data.model.Rating
import com.app.foodranker.data.model.Venue
import com.app.foodranker.data.repository.VenueRepository
import com.app.foodranker.data.repository.VenueSuggestion
import com.app.foodranker.utils.Fallos
import com.app.foodranker.utils.GeoUtils
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.app.foodranker.R
import com.app.foodranker.data.model.sinBloqueados
import com.app.foodranker.data.repository.BloqueoRepository

/** Un local cercano ya en la app, con sus platos mejor puntuados. */
data class NearbyVenueDishes(
    val venue: Venue,
    val distanceMeters: Double,
    val dishes: List<Plate>
)

data class NearbyDishesUiState(
    val isLoading: Boolean = false,
    val results: List<NearbyVenueDishes> = emptyList(),
    val noLocationPermission: Boolean = false,
    val error: String? = null,
    // Fallback a Places, solo si el usuario lo pide (ver docs/HANDOFF.md sobre cuota).
    val isSearchingPlaces: Boolean = false,
    val placesSuggestions: List<VenueSuggestion> = emptyList(),
    val searchedPlaces: Boolean = false
)

/**
 * "Qué pido aquí": platos ya puntuados en la app cerca de tu posición real. Primero
 * consulta SOLO Firestore (gratis, sin tocar la cuota de Places): un filtro de rango en
 * `lat` acota candidatos baratos, y GeoUtils.haversineMeters calcula la distancia exacta en
 * cliente para filtrar y ordenar. Solo si no hay nada propio cerca se ofrece, a petición del
 * usuario, buscar locales por Places (searchNearby) — nunca automático.
 */
@HiltViewModel
class NearbyDishesViewModel @Inject constructor(
    private val bloqueos: BloqueoRepository,
    private val firestore: FirebaseFirestore,
    private val venueRepository: VenueRepository,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    companion object {
        private const val RADIUS_METERS = 1_600.0
        private const val PLACES_FALLBACK_RADIUS_METERS = 1_000.0
    }

    private val _uiState = MutableStateFlow(NearbyDishesUiState())
    val uiState: StateFlow<NearbyDishesUiState> = _uiState

    /**
     * El usuario ha dicho que no a la ubicación.
     *
     * Hace falta porque `noLocationPermission` solo se ponía DENTRO de `load()`, y al
     * denegar el permiso `load()` no llegaba a llamarse: el estado se quedaba como recién
     * creado y la pantalla enseñaba "no hay platos por aquí" sin haber consultado nada.
     */
    fun sinPermiso() {
        _uiState.value = NearbyDishesUiState(noLocationPermission = true)
    }

    fun load() {
        _uiState.value = NearbyDishesUiState(isLoading = true)
        viewModelScope.launch {
            val location = venueRepository.currentLocation()
            if (location == null) {
                _uiState.value = NearbyDishesUiState(noLocationPermission = true)
                return@launch
            }

            try {
                // Radio único desde que se retiró Premium (2026-11-22). Ampliarlo para
                // todos no cuesta nada: la consulta va contra `venues` en Firestore con
                // `limit(50)`, así que el número de lecturas no depende del radio.
                val radiusMeters = RADIUS_METERS
                val deltaLat = GeoUtils.metersToLatDegrees(radiusMeters)

                val venueSnap = firestore.collection("venues")
                    .whereGreaterThan("lat", location.latitude - deltaLat)
                    .whereLessThan("lat", location.latitude + deltaLat)
                    .limit(50)
                    .get().await()

                val nearby = venueSnap.documents
                    // bloqueo-ok: un local es un local, no lo publica nadie — lo resuelve
                    // la CF resolveVenue contra Places. Ver docs/VENUES.md.
                    .mapNotNull { it.toObject(Venue::class.java)?.copy(id = it.id) }
                    .map { venue ->
                        venue to GeoUtils.haversineMeters(location.latitude, location.longitude, venue.lat, venue.lng)
                    }
                    .filter { (_, distance) -> distance <= radiusMeters }
                    .sortedBy { (_, distance) -> distance }

                // Check-in: de los locales ya resueltos aquí, aquellos en los que se puede
                // AFIRMAR que el usuario está dentro. Sirve para verificar un voto que
                // escriba más tarde (ver VenueCheckInStore). No cuesta ninguna llamada
                // extra: la ubicación y los venues ya estaban pedidos.
                //
                // ⚠️ Antes bastaba `distancia <= 200 m` y no era suficiente, por dos motivos
                // que se tapaban el uno al otro:
                //
                //   - La lectura puede venir de la ubicación APROXIMADA, que desde Android 12
                //     el usuario puede conceder sola y que llega a errar kilómetros. Filtrar
                //     por 200 m sobre una posición con 2 km de error atribuye la visita a un
                //     restaurante en el que no ha estado nadie.
                //   - `currentLocation()` usa `lastLocation`, que puede devolver una posición
                //     CACHEADA de hace horas y de otro barrio.
                //
                // Para descubrir platos siguen valiendo las dos cosas —el radio de búsqueda
                // son kilómetros— así que la lista de arriba no se toca. Lo que se endurece
                // es solo afirmar dónde estuvo alguien. Ver GeoUtils.visitaFiable.
                val antiguedadMs = System.currentTimeMillis() - location.time
                venueRepository.recordVenueCheckIns(
                    nearby.filter { (_, distance) ->
                        GeoUtils.visitaFiable(
                            distanciaMetros = distance,
                            precisionMetros = location.accuracy,
                            antiguedadMs = antiguedadMs,
                            radioMetros = Rating.VENUE_RADIUS_METERS
                        )
                    }.map { (venue, _) -> venue.id }
                )

                if (nearby.isEmpty()) {
                    _uiState.value = NearbyDishesUiState(results = emptyList())
                    return@launch
                }

                val venueIds = nearby.map { (venue, _) -> venue.id }.take(30)
                val platesSnap = firestore.collection("plates")
                    .whereIn("venueId", venueIds)
                    .get().await()
                val platesByVenue = platesSnap.documents
                    .mapNotNull { it.toObject(Plate::class.java)?.copy(id = it.id) }
                    .soloPublicos()
                    .sinBloqueados(bloqueos.ocultos.value)
                    .groupBy { it.venueId }

                val results = nearby.mapNotNull { (venue, distance) ->
                    val dishes = platesByVenue[venue.id]?.sortedByDescending { it.rankingScore } ?: return@mapNotNull null
                    if (dishes.isEmpty()) return@mapNotNull null
                    NearbyVenueDishes(venue = venue, distanceMeters = distance, dishes = dishes)
                }

                _uiState.value = NearbyDishesUiState(results = results)
            } catch (e: Exception) {
                Fallos.reportar(e, "cerca: cargar platos")
                _uiState.value = NearbyDishesUiState(error = com.app.foodranker.utils.ErrorMapper.toUserMessage(e))
            }
        }
    }

    /** Fallback explícito a Places, solo si el usuario lo pide tras no encontrar nada propio. */
    fun searchNearbyViaPlaces() {
        _uiState.value = _uiState.value.copy(isSearchingPlaces = true)
        viewModelScope.launch {
            venueRepository.nearbyVenues(radiusMeters = PLACES_FALLBACK_RADIUS_METERS)
                .onSuccess { suggestions ->
                    _uiState.value = _uiState.value.copy(
                        isSearchingPlaces = false,
                        placesSuggestions = suggestions,
                        searchedPlaces = true
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(
                        isSearchingPlaces = false,
                        searchedPlaces = true,
                        error = appContext.getString(R.string.vm_venues_nearby_fail)
                    )
                }
        }
    }
}
