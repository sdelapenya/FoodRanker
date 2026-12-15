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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
        viewModel.clearError()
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
                    CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
                }

                uiState.noLocationPermission -> EmptyStateCentered(
                    icon = Icons.Default.LocationOn,
                    title = stringResource(R.string.nrb_need_loc),
                    message = stringResource(R.string.nrb_need_loc_d),
                    actionLabel = stringResource(R.string.nrb_enable),
                    onAction = { permisoUbicacion.launch(PERMISOS_UBICACION) }
                )

                // F17: permiso dado pero la ubicacion del movil apagada. Antes caia en la
                // rama de arriba y el boton pedia un permiso que ya estaba concedido: no
                // pasaba nada y no habia pista de que tocar. Ahora lleva a los ajustes del
                // sistema, que es el unico sitio donde esto se arregla.
                uiState.ubicacionApagada -> EmptyStateCentered(
                    icon = Icons.Default.LocationOff,
                    title = stringResource(R.string.nrb_loc_off),
                    message = stringResource(R.string.nrb_loc_off_d),
                    actionLabel = stringResource(R.string.nrb_loc_off_action),
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                )

                // ⚠️ ESTA COLUMNA NO TENIA SCROLL, y es la rama que mas contenido mete.
                //
                // Debajo del estado vacio van hasta 10 locales de Places (el repositorio
                // pide `setMaxResultCount(10)`), y sin scroll la mitad no se alcanzaban.
                // Medido en el banco a 720x1640 con densidad 320: el bloque vacio ocupa
                // 566 de los 1348 px de contenido, quedan 782, la cabecera se lleva ~70 y
                // cada fila de local ~138 -> caben unas CINCO de las diez.
                //
                // Y es justo la pantalla donde mas duele: es el momento de "no hay nada
                // nuestro por aqui, pero mira estos sitios donde podrias ser el primero".
                uiState.results.isEmpty() -> Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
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
                        // El `isSearchingPlaces` no sobra: `searchedPlaces` solo pasa a
                        // true DESPUÉS de la respuesta, así que durante todo el viaje de
                        // red el botón seguía ahí, pulsable, con el indicador girando
                        // justo debajo. Ahora deja su sitio al indicador mientras busca.
                        // (El guardia de verdad está en el ViewModel: cada llamada a
                        // Places se factura.)
                        actionLabel = if (uiState.searchedPlaces || uiState.isSearchingPlaces) null
                                      else stringResource(R.string.nrb_search),
                        onAction = if (uiState.searchedPlaces || uiState.isSearchingPlaces) null
                                   else { { viewModel.searchNearbyViaPlaces() } }
                    )
                    if (uiState.isSearchingPlaces) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FoodTheme.colors.orangeStrong)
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
                                // Esta misma lista, en VenuePicker, ya corta nombre y
                                // direccion a una linea y se salta la direccion si viene
                                // vacia. Aqui no, y eso hacia crecer unas filas mas que
                                // otras en la unica lista de la app que no cabia entera.
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        suggestion.name,
                                        fontWeight = FontWeight.SemiBold,
                                        color = FoodTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (suggestion.address.isNotBlank()) {
                                        Text(
                                            suggestion.address,
                                            fontSize = 12.sp,
                                            color = FoodTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                // Sin una pista visual, la lista parecía decorativa: los
                                // testers informaron de que no se podía "hacer nada" con ella.
                                //
                                // ⚠️ Y la pista que se añadió por eso iba en el naranja de
                                // marca sobre el fondo gris claro: 2,69, ni se acerca al
                                // 3,0 que WCAG pide a un grafico. Con `orangeStrong`, 4,66.
                                Icon(
                                    Icons.Default.AddCircleOutline,
                                    contentDescription = stringResource(R.string.nrb_post_here),
                                    tint = FoodTheme.colors.orangeStrong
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
                                // ⚠️ El nombre no tenia `weight` ni `maxLines`, y comparte
                                // Row con la distancia. Un Row mide primero a los hijos SIN
                                // peso, asi que un nombre que necesite todo el ancho deja a
                                // la distancia sin margen para medirse.
                                //
                                // REPRODUCIDO en el banco subiendo la escala de fuente al
                                // 130%, con "Pasteleria Panaderia Fuentes":
                                //
                                //     antes:  `Pasteleria Panaderia Fuentes1,0`  y el "km"
                                //             partido solo a la linea siguiente
                                //     ahora:  `Pasteleria Panaderia Fue...  1,0 km`
                                //
                                // Al 100% todavia no se ve, porque ese nombre entra con unos
                                // ocho caracteres de margen -- pero los nombres los pone
                                // Google Places, no nosotros, y el 130% lo usa gente de
                                // verdad. El Spacer es la leccion de PlateCard: con el
                                // nombre al maximo, el hueco seria cero.
                                Text(
                                    nearbyVenue.venue.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = FoodTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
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
