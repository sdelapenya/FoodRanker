package com.app.foodranker.ui.screens.addplate

import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.app.foodranker.data.model.Plate
import com.app.foodranker.data.model.Venue
import com.app.foodranker.data.repository.VenueSuggestion
import com.app.foodranker.ui.theme.*

/**
 * Las dos variantes de ubicación, precisa y aproximada.
 *
 * ⚠️ Desde Android 12 hay que pedirlas JUNTAS: solicitando solo `ACCESS_FINE_LOCATION` el
 * sistema no puede ofrecer el botón de "Aproximada", y hay versiones que directamente
 * ignoran la petición. Con la aproximada basta para esto: sirve para listar locales
 * cercanos, no para afirmar en cuál está el usuario (de eso se encarga
 * `GeoUtils.visitaFiable`, que exige una lectura precisa y reciente).
 */
private val PERMISOS_UBICACION = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

/**
 * Selector del local, primer paso de la identidad canónica (ver docs/VENUES.md).
 *
 * Camino principal: "usar mi ubicación", porque quien fotografía un plato está
 * físicamente en el restaurante — el local es uno de los más cercanos y basta con
 * tocarlo. La búsqueda por texto queda como alternativa para quien no da permiso.
 *
 * Una vez elegido el local se muestran los platos que ya tiene registrados: tocar
 * uno lleva a valorarlo en vez de crear un duplicado. Ese es el mecanismo que de
 * verdad evita los casi-duplicados; el slug solo caza los exactos.
 */
@Composable
fun VenuePicker(
    venue: Venue?,
    suggestions: List<VenueSuggestion>,
    isLoading: Boolean,
    error: String?,
    dishes: List<Plate>,
    isLoadingDishes: Boolean,
    onUseLocation: () -> Unit,
    onSearch: (String) -> Unit,
    onSelect: (VenueSuggestion) -> Unit,
    onClear: () -> Unit,
    onExistingDishClick: (String) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    // Si deniega hay que DECÍRSELO: antes el callback era `if (granted) onUseLocation()`
    // sin rama de denegación, así que al rechazar el permiso el botón se quedaba mudo y
    // parecía estropeado. Mismo fallo que tenía "Qué pido aquí" y que se arregló allí.
    var permisoDenegado by remember { mutableStateOf(false) }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidos ->
        if (concedidos.values.any { it }) {
            permisoDenegado = false
            onUseLocation()
        } else {
            permisoDenegado = true
        }
    }

    if (venue != null) {
        SelectedVenue(venue = venue, onClear = onClear)

        Spacer(Modifier.height(12.dp))
        when {
            isLoadingDishes -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = FoodTheme.colors.orangeStrong)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.vp_searching_dishes), fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
            }

            dishes.isNotEmpty() -> {
                Text(
                    stringResource(R.string.vp_already_rated),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FoodTheme.colors.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(dishes.size) { i ->
                        ExistingDishChip(dishes[i]) { onExistingDishClick(dishes[i].id) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.vp_not_listed),
                    fontSize = 11.sp,
                    color = FoodTheme.colors.textSecondary
                )
            }

            else -> Text(
                stringResource(R.string.vp_nobody_rated),
                fontSize = 12.sp,
                color = FoodTheme.colors.textSecondary
            )
        }
        return
    }

    // ── Sin local elegido ──────────────────────────────────────────────────
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = {
                val granted = PERMISOS_UBICACION.any {
                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                }
                if (granted) onUseLocation()
                else locationPermission.launch(PERMISOS_UBICACION)
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp),
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.vp_search_near), fontWeight = FontWeight.Bold)
        }

        if (permisoDenegado) {
            Text(
                stringResource(R.string.vp_no_permission),
                fontSize = 12.sp,
                color = FoodTheme.colors.textSecondary
            )
        }

        Text(stringResource(R.string.vp_or_by_name), fontSize = 11.sp, color = FoodTheme.colors.textSecondary)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.vp_restaurant_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                IconButton(onClick = { onSearch(query) }, enabled = query.isNotBlank() && !isLoading) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.vp_search))
                }
            }
        )

        if (isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = FoodTheme.colors.orangeStrong)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.vp_searching), fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
            }
        }

        error?.let {
            Text(it, color = FoodTheme.colors.errorStrong, fontSize = 12.sp)
        }

        suggestions.forEach { s ->
            Surface(
                onClick = { onSelect(s) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                // Era `OrangePrimary.copy(alpha = 0.06f)`, un acento suave hecho a mano.
                // El tema ya tiene el par para esto (`accentSoft` + `onAccentSoft(Muted)`),
                // y usarlo arregla dos cosas: el texto secundario se quedaba en 4,30 de
                // los 4,5, y en tema oscuro un naranja al 6% sobre fondo negro no es el
                // mismo color que el acento del tema.
                color = FoodTheme.colors.accentSoft
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = FoodTheme.colors.orangeStrong, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = FoodTheme.colors.onAccentSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (s.address.isNotBlank()) {
                            Text(s.address, fontSize = 11.sp, color = FoodTheme.colors.onAccentSoftMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedVenue(venue: Venue, onClear: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        // Mismo caso que la tarjeta de sugerencia de arriba, en verde.
        color = FoodTheme.colors.successSoft
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Place, contentDescription = null, tint = FoodTheme.colors.successStrong, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(venue.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = FoodTheme.colors.onSuccessSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val place = listOf(venue.address.ifBlank { venue.city }, venue.country)
                    .filter { it.isNotBlank() }.joinToString(" · ")
                if (place.isNotBlank()) {
                    Text(place, fontSize = 11.sp, color = FoodTheme.colors.onSuccessSoftMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.vp_change), tint = FoodTheme.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun ExistingDishChip(plate: Plate, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = FoodTheme.colors.surface,
        modifier = Modifier.width(120.dp)
    ) {
        Column {
            AsyncImage(
                model = plate.imageUrl,
                contentDescription = plate.name,
                modifier = Modifier.fillMaxWidth().height(72.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(plate.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = FoodTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "★ %.1f".format(plate.averageScore),
                    fontSize = 10.sp,
                    color = FoodTheme.colors.orangeStrong,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
