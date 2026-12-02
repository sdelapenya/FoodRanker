package com.app.foodranker.ui.screens.nearby

import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.app.foodranker.ui.components.EmptyStateCentered
import com.app.foodranker.ui.components.PlateCardHorizontal
import com.app.foodranker.ui.theme.*
import com.app.foodranker.viewmodel.NearbyDishesViewModel

/** Las dos variantes de ubicación. Ver el comentario de `permisoUbicacion`. */
private val PERMISOS_UBICACION = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyDishesScreen(
    onNavigateBack: () -> Unit,
    onPlateClick: (String) -> Unit,
    /** Lleva a publicar el primer plato de ese local, que es lo que promete el texto. */
    onVenueClick: (String) -> Unit = {},
    viewModel: NearbyDishesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // ⚠️ Se piden las DOS, precisa y aproximada, y no solo la precisa.
    //
    // Android pide que vayan juntas desde Android 12: si solo se solicita
    // ACCESS_FINE_LOCATION, el sistema no puede ofrecer el botón de "Aproximada" y hay
    // versiones que directamente ignoran la petición. El manifest ya declara las dos.
    // Con la aproximada basta de sobra aquí: el radio de búsqueda es de kilómetros.
    val permisoUbicacion = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidos ->
        // ⚠️ El `else` NO estaba, y ese era el fallo: al denegar no se llamaba a nada, el
        // estado se quedaba recién creado (sin resultados y sin el aviso de permiso) y la
        // pantalla caía en la rama de lista vacía. Le decía al usuario "no hay platos por
        // aquí" SIN HABER MIRADO, que es justo lo contrario de lo que pasaba.
        if (concedidos.values.any { it }) viewModel.load() else viewModel.sinPermiso()
    }

    LaunchedEffect(Unit) {
        val tienePermiso = PERMISOS_UBICACION.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (tienePermiso) viewModel.load() else permisoUbicacion.launch(PERMISOS_UBICACION)
    }

    LaunchedEffect(uiState.error) {
        val msg = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = FoodTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nb_title), fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.legal_back), tint = FoodTheme.colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when {
                uiState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OrangePrimary)
                }

                uiState.noLocationPermission -> EmptyStateCentered(
                    icon = Icons.Default.LocationOn,
                    title = stringResource(R.string.nrb_need_loc),
                    message = stringResource(R.string.nrb_need_loc_d),
                    actionLabel = stringResource(R.string.nrb_enable),
                    onAction = { permisoUbicacion.launch(PERMISOS_UBICACION) }
                )

                uiState.results.isEmpty() -> Column {
                    EmptyStateCentered(
                        icon = Icons.Default.MyLocation,
                        title = stringResource(R.string.nrb_empty),
                        // Tres casos, no dos: antes, buscar y SÍ encontrar locales
                        // enseñaba "tampoco hemos encontrado locales cerca" con la
                        // lista de locales justo debajo.
                        message = when {
                            !uiState.searchedPlaces ->
                                stringResource(R.string.nrb_empty_hint)
                            uiState.placesSuggestions.isEmpty() ->
                                stringResource(R.string.nrb_empty_searched)
                            else ->
                                stringResource(R.string.nrb_empty_pick)
                        },
                        actionLabel = if (uiState.searchedPlaces) null else stringResource(R.string.nrb_search),
                        onAction = if (uiState.searchedPlaces) null else { { viewModel.searchNearbyViaPlaces() } }
                    )
                    if (uiState.isSearchingPlaces) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = OrangePrimary)
                        }
                    }
                    if (uiState.placesSuggestions.isNotEmpty()) {
                        Text(
                            stringResource(R.string.nrb_venues),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FoodTheme.colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        uiState.placesSuggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onVenueClick(suggestion.placeId) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(suggestion.name, fontWeight = FontWeight.SemiBold, color = FoodTheme.colors.textPrimary)
                                    Text(suggestion.address, fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
                                }
                                // Sin una pista visual, la lista parecía decorativa: los
                                // testers informaron de que no se podía "hacer nada" con ella.
                                Icon(
                                    Icons.Default.AddCircleOutline,
                                    contentDescription = stringResource(R.string.nrb_post_here),
                                    tint = OrangePrimary
                                )
                            }
                            HorizontalDivider(color = FoodTheme.colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(uiState.results) { nearbyVenue ->
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    nearbyVenue.venue.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = FoodTheme.colors.textPrimary
                                )
                                Text(
                                    formatDistance(nearbyVenue.distanceMeters),
                                    fontSize = 12.sp,
                                    color = FoodTheme.colors.textSecondary
                                )
                            }
                            nearbyVenue.dishes.take(3).forEachIndexed { index, plate ->
                                PlateCardHorizontal(
                                    plate = plate,
                                    position = index + 1,
                                    onClick = { onPlateClick(plate.id) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000)
