package com.app.foodranker.ui.screens.addplate

import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.app.foodranker.data.repository.VenueSuggestion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.data.model.categoryName
import com.app.foodranker.ui.theme.*
import com.app.foodranker.utils.InputLimits
import com.app.foodranker.viewmodel.AddPlateState
import com.app.foodranker.viewmodel.AddPlateViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPlateScreen(
    onNavigateBack: () -> Unit,
    onSuccess: () -> Unit,
    onNavigateToPlate: (String) -> Unit = {},
    /** Local ya elegido al venir desde "Qué pido aquí"; null si se entra por el botón +. */
    preselectedPlaceId: String? = null,
    viewModel: AddPlateViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()

    // El local llega resuelto desde la pantalla anterior: se pide una sola vez, y solo
    // si aún no hay ninguno elegido, para no pisar la selección al recomponer.
    // resolveVenue solo necesita el placeId; nombre y dirección los devuelve él.
    LaunchedEffect(preselectedPlaceId) {
        val placeId = preselectedPlaceId
        if (!placeId.isNullOrBlank() && viewModel.formVenue == null) {
            viewModel.selectVenue(VenueSuggestion(placeId = placeId, name = "", address = ""))
        }
    }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val plateName        = viewModel.formName
    val description      = viewModel.formDescription
    val selectedCategory = viewModel.formCategory
    val flavorScore      = viewModel.formFlavorScore
    val presentationScore = viewModel.formPresentationScore
    val satisfactionScore = viewModel.formSatisfactionScore
    val wouldOrderAgain  = viewModel.formWouldOrderAgain
    val priceText        = viewModel.formPriceText
    val comment          = viewModel.formComment
    val imageUri         = viewModel.formImageUri
    val imageValidating  = viewModel.formImageValidating
    val imageValidationError = viewModel.formImageValidationError
    val currentStep      = viewModel.formCurrentStep
    var formVisible      by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { kotlinx.coroutines.delay(100); formVisible = true }

    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> viewModel.onImageSelected(uri) }

    // Confirm discard when form has data
    val hasData = plateName.isNotEmpty() || imageUri != null || viewModel.formVenue != null
    var showDiscardDialog by remember { mutableStateOf(false) }

    // ⚠️ Esto estaba en `currentStep == 1 && hasData`, asi que EN EL PASO 2 NO EXISTIA.
    //
    // Reproducido en el banco: con la foto puesta y el nombre escrito, un gesto de atras
    // en el paso 2 se llevaba por delante foto, local, las tres notas, el precio y el
    // comentario, sin preguntar; al volver a entrar, el formulario estaba vacio. Y la
    // flecha de la barra SI hacia lo correcto en ese mismo paso (volver al paso 1), de
    // modo que el mismo gesto hacia dos cosas distintas segun el paso -- y la destructiva
    // era justo la que no avisaba.
    //
    // La asimetria estaba del reves: protegia el caso barato (un nombre a medio escribir)
    // y dejaba sin red el caro. Ahora el atras del sistema hace exactamente lo mismo que
    // la flecha, que es lo unico que el usuario puede dar por hecho.
    BackHandler(enabled = currentStep > 1 || hasData) {
        if (currentStep > 1) viewModel.formCurrentStep-- else showDiscardDialog = true
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.add_discard_title), fontWeight = FontWeight.Bold) },
            text  = { Text(stringResource(R.string.add_discard_body)) },
            // F16: un TextButton sin color usa `primary`, o sea el naranja de marca, y como
            // LETRA se queda en 2,69 sobre el fondo del dialogo. Y "Descartar" iba en
            // `colorScheme.error` (0xFFEF4444), que da 3,57 en claro y 3,70 en oscuro: los
            // dos botones del dialogo que borra el trabajo eran los dos ilegibles.
            confirmButton = {
                TextButton(onClick = { showDiscardDialog = false; onNavigateBack() }) {
                    Text(stringResource(R.string.add_discard), color = FoodTheme.colors.errorStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.add_keep_editing), color = FoodTheme.colors.orangeStrong)
                }
            }
        )
    }

    // Tras publicar: volver al feed sin interstitial (castigaba la acción más valiosa).
    LaunchedEffect(state) {
        if (state is AddPlateState.Success) {
            // ⚠️ Aquí NO se pide la reseña, aunque fuera lo primero que se intentó.
            // `Success` se emite al GUARDAR, y el plato nace con `status = PENDING`: la
            // moderación puede rechazarlo después. Pedir valoración por algo que aún
            // puede fallar es pedirla en el peor momento posible. Se pide desde el perfil
            // propio, donde los platos que se cuentan ya están aprobados de verdad.
            onSuccess()
            viewModel.resetState()
        }
    }

    // El plato ya existe en ese local. No es un error del usuario: es justo el caso
    // que hace converger los rankings, así que se le ofrece valorar el que ya hay.
    (state as? AddPlateState.AlreadyExists)?.let { existing ->
        AlertDialog(
            onDismissRequest = { viewModel.resetState() },
            title = { Text(stringResource(R.string.add_exists_title)) },
            text = {
                Text(stringResource(R.string.add_exists_body, "\"${existing.plateName}\""))
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.resetState()
                    onNavigateToPlate(existing.plateId)
                }) { Text(stringResource(R.string.add_exists_rate)) }
            },
            dismissButton = {
                // F16: sin color explicito saldria en `primary`, el naranja de marca, que
                // como letra da 2,69 sobre el fondo del dialogo. Mismo token que el
                // "Seguir editando" del dialogo de descartar, unas lineas mas arriba.
                TextButton(onClick = { viewModel.resetState() }) {
                    Text(stringResource(R.string.add_exists_rename), color = FoodTheme.colors.orangeStrong)
                }
            }
        )
    }

    Scaffold(
        containerColor = FoodTheme.colors.background,
        topBar = {
            TopAppBar(
                // Solo el título: la TopAppBar tiene altura fija, así que con la fuente
                // del sistema grande las dos líneas no cabían y "Paso X de 2" salía
                // cortado por la mitad. El paso se indica ahora junto a la barra de
                // progreso, que es donde puede crecer sin romper nada.
                title = {
                    Text(stringResource(R.string.add_title), fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary, fontSize = 16.sp)
                },
                navigationIcon = {
                    IconButton(onClick = {
                        when {
                            currentStep > 1 -> viewModel.formCurrentStep--
                            hasData         -> showDiscardDialog = true
                            else            -> onNavigateBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back_cd), tint = FoodTheme.colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        }
    ) { paddingValues ->
        AnimatedVisibility(
            visible = formVisible,
            enter = slideInVertically(initialOffsetY = { 80 }, animationSpec = tween(500)) + fadeIn(tween(500))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            // Barra de progreso 2 pasos
            LinearProgressIndicator(
                progress = { if (currentStep == 1) 0.5f else 1f },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                // contraste-ok: barra de progreso de 3dp, un GRÁFICO y no texto, así que
                // WCAG le pide 3,0 y se queda en 2,84 — 0,16 corto. Oscurecerla sería
                // cambiar el naranja de marca en algo que no se lee, y además el paso en
                // el que vas lo dice el texto de debajo ("Paso 1 de 2").
                color = OrangePrimary,
                trackColor = FoodTheme.colors.divider
            )
            Text(
                stringResource(R.string.add_step, currentStep),
                fontSize = 12.sp,
                color = FoodTheme.colors.textSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp)
            )

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(300)) { if (forward) it else -it } +
                        fadeIn(tween(250))) togetherWith
                    (slideOutHorizontally(tween(300)) { if (forward) -it else it } +
                        fadeOut(tween(200)))
                },
                modifier = Modifier.fillMaxSize(),
                label = "addplate_step"
            ) { step ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {

                // ── PASO 1: FOTO + NOMBRE + CATEGORÍA ─────────────────
                if (step == 1) {
                item {
                    PhotoPickerSection(
                        imageUri = imageUri,
                        imageValidating = imageValidating,
                        imageValidationError = imageValidationError,
                        onPickImage = { imageLauncher.launch("image/*") }
                    )
                }

                // ── DATOS DEL PLATO ───────────────────────────────────
                item {
                    SectionCard(title = stringResource(R.string.add_section_dish)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            FoodTextField(
                                value = plateName,
                                onValueChange = { viewModel.formName = it },
                                label = stringResource(R.string.add_name_label),
                                placeholder = stringResource(R.string.add_name_hint),
                                maxLength = InputLimits.PLATE_NAME
                            )
                            FoodTextField(
                                value = description,
                                onValueChange = { viewModel.formDescription = it },
                                label = stringResource(R.string.add_description),
                                placeholder = stringResource(R.string.add_comment_hint_short),
                                singleLine = false,
                                maxLines = 3,
                                maxLength = InputLimits.PLATE_DESCRIPTION,
                                showCounter = true
                            )
                            // Chips de categoría (más rápido que dropdown)
                            Text(stringResource(R.string.add_category), fontSize = 13.sp, color = FoodTheme.colors.textSecondary, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlateCategory.entries.forEach { category ->
                                    FilterChip(
                                        selected = selectedCategory == category,
                                        onClick = { viewModel.formCategory = category },
                                        label = { Text("${category.emoji} " + category.categoryName(), fontSize = 13.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OrangePrimary,
                                            selectedLabelColor = FoodTheme.colors.onOrange
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Botón "Siguiente" del paso 1
                item {
                    val step1Valid = plateName.isNotBlank() && imageUri != null && !imageValidating && imageValidationError == null
                    Button(
                        onClick = { viewModel.formCurrentStep = 2 },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        enabled = step1Valid,
                        shape = RoundedCornerShape(14.dp),
                        // F19: solo se apaga porque el paso 1 aun no esta completo, nunca
                        // por estar ocupado. El `color` explicito del Text sobraba y encima
                        // pisaba el gris de apagado: quitarlo hace que el boton parezca
                        // apagado de verdad. Encendido resuelve a onPrimary, que es negro.
                        colors = botonNaranjaColors(ocupado = false)
                    ) {
                        Text(stringResource(R.string.add_next), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    if (!step1Valid && imageUri == null && imageValidationError == null) {
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.add_need_photo_name),
                            fontSize = 12.sp, color = FoodTheme.colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                } // fin if (step == 1)

                // ── PASO 2: UBICACIÓN + PUNTUACIÓN ────────────────────
                if (step == 2) {
                item {
                    SectionCard(title = stringResource(R.string.add_section_where)) {
                        VenuePicker(
                            venue = viewModel.formVenue,
                            suggestions = viewModel.venueSuggestions,
                            isLoading = viewModel.isLoadingVenues,
                            error = viewModel.venueError,
                            dishes = viewModel.venueDishes,
                            isLoadingDishes = viewModel.isLoadingVenueDishes,
                            onUseLocation = { viewModel.loadNearbyVenues() },
                            onSearch = { viewModel.searchVenues(it) },
                            onSelect = { viewModel.selectVenue(it) },
                            onClear = { viewModel.clearVenue() },
                            onExistingDishClick = onNavigateToPlate
                        )
                    }
                }

                // ── PUNTUACIÓN ────────────────────────────────────────
                item {
                    SectionCard(title = stringResource(R.string.add_section_score)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ScoreSlider(stringResource(R.string.add_flavor), "😋", flavorScore) { viewModel.formFlavorScore = it }
                            ScoreSlider(stringResource(R.string.add_presentation), "🎨", presentationScore) { viewModel.formPresentationScore = it }
                            ScoreSlider(stringResource(R.string.add_satisfaction), "🍽️", satisfactionScore) { viewModel.formSatisfactionScore = it }

                            // El precio es obligatorio SOLO aquí: quien publica acaba de comer y
                            // tiene el ticket delante. Ver docs/RATINGS.md §1.3.
                            FoodTextField(
                                value = priceText,
                                onValueChange = {
                                    viewModel.formPriceText = it.filter { c -> c.isDigit() || c == ',' || c == '.' }
                                },
                                label = stringResource(R.string.add_price_q),
                                placeholder = "12,50",
                                maxLength = 7,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                supportingText = if (priceText.isNotBlank() && com.app.foodranker.data.model.Rating.parsePriceToCents(priceText) == null)
                                    stringResource(R.string.add_price_range,
                                        com.app.foodranker.data.model.Rating.currencySymbol(
                                            viewModel.formVenue?.countryCode))
                                else stringResource(R.string.add_price_hint)
                            )

                            Text(
                                stringResource(R.string.add_order_again),
                                fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FoodTheme.colors.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                listOf(true to stringResource(R.string.add_yes), false to stringResource(R.string.add_no)).forEach { (value, label) ->
                                    val selected = wouldOrderAgain == value
                                    Button(
                                        onClick = { viewModel.formWouldOrderAgain = value },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        // Era `Color.White` sobre el naranja: 2,84. No es un
                                        // juicio de 0,16, es una incoherencia -- TODOS los
                                        // demas botones de esta pantalla ya usaban `onOrange`
                                        // (negro, 7,41) y este se quedo descolgado.
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (selected) OrangePrimary else Color.Transparent,
                                            contentColor = if (selected) FoodTheme.colors.onOrange else FoodTheme.colors.textSecondary
                                        ),
                                        border = if (selected) null
                                                 else androidx.compose.foundation.BorderStroke(1.dp, FoodTheme.colors.textSecondary.copy(alpha = 0.4f))
                                    ) {
                                        Text(label, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            val avg = com.app.foodranker.data.model.Rating
                                .computeAverage(flavorScore, presentationScore, satisfactionScore).toFloat()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                // Los 22 sp en ExtraBold cuentan como texto grande, asi que
                                // el minimo es 3,0 -- y el naranja sobre su tinte da 2,44.
                                color = FoodTheme.colors.accentSoft
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(R.string.add_avg_score), fontWeight = FontWeight.Medium, color = FoodTheme.colors.textPrimary)
                                    Text(
                                        "★ ${"%.1f".format(avg)}/10",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 22.sp,
                                        color = FoodTheme.colors.onAccentSoft
                                    )
                                }
                            }

                            FoodTextField(
                                value = comment,
                                onValueChange = { viewModel.formComment = it },
                                label = stringResource(R.string.add_comment),
                                placeholder = stringResource(R.string.add_comment_hint),
                                singleLine = false,
                                maxLines = 4,
                                maxLength = InputLimits.RATING_COMMENT,
                                showCounter = true
                            )
                        }
                    }
                }

                // ── BOTÓN PUBLICAR (paso 2) ───────────────────────────
                item {
                    // El local ya no se teclea: debe estar resuelto contra la CF, que es
                    // lo que aporta ciudad, país y coordenadas canónicas.
                    val priceCents = com.app.foodranker.data.model.Rating.parsePriceToCents(priceText)
                    val isValid = plateName.isNotBlank() && viewModel.formVenue != null
                            && imageUri != null
                            && priceCents != null
                            && wouldOrderAgain != null
                    val btnScale by animateFloatAsState(
                        targetValue = if (state is AddPlateState.Loading) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "btnScale"
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                focusManager.clearFocus()
                                viewModel.submitPlate(
                                    context = context,
                                    name = plateName,
                                    description = description,
                                    category = selectedCategory,
                                    flavorScore = flavorScore,
                                    presentationScore = presentationScore,
                                    satisfactionScore = satisfactionScore,
                                    wouldOrderAgain = wouldOrderAgain == true,
                                    pricePaidCents = priceCents ?: 0,
                                    comment = comment,
                                    imageUri = imageUri
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp).scale(btnScale),
                            enabled = isValid && state !is AddPlateState.Loading,
                            shape = RoundedCornerShape(16.dp),
                            // F19: se apaga por DOS motivos distintos. Con el formulario
                            // incompleto va en gris, como cualquier boton apagado. Mientras
                            // sube se queda naranja, porque el indicador y el "Subiendo
                            // 45%" van en onOrange (negro) y sobre el gris se perdian.
                            colors = botonNaranjaColors(ocupado = state is AddPlateState.Loading)
                        ) {
                            if (state is AddPlateState.Loading) {
                                val pct = (state as AddPlateState.Loading).uploadProgress
                                if (pct in 0..100) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { pct / 100f },
                                            modifier = Modifier.size(22.dp),
                                            color = FoodTheme.colors.onOrange,
                                            strokeWidth = 2.5.dp
                                        )
                                        Text(stringResource(R.string.add_uploading, pct), color = FoodTheme.colors.onOrange, fontSize = 14.sp)
                                    }
                                } else {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FoodTheme.colors.onOrange)
                                }
                            } else {
                                Text(stringResource(R.string.add_publish), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (state is AddPlateState.Error) {
                            Text(
                                text = (state as AddPlateState.Error).message,
                                // `ErrorRed` es el rojo de `colorScheme.error` y vale de
                                // fondo, pero como letra da 3,76 sobre blanco.
                                color = FoodTheme.colors.errorStrong,
                                fontSize = 13.sp
                            )
                        } else if (!isValid) {
                            Text(
                                text = stringResource(R.string.add_need_place),
                                color = FoodTheme.colors.textSecondary,
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                } // fin if (step == 2)
            }
            } // fin AnimatedContent
            } // fin Column
        }
    }
}

@Composable
private fun PhotoPickerSection(
    imageUri: Uri?,
    imageValidating: Boolean = false,
    imageValidationError: String? = null,
    onPickImage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onPickImage() },
        contentAlignment = Alignment.Center
    ) {
        if (imageUri != null) {
            AsyncImage(
                model = imageUri,
                contentDescription = stringResource(R.string.cd_plate_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .clickable { onPickImage() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(stringResource(R.string.add_photo_change), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // ⚠️ DEGRADADO OSCURECIDO POR LEGIBILIDAD, no por estética.
                    //
                    // Era `FF8C42 → FF6B35 → BF3D10`, y encima van dos textos BLANCOS. Medido
                    // sobre una captura real del emulador, no calculado contra el código: el
                    // título ("Foto obligatoria") caía en 3,03 —pasa por los pelos, porque a
                    // 18sp en negrita cuenta como texto grande y le basta 3,0— pero el
                    // subtítulo, a 13sp, se quedaba en **3,13 de los 4,5** que le tocan. Y el
                    // checker ni lo señalaba, porque mide contra la franja más clara y el
                    // texto cae en otra.
                    //
                    // La franja de en medio es la que importa: es donde se centra la columna
                    // de texto. `CE4310` da 4,74 al blanco; `FF6B35` daba 2,84.
                    //
                    // Sigue siendo el naranja de la marca, solo que más profundo. Si se vuelve
                    // a aclarar, hay que bajar los textos a `onOrange` o no se leen.
                    .background(Brush.verticalGradient(listOf(OrangePrimary, Color(0xFFCE4310), Color(0xFFA33308)))),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("📷", fontSize = 48.sp)
                    Text(stringResource(R.string.add_photo_required), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.add_photo_hint),
                        // Blanco ENTERO, sin el `.copy(alpha = 0.8f)` que llevaba. Medido
                        // sobre la captura: con el alpha se renderiza como #F1D8CE y, aun
                        // con el degradado ya oscurecido, se quedaba en 4,21 de los 4,5 que
                        // pide un texto de 13sp. Sin él, 5,73. El atenuado no aportaba
                        // jerarquía que no diera ya el tamaño frente al título de 18sp.
                        color = Color.White,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    // Error de validación de imagen con entrada animada
    AnimatedVisibility(
        visible = imageValidationError != null,
        enter = slideInVertically(tween(280)) { -20 } + fadeIn(tween(280)),
        exit = slideOutVertically(tween(200)) { -20 } + fadeOut(tween(200))
    ) {
        if (imageValidationError != null) {
            // Esta tarjeta estaba escrita a pelo en claro (0xFFFFEDED con 0xFFB00020) y no
            // cambiaba con el tema: visto en el banco, en modo OSCURO era un bloque casi
            // blanco, lo unico claro de una pantalla negra. Los valores claros se conservan
            // tal cual dentro de `errorSoft`/`onErrorSoft`; lo que faltaba era la pareja
            // oscura. Ver Color.kt.
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.errorSoft)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⚠️", fontSize = 16.sp)
                    Text(
                        imageValidationError,
                        fontSize = 13.sp,
                        color = FoodTheme.colors.onErrorSoft,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
    } // fin Column
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = FoodTheme.colors.textPrimary,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            content()
        }
    }
}

@Composable
fun FoodTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    maxLength: Int? = null,
    showCounter: Boolean = false,
    keyboardType: androidx.compose.ui.text.input.KeyboardType =
        androidx.compose.ui.text.input.KeyboardType.Text,
    supportingText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { new ->
            if (maxLength == null || new.length <= maxLength) onValueChange(new)
            else onValueChange(new.take(maxLength))
        },
        label = { Text(label) },
        // El `.copy(alpha = 0.5f)` que llevaba dejaba el texto de pista en #B5B8BF sobre
        // blanco: 1,98 de contraste en claro y 2,46 en oscuro, de los 4,5 que pide un
        // texto normal. No era un adorno apagado, es la pista que te dice que escribir.
        // Sin el alpha sube a 4,83 y 5,86, y sigue distinguiendose de lo escrito, que va
        // en `textPrimary` a 17,06 -- la jerarquia la daba el color, no la transparencia.
        placeholder = { Text(placeholder, color = FoodTheme.colors.textSecondary) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
        supportingText = when {
            supportingText != null -> {
                { Text(supportingText, color = FoodTheme.colors.textSecondary, fontSize = 11.sp) }
            }
            showCounter && maxLength != null -> {
                { Text("${value.length}/$maxLength", color = FoodTheme.colors.textSecondary, fontSize = 11.sp) }
            }
            else -> null
        },
        // La etiqueta flotante del campo enfocado son ~12sp SIN negrita, asi que le tocan
        // los 4,5 enteros y el naranja de marca se queda en 2,84. Medido en el banco: el
        // pixel de "Nombre del plato *" con el campo enfocado daba #FF6B35 clavado.
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FoodTheme.colors.orangeStrong,
            focusedLabelColor = FoodTheme.colors.orangeStrong,
            cursorColor = FoodTheme.colors.orangeStrong
        )
    )
}

@Composable
fun ScoreSlider(label: String, emoji: String, value: Float, onValueChange: (Float) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$emoji $label", fontWeight = FontWeight.Medium, color = FoodTheme.colors.textPrimary)
            // 18sp en negrita cuenta como texto grande, asi que el minimo son 3,0 -- y el
            // naranja de marca se queda en 2,84. Son 0,16, pero aqui no cabe el argumento
            // de "nadie lo lee" que si vale para la barra de progreso de 3dp de arriba:
            // este numero ES la nota que estas poniendo, y es lo unico que te dice donde
            // has dejado el deslizador.
            Text("${"%.1f".format(value)}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.orangeStrong)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 1f..10f,
            steps = 17,
            colors = SliderDefaults.colors(
                thumbColor = OrangePrimary,
                activeTrackColor = OrangePrimary,
                inactiveTrackColor = FoodTheme.colors.divider
            )
        )
    }
}
