package com.app.foodranker.ui.screens.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.data.model.categoryName
import com.app.foodranker.data.model.categoryType
import com.app.foodranker.ui.components.EmptyStateCentered
import com.app.foodranker.ui.components.PlateCardHorizontal
import com.app.foodranker.ui.theme.AppSpacing
import com.app.foodranker.ui.theme.*
import com.app.foodranker.utils.formatCompact
import com.app.foodranker.viewmodel.ExploreViewModel
import com.app.foodranker.viewmodel.SortOption
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.app.foodranker.R
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    onNavigateBack: () -> Unit,
    onPlateClick: (String) -> Unit,
    onUserClick: (String) -> Unit = {},
    startInUsersMode: Boolean = false,
    viewModel: ExploreViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(startInUsersMode) {
        if (startInUsersMode) viewModel.setSearchMode(com.app.foodranker.viewmodel.SearchMode.USERS)
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var isGridView  by remember { mutableStateOf(false) }
    val enPlatos = uiState.searchMode == com.app.foodranker.viewmodel.SearchMode.PLATES

    // ⚠️ Si el menu de orden se queda abierto y se cambia a Personas, su composable
    // desaparece pero la bandera sigue en true, y al volver a Platos el menu se abriria
    // solo. Se baja al salir del modo.
    LaunchedEffect(enPlatos) { if (!enPlatos) showSortMenu = false }

    Scaffold(
        containerColor = FoodTheme.colors.background,
        topBar = {
            Column(
                modifier = Modifier
                    .background(FoodTheme.colors.surface)
                    .padding(bottom = 8.dp)
            ) {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.ex_title), fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary)
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = FoodTheme.colors.textPrimary
                            )
                        }
                    },
                    actions = {
                        // Solo en Platos: en Personas estos dos controles no hacen nada
                        // -- isGridView y sortBy se leen despues del return@Column de la
                        // rama de usuarios--, y un boton que no hace nada miente.
                        if (enPlatos) {
                        IconButton(onClick = { isGridView = !isGridView }) {
                            Icon(
                                if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                contentDescription = stringResource(R.string.ex_toggle_view),
                                tint = FoodTheme.colors.textPrimary
                            )
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    Icons.Default.Sort,
                                    contentDescription = stringResource(R.string.ex_sort),
                                    tint = FoodTheme.colors.textPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                SortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(option.label),
                                                color = if (uiState.sortBy == option) FoodTheme.colors.orangeStrong else FoodTheme.colors.textPrimary,
                                                fontWeight = if (uiState.sortBy == option) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            viewModel.onSortChange(option)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        } // fin if enPlatos (cuadricula y orden)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
                )

                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = { viewModel.onQueryChange(it) },
                    placeholder = {
                        Text(stringResource(
                            if (enPlatos) R.string.ex_search_hint
                            else R.string.ex_search_hint_people
                        ))
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = FoodTheme.colors.textSecondary)
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.ex_clear),
                                    tint = FoodTheme.colors.textSecondary
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.screenHorizontal, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FoodTheme.colors.orangeStrong,
                        unfocusedBorderColor = FoodTheme.colors.divider
                    )
                )

                // Toggle Platos / Usuarios
                Row(
                    modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.searchMode == com.app.foodranker.viewmodel.SearchMode.PLATES,
                        onClick = { viewModel.setSearchMode(com.app.foodranker.viewmodel.SearchMode.PLATES) },
                        label = { Text(stringResource(R.string.ex_tab_plates)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OrangePrimary, selectedLabelColor = FoodTheme.colors.onOrange)
                    )
                    FilterChip(
                        selected = uiState.searchMode == com.app.foodranker.viewmodel.SearchMode.USERS,
                        onClick = { viewModel.setSearchMode(com.app.foodranker.viewmodel.SearchMode.USERS) },
                        label = { Text(stringResource(R.string.ex_tab_people)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OrangePrimary, selectedLabelColor = FoodTheme.colors.onOrange)
                    )
                }

                if (enPlatos) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.screenHorizontal, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { viewModel.onCategoryChange(null) },
                        label = { Text(stringResource(R.string.ex_all)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OrangePrimary,
                            selectedLabelColor = FoodTheme.colors.onOrange
                        )
                    )
                    PlateCategory.entries.forEach { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = { viewModel.onCategoryChange(category) },
                            label = { Text("${category.emoji} " + category.categoryName()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OrangePrimary,
                                selectedLabelColor = FoodTheme.colors.onOrange
                            )
                        )
                    }
                }
                } // fin if PLATES mode (categorías)
            }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {

            // Vista de usuarios
            if (uiState.searchMode == com.app.foodranker.viewmodel.SearchMode.USERS) {
                if (uiState.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(AppSpacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.userResults.isEmpty()) {
                            item {
                                EmptyStateCentered(
                                    title = stringResource(R.string.ex_no_results),
                                    message = stringResource(R.string.ex_try_username),
                                    modifier = Modifier.padding(vertical = 24.dp), icon = Icons.Outlined.SearchOff)
                            }
                        }
                        items(uiState.userResults, key = { it.id }) { user ->
                            UserResultCard(user = user, onClick = { onUserClick(user.id) })
                        }
                    }
                }
                return@Column
            }

            // Barra de estado de búsqueda
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screenHorizontal, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (uiState.isLoading) stringResource(R.string.ex_searching)
                    else pluralStringResource(
                        R.plurals.ex_found,
                        uiState.results.size,
                        uiState.results.size.formatCompact()
                    ),
                    fontSize = 14.sp, color = FoodTheme.colors.textSecondary
                )
                // ⚠️ Esto iba en naranja, alineado a la derecha y nombrando un criterio
                // de orden: lee como control. Y era un Text pelado -- el unico sitio
                // tocable era el icono de la barra. Ahora abre el mismo menu. El padding
                // no es decorativo: ensancha el area de toque, que con 12sp se queda muy
                // por debajo de los 48dp.
                Text(
                    text = stringResource(uiState.sortBy.label),
                    fontSize = 12.sp, color = FoodTheme.colors.orangeStrong, fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable { showSortMenu = true }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
                }
            } else {
            AnimatedContent(
                targetState = isGridView,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "explore_view_toggle"
            ) { gridView ->
            if (gridView) {
                // Vista cuadrícula
                if (uiState.results.isEmpty()) {
                    EmptyStateCentered(
                        title = stringResource(
                            if (uiState.query.isNotEmpty()) R.string.ex_no_results
                            else R.string.ex_nothing_here
                        ),
                        message = if (uiState.query.isNotEmpty())
                            stringResource(R.string.ex_check_spelling, uiState.query)
                        else stringResource(R.string.ex_change_category),
                        modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
                        icon = if (uiState.query.isNotEmpty()) Icons.Outlined.SearchOff else Icons.Outlined.Search
                    )
                } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(AppSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = uiState.results,
                        key = { _, plate -> plate.id }
                    ) { index, plate ->
                        var visible by remember { mutableStateOf(false) }
                        LaunchedEffect(plate.id) {
                            kotlinx.coroutines.delay(index * 40L)
                            visible = true
                        }
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.92f)
                        ) {
                            ExploreGridCard(plate = plate, onClick = { onPlateClick(plate.id) })
                        }
                    }
                }
                }
            } else {
                // Vista lista (gridView == false)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(AppSpacing.screenHorizontal),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = uiState.results,
                        key = { _, plate -> plate.id }
                    ) { index, plate ->
                        var visible by remember { mutableStateOf(false) }
                        LaunchedEffect(plate.id) {
                            kotlinx.coroutines.delay(index * 50L)
                            visible = true
                        }
                        AnimatedVisibility(
                            visible = visible,
                            enter = slideInVertically(initialOffsetY = { 80 }, animationSpec = tween(300)) + fadeIn(tween(300))
                        ) {
                            PlateCardHorizontal(
                                plate = plate,
                                position = index + 1,
                                onClick = { onPlateClick(plate.id) }
                            )
                        }
                    }

                    if (uiState.results.isEmpty()) {
                        item {
                            EmptyStateCentered(
                                title = stringResource(
                                    if (uiState.query.isNotEmpty()) R.string.ex_no_results
                                    else R.string.ex_nothing_here
                                ),
                                message = if (uiState.query.isNotEmpty())
                                    stringResource(R.string.ex_check_spelling, uiState.query)
                                else stringResource(R.string.ex_change_category),
                                modifier = Modifier.padding(vertical = 24.dp),
                                icon = if (uiState.query.isNotEmpty()) Icons.Outlined.SearchOff else Icons.Outlined.Search
                            )
                        }
                    }
                }
            }
            } // fin AnimatedContent gridView
            } // fin else (no loading)
        }
    }
}

@Composable
private fun ExploreGridCard(plate: com.app.foodranker.data.model.Plate, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
        shape = MaterialTheme.shapes.medium,
        // Era el unico Card de la app sin containerColor. Solo se ve el instante que
        // tarda en cargar la foto, pero sin esto heredaba el gris de Material.
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (plate.imageUrl.isNotEmpty()) {
                coil.compose.AsyncImage(
                    model = plate.imageUrl,
                    contentDescription = plate.name,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(
                                    plate.categoryType.gridColor(),
                                    plate.categoryType.gridColor().copy(alpha = 0.6f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Text(plate.categoryType.emoji, fontSize = 40.sp)
                }
            }
            // Gradiente + info
            Box(
                modifier = Modifier.fillMaxSize()
                    // ⚠️ Dos cosas iban mal en este degradado.
                    //
                    // 1. `startY = 100f` son PIXELES, no dp: donde empieza a oscurecer
                    //    dependia de la densidad de la pantalla. A 320 arranca al 24% de
                    //    la tarjeta; a 440 arrancaria mas arriba y se comeria mas foto.
                    //    Mismo fallo que ya se arreglo en la tarjeta de Inicio, aqui se
                    //    habia quedado. Con paradas fraccionarias da igual la densidad.
                    //
                    // 2. Solo llegaba a 0,75 en el borde de abajo, asi que el NOMBRE del
                    //    plato caia donde la opacidad ronda 0,50. Medido sobre una foto
                    //    blanca --un arroz, un mantel-- eso da 3,95, por debajo del 4,5
                    //    que pide 13sp en negrita. Ahora el bloque de texto entero queda
                    //    entre 0,57 y 0,80: de 4,9 para arriba en el peor caso.
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0.30f to androidx.compose.ui.graphics.Color.Transparent,
                            0.62f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
                            1.00f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f)
                        )
                    )
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = OrangePrimary
                ) {
                    Text(
                        "★ ${"%.1f".format(plate.averageScore)}",
                        color = FoodTheme.colors.onOrange,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    plate.name,
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    "${plate.city}, ${plate.country}",
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UserResultCard(user: com.app.foodranker.viewmodel.UserResult, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(FoodTheme.colors.divider), contentAlignment = Alignment.Center) {
                if (user.photoUrl.isNotEmpty()) {
                    coil.compose.AsyncImage(model = user.photoUrl, contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Text(user.name.firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.Bold,
                        color = FoodTheme.colors.textSecondary, fontSize = 18.sp)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(user.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FoodTheme.colors.textPrimary,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (user.bio.isNotEmpty()) Text(user.bio, fontSize = 13.sp, color = FoodTheme.colors.textSecondary, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (user.xp > 0) {
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    color = FoodTheme.colors.accentSoft) {
                    Text("${user.xp} XP", fontSize = 11.sp, color = FoodTheme.colors.onAccentSoft,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }
}

private fun com.app.foodranker.data.model.PlateCategory.gridColor() = when (this) {
    com.app.foodranker.data.model.PlateCategory.PASTA     -> androidx.compose.ui.graphics.Color(0xFFE8A838)
    com.app.foodranker.data.model.PlateCategory.SUSHI     -> androidx.compose.ui.graphics.Color(0xFF2D7AAF)
    com.app.foodranker.data.model.PlateCategory.BURGER    -> androidx.compose.ui.graphics.Color(0xFFBF4828)
    com.app.foodranker.data.model.PlateCategory.PIZZA     -> androidx.compose.ui.graphics.Color(0xFFD44030)
    com.app.foodranker.data.model.PlateCategory.TAPAS     -> androidx.compose.ui.graphics.Color(0xFFBF6840)
    com.app.foodranker.data.model.PlateCategory.RAMEN     -> androidx.compose.ui.graphics.Color(0xFFD47828)
    com.app.foodranker.data.model.PlateCategory.STEAK     -> androidx.compose.ui.graphics.Color(0xFF8B4040)
    com.app.foodranker.data.model.PlateCategory.SEAFOOD   -> androidx.compose.ui.graphics.Color(0xFF2090B0)
    com.app.foodranker.data.model.PlateCategory.DESSERT   -> androidx.compose.ui.graphics.Color(0xFFD46898)
    com.app.foodranker.data.model.PlateCategory.BREAKFAST -> androidx.compose.ui.graphics.Color(0xFFD4A828)
    com.app.foodranker.data.model.PlateCategory.SALAD     -> androidx.compose.ui.graphics.Color(0xFF4A9848)
    com.app.foodranker.data.model.PlateCategory.RICE      -> androidx.compose.ui.graphics.Color(0xFFD9A441)
    com.app.foodranker.data.model.PlateCategory.FISH      -> androidx.compose.ui.graphics.Color(0xFF3E8FA8)
    com.app.foodranker.data.model.PlateCategory.VEGGIE    -> androidx.compose.ui.graphics.Color(0xFF5A9A4A)
    com.app.foodranker.data.model.PlateCategory.EGGS      -> androidx.compose.ui.graphics.Color(0xFFE0B13A)
    com.app.foodranker.data.model.PlateCategory.SOUP      -> androidx.compose.ui.graphics.Color(0xFFC06838)
    com.app.foodranker.data.model.PlateCategory.SANDWICH  -> androidx.compose.ui.graphics.Color(0xFFC89050)
    com.app.foodranker.data.model.PlateCategory.OTHER     -> androidx.compose.ui.graphics.Color(0xFF787888)
}