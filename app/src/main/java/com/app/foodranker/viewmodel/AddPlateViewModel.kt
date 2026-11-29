package com.app.foodranker.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.foodranker.data.model.Venue
import com.app.foodranker.data.repository.VenueRepository
import com.app.foodranker.data.repository.VenueSuggestion
import com.app.foodranker.utils.Fallos
import com.app.foodranker.utils.plateDocId
import com.app.foodranker.utils.toDishSlug
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.app.foodranker.data.model.Plate
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.data.model.Rating
import com.app.foodranker.utils.CloudinaryManager
import com.app.foodranker.utils.FoodImageValidator
import com.app.foodranker.utils.InputLimits
import com.app.foodranker.utils.InputLimits.sanitized
import com.app.foodranker.utils.RemoteConfigManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.app.foodranker.R

sealed class AddPlateState {
    object Idle    : AddPlateState()
    // uploadProgress: 0-100 (-1 = indeterminado / preparando)
    data class Loading(val uploadProgress: Int = -1) : AddPlateState()
    object Success : AddPlateState()
    data class Error(val message: String) : AddPlateState()
    /**
     * El plato ya existe en ese local. No es un fallo: es el caso que hace converger
     * los rankings — en vez de crear un duplicado, se manda a valorar el que ya hay.
     */
    data class AlreadyExists(val plateId: String, val plateName: String) : AddPlateState()
}

@HiltViewModel
class AddPlateViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions,
    private val venueRepository: VenueRepository,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    private val _state = MutableStateFlow<AddPlateState>(AddPlateState.Idle)
    val state: StateFlow<AddPlateState> = _state

    // auth.currentUser?.displayName no es de fiar tras el login por navegador (ver
    // AuthRepository.signInWithGoogle) — Firestore users/{uid}.name es la fuente de verdad
    // ya corregida en el login. Sin esto, publicar un plato con displayName vacío deja
    // addedByUserName = "Usuario" para siempre (visto en producción en comentarios/valoraciones
    // con el mismo fallo, ver PlateDetailViewModel.resolveCurrentUserNameAndPhoto).
    private suspend fun resolveCurrentUserNameAndPhoto(): Pair<String, String> {
        val user = auth.currentUser
        val fallbackPhoto = user?.photoUrl?.toString() ?: ""
        return try {
            val snap = firestore.collection("users").document(user?.uid ?: "").get().await()
            val name = snap.getString("name")?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.user_fallback_name)
            val photo = snap.getString("photoUrl")?.takeIf { it.isNotBlank() } ?: fallbackPhoto
            name.sanitized(InputLimits.USER_NAME) to photo
        } catch (e: Exception) {
            Fallos.reportar(e, "añadir: nombre y foto del autor")
            (user?.displayName?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.user_fallback_name)).sanitized(InputLimits.USER_NAME) to fallbackPhoto
        }
    }

    // ── Estado del formulario (persiste al navegar hacia atrás) ───────────────
    var formName by mutableStateOf("")
    var formDescription by mutableStateOf("")
    var formCategory by mutableStateOf(PlateCategory.OTHER)
    // Restaurante, ciudad y país ya no se teclean: salen del local resuelto
    // (formVenue), que es la identidad canónica. Ver docs/VENUES.md.
    var formFlavorScore by mutableFloatStateOf(7f)
    var formPresentationScore by mutableFloatStateOf(7f)
    var formSatisfactionScore by mutableFloatStateOf(7f)
    var formWouldOrderAgain by mutableStateOf<Boolean?>(null)
    /** Texto en euros tal cual lo teclea el usuario; se convierte a céntimos al publicar. */
    var formPriceText by mutableStateOf("")
    var formComment by mutableStateOf("")
    var formImageUri by mutableStateOf<Uri?>(null)
    var formImageValidating by mutableStateOf(false)
    var formImageValidationError by mutableStateOf<String?>(null)
    var formCurrentStep by mutableIntStateOf(1)

    // ── Local (identidad canónica) — ver docs/VENUES.md ───────────────────────
    /** Local ya resuelto contra la CF. Sin esto no se puede publicar. */
    var formVenue by mutableStateOf<Venue?>(null)
        private set
    var venueSuggestions by mutableStateOf<List<VenueSuggestion>>(emptyList())
        private set
    var isLoadingVenues by mutableStateOf(false)
        private set
    var venueError by mutableStateOf<String?>(null)
        private set
    /** Platos ya registrados en el local elegido, para no crear duplicados. */
    var venueDishes by mutableStateOf<List<Plate>>(emptyList())
        private set
    var isLoadingVenueDishes by mutableStateOf(false)
        private set

    fun loadNearbyVenues() {
        isLoadingVenues = true
        venueError = null
        viewModelScope.launch {
            venueRepository.nearbyVenues()
                .onSuccess { venueSuggestions = it }
                .onFailure { venueError = appContext.getString(R.string.vm_venues_nearby_fail) }
            isLoadingVenues = false
        }
    }

    fun searchVenues(query: String) {
        isLoadingVenues = true
        venueError = null
        viewModelScope.launch {
            venueRepository.searchVenues(query)
                .onSuccess { venueSuggestions = it }
                .onFailure { venueError = appContext.getString(R.string.vm_venue_search_fail) }
            isLoadingVenues = false
        }
    }

    /** Resuelve el local canónico y carga los platos que ya tiene registrados. */
    fun selectVenue(suggestion: VenueSuggestion) {
        isLoadingVenues = true
        venueError = null
        viewModelScope.launch {
            venueRepository.resolveVenue(suggestion.placeId)
                .onSuccess { venue ->
                    formVenue = venue
                    venueSuggestions = emptyList()
                    loadVenueDishes(venue.id)
                }
                .onFailure { venueError = appContext.getString(R.string.vm_venue_pick_fail) }
            isLoadingVenues = false
        }
    }

    fun clearVenue() {
        formVenue = null
        venueDishes = emptyList()
        venueSuggestions = emptyList()
        venueError = null
    }

    private fun loadVenueDishes(venueId: String) {
        isLoadingVenueDishes = true
        viewModelScope.launch {
            try {
                venueDishes = firestore.collection("plates")
                    .whereEqualTo("venueId", venueId)
                    .limit(50).get().await()
                    // bloqueo-ok: los platos que YA existen en este local, para no
                    // duplicarlos. Filtrarlos sería peor que enseñarlos: el id de un plato
                    // es venueId__dishSlug, así que ocultar el de alguien bloqueado
                    // invitaría a crearlo otra vez y la publicación fallaría contra un
                    // documento que el usuario no puede ver ni entender. Aquí no hay nombre
                    // ni foto de nadie: es la carta del restaurante.
                    .documents.mapNotNull { it.toObject(Plate::class.java) }
                    .sortedByDescending { it.totalRatings }
            } catch (e: Exception) {
                Fallos.reportar(e, "añadir: platos del local")
                android.util.Log.w("AddPlateVM", "No se pudieron cargar los platos del local: ${e.message}")
                venueDishes = emptyList()
            }
            isLoadingVenueDishes = false
        }
    }

    fun onImageSelected(uri: Uri?) {
        if (uri == null) return
        formImageUri = uri
        formImageValidating = true
        formImageValidationError = null
        viewModelScope.launch {
            val (ok, error) = FoodImageValidator.validate(appContext, uri, functions)
            formImageValidating = false
            if (!ok) {
                formImageValidationError = error
                formImageUri = null
            }
        }
    }

    private fun resetForm() {
        formName = ""
        formDescription = ""
        formCategory = PlateCategory.OTHER
        clearVenue()
        formFlavorScore = 7f
        formPresentationScore = 7f
        formSatisfactionScore = 7f
        formWouldOrderAgain = null
        formPriceText = ""
        formComment = ""
        formImageUri = null
        formImageValidating = false
        formImageValidationError = null
        formCurrentStep = 1
    }

    fun submitPlate(
        context: Context,
        name: String,
        description: String,
        category: PlateCategory,
        flavorScore: Float,
        presentationScore: Float,
        satisfactionScore: Float,
        wouldOrderAgain: Boolean,
        pricePaidCents: Int,
        comment: String,
        imageUri: Uri?
    ) {
        val user = auth.currentUser ?: run {
            _state.value = AddPlateState.Error(appContext.getString(R.string.vm_need_login))
            return
        }

        // El local ya viene resuelto por la CF: sus datos son los canónicos, no los
        // que escriba el usuario. De ahí salen restaurante, ciudad, país y coordenadas.
        val venue = formVenue ?: run {
            _state.value = AddPlateState.Error(appContext.getString(R.string.vm_pick_restaurant))
            return
        }

        val cleanName = name.sanitized(InputLimits.PLATE_NAME)
        val cleanDescription = description.sanitized(InputLimits.PLATE_DESCRIPTION)
        val cleanComment = comment.sanitized(InputLimits.RATING_COMMENT)

        if (cleanName.isBlank()) {
            _state.value = AddPlateState.Error(appContext.getString(R.string.vm_name_required))
            return
        }

        val plateId = plateDocId(venue.id, cleanName)
        if (plateId.isEmpty()) {
            _state.value = AddPlateState.Error(appContext.getString(R.string.vm_name_invalid))
            return
        }

        viewModelScope.launch {
            _state.value = AddPlateState.Loading(uploadProgress = -1)
            var uploadedImageUrl: String? = null
            try {
                // Antes había dos límites, 10 para todos y 20 para Premium. Al retirar
                // Premium (2026-11-22) se queda el valor alto para todo el mundo: bajar a
                // todos a 10 habría sido quitar algo que ya tenían ocho usuarios.
                val maxDaily = RemoteConfigManager.maxDailyPlates
                if (maxDaily > 0) {
                    // Medianoche local de hoy, no "hace 24h" (que permitiría más de
                    // maxDaily platos si se publican a horas distintas cada día).
                    val todayStart = java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.HOUR_OF_DAY, 0)
                        set(java.util.Calendar.MINUTE, 0)
                        set(java.util.Calendar.SECOND, 0)
                        set(java.util.Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    // Requiere índice compuesto: addedByUserId ASC + createdAt ASC.
                    // FAILED_PRECONDITION = índice faltante → fail-open para no bloquear.
                    // Otros errores (red, auth) se relancen al catch exterior → error visible.
                    val todayCount = try {
                        firestore.collection("plates")
                            .whereEqualTo("addedByUserId", user.uid)
                            .whereGreaterThanOrEqualTo("createdAt", todayStart)
                            .limit((maxDaily + 1).toLong())
                            .get().await().size()
                    } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                        if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                            // El fail-open es deliberado, pero tiene una consecuencia que no
                            // se ve: mientras falte el índice, el límite diario NO existe
                            // para nadie. Un 0 silencioso aquí es un límite desactivado en
                            // producción sin que nadie lo sepa, así que se reporta.
                            // Solo esta rama: el `throw e` ya acaba en el catch exterior,
                            // que reporta por su cuenta, y si no se repetiría el informe.
                            Fallos.reportar(e, "añadir: falta el índice del límite diario")
                            0
                        } else throw e
                    }
                    if (todayCount >= maxDaily) {
                        _state.value = AddPlateState.Error(
                            appContext.resources.getQuantityString(R.plurals.vm_daily_limit, maxDaily, maxDaily)
                        )
                        return@launch
                    }
                }

                if (imageUri == null) {
                    _state.value = AddPlateState.Error(appContext.getString(R.string.vm_photo_required))
                    return@launch
                }

                // El id es determinista, así que este plato puede existir ya en este
                // local. Se comprueba ANTES de subir la imagen para no dejar una
                // huérfana en Cloudinary por algo que no vamos a escribir.
                val existing = firestore.collection("plates").document(plateId).get().await()
                if (existing.exists()) {
                    _state.value = AddPlateState.AlreadyExists(
                        plateId = plateId,
                        plateName = existing.getString("name") ?: cleanName
                    )
                    return@launch
                }

                val imageUrl = uploadImageToCloudinary(context, imageUri).also { uploadedImageUrl = it }

                val safeFlavor = flavorScore.coerceIn(1f, 10f)
                val safePresentation = presentationScore.coerceIn(1f, 10f)
                val safeSatisfaction = satisfactionScore.coerceIn(1f, 10f)
                val safePrice = pricePaidCents.takeIf { it in 1..Rating.MAX_PRICE_CENTS }
                val avgScore = Rating.computeAverage(safeFlavor, safePresentation, safeSatisfaction)
                val ratingId = "${plateId}_${user.uid}"

                val (safeUserName, safeUserPhoto) = resolveCurrentUserNameAndPhoto()
                val now = System.currentTimeMillis()
                val plate = Plate(
                    id = plateId,
                    name = cleanName,
                    description = cleanDescription,
                    category = category.name,
                    venueId = venue.id,
                    dishSlug = cleanName.toDishSlug(),
                    // Datos del local: canónicos, vienen de Places via resolveVenue
                    restaurantName = venue.name,
                    restaurantAddress = venue.address,
                    city = venue.city,
                    country = venue.country,
                    countryCode = venue.countryCode,
                    latitude = venue.lat,
                    longitude = venue.lng,
                    imageUrl = imageUrl,
                    addedByUserId = user.uid,
                    addedByUserName = safeUserName,
                    averageScore = 0.0,
                    totalRatings = 0,
                    createdAt = now,
                    status = com.app.foodranker.data.model.PlateStatus.PENDING
                )
                val rating = Rating(
                    id = ratingId,
                    plateId = plateId,
                    userId = user.uid,
                    userName = safeUserName,
                    userPhotoUrl = safeUserPhoto,
                    flavorScore = safeFlavor,
                    presentationScore = safePresentation,
                    satisfactionScore = safeSatisfaction,
                    wouldOrderAgain = wouldOrderAgain,
                    pricePaidCents = safePrice,
                    verifiedAtVenue = venueRepository.isAtVenue(venue.id, venue.lat, venue.lng),
                    averageScore = avgScore,
                    comment = cleanComment,
                    createdAt = now
                )

                // Plato + rating se crean atómicamente con un batch: o se crean
                // los dos o no se crea ninguno. El batch debe respetar la regla
                // "create plate con averageScore == 0", por eso el plate se crea
                // con score a cero y luego actualizamos el score con un update
                // independiente (que sí permite las reglas).
                val plateRef = firestore.collection("plates").document(plateId)
                val ratingRef = firestore.collection("ratings").document(ratingId)
                firestore.batch().apply {
                    set(plateRef, plate)
                    set(ratingRef, rating)
                }.commit().await()

                // averageScore, totalRatings, XP y badges los actualiza moderatePlateImage
                // (Cloud Function) cuando aprueba la imagen via Vision API.
                com.app.foodranker.utils.AnalyticsManager.logPlatePublished(category.name)

                // Verificar challenge semanal activo
                checkAndCompleteChallenge(user.uid, category.name, plateId)

                _state.value = AddPlateState.Success
            } catch (e: Exception) {
                Fallos.reportar(e, "añadir: publicar plato")
                uploadedImageUrl?.let { android.util.Log.w("AddPlateVM", "Imagen Cloudinary huérfana: $it — ${e.message}") }
                _state.value = AddPlateState.Error(com.app.foodranker.utils.ErrorMapper.toUserMessage(e))
            }
        }
    }

    private suspend fun uploadImageToCloudinary(context: Context, uri: Uri): String {
        return suspendCancellableCoroutine { continuation ->
            CloudinaryManager.uploadImage(
                context    = context,
                imageUri   = uri,
                onSuccess  = { url   -> continuation.resume(url) },
                onError    = { error -> continuation.resumeWithException(Exception(error)) },
                onProgress = { pct   -> _state.value = AddPlateState.Loading(uploadProgress = pct) }
            )
        }
    }

    private suspend fun checkAndCompleteChallenge(userId: String, categoryName: String, plateId: String) {
        try {
            val now = System.currentTimeMillis()
            val snap = firestore.collection("challenges")
                .whereLessThanOrEqualTo("startDate", now)
                .orderBy("startDate", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(5).get().await()
            val active = snap.documents
                // bloqueo-ok: un reto semanal no lo escribe ningún usuario.
                .mapNotNull { it.toObject(com.app.foodranker.data.model.WeeklyChallenge::class.java)?.copy(id = it.id) }
                .firstOrNull { it.endDate >= now } ?: return

            val categoryMatches = active.category.isBlank() || active.category.equals(categoryName, ignoreCase = true)
            if (categoryMatches) {
                val challengeRef = firestore.collection("challenges").document(active.id)
                val alreadyIn = firestore.runTransaction { tx ->
                    @Suppress("UNCHECKED_CAST")
                    val ids = (tx.get(challengeRef).get("participantIds") as? List<String>) ?: emptyList()
                    if (userId in ids) return@runTransaction true
                    tx.update(challengeRef, mapOf(
                        "participantIds" to com.google.firebase.firestore.FieldValue.arrayUnion(userId),
                        "participantCount" to com.google.firebase.firestore.FieldValue.increment(1)
                    ))
                    false
                }.await()
                if (!alreadyIn) {
                    android.util.Log.d("Challenge", "✅ Challenge completado: ${active.id}")
                }
            }
        } catch (e: Exception) {
            Fallos.reportar(e, "añadir: verificar reto")
            android.util.Log.w("Challenge", "No se pudo verificar challenge: ${e.message}")
        }
    }

    fun resetState() {
        _state.value = AddPlateState.Idle
        resetForm()
    }
}
