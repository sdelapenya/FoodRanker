package com.app.foodranker.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import androidx.core.content.ContextCompat
import com.app.foodranker.data.model.Rating
import com.app.foodranker.data.model.Venue
import com.app.foodranker.utils.GeoUtils
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import com.google.firebase.functions.FirebaseFunctions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Candidato de local, antes de resolverse contra la CF. */
data class VenueSuggestion(
    val placeId: String,
    val name: String,
    val address: String
)

/**
 * Búsqueda de locales (Places, desde el cliente) y resolución del local canónico
 * (Cloud Function `resolveVenue`, en servidor).
 *
 * El reparto es deliberado: Places desde el cliente solo devuelve *candidatos*
 * (place_id + nombre). Los datos que acaban guardados en `venues` los escribe la CF
 * con una clave de servidor, porque ese documento lo ven todos los usuarios.
 * Ver docs/VENUES.md.
 */
@Singleton
class VenueRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val placesClient: PlacesClient,
    private val functions: FirebaseFunctions,
    private val checkInStore: com.app.foodranker.utils.VenueCheckInStore
) {

    private val fields = listOf(Place.Field.ID, Place.Field.NAME, Place.Field.ADDRESS)

    /**
     * Locales alrededor del usuario. Requiere permiso de localización ya concedido —
     * quien llama debe comprobarlo.
     *
     * Usa `searchNearby` (Places API New) y no `findCurrentPlace`: este último es de
     * la superficie legacy y falla con "9011: You're calling a legacy API" en
     * proyectos que solo tienen habilitada la API nueva, que es lo que Google
     * habilita hoy. Por eso hay que obtener las coordenadas aparte.
     */
    @SuppressLint("MissingPermission")
    suspend fun nearbyVenues(radiusMeters: Double = SEARCH_RADIUS_METERS): Result<List<VenueSuggestion>> = runCatching {
        // ⚠️ El tope de tiempo NO es una precaución teórica: sin red el `Task` de Places
        // nunca completa. Reproducido en el banco con el modo avión puesto — a los 200
        // segundos la llamada seguía viva, sin error y sin resultado, así que quien
        // llamaba se quedaba esperando para siempre: el indicador girando y ninguna
        // forma de reintentar salvo salir de la pantalla. El SDK reintenta la resolución
        // de DNS por su cuenta y no se rinde. Sin este tope, el `onFailure` de abajo
        // —y el arreglo de `searchedPlaces` que depende de él— no llegan a ejecutarse.
        withTimeoutOrNull(BUSQUEDA_TIMEOUT_MS) {
            val location = currentLocation() ?: error("sin ubicación disponible")
            val circle = CircularBounds.newInstance(
                LatLng(location.latitude, location.longitude),
                radiusMeters
            )
            val response = placesClient.searchNearby(
                SearchNearbyRequest.builder(circle, fields)
                    .setIncludedPrimaryTypes(RESTAURANT_TYPES)
                    .setMaxResultCount(10)
                    .build()
            ).await()
            response.places.mapNotNull { it.toSuggestion() }
        } ?: error("Places no respondió en ${BUSQUEDA_TIMEOUT_MS / 1000} s")
    }.onFailure { Log.w(TAG, "nearbyVenues falló: ${it.message}") }

    /** Ubicación GPS actual, o null si no hay permiso/señal. Pública: la reutiliza
     * cualquier pantalla que necesite la posición real del usuario (ver NearbyDishesViewModel). */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)
        // lastLocation es instantáneo cuando hay una posición reciente en caché; si no
        // hay ninguna (GPS recién encendido) se pide una lectura fresca.
        return try {
            client.lastLocation.await()
                ?: client.getCurrentLocation(
                    CurrentLocationRequest.Builder()
                        .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                        .build(),
                    null
                ).await()
        } catch (e: Exception) {
            // La cancelación no es "no se pudo obtener la ubicación": es que el usuario se
            // ha ido de la pantalla. Devolver `null` aquí hace que quien llamó siga
            // adelante sin ubicación, buscando locales para nadie. Se relanza.
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "No se pudo obtener la ubicación: ${e.message}")
            null
        }
    }

    /**
     * ¿El voto se puede dar por emitido en el local? Se usa solo para el distintivo
     * "📍 en el local": **nunca bloquea ni pondera nada** (ver docs/RATINGS.md §1.1).
     *
     * Vale por dos vías, en este orden:
     *  1. Un **check-in reciente** por ese local (24 h) — cubre a quien valora al salir o ya
     *     en casa, que es el caso normal. Se resuelve sin encender el GPS.
     *  2. Estar allí **ahora mismo**, dentro de [Rating.VENUE_RADIUS_METERS].
     *
     * Deliberadamente **no pide el permiso**: sin él devuelve false y la valoración sale sin
     * verificar. Pedirlo justo al valorar metería fricción en la acción más valiosa de la app.
     */
    suspend fun isAtVenue(venueId: String?, lat: Double?, lng: Double?): Boolean {
        if (checkInStore.wasRecentlyAt(venueId)) return true
        if (lat == null || lng == null) return false
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        val location = currentLocation() ?: return false
        // Mismo listón que el check-in: tener el permiso preciso NO significa que ESTA
        // lectura lo sea. `currentLocation()` puede devolver una posición de la caché del
        // sistema, tomada hace horas o resuelta por red con cientos de metros de error.
        // Comparar solo la distancia daba el distintivo por una lectura que no lo sostiene.
        return GeoUtils.visitaFiable(
            distanciaMetros = GeoUtils.haversineMeters(location.latitude, location.longitude, lat, lng),
            precisionMetros = location.accuracy,
            antiguedadMs = System.currentTimeMillis() - location.time,
            radioMetros = Rating.VENUE_RADIUS_METERS
        )
    }

    /** Anota un paso por estos locales. Lo llama "Qué pido aquí" con lo que ya ha resuelto. */
    fun recordVenueCheckIns(venueIds: List<String>) = checkInStore.record(venueIds)

    /** Búsqueda por texto, para quien no da permiso de ubicación o publica más tarde. */
    suspend fun searchVenues(query: String): Result<List<VenueSuggestion>> {
        if (query.isBlank()) return Result.success(emptyList())
        return runCatching {
            // Mismo tope y mismo motivo que en `nearbyVenues`: es la misma llamada al
            // mismo SDK, y sin red se queda colgada igual.
            withTimeoutOrNull(BUSQUEDA_TIMEOUT_MS) {
                val response = placesClient
                    .searchByText(SearchByTextRequest.builder(query, fields).setMaxResultCount(10).build())
                    .await()
                response.places.mapNotNull { it.toSuggestion() }
            } ?: error("Places no respondió en ${BUSQUEDA_TIMEOUT_MS / 1000} s")
        }.onFailure { Log.w(TAG, "searchVenues falló: ${it.message}") }
    }

    /**
     * Da de alta el local canónico y lo devuelve. Idempotente: si el venue ya existe
     * la CF lo devuelve sin volver a consultar Places.
     */
    suspend fun resolveVenue(placeId: String): Result<Venue> = runCatching {
        val result = functions
            .getHttpsCallable("resolveVenue")
            // Se manda el idioma del móvil: el local se da de alta en él y queda así para
            // todo el mundo, porque el documento es único y compartido. Quien publica un
            // sitio casi siempre es de allí, así que cada local acaba en su propio idioma.
            .call(mapOf(
                "placeId" to placeId,
                "languageCode" to java.util.Locale.getDefault().language,
            ))
            .await()

        @Suppress("UNCHECKED_CAST")
        val data = result.data as? Map<String, Any>
            ?: error("respuesta vacía de resolveVenue")
        @Suppress("UNCHECKED_CAST")
        val v = data["venue"] as? Map<String, Any>
            ?: error("resolveVenue no devolvió venue")

        Venue(
            id = v["id"] as? String ?: placeId,
            name = v["name"] as? String ?: "",
            address = v["address"] as? String ?: "",
            city = v["city"] as? String ?: "",
            cityNormalized = v["cityNormalized"] as? String ?: "",
            country = v["country"] as? String ?: "",
            lat = (v["lat"] as? Number)?.toDouble() ?: 0.0,
            lng = (v["lng"] as? Number)?.toDouble() ?: 0.0,
            plateCount = (v["plateCount"] as? Number)?.toInt() ?: 0,
            createdAt = (v["createdAt"] as? Number)?.toLong() ?: 0L
        )
    }.onFailure { Log.w(TAG, "resolveVenue falló: ${it.message}") }

    private fun Place.toSuggestion(): VenueSuggestion? {
        val pid = id ?: return null
        return VenueSuggestion(
            placeId = pid,
            name = name ?: "",
            address = address ?: ""
        )
    }

    private companion object {
        const val TAG = "VenueRepository"
        /** 150 m: quien fotografía un plato está dentro del local, no a un barrio. */
        const val SEARCH_RADIUS_METERS = 150.0
        /**
         * 15 s de tope para toda la búsqueda (ubicación + Places). Una respuesta buena
         * tarda 1-3 s; 15 da margen de sobra a una red lenta y aun así corta mucho antes
         * de que nadie siga mirando el indicador. Vale `withTimeoutOrNull` y no
         * `withTimeout` a propósito: este último lanza `TimeoutCancellationException`,
         * que es una `CancellationException`, y el `runCatching` de fuera la confundiría
         * con que el usuario se ha ido de la pantalla.
         */
        const val BUSQUEDA_TIMEOUT_MS = 15_000L
        /** Solo sitios donde se come, para no ofrecer farmacias ni cajeros. */
        val RESTAURANT_TYPES = listOf("restaurant", "cafe", "bar", "bakery", "meal_takeaway")
    }
}
