package com.app.foodranker.ui.screens.discover

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.app.foodranker.ui.components.EmptyStateCentered
import com.app.foodranker.R
import com.app.foodranker.data.model.Plate
import com.app.foodranker.data.model.categoryType
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.ui.theme.*
import com.app.foodranker.ui.theme.categoryGradient
import com.app.foodranker.utils.votesLabel
import com.app.foodranker.viewmodel.AuthViewModel
import com.app.foodranker.viewmodel.DiscoverViewModel
import com.app.foodranker.viewmodel.LeagueViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    onNavigateToExplore: () -> Unit,
    onNavigateToExploreUsers: () -> Unit = {},
    onNavigateToAddPlate: () -> Unit,
    onNavigateToProfile: (String) -> Unit,
    onNavigateToPlateDetail: (String) -> Unit,
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToLeague: () -> Unit = {},
    onNavigateToNearby: () -> Unit = {},
    viewModel: DiscoverViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentUser = authViewModel.currentUser
    val currentUserId = viewModel.currentUserId
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val isOnline by viewModel.isOnline.collectAsState()

    // Snackbars
    LaunchedEffect(uiState.reportFeedback) {
        val msg = uiState.reportFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
        viewModel.clearReportFeedback()
    }

    // Save feedback — evento explícito del ViewModel, no un diff de savedPlateIds:
    // ese set lo escribe también la carga inicial, así que al abrir Discover con
    // platos ya guardados el diff los leía como "acabas de guardar" y soltaba el
    // snackbar sin que el usuario hubiera tocado nada.
    LaunchedEffect(uiState.saveFeedback) {
        val msg = uiState.saveFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.clearSaveFeedback()
    }

    // Reload on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadPlatesIfStale()
                currentUser?.uid?.let { viewModel.startListeningForNotifications(it) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(currentUserId) {
        if (currentUserId.isNotEmpty()) viewModel.startListeningForNotifications(currentUserId)
    }

    val currentTabPlates = when (uiState.selectedTab) {
        1    -> uiState.nearbyPlates
        2    -> uiState.followingPlates
        else -> uiState.plates
    }
    val topScore = uiState.plates.maxOfOrNull { it.averageScore } ?: 10.0

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Color(0xFF2A2A2A),  // tema-fijo: el snackbar es una pastilla oscura en los dos temas, como el de Material
                    contentColor = Color.White
                )
            }
        },
        containerColor = FoodTheme.colors.background,
        topBar = {
            RankingTopBar(
                unreadCount   = uiState.unreadNotificationCount,
                selectedTab   = uiState.selectedTab,
                isOnline      = isOnline,
                onSearch      = onNavigateToExplore,
                onNotifications = onNavigateToNotifications,
                onNearby      = onNavigateToNearby,
                onTabSelected = { viewModel.setTab(it) }
            )
        },
        bottomBar = {
            // Aquí había un `Column` que apilaba el banner de AdMob sobre la barra. Al
            // retirar la publicidad (2026-11-22) el Column se queda sin función: envolver
            // un único hijo añade un nodo de composición y nada más.
            RankingNavBar(
                onAddPlate = onNavigateToAddPlate,
                onLeague   = onNavigateToLeague,
                onProfile  = { onNavigateToProfile(currentUser?.uid ?: "") }
            )
        }
    ) { padding ->

        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = uiState.isLoading,
            onRefresh    = viewModel::loadPlates,
            state        = pullState,
            modifier     = Modifier.fillMaxSize().padding(padding)
        ) {
            // Seeding progress overlay
            val seeding = uiState.seedingProgress
            if (seeding != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("🌍", fontSize = 52.sp)
                        Text(stringResource(R.string.loading_plates), fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary)
                        LinearProgressIndicator(
                            progress = { if (seeding.second > 0) seeding.first.toFloat() / seeding.second else 0f },
                            modifier = Modifier.fillMaxWidth(0.7f),
                            color = OrangePrimary
                        )
                        Text("${seeding.first} / ${seeding.second}", color = FoodTheme.colors.textSecondary, fontSize = 13.sp)
                    }
                }
                return@PullToRefreshBox
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // Mission card — only while in progress
                val progress = uiState.dailyMissionProgress
                val goal     = uiState.dailyMissionGoal
                if (progress < goal) {
                    item(key = "mission") {
                        MissionCard(progress = progress, goal = goal, streak = uiState.voteStreak)
                    }
                }

                // Countdown + ticker
                item(key = "countdown") {
                    CountdownTickerRow(
                        missionGoal = uiState.dailyMissionGoal,
                        voteStreak  = uiState.voteStreak,
                        userCity    = uiState.userCity
                    )
                }

                // Empty / loading state
                if (currentTabPlates.isEmpty()) {
                    item(key = "empty") {
                        if (uiState.isLoading || uiState.isLoadingFollowing) {
                            Box(
                                Modifier.fillMaxWidth().padding(80.dp),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator(color = OrangePrimary) }
                        } else {
                            RankingEmptyState(
                                tab            = uiState.selectedTab,
                                userCity       = uiState.userCity,
                                onAddPlate     = onNavigateToAddPlate,
                                onExploreUsers = onNavigateToExploreUsers,
                                onSetCity      = { onNavigateToProfile(currentUserId) }
                            )
                        }
                    }
                    return@LazyColumn
                }

                // Ranked plate cards
                itemsIndexed(currentTabPlates, key = { _, p -> p.id }) { index, plate ->
                    val gapToTop = if (index == 0) null else {
                        val g = topScore - plate.averageScore
                        if (g < 0.05) null else g
                    }
                    RankedPlateCard(
                        rank     = index + 1,
                        plate    = plate,
                        gapToTop = gapToTop,
                        onClick  = { onNavigateToPlateDetail(plate.id) }
                    )
                }

                // Load more (Top tab only)
                if (uiState.hasMorePlates && uiState.selectedTab == 0 && currentTabPlates.isNotEmpty()) {
                    item(key = "loadmore") {
                        LaunchedEffect(Unit) { viewModel.loadMorePlates() }
                        Box(
                            Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isLoadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = OrangePrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Top bar ──────────────────────────────────────────────────────────────────

@Composable
private fun RankingTopBar(
    unreadCount: Int,
    selectedTab: Int,
    isOnline: Boolean,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onNearby: () -> Unit,
    onTabSelected: (Int) -> Unit
) {
    Surface(shadowElevation = 2.dp, color = FoodTheme.colors.surface) {
        Column {
            if (!isOnline) {
                // tema-fijo: franja de "sin conexion". Es un color de alarma, y una
                // alarma que cambia de tono segun el tema deja de leerse como alarma.
                Surface(color = Color(0xFFB71C1C), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.WifiOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(stringResource(R.string.offline_short), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Logo
                Surface(shape = RoundedCornerShape(10.dp), color = OrangePrimary, modifier = Modifier.size(32.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        // contraste-ok: es el LOGOTIPO de la marca, y WCAG 2.1 exime
                        // expresamente los logotipos del contraste mínimo (1.4.3). Esta "F"
                        // blanca sobre el naranja da 2,84, igual que las pastillas que sí se
                        // pasaron a `onOrange` en la v29 — la diferencia es que aquellas son
                        // texto que hay que LEER y esta es la identidad de la app. Si se
                        // cambia a negro, el icono de launcher y el de la ficha de Play
                        // dejan de parecerse a la cabecera.
                        Text("F", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                // `autoSize` y no un 20.sp a secas: la cabecera lleva el logo (32dp) y tres
                // botones de icono (48dp cada uno), asi que a la marca le quedan ~142dp de
                // los 360 del movil. A 20sp cabe justa; con el texto del sistema al 130%
                // pasa de ~125dp a ~163dp y se partia en dos lineas -- "FoodRanke" encima
                // de "r". Visto en el banco de pruebas el 2026-12-08.
                //
                // Encoger es mejor que las dos alternativas: `maxLines = 1` con ellipsis
                // deja la marca como "FoodRanke...", y clavar el tamano en dp para que no
                // escale le quita al usuario el ajuste de accesibilidad. Asi crece con el
                // sistema mientras quepa y solo entonces baja, nunca de 14sp.
                Text(
                    "FoodRanker",
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 20.sp),
                    color = FoodTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onNearby) {
                    Icon(Icons.Default.LocationOn, contentDescription = stringResource(R.string.cd_nearby_dishes), tint = FoodTheme.colors.textSecondary)
                }
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.cd_search), tint = FoodTheme.colors.textSecondary)
                }
                Box {
                    IconButton(onClick = onNotifications) {
                        Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.cd_notifications), tint = FoodTheme.colors.textSecondary)
                    }
                    if (unreadCount > 0) {
                        Badge(
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
                            containerColor = OrangePrimary
                        ) {
                            Text(unreadCount.coerceAtMost(99).toString(), fontSize = 9.sp, color = FoodTheme.colors.onOrange)
                        }
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor   = FoodTheme.colors.surface,
                // `orangeStrong`: esto pinta la ETIQUETA de la pestana seleccionada, que es
                // texto. El naranja de marca sobre la superficie clara da 2,84.
                contentColor     = FoodTheme.colors.orangeStrong,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        // contraste-ok: el SUBRAYADO de la pestaña, no su rótulo. Es un
                        // gráfico y la información ya la da el rótulo, que sí se pasó a
                        // `orangeStrong`. Dejarlo en el naranja de marca mantiene el
                        // subrayado reconocible.
                        color    = OrangePrimary
                    )
                }
            ) {
                // "Top semana" era mentira: la consulta ordena por nota sin filtrar fecha ninguna,
                // así que es el ranking de siempre, no el de esta semana.
                listOf(
                    stringResource(R.string.tab_top),
                    stringResource(R.string.tab_nearby),
                    stringResource(R.string.feed_following)
                ).forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick  = { onTabSelected(index) },
                        text = {
                            // Una línea: el TabRow reparte el ancho a partes iguales y
                            // tiene altura fija, así que con la fuente del sistema grande
                            // "Siguiendo" se partía a media palabra y dejaba la "o" sola
                            // en una segunda línea que además desbordaba la pestaña.
                            Text(
                                label,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                // ⚠️ Este color PISA al `contentColor` del TabRow de arriba:
                                // cambiar solo aquel no mueve nada, que es lo que pasó al
                                // primer intento. El naranja de marca a 13sp sobre la
                                // superficie clara da 2,84; `orangeStrong`, 4,91.
                                color = if (selectedTab == index) FoodTheme.colors.orangeStrong else FoodTheme.colors.textSecondary
                            )
                        }
                    )
                }
            }
        }
    }
}

// ── Bottom nav ────────────────────────────────────────────────────────────────

@Composable
private fun RankingNavBar(
    onAddPlate: () -> Unit,
    onLeague: () -> Unit,
    onProfile: () -> Unit
) {
    NavigationBar(containerColor = FoodTheme.colors.surface, tonalElevation = 0.dp) {
        NavigationBarItem(
            selected = true,
            onClick  = {},
            icon     = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
            label    = { Text(stringResource(R.string.nav_ranking), fontSize = 11.sp) },
            colors   = NavigationBarItemDefaults.colors(
                // El ICONO se queda en el naranja de marca: es un gráfico, y WCAG le pide
                // 3,0 en vez de 4,5. El RÓTULO no: son 11sp de texto, y a 2,84 no llega ni
                // al umbral de los gráficos. Medido en una captura del emulador, que daba
                // #FF6B35 en "Ranking" cuando el resto de la pantalla ya estaba corregido.
                selectedIconColor = OrangePrimary,
                selectedTextColor = FoodTheme.colors.orangeStrong,
                indicatorColor    = OrangePrimary.copy(alpha = 0.12f)
            )
        )
        NavigationBarItem(
            selected = false,
            onClick  = onAddPlate,
            icon = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(OrangePrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    // El "+" es el control principal de la app, no un adorno: aunque WCAG
                    // pida 3,0 a los gráficos y no 4,5, blanco sobre el naranja se queda en
                    // 2,84 y no llega ni a eso. Con `onOrange` sube a 7,41.
                    Icon(Icons.Default.Add, contentDescription = null, tint = FoodTheme.colors.onOrange, modifier = Modifier.size(22.dp))
                }
            },
            label  = { Text(stringResource(R.string.nav_upload), fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
                unselectedTextColor = FoodTheme.colors.textSecondary,
                indicatorColor      = Color.Transparent
            )
        )
        NavigationBarItem(
            selected = false,
            onClick  = onLeague,
            icon     = { Icon(Icons.Default.MilitaryTech, contentDescription = null) },
            label    = { Text(stringResource(R.string.nav_league), fontSize = 11.sp) },
            colors   = NavigationBarItemDefaults.colors(
                unselectedIconColor = FoodTheme.colors.textSecondary,
                unselectedTextColor = FoodTheme.colors.textSecondary
            )
        )
        NavigationBarItem(
            selected = false,
            onClick  = onProfile,
            icon     = { Icon(Icons.Default.Person, contentDescription = null) },
            label    = { Text(stringResource(R.string.nav_profile), fontSize = 11.sp) },
            colors   = NavigationBarItemDefaults.colors(
                unselectedIconColor = FoodTheme.colors.textSecondary,
                unselectedTextColor = FoodTheme.colors.textSecondary
            )
        )
    }
}

// ── Mission card ──────────────────────────────────────────────────────────────

@Composable
private fun MissionCard(progress: Int, goal: Int, streak: Int = 0) {
    val fraction = (progress.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        shape  = RoundedCornerShape(16.dp),
        // Era un `Color(0xFF1A2419)` clavado a mano y, al no pasar por el tema, IDENTICO
        // en claro y en oscuro. En claro daba 15,20 contra el fondo (la tarjeta mas
        // llamativa de la pantalla, por encima de los platos); en oscuro, 1,21: dejaba de
        // existir como tarjeta y quedaba el texto flotando sobre el fondo negro.
        // `check_theme_colors.py` no lo veia porque solo busca colores del tema CLARO
        // clavados, y este era oscuro.
        //
        // Los tokens verdes ya resuelven las dos cosas y son el patron de la casa: los
        // usan LeagueScreen (dos veces), VenuePicker y PlateDetailScreen. En oscuro lo que
        // dibuja la tarjeta es el BORDE (2,13 contra el fondo), no el relleno.
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.successSoft),
        border = BorderStroke(1.dp, FoodTheme.colors.successSoftBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.mission_title),
                        // 11,26 en claro y 12,48 en oscuro. El blanco de antes solo valia
                        // porque el fondo era negro en los dos temas.
                        color = FoodTheme.colors.onSuccessSoft,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (streak >= 2) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            // ⚠️ Esta pastilla de racha es la GEMELA de la de
                            // `CountdownTickerRow`, más abajo en este mismo fichero. Las dos
                            // estaban en blanco sobre un `0xFFFF6D00` clavado a mano, y al
                            // arreglar solo aquella esta se quedó rota. Si se toca una, la otra.
                            color = OrangePrimary
                        ) {
                            Text(
                                pluralStringResource(R.plurals.streak_days, streak, streak),
                                color = FoodTheme.colors.onOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.mission_progress, progress, goal, goal * 5),
                    // 5,15 en claro y 8,12 en oscuro, a 12sp (pide 4,5).
                    color = FoodTheme.colors.onSuccessSoftMuted,
                    fontSize = 12.sp
                )
            }
            // El anillo era de 52dp y ponia por si solo el suelo de altura de la
            // tarjeta: 52 mas el relleno. A 40dp sigue leyendose bien y deja de mandar.
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier  = Modifier.size(40.dp),
                    // El verde iba clavado tambien (0xFF4CAF50) y la pista era blanco al
                    // 15%, que sobre el relleno claro no se habria visto. `successStrong`
                    // da 4,83 en claro y 8,23 en oscuro sobre el nuevo relleno.
                    color     = FoodTheme.colors.successStrong,
                    trackColor = FoodTheme.colors.successSoftBorder,
                    strokeWidth = 4.dp
                )
                Text(
                    "$progress/$goal",
                    color = FoodTheme.colors.onSuccessSoft,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

// ── Reloj de la liga ────────────────────────────────────────────

/**
 * Lo que queda para el reinicio de la liga, con su reloj dentro.
 *
 * Es un composable propio y no un String calculado por quien lo pinta: así el latido
 * invalida SOLO este nodo de texto. Si el valor se leyera en el cuerpo de la fila, cada
 * tic volvería a componer también el AnimatedContent del carrusel y la pastilla de racha.
 */
@Composable
private fun LeagueCountdownText() {
    var remainingMs by remember { mutableLongStateOf(LeagueViewModel.millisUntilNextMonday()) }
    LaunchedEffect(Unit) {
        while (true) {
            // Latido adaptativo. Con más de una hora por delante no se enseñan segundos,
            // así que despertar cada segundo era repintar 59 veces lo mismo. Al cruzar la
            // hora se paga un último sueño largo (como mucho se entra en la cuenta fina
            // con 59 min y pico, no con 60 justos) y de ahí en adelante va a 1 Hz.
            delay(if (remainingMs > 3_600_000L) 60_000L else 1_000L)
            remainingMs = LeagueViewModel.millisUntilNextMonday()
        }
    }
    val totalSecs = (remainingMs / 1_000L).coerceAtLeast(0L)
    val days    = (totalSecs / 86_400L).toInt()
    val hours   = ((totalSecs % 86_400L) / 3_600L).toInt()
    val minutes = ((totalSecs % 3_600L) / 60L).toInt()
    val seconds = (totalSecs % 60L).toInt()
    // Antes ponía "5d 07:08:48": segundos que nadie mira a cinco días vista, y lo único
    // que obligaba a latir cada segundo. Ahora cada tramo enseña solo lo que se mueve.
    val countdownText = when {
        days > 0  -> stringResource(R.string.countdown_days_hours, days, hours)
        hours > 0 -> stringResource(R.string.countdown_hours_mins, hours, minutes)
        else      -> stringResource(R.string.countdown_mins_secs, minutes, seconds)
    }
    // `orangeStrong`, no `OrangePrimary`: a 12sp en negrita esto es texto normal para
    // WCAG (lo "grande" empieza en 14sp negrita), y el naranja de marca sobre el fondo
    // claro se queda en 2,84 de los 4,5 que pide. Con el token sube a 4,91 en claro y
    // 8,03 en oscuro, y sigue siendo naranja.
    Text(
        countdownText,
        color = FoodTheme.colors.orangeStrong,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp
    )
}

// ── Countdown + ticker ────────────────────────────────────────────────────────

@Composable
private fun CountdownTickerRow(missionGoal: Int, voteStreak: Int = 0, userCity: String = "") {
    // El carrusel y el reloj viven AQUÍ, no en el cuerpo de DiscoverScreen.
    //
    // Antes `remainingMs` se leía arriba (`val totalSecs = remainingMs / 1_000L`), y en
    // Compose leer un estado en el cuerpo de un composable invalida ese ámbito ENTERO:
    // cada segundo se volvían a ejecutar el Scaffold y el lambda de contenido del
    // LazyColumn de toda la pantalla. Las tarjetas se saltaban por tener los mismos
    // parámetros, pero el trabajo inútil era una vez por segundo mientras Inicio
    // estuviera abierto. Bajando el estado al hijo solo se invalida lo que cambia.
    //
    // De paso, al vivir dentro de un item del LazyColumn, los dos temporizadores se
    // cancelan solos cuando la fila se sale de pantalla al bajar por el ranking.

    // Los textos se leen FUERA del remember: su lambda no es componible y ahí no se puede
    // resolver un recurso. Van como claves para que la lista se rehaga si cambia el idioma.
    val tickerRanking = stringResource(R.string.ranking_updates_live)
    val tickerVotar = pluralStringResource(R.plurals.mission_cta, missionGoal, missionGoal)
    val tickerRecord = stringResource(R.string.ticker_city_record)
    // Decía "¡Nuevos platos añadidos cerca de ti!": una AFIRMACIÓN que la app no
    // comprueba. No sabe si hay platos nuevos, ni si están cerca, ni dónde estás — y en
    // la pestaña Cerca sin ciudad se leía tres centímetros encima de "Nos falta tu
    // ciudad". Ahora es una pregunta, como `ticker_city_record`: una pregunta no miente.
    //
    // Se condiciona a `userCity` y NO a `nearbyPlates`, que era lo primero que se pensó:
    // esa lista solo se carga al entrar en la pestaña Cerca (`DiscoverViewModel.setTab`),
    // así que en Top y en Siguiendo está vacía siempre y la condición habría escondido la
    // variante buena casi todo el rato. `userCity` sí se carga en la carga principal.
    //
    // La lista mantiene sus CUATRO mensajes en los dos casos: lo que cambia es el texto
    // del cuarto, no el tamaño. Si la lista pudiera encoger, `tickerMessages[tickerIdx]`
    // se saldría del índice entre recomposiciones.
    val tickerCerca = if (userCity.isNotEmpty())
        stringResource(R.string.ticker_nearby_city, userCity)
    else
        stringResource(R.string.ticker_nearby_anywhere)
    // Había un quinto mensaje, `league_resets_monday` ("La liga semanal reinicia cada
    // lunes"), que decía lo mismo que el contador que tiene justo al lado: una de cada
    // cinco rotaciones repetía la línea de arriba. Fuera el mensaje y fuera la cadena.
    val tickerMessages = remember(tickerRanking, tickerVotar, tickerRecord, tickerCerca) {
        listOf(tickerRanking, tickerVotar, tickerRecord, tickerCerca)
    }
    var tickerIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000L)
            tickerIdx = (tickerIdx + 1) % tickerMessages.size
        }
    }
    val tickerMessage = tickerMessages[tickerIdx]
    Surface(color = FoodTheme.colors.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Decía "Reset semanal del ranking", pero el ranking no se reinicia nunca:
                // lo que vuelve a empezar cada lunes es la liga.
                Text(stringResource(R.string.league_ends_in), color = FoodTheme.colors.textSecondary, fontSize = 12.sp)
                LeagueCountdownText()
                if (voteStreak >= 2) {
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        // Era un 0xFFFF6D00 clavado a mano: un segundo naranja, parecido
                        // pero distinto al de marca, e idéntico en los dos temas porque no
                        // pasaba por el tema. Ahora es el de marca y uno menos que mantener.
                        color = OrangePrimary
                    ) {
                        Text(
                            pluralStringResource(R.plurals.streak_days, voteStreak, voteStreak),
                            // Blanco sobre este naranja da 2,82 y no llega ni a texto
                            // grande. `onOrange` (negro) da 7,41. Es el mismo token que ya
                            // usan los botones naranjas desde la v28.
                            color = FoodTheme.colors.onOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            AnimatedContent(
                targetState = tickerMessage,
                // El fadeIn espera a que termine el fadeOut. Si solapan, los dos
                // mensajes se dibujan a la vez en la misma posición y el texto se
                // ve emborronado (AnimatedContent no los separa por sí solo).
                // SizeTransform en snap: si no, el ancho se anima entre mensajes de
                // distinta longitud y el ellipsis parpadea.
                transitionSpec = {
                    fadeIn(tween(250, delayMillis = 250)) togetherWith
                        fadeOut(tween(250)) using SizeTransform { _, _ -> snap() }
                },
                label = "ticker"
            ) { msg ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(modifier = Modifier.size(6.dp)) { drawCircle(Color(0xFF4CAF50)) }
                    Text(msg, color = FoodTheme.colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ── Ranked plate card ─────────────────────────────────────────────────────────

@Composable
private fun RankedPlateCard(
    rank: Int,
    plate: Plate,
    gapToTop: Double?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clickable { onClick() },
        shape     = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors    = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            // Background image or gradient
            if (plate.imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = plate.imageUrl,
                    contentDescription = plate.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(plate.categoryType.categoryGradient())),
                    contentAlignment = Alignment.Center
                ) {
                    Text(plate.categoryType.emoji, fontSize = 52.sp)
                }
            }

            // Dark gradient overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        // Paradas explícitas, no repartidas a tercios. Con el título a dos
                        // líneas el texto sube unos 20dp y ahí el velo repartido solo daba
                        // ~0,14 de negro: la segunda línea quedaba sobre la foto desnuda.
                        // Subiendo la parada transparente al 28% el oscurecido arranca
                        // antes y las DOS líneas tienen más velo que antes la única,
                        // mientras el centro de la foto se ve más limpio que con el 33%.
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.30f),
                            0.28f to Color.Transparent,
                            1.00f to Color.Black.copy(alpha = 0.80f)
                        )
                    )
            )

            // Rank badge — top left
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                shape    = RoundedCornerShape(8.dp),
                color    = Color.Black.copy(alpha = 0.65f)
            ) {
                Text(
                    when (rank) { 1 -> "🥇 #1"; 2 -> "🥈 #2"; 3 -> "🥉 #3"; else -> "#$rank" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Score badge — top right
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                shape    = RoundedCornerShape(8.dp),
                color    = OrangePrimary
            ) {
                Text(
                    "★ ${"%.1f".format(plate.averageScore)}",
                    color = FoodTheme.colors.onOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bottom info
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Dos líneas, no una: es el dato principal de la tarjeta y era el que se
                // cortaba ("Nachos con jalapeños, salsa de g..."). La tarjeta mide 190dp
                // fijos y este bloque está anclado abajo, así que la segunda línea crece
                // hacia dentro de la foto sin desbordar nada.
                Text(
                    plate.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // El recurso se lee fuera: buildString no es componible.
                val gapRecord = stringResource(R.string.gap_to_record, "%.1f")
                // Orden: sitio primero, recuento despues. Esto va a `maxLines = 1`, asi
                // que lo que no quepa se pierde por la derecha -- y con el orden anterior
                // (`local · N votos · ciudad`) la primera en caerse era la CIUDAD, que es
                // justo el dato que dice si el plato te pilla cerca. El recuento de votos
                // es el mas prescindible de los tres, asi que se va al final.
                //
                // `votesLabel()` se anade siempre y sin separador delante: es el ancla que
                // garantiza que ningun " · " se quede colgando cuando falten local o ciudad.
                val subtitle = buildString {
                    if (plate.restaurantName.isNotEmpty()) append("${plate.restaurantName} · ")
                    if (!plate.city.isNullOrEmpty()) append("${plate.city} · ")
                    append(plate.totalRatings.votesLabel())
                    if (gapToTop != null && gapToTop < 1.5) {
                        append(" · " + gapRecord.format(gapToTop))
                    }
                }
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ── Empty state ───────────────────────────────────────────────────────────────

// ── Estado vacio del ranking ────────────────────────────────────────

/**
 * Pintaba un emoji a 52sp y un parrafo, y SOLO la pestana "Siguiendo" ofrecia un boton:
 * las otras tres pedian una accion ("publica una comida real con foto", "configura tu
 * ciudad en tu perfil") y no daban forma ninguna de hacerla. El parametro `onExplore` se
 * pasaba desde arriba y no se usaba dentro: el cable de un boton que alguien quito.
 *
 * Ahora usa `EmptyStateCentered`, que es el componente de estado vacio del resto de la
 * app -- Explorar, Que pido aqui y Perfil lo usan en nueve sitios y este era el unico que
 * iba por libre. Con el llegan hechos el boton bien pintado (`onOrange` sobre naranja,
 * 7,41), un icono vectorial en lugar de un emoji que cada movil dibuja a su manera, y un
 * titulo en negrita: antes el "titulo" era la primera linea de la cadena, separada del
 * resto con un \n a mano.
 *
 * Las cuatro ramas tienen salida. La de "Cerca sin ciudad" lleva al perfil, donde el
 * lapiz de la barra superior abre la hoja con el campo de ciudad.
 */
@Composable
private fun RankingEmptyState(
    tab: Int,
    userCity: String,
    onAddPlate: () -> Unit,
    onExploreUsers: () -> Unit,
    onSetCity: () -> Unit
) {
    when {
        // Cerca sin ciudad en el perfil: el unico caso cuya salida no es publicar.
        tab == 1 && userCity.isEmpty() -> EmptyStateCentered(
            title       = stringResource(R.string.empty_nearby_no_city_title),
            message     = stringResource(R.string.empty_nearby_no_city_msg),
            icon        = Icons.Outlined.LocationOff,
            actionLabel = stringResource(R.string.empty_set_city_cta),
            onAction    = onSetCity
        )
        tab == 1 -> EmptyStateCentered(
            title       = stringResource(R.string.empty_nearby_city_title, userCity),
            message     = stringResource(R.string.empty_nearby_city_msg),
            icon        = Icons.Outlined.LocationOn,
            actionLabel = stringResource(R.string.add_title),
            onAction    = onAddPlate
        )
        tab == 2 -> EmptyStateCentered(
            title       = stringResource(R.string.empty_following_title),
            message     = stringResource(R.string.empty_following_msg),
            icon        = Icons.Outlined.Group,
            actionLabel = stringResource(R.string.explore_users),
            onAction    = onExploreUsers
        )
        else -> EmptyStateCentered(
            title       = stringResource(R.string.empty_ranking_title),
            message     = stringResource(R.string.empty_ranking_msg),
            icon        = Icons.Outlined.Restaurant,
            actionLabel = stringResource(R.string.add_title),
            onAction    = onAddPlate
        )
    }
}

