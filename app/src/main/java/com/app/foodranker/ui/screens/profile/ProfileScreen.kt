package com.app.foodranker.ui.screens.profile

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.os.Build
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.annotation.RequiresApi
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.app.foodranker.utils.Fallos
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.app.foodranker.ui.components.EmptyStateCentered
import com.app.foodranker.data.model.Plate
import com.app.foodranker.data.model.categoryType
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.ui.theme.*
import com.app.foodranker.ui.theme.cardGradient
import com.app.foodranker.utils.RewardManager
import com.app.foodranker.utils.ShareManager
import com.app.foodranker.utils.formatCompact
import com.app.foodranker.viewmodel.AuthViewModel
import com.app.foodranker.viewmodel.ProfileViewModel
import androidx.compose.ui.text.style.TextOverflow

// El arranque del degradado de la cabecera. Esta aqui, y no suelto dentro de
// ProfileHero, porque la barra superior lo reutiliza al bajar: si cada uno llevara su
// propio literal, cambiar el degradado dejaria la barra de otro color sin avisar.
private val CabeceraOscura = Color(0xFF1A0A00)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: String,
    onNavigateBack: () -> Unit,
    onSignOut: () -> Unit,
    onNavigateToPlate: (String) -> Unit = {},
    onNavigateToFollowList: (profileUserId: String, followers: Boolean) -> Unit = { _, _ -> },
    onNavigateToPrivacy: () -> Unit = {},
    onNavigateToBloqueados: () -> Unit = {},
    onNavigateToTerms: () -> Unit = {},
    onNavigateToReferral: () -> Unit = {},
    onAccountDeleted: () -> Unit = onSignOut,
    viewModel: ProfileViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    // La cabecera del perfil es un degradado oscuro y ocupa la zona de la barra de
    // estado: sin esto los iconos del sistema salen oscuros sobre oscuro.
    LightStatusBarIcons()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val currentUser = authViewModel.currentUser
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showEditPlateId by remember { mutableStateOf<String?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    // Id de texto del error al corregir el nombre de un plato, o null. Vive aqui y no
    // en la hoja porque quien conoce el veredicto es el ViewModel, no la hoja.
    var renameError by remember { mutableStateOf<Int?>(null) }
    var menuBloqueo by remember { mutableStateOf(false) }
    var confirmarBloqueo by remember { mutableStateOf(false) }
    var denunciando by remember { mutableStateOf(false) }

    // ON_RESUME carga el perfil tanto en la primera apertura como al volver.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.loadProfileIfStale(userId)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.error) {
        val msg = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    LaunchedEffect(uiState.mensaje) {
        val msg = uiState.mensaje ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.limpiarMensaje()
    }

    // Pedir la reseña aquí y no al publicar: `AddPlateState.Success` se emite al guardar
    // y el plato nace PENDIENTE, así que la moderación aún puede tumbarlo. Estos ya están
    // aprobados, o sea que son platos que de verdad salieron bien.
    //
    // Se filtra por `status` y no se usa `uiState.plates.size`: el perfil propio enseña
    // también los pendientes a propósito (para que tu plato recién subido no parezca
    // perdido), así que contar la lista entera volvería a meter los no aprobados.
    //
    // El diálogo no debe salir encima de otra pantalla: la petición a Play tarda, y en
    // ese rato el usuario puede haberse ido. La condición mira el ciclo de vida de ESTE
    // destino, que es el `LocalLifecycleOwner` de arriba —en Compose Navigation cada
    // destino tiene el suyo—, y no el de la Activity, que seguiría en RESUMED aunque la
    // pantalla hubiese cambiado.
    //
    // ⚠️ Un `DisposableEffect` que marque "ya no estoy" NO basta, y fue el primer
    // intento: la app anima la salida durante 200 ms, así que entre pulsar Atrás y morir
    // la composición hay una ventana en la que seguiría diciendo que sí. Y con la app en
    // segundo plano la composición tampoco muere. El estado del destino cubre los dos:
    // deja de ser RESUMED al empezar a salir y al irse la app atrás.
    LaunchedEffect(uiState.isOwnProfile, uiState.plates) {
        if (!uiState.isOwnProfile) return@LaunchedEffect
        val aprobados = uiState.plates.count {
            it.status == com.app.foodranker.data.model.PlateStatus.APPROVED
        }
        com.app.foodranker.utils.GestorDeResenas.pideSiProcedeDesde(context, aprobados) {
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
    }

    // El estado de la lista vive AQUI, no dentro del contenido, porque la barra superior
    // tiene que saber si ya se ha bajado: se declara antes del Scaffold porque `topBar`
    // se evalua antes que el cuerpo.
    val listState = rememberLazyListState()

    // La barra es transparente sobre la cabecera y se vuelve opaca al bajar. El umbral
    // es menor que los 156.dp que tarda la cabecera en descubrirla, para que el color ya
    // este puesto cuando las fotos de los platos pasen por debajo.
    val umbral = with(LocalDensity.current) { 120.dp.toPx() }
    val hayCabeceraDetras = !uiState.hayBloqueo && !uiState.isLoading
    val barraSobreContenido by remember(umbral) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > umbral
        }
    }
    // Se tine con el oscuro de la cabecera y NO con `surface` a proposito: los iconos son
    // blancos y la pantalla fuerza los de la barra de estado en claro con
    // LightStatusBarIcons(). Un fondo claro aqui arreglaria los iconos de la app y
    // dejaria los del sistema blancos sobre blanco. Asi los dos siguen siendo correctos.
    // Sin cabecera detras (perfil bloqueado o cargando) va opaca desde el principio: ahi
    // el fondo es `background`, y en tema claro el boton de volver atras desaparecia.
    val fondoBarra by animateColorAsState(
        targetValue = if (barraSobreContenido || !hayCabeceraDetras) CabeceraOscura else Color.Transparent,
        label = "fondoBarraPerfil"
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = FoodTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                    }
                },
                actions = {
                    if (uiState.isOwnProfile) {
                        IconButton(
                            onClick = {
                                val name = uiState.user?.name ?: authViewModel.currentUser?.displayName ?: "Yo"
                                ShareManager.shareProfile(context, userId, name)
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.prof_share), tint = Color.White)
                        }
                        IconButton(onClick = { showEditSheet = true }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.prof_edit), tint = Color.White)
                        }
                        IconButton(onClick = { authViewModel.signOut(); onSignOut() }) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = stringResource(R.string.prof_sign_out), tint = Color.White)
                        }
                    } else if (currentUser != null && currentUser.uid != userId) {
                        // Bloquear vive en un menú y no en un botón suelto: no es algo que
                        // deba poder pulsarse sin querer al volver atrás.
                        // El mismo aviso que da el botón grande de la pantalla de
                        // perfil bloqueado. Hasta ahora desbloquear desde el menú
                        // llamaba sin callback, así que si fallaba no se decía nada:
                        // el menú se cerraba y el perfil seguía bloqueado sin más.
                        val desbloqueoHecho = stringResource(R.string.block_undone)
                        val desbloqueoFallo = stringResource(R.string.block_failed)
                        Box {
                            IconButton(onClick = { menuBloqueo = true }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.block_action),
                                    tint = Color.White
                                )
                            }
                            DropdownMenu(
                                expanded = menuBloqueo,
                                onDismissRequest = { menuBloqueo = false },
                                containerColor = FoodTheme.colors.surface
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (uiState.loBloqueeYo) R.string.block_unblock
                                                else R.string.block_action
                                            ),
                                            color = FoodTheme.colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Block,
                                            contentDescription = null,
                                            tint = FoodTheme.colors.textSecondary
                                        )
                                    },
                                    onClick = {
                                        menuBloqueo = false
                                        if (uiState.loBloqueeYo) {
                                            viewModel.desbloquear(userId) { ok ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (ok) desbloqueoHecho else desbloqueoFallo
                                                    )
                                                }
                                            }
                                        } else confirmarBloqueo = true
                                    }
                                )
                                // Denunciar va junto a bloquear y no en un botón aparte:
                                // son las dos cosas que se hacen con una persona que
                                // molesta, y bloquear sigue siendo la primera. Son
                                // distintas y las dos hacen falta: bloquear te protege a
                                // ti y es inmediato; denunciar avisa de que esa cuenta es
                                // un problema para todos, y eso lo revisa una persona.
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.prof_report_user),
                                            color = FoodTheme.colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Flag,
                                            contentDescription = null,
                                            tint = FoodTheme.colors.textSecondary
                                        )
                                    },
                                    onClick = {
                                        menuBloqueo = false
                                        denunciando = true
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = fondoBarra)
            )
        }
    ) { paddingValues ->
        if (uiState.hayBloqueo) {
            // Ni foto, ni nombre, ni platos: el ViewModel no ha traído nada. Lo único
            // que se ofrece es deshacerlo, y solo a quien lo hizo.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Block,
                    contentDescription = null,
                    tint = FoodTheme.colors.textSecondary,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.block_profile_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = FoodTheme.colors.textPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        if (uiState.loBloqueeYo) R.string.block_profile_mine
                        else R.string.block_profile_theirs
                    ),
                    fontSize = 14.sp,
                    color = FoodTheme.colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (uiState.loBloqueeYo) {
                    Spacer(Modifier.height(24.dp))
                    val textoHecho = stringResource(R.string.block_undone)
                    val textoFallo = stringResource(R.string.block_failed)
                    Button(onClick = {
                        viewModel.desbloquear(userId) { ok ->
                            scope.launch {
                                snackbarHostState.showSnackbar(if (ok) textoHecho else textoFallo)
                            }
                        }
                    }) {
                        Text(stringResource(R.string.block_unblock))
                    }
                }
            }
        } else if (uiState.isLoading) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(220.dp)
                        .background(com.app.foodranker.ui.components.shimmerBrush()))
                }
                item { Spacer(Modifier.height(16.dp)) }
                items(6) { rowIdx ->
                    if (rowIdx % 2 == 0) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.app.foodranker.ui.components.PlateCardSkeleton(modifier = Modifier.weight(1f).aspectRatio(0.85f))
                            com.app.foodranker.ui.components.PlateCardSkeleton(modifier = Modifier.weight(1f).aspectRatio(0.85f))
                        }
                    }
                }
            }
        } else {
            // Volver al inicio al cambiar de tab para evitar posición obsoleta.
            //
            // El guardia NO sobra. `LaunchedEffect` también corre en la PRIMERA
            // composición, así que tras recrearse la Activity -- girar el móvil, cambiar
            // a oscuro, subir la letra, o cambiar el idioma desde esta misma pantalla --
            // esto tiraba a la basura la posición que `rememberLazyListState` acababa de
            // restaurar, y el perfil volvía arriba del todo. Se ve en el banco.
            //
            // `remember` y no `rememberSaveable` a propósito: cada instancia nueva de la
            // composición tiene que empezar con el guardia bajado para saltarse su
            // primera pasada. Guardado valdría `true` al restaurar y el efecto volvería
            // a disparar, que es justo lo que se quiere evitar.
            var yaCompuesto by remember { mutableStateOf(false) }
            LaunchedEffect(uiState.activeTab) {
                if (yaCompuesto) listState.scrollToItem(0) else yaCompuesto = true
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // El contenido ocupa la pantalla entera a propósito (la cabecera se
                // dibuja bajo la barra de estado), así que el inset inferior hay que
                // sumarlo a mano: con solo 40.dp fijos, las últimas filas quedaban
                // tapadas por la barra de navegación en móviles de 3 botones.
                contentPadding = PaddingValues(
                    bottom = 40.dp + WindowInsets.navigationBars
                        .asPaddingValues().calculateBottomPadding()
                )
            ) {
                // Hero banner con foto
                item {
                    ProfileHero(
                        name = uiState.user?.name ?: currentUser?.displayName ?: stringResource(R.string.det_user_fallback),
                        photoUrl = uiState.user?.photoUrl ?: currentUser?.photoUrl?.toString() ?: "",
                        paddingTop = paddingValues.calculateTopPadding(),
                        bio = uiState.user?.bio ?: "",
                        city = uiState.user?.city ?: "",
                        website = uiState.user?.website ?: ""
                    )
                }

                // Red social propia (seguidores / siguiendo) "" mismo dato que en perfiles ajenos
                if (uiState.isOwnProfile) {
                    item {
                        ProfileSocialSummary(
                            followerCount = uiState.followerCount,
                            followingCount = uiState.followingCount,
                            onFollowersClick = { onNavigateToFollowList(userId, true) },
                            onFollowingClick = { onNavigateToFollowList(userId, false) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // Botón seguir (solo perfil ajeno)
                if (!uiState.isOwnProfile) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val fondoSeguir = if (uiState.isFollowing) FoodTheme.colors.divider else OrangePrimary
                            val tintaSeguir = if (uiState.isFollowing) FoodTheme.colors.textPrimary else FoodTheme.colors.onOrange
                            Button(
                                onClick = { viewModel.toggleFollow(userId) },
                                modifier = Modifier.weight(0.9f),
                                enabled = !uiState.isTogglingFollow,
                                // Los colores `disabled` repiten los de siempre A PROPÓSITO.
                                // Aquí el botón no está "inactivo", está ocupado: dejar que
                                // Material lo tiñera de gris lo haría parecer roto, y el
                                // indicador (que hereda el color de contenido) se perdería
                                // encima. Es el caso B de F19.
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = fondoSeguir,
                                    contentColor = tintaSeguir,
                                    disabledContainerColor = fondoSeguir,
                                    disabledContentColor = tintaSeguir
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (uiState.isTogglingFollow) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = tintaSeguir
                                    )
                                } else {
                                    Text(
                                        if (uiState.isFollowing) stringResource(R.string.prof_following) else stringResource(R.string.prof_follow),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.weight(1.1f),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                // Dos cosas, y hacen falta las dos. Sin `weight(1f)` las
                                // columnas se miden en orden: "Seguidores", que es más
                                // largo, se queda con el ancho que necesita y a
                                // "Siguiendo" le tocan las sobras -- al 130% de fuente no
                                // le llegaban y la palabra se partía: "Siguie / ndo".
                                //
                                // ⚠️ Pero el `weight` SOLO empeora la cosa, y hicieron
                                // falta tres vueltas de banco para dar con la medida. La
                                // fila útil son 656px menos 24 de hueco = 632, así que
                                // con pesos 1/1 cada columna se queda en 158 y
                                // "Seguidores" mide 152: con 8dp de hueco a cada lado se
                                // partían las DOS, y con 2dp se partía esta por una letra.
                                // Por eso el botón cede peso (0,9 contra 1,1): los
                                // contadores son dos palabras largas y "Seguir" es una
                                // corta. Así la columna son 173px y el texto 165.
                                // El hueco de 2dp no encoge el área pulsable: con `weight`
                                // la columna ya ocupa su mitad entera, y `clickable` va
                                // por fuera del `padding`.
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onNavigateToFollowList(userId, true) }
                                        .padding(horizontal = 2.dp, vertical = 8.dp)
                                ) {
                                    Text(uiState.followerCount.formatCompact(), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.orangeStrong)
                                    Text(stringResource(R.string.prof_followers), fontSize = 11.sp, color = FoodTheme.colors.textSecondary)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onNavigateToFollowList(userId, false) }
                                        .padding(horizontal = 2.dp, vertical = 8.dp)
                                ) {
                                    Text(uiState.followingCount.formatCompact(), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.orangeStrong)
                                    Text(stringResource(R.string.prof_following), fontSize = 11.sp, color = FoodTheme.colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // Tarjeta de nivel y XP
                item {
                    val xp = uiState.user?.xp ?: 0
                    val badges = uiState.user?.badges ?: emptyList()
                    LevelCard(xp = xp, badges = badges, leagueWins = uiState.leagueWins)
                }

                // Rival card (own profile, rival found)
                uiState.nearbyRival?.takeIf { uiState.isOwnProfile }?.let { rival ->
                    item {
                        RivalCard(
                            rivalName = rival.name,
                            rivalXp = rival.xp,
                            gap = uiState.nearbyRivalGap
                        )
                    }
                }

                // Stats 2x2
                item {
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); visible = true }
                    AnimatedVisibility(
                        visible = visible,
                        enter = slideInVertically(initialOffsetY = { 60 }, animationSpec = tween(500)) + fadeIn(tween(500))
                    ) {
                        val likesReceived = uiState.plates.sumOf { it.likes }
                        ProfileStats2x2(
                            totalPlates    = uiState.plates.size,
                            likesReceived  = likesReceived,
                            likesGiven     = uiState.likesGiven,
                            ratingsGiven   = uiState.ratingsGiven,
                            cityRank       = uiState.cityRank,
                            city           = uiState.user?.city ?: ""
                        )
                    }
                }

                // Tabs Mis platos / Guardados (solo perfil propio)
                item {
                    if (uiState.isOwnProfile) {
                        TabRow(
                            selectedTabIndex = when (uiState.activeTab) {
                                com.app.foodranker.viewmodel.ProfileTab.MY_PLATES -> 0
                                com.app.foodranker.viewmodel.ProfileTab.SAVED -> 1
                                com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS -> 2
                            },
                            containerColor = FoodTheme.colors.surface,
                            contentColor = OrangePrimary,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(
                                        tabPositions[when (uiState.activeTab) {
                                            com.app.foodranker.viewmodel.ProfileTab.MY_PLATES -> 0
                                            com.app.foodranker.viewmodel.ProfileTab.SAVED -> 1
                                            com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS -> 2
                                        }]
                                    ),
                                    // contraste-ok: el SUBRAYADO de la pestaña, no su rótulo.
                                    // Los tres rótulos ya usan `orangeStrong`; esto es el
                                    // gráfico que los acompaña.
                                    color = OrangePrimary
                                )
                            }
                        ) {
                            Tab(
                                selected = uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.MY_PLATES,
                                onClick = { viewModel.setTab(com.app.foodranker.viewmodel.ProfileTab.MY_PLATES) },
                                text = { Text(stringResource(R.string.prof_tab_my_plates, uiState.plates.size), fontWeight = FontWeight.Medium,
                                    // Tres pestanas en 360.dp dejan ~88.dp utiles por una, y
                                    // "Guardados (0)" a 14 sp no cabe: Compose la partia en
                                    // mitad de palabra ("Guardado" / "s (0)"). A 12 sp la
                                    // palabra si cabe, asi que en dos lineas parte por el
                                    // espacio y el contador se sigue viendo -- con una sola
                                    // linea se perdia, que es justo el dato que informa.
                                    // El Ellipsis queda de red por si crece la fuente.
                                    fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.MY_PLATES) FoodTheme.colors.orangeStrong else FoodTheme.colors.textSecondary) }
                            )
                            Tab(
                                selected = uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.SAVED,
                                onClick = { viewModel.setTab(com.app.foodranker.viewmodel.ProfileTab.SAVED) },
                                text = { Text(stringResource(R.string.prof_tab_saved, uiState.savedPlates.size), fontWeight = FontWeight.Medium,
                                    // Tres pestanas en 360.dp dejan ~88.dp utiles por una, y
                                    // "Guardados (0)" a 14 sp no cabe: Compose la partia en
                                    // mitad de palabra ("Guardado" / "s (0)"). A 12 sp la
                                    // palabra si cabe, asi que en dos lineas parte por el
                                    // espacio y el contador se sigue viendo -- con una sola
                                    // linea se perdia, que es justo el dato que informa.
                                    // El Ellipsis queda de red por si crece la fuente.
                                    fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.SAVED) FoodTheme.colors.orangeStrong else FoodTheme.colors.textSecondary) }
                            )
                            Tab(
                                selected = uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS,
                                onClick = { viewModel.setTab(com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS) },
                                text = { Text(stringResource(R.string.prof_tab_lists, uiState.collections.size), fontWeight = FontWeight.Medium,
                                    // Tres pestanas en 360.dp dejan ~88.dp utiles por una, y
                                    // "Guardados (0)" a 14 sp no cabe: Compose la partia en
                                    // mitad de palabra ("Guardado" / "s (0)"). A 12 sp la
                                    // palabra si cabe, asi que en dos lineas parte por el
                                    // espacio y el contador se sigue viendo -- con una sola
                                    // linea se perdia, que es justo el dato que informa.
                                    // El Ellipsis queda de red por si crece la fuente.
                                    fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS) FoodTheme.colors.orangeStrong else FoodTheme.colors.textSecondary) }
                            )
                        }
                    } else {
                        ProfileSectionTitle(
                            title = stringResource(R.string.prof_public_plates),
                            subtitle = stringResource(
                                R.string.prof_posts_count,
                                uiState.plates.size.formatCompact()
                            ),
                            icon = Icons.Outlined.Collections,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
                        )
                    }
                }

                // Contenido según tab activo
                // Tab Colecciones
                if (uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS && uiState.isOwnProfile) {
                    item {
                        CollectionsSection(
                            collections = uiState.collections,
                            collectionPlates = uiState.collectionPlates,
                            isLoadingCollectionPlates = uiState.isLoadingCollectionPlates,
                            onCreateCollection = { name, emoji -> viewModel.createCollection(name, emoji) },
                            onDeleteCollection = { id -> viewModel.deleteCollection(id) },
                            onCollectionTap = { plateIds -> viewModel.loadCollectionPlates(plateIds) },
                            onClearCollectionPlates = { viewModel.clearCollectionPlates() },
                            onNavigateToPlate = onNavigateToPlate
                        )
                    }
                }

                val displayedPlates = when {
                    uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.SAVED && uiState.isOwnProfile -> uiState.savedPlates
                    uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.COLLECTIONS -> emptyList()
                    else -> uiState.plates
                }

                if (uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.SAVED && uiState.isOwnProfile && uiState.savedPlates.isEmpty()) {
                    item {
                        EmptyStateCentered(
                            title = stringResource(R.string.prof_empty_saved),
                            message = stringResource(R.string.prof_empty_saved_hint),
                            icon = Icons.Default.Star,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 24.dp)
                        )
                    }
                }

                // Grid de platos o empty state
                if (displayedPlates.isEmpty() && !(uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.SAVED && uiState.isOwnProfile)) {
                    item {
                        EmptyStateCentered(
                            title = if (uiState.isOwnProfile) stringResource(R.string.prof_empty_gallery) else stringResource(R.string.prof_empty_posts),
                            message = if (uiState.isOwnProfile) {
                                stringResource(R.string.prof_empty_posts_hint)
                            } else {
                                stringResource(R.string.prof_empty_other)
                            },
                            icon = Icons.Default.Collections,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
                        )
                    }
                } else if (displayedPlates.isNotEmpty()) {
                    val plateRows = displayedPlates.chunked(2)
                    items(plateRows.size) { rowIndex ->
                        val rowPlates = plateRows[rowIndex]
                        val rowKey = rowPlates.joinToString { it.id }
                        var visible by remember(rowKey) { mutableStateOf(false) }
                        LaunchedEffect(rowKey) {
                            kotlinx.coroutines.delay(rowIndex * 60L)
                            visible = true
                        }
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(250)) + slideInVertically(tween(280)) { 30 }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPlates.forEach { plate ->
                                    PlateGridItem(
                                        plate = plate,
                                        modifier = Modifier.weight(1f),
                                        showEditButton = uiState.isOwnProfile && uiState.activeTab == com.app.foodranker.viewmodel.ProfileTab.MY_PLATES,
                                        onEdit = { showEditPlateId = plate.id },
                                        onClick = { onNavigateToPlate(plate.id) }
                                    )
                                }
                                if (rowPlates.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Zona de cuenta al final (propio perfil): no interrumpe el grid de platos
                if (uiState.isOwnProfile) {
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    item {
                        ProfileAccountDangerZone(
                            deleteError = deleteError,
                            isDeleting = uiState.isDeletingAccount,
                            onDeleteClick = { showDeleteDialog = true },
                            onPrivacy = onNavigateToPrivacy,
                            onBloqueados = onNavigateToBloqueados,
                            onTerms = onNavigateToTerms,
                            onReferral = onNavigateToReferral,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }

    // Bottom sheet editar plato
    showEditPlateId?.let { plateId ->
        val plate = uiState.plates.find { it.id == plateId }
        if (plate != null) {
            EditPlateSheet(
                plate = plate,
                nameError = renameError,
                onNameEdited = { if (renameError != null) renameError = null },
                onDismiss = { showEditPlateId = null; renameError = null },
                onSave = { nombre, desc ->
                    viewModel.updatePlateDescription(plateId, desc)
                    if (nombre.trim() == plate.name.trim()) {
                        // Nombre intacto: no se molesta al servidor.
                        showEditPlateId = null
                        renameError = null
                    } else {
                        // La hoja NO se cierra hasta saber si el servidor lo aceptó: si
                        // cerrara y el nombre se quedara igual, parecería que se ha
                        // perdido el cambio sin decir por qué.
                        renameError = null
                        viewModel.renamePlate(plateId, nombre) { resultado ->
                            when (resultado) {
                                ProfileViewModel.ResultadoRenombrar.OK -> {
                                    showEditPlateId = null
                                    renameError = null
                                }
                                ProfileViewModel.ResultadoRenombrar.SOLO_COSMETICO ->
                                    renameError = R.string.prof_plate_name_only_cosmetic
                                ProfileViewModel.ResultadoRenombrar.ERROR ->
                                    renameError = R.string.prof_plate_name_error
                            }
                        }
                    }
                },
                onDelete = {
                    viewModel.deletePlate(plateId)
                    showEditPlateId = null
                }
            )
        }
    }

    // Bottom sheet editar perfil
    if (showEditSheet) {
        EditProfileSheet(
            currentBio = uiState.user?.bio ?: "",
            currentCity = uiState.user?.city ?: "",
            currentWebsite = uiState.user?.website ?: "",
            isSaving = uiState.isSavingProfile,
            onDismiss = { showEditSheet = false },
            onSave = { bio, city, website ->
                viewModel.updateProfile(bio, city, website) { showEditSheet = false }
            }
        )
    }

    // Diálogo confirmación eliminar cuenta
    if (denunciando) {
        // Mismo diálogo que las denuncias de plato y comentario, para que denunciar se
        // haga igual en toda la app. Los motivos sí son otros: aquí se denuncia a una
        // persona por cómo se comporta, no un contenido concreto.
        com.app.foodranker.ui.screens.platedetail.ReportReasonDialog(
            title = stringResource(R.string.prof_report_user),
            reasons = listOf(
                stringResource(R.string.prof_reason_harass),
                stringResource(R.string.prof_reason_impersonate),
                stringResource(R.string.prof_reason_spam)
            ),
            onDismiss = { denunciando = false },
            onSelect = { reason ->
                denunciando = false
                viewModel.denunciarUsuario(userId, reason)
            }
        )
    }

    if (confirmarBloqueo) {
        val nombre = uiState.user?.name?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.user_fallback_name)
        val textoHecho = stringResource(R.string.block_done)
        val textoFallo = stringResource(R.string.block_failed)
        AlertDialog(
            onDismissRequest = { confirmarBloqueo = false },
            title = {
                Text(
                    stringResource(R.string.block_confirm_title, nombre),
                    fontWeight = FontWeight.Bold,
                    color = FoodTheme.colors.textPrimary
                )
            },
            // Se dice lo que hace ANTES de hacerlo, y entero: que deja de verse, que
            // deja de poder interactuar y que los seguimientos se deshacen. Un bloqueo
            // que hace más de lo que anunció es un bloqueo en el que no se confía.
            text = {
                Text(
                    stringResource(R.string.block_confirm_body),
                    fontSize = 14.sp,
                    color = FoodTheme.colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBloqueo = false
                    viewModel.bloquear(userId) { ok ->
                        scope.launch {
                            snackbarHostState.showSnackbar(if (ok) textoHecho else textoFallo)
                        }
                    }
                }) { Text(stringResource(R.string.block_action), color = FoodTheme.colors.errorStrong) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBloqueo = false }) {
                    Text(stringResource(R.string.action_cancel), color = FoodTheme.colors.textSecondary)
                }
            },
            containerColor = FoodTheme.colors.surface
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.prof_delete_q), fontWeight = FontWeight.Bold, color = FoodTheme.colors.errorStrong) },
            text = {
                Text(
                    stringResource(R.string.prof_delete_bullets),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteAccount(
                        onSuccess = {
                            authViewModel.signOut()
                            onAccountDeleted()
                        },
                        onError = { error -> deleteError = error }
                    )
                }) {
                    Text(stringResource(R.string.prof_delete_forever), color = FoodTheme.colors.errorStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = FoodTheme.colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProfileSectionTitle(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FoodTheme.colors.orangeStrong,
                modifier = Modifier.size(24.dp)
            )
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = FoodTheme.colors.textPrimary)
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, fontSize = 12.sp, color = FoodTheme.colors.textSecondary, lineHeight = 16.sp)
    }
}

@Composable
private fun ProfileSocialSummary(
    followerCount: Int,
    followingCount: Int,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.cardRaised)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileSocialChip(
                    value = followerCount.formatCompact(),
                    label = stringResource(R.string.prof_followers),
                    onClick = onFollowersClick
                )
                Box(modifier = Modifier.width(1.dp).height(36.dp).background(FoodTheme.colors.divider))
                ProfileSocialChip(
                    value = followingCount.formatCompact(),
                    label = stringResource(R.string.prof_following),
                    onClick = onFollowingClick
                )
            }
        }
    }
}

@Composable
private fun ProfileSocialChip(value: String, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = FoodTheme.colors.orangeStrong)
        Text(label, fontSize = 12.sp, color = FoodTheme.colors.textSecondary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProfileMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color,
    arrowTint: Color = FoodTheme.colors.textSecondary,
    backgroundColor: Color = OrangePrimary.copy(alpha = 0.06f),
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(title, fontSize = 14.sp, color = FoodTheme.colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    if (subtitle != null) {
                        Text(subtitle, fontSize = 11.sp, color = FoodTheme.colors.textSecondary)
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = arrowTint)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileAccountDangerZone(
    deleteError: String?,
    isDeleting: Boolean,
    onDeleteClick: () -> Unit,
    onPrivacy: () -> Unit,
    onBloqueados: () -> Unit,
    onTerms: () -> Unit,
    onReferral: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val ctxAjustes = androidx.compose.ui.platform.LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.card)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.prof_account),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = FoodTheme.colors.textSecondary,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
            )

            HorizontalDivider(color = FoodTheme.colors.divider.copy(alpha = 0.85f))

            ProfileMenuRow(
                icon = Icons.Default.CardGiftcard,
                title = stringResource(R.string.prof_invite),
                subtitle = stringResource(R.string.prof_invite_sub),
                iconTint = FoodTheme.colors.orangeStrong,
                arrowTint = FoodTheme.colors.orangeStrong,
                backgroundColor = FoodTheme.colors.accentSoft,
                onClick = onReferral
            )

            Spacer(Modifier.height(6.dp))

            // Solo desde Android 13: LocaleManager es de API 33 y antes no existe el idioma
            // por aplicación. Una fila que no lleva a ninguna parte es peor que no tenerla,
            // así que en 8–12 la app sigue el idioma del móvil, como siempre.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Esta fila abría Ajustes → Idioma de la aplicación con un Intent. Se cambió
                // por un selector propio el 2026-11-15, porque esa pantalla la pone cada
                // fabricante y MIUI la tiene rota: su AppLocalePickerActivity se estrella en
                // su propio onCreate (NPE, ActionBar nulo, línea 82) y, si entraba en NUESTRA
                // tarea, Android terminaba toda la pila con ella y el usuario veía desaparecer
                // FoodRanker creyendo que había petado la app.
                //
                // El FLAG_ACTIVITY_NEW_TASK que había aquí evitaba que se nos llevara por
                // delante, pero no arreglaba lo de fondo: Ajustes seguía cayéndose y el
                // usuario seguía sin poder cambiar de idioma. Un runCatching tampoco servía
                // de nada — la excepción ocurre en otro proceso, no hay nada que capturar.
                //
                // Llamando a LocaleManager no hay pantalla ajena de por medio. Es la misma API
                // que usa Ajustes, así que la elección se guarda en el sistema igual y sigue
                // viéndose ahí: no duplicamos estado ni tenemos que persistir nada.
                // `rememberSaveable` y no `remember`: la app no fija orientación ni
                // declara `configChanges`, así que girar el móvil recrea la Activity y
                // con `remember` el diálogo desaparecía. Reproducido en el banco girando,
                // y también al pasar a tema oscuro y al subir la letra al 130%.
                //
                // No hace que el diálogo reaparezca después de elegir idioma: `elegir`
                // pone esto a false ANTES de llamar a `aplicarIdiomaDeLaApp`, así que lo
                // que se guarda es false y la recreación que provoca el cambio encuentra
                // el diálogo ya cerrado.
                var mostrarDialogoIdioma by rememberSaveable { mutableStateOf(false) }

                // Se lee en cada recomposición a propósito, sin cachear: al aplicar un idioma
                // el sistema recrea la Activity, así que el valor siempre llega fresco.
                val idiomaActual = idiomaDeLaApp(ctxAjustes)

                // Las opciones viven aquí y no en locales_config.xml porque son dos listas
                // distintas: la del XML se la lee Android, esta la pinta la app. Al añadir un
                // idioma hay que tocar las dos, y además la carpeta values-xx.
                val opcionesIdioma = listOf(
                    null to R.string.lang_system,
                    "es" to R.string.lang_es,
                    "en" to R.string.lang_en
                )

                ProfileMenuRow(
                    icon = Icons.Outlined.Language,
                    title = stringResource(R.string.prof_language),
                    // El subtítulo deja de ser un texto fijo y dice en qué idioma está la app
                    // ahora mismo. Es gratis teniendo ya el dato y ahorra abrir el diálogo
                    // solo para mirar.
                    subtitle = stringResource(
                        opcionesIdioma.firstOrNull { it.first == idiomaActual }?.second
                            ?: R.string.lang_system
                    ),
                    iconTint = FoodTheme.colors.orangeStrong,
                    onClick = { mostrarDialogoIdioma = true }
                )

                if (mostrarDialogoIdioma) {
                    AlertDialog(
                        onDismissRequest = { mostrarDialogoIdioma = false },
                        title = {
                            Text(stringResource(R.string.lang_dialog_title), fontWeight = FontWeight.Bold)
                        },
                        text = {
                            // El scroll NO es por si acaso: en horizontal la pantalla mide
                            // 720 de alto y las tres opciones no caben. "English" quedaba
                            // CORTADO por abajo y no se podía pulsar -- o sea que alguien
                            // con el móvil de lado no podía poner la app en inglés. Visto
                            // en el banco abriendo el diálogo ya en horizontal, así que es
                            // anterior al arreglo del giro, no consecuencia suya.
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                opcionesIdioma.forEach { (etiqueta, texto) ->
                                    val elegir = {
                                        mostrarDialogoIdioma = false
                                        aplicarIdiomaDeLaApp(ctxAjustes, etiqueta)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            // El clic va en toda la fila, no solo en el
                                            // círculo: un RadioButton suelto es un objetivo
                                            // de 20 dp y se falla.
                                            .clickable(onClick = elegir)
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = etiqueta == idiomaActual,
                                            onClick = elegir,
                                            // Sin colores, `selectedColor` sale de
                                            // `colorScheme.primary`, o sea el naranja de
                                            // marca: medido en la captura, 2,69 sobre el
                                            // fondo del diálogo con umbral 3,0 de
                                            // gráfico. Y el punto es lo ÚNICO que
                                            // distingue la opción elegida. Con
                                            // `orangeStrong`, 4,66 en claro y 5,97 en
                                            // oscuro. Es el único RadioButton de la app.
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = FoodTheme.colors.orangeStrong
                                            )
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(texto))
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { mostrarDialogoIdioma = false }) {
                                Text(stringResource(R.string.action_cancel), color = FoodTheme.colors.textSecondary)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            ProfileMenuRow(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.prof_notifications),
                subtitle = stringResource(R.string.prof_notifications_sub),
                iconTint = FoodTheme.colors.orangeStrong,
                onClick = {
                    // Se abren los ajustes del sistema en vez de montar interruptores
                    // propios: desde Android 8 cada canal (likes, moderación, recordatorio)
                    // se activa o silencia ahí, y duplicarlo daría dos mandos para lo mismo
                    // que acabarían contradiciéndose.
                    val abrir = runCatching {
                        ctxAjustes.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctxAjustes.packageName)
                        )
                    }
                    if (abrir.isFailure) {
                        // Algunos fabricantes no traen esa pantalla: se cae a la ficha de la app.
                        runCatching {
                            ctxAjustes.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.fromParts("package", ctxAjustes.packageName, null))
                            )
                        }
                    }
                }
            )

            Spacer(Modifier.height(6.dp))

            ProfileMenuRow(
                icon = Icons.Default.Block,
                title = stringResource(R.string.block_list_entry),
                iconTint = FoodTheme.colors.orangeStrong,
                onClick = onBloqueados
            )

            Spacer(Modifier.height(6.dp))

            ProfileMenuRow(
                icon = Icons.Outlined.Lock,
                title = stringResource(R.string.prof_privacy),
                iconTint = FoodTheme.colors.orangeStrong,
                onClick = onPrivacy
            )

            Spacer(Modifier.height(6.dp))

            ProfileMenuRow(
                icon = Icons.AutoMirrored.Outlined.Article,
                title = stringResource(R.string.prof_terms),
                iconTint = FoodTheme.colors.orangeStrong,
                onClick = onTerms
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = FoodTheme.colors.divider.copy(alpha = 0.85f))

            Surface(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.prof_delete_account),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = FoodTheme.colors.textPrimary
                        )
                        Text(
                            stringResource(R.string.prof_delete_warn),
                            fontSize = 12.sp,
                            color = FoodTheme.colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = FoodTheme.colors.textSecondary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (deleteError != null) {
                        Text(deleteError, color = FoodTheme.colors.errorStrong, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    OutlinedButton(
                        onClick = onDeleteClick,
                        enabled = !isDeleting,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FoodTheme.colors.errorStrong),
                        border = BorderStroke(1.dp, FoodTheme.colors.errorStrong.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isDeleting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = FoodTheme.colors.errorStrong, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.prof_delete_account_cta))
                        }
                    }
                    Text(
                        stringResource(R.string.prof_delete_detail),
                        fontSize = 11.sp,
                        color = FoodTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHero(
    name: String, photoUrl: String,
    paddingTop: androidx.compose.ui.unit.Dp,
    bio: String = "", city: String = "", website: String = ""
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // heightIn y no height: la cabecera lleva hasta cuatro lineas debajo del avatar
            // (nombre, bio, ciudad y web) y con la letra del sistema grande no caben en una
            // altura fija -- la columna va alineada abajo, asi que lo que se sale es el
            // avatar por arriba. Con un minimo se conserva el aspecto de siempre y crece
            // solo cuando hace falta.
            .heightIn(min = 220.dp + paddingTop)
            // F9. Encima van el nombre, la bio y la ciudad, los tres en BLANCO, y caen
            // entre la segunda y la tercera parada -- no sobre la ultima, asi que medir
            // solo el tono final no vale. Con `OrangePrimary -> FF8C42` el peor punto de
            // cada texto daba 2,51 / 2,14 / 1,91. Los dos tonos de abajo no son nuevos:
            // BF3D10 es el de la pantalla de Entrada y A33308 el de Publicar plato.
            // Ahora el peor punto da 5,99 / 4,99 / 5,14, comprobado ademas a tres
            // alturas distintas de barra de estado.
            .background(Brush.verticalGradient(listOf(CabeceraOscura, Color(0xFFBF3D10), Color(0xFFA33308))))
    ) {
        // Brillo tipo "historias" detrás del avatar y scrim superior legible sobre la barra
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(100.dp + paddingTop)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                    )
                )
        )
        // Círculos decorativos
        Box(modifier = Modifier.size(200.dp).offset(x = 220.dp, y = (-40).dp).background(Color.White.copy(alpha = 0.05f), CircleShape))
        Box(modifier = Modifier.size(120.dp).offset(x = (-30).dp, y = 120.dp).background(Color.White.copy(alpha = 0.05f), CircleShape))

        Column(
            // El `top = paddingTop` es el que impide que el avatar se suba a la barra.
            // `heightIn(min=)` deja crecer la caja, pero la columna va pegada ABAJO: en
            // cuanto su contenido pasa del mínimo, la caja mide justo lo que la columna y
            // el avatar aterriza en y=0 -- o sea bajo la barra de estado, pisando los
            // iconos de compartir, editar y salir, que se dibujan encima. Con el hueco
            // reservado no puede subir de ahí. `paddingTop` ya trae barra de estado + alto
            // de la barra superior (sale de `paddingValues` del Scaffold), y a altura
            // mínima no cambia nada: el sobrante se reparte arriba por el alineado.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(top = paddingTop, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Foto con anillo tipo "historia" suave sobre blanco
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .background(
                            brush = Brush.sweepGradient(
                                listOf(OrangePrimary, Color.White.copy(alpha = 0.95f), StarYellow.copy(alpha = 0.9f), OrangePrimary)
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(108.dp)
                            .background(Color.White, CircleShape)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(FoodTheme.colors.divider),
                    contentAlignment = Alignment.Center
                ) {
                    if (photoUrl.isNotEmpty()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = stringResource(R.string.prof_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(52.dp), tint = FoodTheme.colors.textSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(name, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White)
            if (bio.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(bio, fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp))
            }
            if (city.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        Icons.Outlined.LocationOn,
                        contentDescription = null,
                        // 0.85 y no 0.75: a 12sp esto es texto normal y pide 4,5. Al 75%
                        // sobre el degradado nuevo se queda en 4,32; al 85% da 5,14.
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(city, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                }
            }
            if (website.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { abrirWeb(context, website) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Link,
                        contentDescription = null,
                        // Mismo 0.85 que la ciudad, y por el mismo motivo: a 12sp esto es
                        // texto normal y pide 4,5. Medido sobre el degradado de la cabecera.
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        website,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        textDecoration = TextDecoration.Underline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Abre la web del perfil en el navegador.
 *
 * El esquema se anade si falta porque `isValidWebsite` acepta el dominio a secas
 * (`instagram.com/alguien`), que es como lo escribe casi todo el mundo, y un Intent con una
 * Uri sin esquema no lo resuelve nadie: saldria el "no hay ninguna aplicacion que pueda
 * abrir esto".
 *
 * El try no sobra aunque la direccion este validada: en un movil sin navegador
 * `startActivity` lanza ActivityNotFoundException y se llevaria la app por delante.
 */
private fun abrirWeb(context: android.content.Context, website: String) {
    val url = if (website.startsWith("http://") || website.startsWith("https://"))
        website else "https://$website"
    try {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    } catch (e: Exception) {
        Fallos.reportar(e, "perfil: abrir la web")
    }
}

@Composable
private fun ProfileStats2x2(
    totalPlates: Int,
    likesReceived: Int,
    likesGiven: Int,
    ratingsGiven: Int,
    cityRank: Int = 0,
    city: String = ""
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.cardRaised)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem(
                    totalPlates.formatCompact(),
                    stringResource(R.string.prof_plates_published),
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider()
                StatItem(likesReceived.formatCompact(), stringResource(R.string.prof_likes_received), modifier = Modifier.weight(1f))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = FoodTheme.colors.divider)
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem(likesGiven.formatCompact(), stringResource(R.string.prof_likes_given), modifier = Modifier.weight(1f))
                VerticalDivider()
                StatItem(ratingsGiven.formatCompact(), stringResource(R.string.prof_ratings_given), modifier = Modifier.weight(1f))
            }
            if (cityRank > 0 && city.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = FoodTheme.colors.divider)
                StatItem(
                    value = stringResource(R.string.prof_city_rank_value, cityRank, city),
                    label = stringResource(R.string.prof_city_rank),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(40.dp)
            .background(FoodTheme.colors.divider)
    )
}

@Composable
fun StatItem(value: String, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(text = value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.orangeStrong, textAlign = TextAlign.Center)
        Spacer(Modifier.height(2.dp))
        Text(text = label, fontSize = 11.sp, color = FoodTheme.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    currentBio: String,
    currentCity: String,
    currentWebsite: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var bio     by remember { mutableStateOf(currentBio) }
    var city    by remember { mutableStateOf(currentCity) }
    var website by remember { mutableStateOf(currentWebsite) }

    val websiteValid = website.isBlank() || isValidWebsite(website)

    // Receta de "hoja que cabe", copiada de `EmailAuthSheet`, donde se aprendio
    // rompiendola dos veces (v24 y v25). Aqui no se habia aplicado nunca: es el fallo F2
    // de la revision de UI, y en `25_editar_perfil.png` se ve que del boton naranja de
    // guardar solo asoma el borde superior, por debajo de la barra de navegacion.
    //
    // Son tres cosas, y la primera es la que de verdad rompia:
    //
    // 1. Sin `skipPartiallyExpanded` la hoja se abre a MEDIA PANTALLA. Este formulario
    //    son tres campos mas el boton y no cabe en esa mitad: lo que sobra queda fuera de
    //    la parte visible y SOLO se alcanza arrastrando la hoja hacia arriba, cosa que
    //    nadie adivina.
    // 2. `ModalBottomSheet` CONSUME los insets de la barra de navegacion, asi que dentro
    //    de su contenido `navigationBarsPadding()` no anade nada. Hay que leer el inset
    //    crudo con `asPaddingValues()`, que ese consumo no toca.
    // 3. Ese hueco va FUERA del `verticalScroll`. Metido dentro se convierte en espacio al
    //    final del contenido desplazable, la hoja se sigue extendiendo hasta el fondo y el
    //    ultimo elemento cae igual bajo la barra.
    //
    // El teclado lo lleva `imePadding` DENTRO del scroll: ese inset no esta consumido, y
    // asi el contenido se puede desplazar por encima del teclado. Sin el, al tocar
    // "Ciudad" el teclado tapa justo el boton de guardar.
    val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = estadoHoja) {
        Box(modifier = Modifier.padding(bottom = huecoBarra)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = FoodTheme.colors.orangeStrong, modifier = Modifier.size(26.dp))
                    Text(stringResource(R.string.prof_edit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary)
                }

                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= com.app.foodranker.utils.InputLimits.BIO) bio = it },
                    label = { Text(stringResource(R.string.prof_bio_label)) },
                    placeholder = { Text(stringResource(R.string.prof_bio_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.small,
                    supportingText = { Text("${bio.length}/${com.app.foodranker.utils.InputLimits.BIO}", color = FoodTheme.colors.textSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FoodTheme.colors.orangeStrong,
                        focusedLabelColor = FoodTheme.colors.orangeStrong
                    )
                )

                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= com.app.foodranker.utils.InputLimits.CITY) city = it },
                    label = { Text(stringResource(R.string.prof_city)) },
                    placeholder = { Text(stringResource(R.string.prof_city_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    leadingIcon = {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = FoodTheme.colors.textSecondary)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FoodTheme.colors.orangeStrong,
                        focusedLabelColor = FoodTheme.colors.orangeStrong
                    )
                )

                OutlinedTextField(
                    value = website,
                    onValueChange = { if (it.length <= com.app.foodranker.utils.InputLimits.WEBSITE) website = it },
                    label = { Text(stringResource(R.string.prof_web)) },
                    placeholder = { Text(stringResource(R.string.prof_web_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = !websiteValid,
                    supportingText = if (!websiteValid) {
                        { Text(stringResource(R.string.prof_web_invalid), color = FoodTheme.colors.errorStrong, fontSize = 11.sp) }
                    } else null,
                    shape = MaterialTheme.shapes.small,
                    leadingIcon = {
                        Icon(Icons.Outlined.Link, contentDescription = null, tint = FoodTheme.colors.textSecondary)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FoodTheme.colors.orangeStrong,
                        focusedLabelColor = FoodTheme.colors.orangeStrong
                    )
                )

                Button(
                    onClick = { onSave(bio, city, website) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = !isSaving && websiteValid,
                    shape = MaterialTheme.shapes.medium,
                    // F19: se apaga por dos motivos. Con la web mal escrita va en gris,
                    // que es la senal de "arregla eso primero". Guardando sigue naranja,
                    // para que el indicador (negro) no desaparezca en tema oscuro.
                    colors = botonNaranjaColors(ocupado = isSaving)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = FoodTheme.colors.onOrange)
                    } else {
                        Text(stringResource(R.string.prof_save_changes), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun isValidWebsite(input: String): Boolean {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.contains(" ")) return false
    // Acepta dominio simple (algo.algo) o URL con esquema http(s)
    val pattern = Regex(
        pattern = "^(https?://)?([\\w-]+\\.)+[a-zA-Z]{2,}(/[\\w\\-./?%&=#@]*)?$"
    )
    return pattern.matches(trimmed)
}

@Composable
private fun LevelCard(xp: Int, badges: List<String>, leagueWins: Int = 0) {
    val level = RewardManager.getLevel(xp)
    val progress = RewardManager.getProgress(xp)
    val nextXP = RewardManager.getNextLevelXP(xp)
    var badgeDetail by remember { mutableStateOf<RewardManager.Badge?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.cardRaised)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(level.emoji, fontSize = 28.sp)
                    Column {
                        Text(stringResource(R.string.prof_level_xp), fontSize = 11.sp, color = FoodTheme.colors.textSecondary, fontWeight = FontWeight.Medium)
                        Text(stringResource(level.nameRes), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = FoodTheme.colors.textPrimary)
                        Text(stringResource(R.string.prof_xp, xp), fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
                    }
                }
                if (level.number < 6) {
                    Text("🎯 $nextXP XP", fontSize = 12.sp, color = FoodTheme.colors.orangeStrong, fontWeight = FontWeight.Medium)
                }
            }

            // Barra de progreso
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                // 8dp de alto sobre `divider`: OrangePrimary se queda en 2,29 con umbral
                // 3,0 de grafico. No es el caso de la barra de 3dp de Publicar plato
                // (2,84, 0,16 corto y marcada contraste-ok): aqui falta 0,71 y la barra
                // es el grafico principal de la tarjeta. `orangeStrong` da 3,97.
                color = FoodTheme.colors.orangeStrong,
                trackColor = FoodTheme.colors.divider
            )

            if (badges.isNotEmpty()) {
                Text(stringResource(R.string.prof_badges_hint), fontSize = 13.sp, color = FoodTheme.colors.textSecondary, fontWeight = FontWeight.Medium)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    lazyItems(badges.distinct(), key = { it }) { badgeId ->
                        val badge = RewardManager.getBadge(badgeId)
                        if (badge != null) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                // `accentSoft`/`onAccentSoft` y no el naranja de marca con
                                // alpha: a 12 sp el texto naranja sobre su propio tinte se
                                // queda en 2,39 de contraste.
                                color = FoodTheme.colors.accentSoft,
                                tonalElevation = 0.dp,
                                modifier = Modifier.clickable { badgeDetail = badge }
                            ) {
                                Text(
                                    // El campeón semanal se puede ganar muchas veces, pero
                                    // los logros son un conjunto sin repetición: sin este
                                    // contador, ganar cinco ligas se vería igual que ganar una.
                                    if (badge.id == "league_winner" && leagueWins > 1)
                                        stringResource(R.string.prof_badge_times,
                                            "${badge.emoji} " + stringResource(badge.nameRes), leagueWins)
                                    else "${badge.emoji} " + stringResource(badge.nameRes),
                                    fontSize = 12.sp,
                                    color = FoodTheme.colors.onAccentSoft,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    badgeDetail?.let { b ->
        AlertDialog(
            onDismissRequest = { badgeDetail = null },
            title = { Text("${b.emoji} " + stringResource(b.nameRes), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(b.descriptionRes), fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = { badgeDetail = null }) {
                    Text(stringResource(R.string.prof_understood), color = FoodTheme.colors.orangeStrong, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionsSection(
    collections: List<com.app.foodranker.data.model.PlateCollection>,
    collectionPlates: List<Plate>,
    isLoadingCollectionPlates: Boolean,
    onCreateCollection: (String, String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onCollectionTap: (List<String>) -> Unit,
    onClearCollectionPlates: () -> Unit,
    onNavigateToPlate: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newEmoji by remember { mutableStateOf("★") }
    var openCollection by remember { mutableStateOf<com.app.foodranker.data.model.PlateCollection?>(null) }
    var collectionToDelete by remember { mutableStateOf<com.app.foodranker.data.model.PlateCollection?>(null) }

    val emojiOptions = listOf("★","♥","◆","♦","♠","♣","✿","♪","☺","✓","●","▲")

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.prof_my_lists), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = FoodTheme.colors.textPrimary)
            TextButton(onClick = { showCreate = true }) {
                Text(stringResource(R.string.prof_new_list), color = FoodTheme.colors.orangeStrong, fontWeight = FontWeight.Medium)
            }
        }

        if (collections.isEmpty()) {
            EmptyStateCentered(
                title = stringResource(R.string.prof_no_lists),
                message = stringResource(R.string.prof_lists_hint),
                icon = Icons.Default.Star,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            collections.forEach { col ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        openCollection = col
                        onCollectionTap(col.plateIds)
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.small, color = OrangePrimary.copy(alpha = 0.1f)) {
                            Text(col.emoji, fontSize = 24.sp, modifier = Modifier.padding(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(col.name, fontWeight = FontWeight.SemiBold, color = FoodTheme.colors.textPrimary)
                            Text(pluralStringResource(R.plurals.prof_list_plates, col.plateIds.size, col.plateIds.size), fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = FoodTheme.colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        IconButton(onClick = { collectionToDelete = col }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete),
                                tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet: platos de la lista seleccionada
    openCollection?.let { col ->
        // F12, pero NO la receta completa, y a proposito: esta hoja lleva dentro un
        // `LazyVerticalGrid`, que ya se desplaza solo. Meterlo en un `verticalScroll`
        // es justo lo que hace reventar a Compose con "measured with infinity maximum
        // height constraints"; aqui probablemente lo salvaria su `heightIn(max = 500.dp)`,
        // pero seria fragil y no aporta nada.
        //
        // Lo que SI le faltaba: `skipPartiallyExpanded`, porque sin el la hoja sale a
        // media pantalla y la rejilla aparece cortada por abajo; y el hueco de la barra,
        // que va fuera para que la ultima fila no quede bajo los botones.
        val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                openCollection = null
                onClearCollectionPlates()
            },
            sheetState = estadoHoja
        ) {
          Box(modifier = Modifier.padding(bottom = huecoBarra)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(col.emoji, fontSize = 22.sp)
                    Text(col.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary)
                    Spacer(Modifier.weight(1f))
                    Text(pluralStringResource(R.plurals.prof_list_plates, col.plateIds.size, col.plateIds.size), fontSize = 13.sp, color = FoodTheme.colors.textSecondary)
                }

                if (isLoadingCollectionPlates) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
                    }
                } else if (collectionPlates.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (col.plateIds.isEmpty()) stringResource(R.string.prof_list_empty) else stringResource(R.string.prof_plates_load_fail),
                            color = FoodTheme.colors.textSecondary, textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 500.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(collectionPlates) { plate ->
                            Card(
                                modifier = Modifier
                                    .aspectRatio(0.85f)
                                    .clickable {
                                        openCollection = null
                                        onClearCollectionPlates()
                                        onNavigateToPlate(plate.id)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Box {
                                    if (plate.imageUrl.isNotEmpty()) {
                                        AsyncImage(
                                            model = plate.imageUrl,
                                            contentDescription = plate.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(
                                                Brush.verticalGradient(listOf(OrangePrimary.copy(alpha = 0.3f), OrangePrimary.copy(alpha = 0.7f)))
                                            ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(plate.categoryType.emoji, fontSize = 40.sp)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                                                startY = 0.4f
                                            ))
                                    )
                                    Text(
                                        plate.name,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
          }
        }
    }

    // Confirmación antes de borrar una lista
    collectionToDelete?.let { col ->
        AlertDialog(
            onDismissRequest = { collectionToDelete = null },
            title = { Text(stringResource(R.string.prof_delete_list_q), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.prof_delete_list_detail, col.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCollection(col.id)
                    collectionToDelete = null
                }) {
                    Text(stringResource(R.string.action_delete), color = FoodTheme.colors.errorStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionToDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = FoodTheme.colors.textSecondary)
                }
            }
        )
    }

    if (showCreate) {
        // F12. Dos piezas de la receta, no tres: `skipPartiallyExpanded` para que no
        // salga a media pantalla, y el hueco de la barra fuera del scroll.
        //
        // `imePadding` NO va, y esto esta comprobado en el banco, no supuesto: se abrio
        // la hoja, se toco el campo del nombre y el teclado NO lo tapa -- la hoja sube
        // sola. `ModalBottomSheet` gestiona el IME por su cuenta en la version que
        // usamos. La ficha de F12 predecia lo contrario y se equivocaba.
        val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreate = false; newName = "" },
            sheetState = estadoHoja
        ) {
          Box(modifier = Modifier.padding(bottom = huecoBarra)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.prof_new_list_title), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary)
                // Doce opciones de 36dp mas sus huecos suman 520dp, y en un movil de
                // 360dp quedan ~312dp utiles: solo entran siete. Las cinco ultimas no se
                // podian elegir de ninguna manera, porque un Row no se desplaza. Visto en
                // el banco: la octava aparecia cortada por el borde derecho.
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    emojiOptions.forEach { emoji ->
                        Surface(modifier = Modifier.size(36.dp).clickable { newEmoji = emoji },
                            shape = MaterialTheme.shapes.small,
                            color = if (newEmoji == emoji) OrangePrimary.copy(alpha = 0.15f) else FoodTheme.colors.surfaceMuted) {
                            Box(contentAlignment = Alignment.Center) { Text(emoji) }
                        }
                    }
                }
                OutlinedTextField(value = newName, onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.prof_list_name)) }, placeholder = { Text(stringResource(R.string.prof_list_hint)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FoodTheme.colors.orangeStrong,
                        focusedLabelColor = FoodTheme.colors.orangeStrong))
                Button(onClick = { onCreateCollection(newName, newEmoji); showCreate = false; newName = "" },
                    enabled = newName.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = MaterialTheme.shapes.small,
                    // F19: solo se apaga porque falta el nombre, nunca por estar
                    // ocupado. Gris de Material, y el Text sin `color` para no pisarlo.
                    colors = botonNaranjaColors(ocupado = false)) {
                    Text(stringResource(R.string.prof_create_list), fontWeight = FontWeight.Bold)
                }
            }
          }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlateSheet(
    plate: Plate,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit,
    /** Id de texto del error del nombre, o null. Lo decide el servidor, no esta hoja. */
    nameError: Int? = null,
    /**
     * Avisa de que el usuario ha tocado el nombre, para que quien guarda [nameError] lo
     * borre. El error lo decide el servidor y vive fuera de esta hoja, asi que la hoja no
     * puede limpiarlo ella sola: sin esto el texto rojo se queda puesto mientras corriges,
     * contradiciendo lo que estas escribiendo hasta que vuelves a darle a guardar.
     */
    onNameEdited: () -> Unit = {}
) {
    val maxLen = com.app.foodranker.utils.InputLimits.PLATE_DESCRIPTION
    val maxLenNombre = com.app.foodranker.utils.InputLimits.PLATE_NAME
    var name by remember { mutableStateOf(plate.name) }
    var description by remember { mutableStateOf(plate.description) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.prof_delete_plate_q), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.prof_delete_plate_detail, plate.name)
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.action_delete), color = FoodTheme.colors.errorStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel), color = FoodTheme.colors.textSecondary)
                }
            }
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // El alto de esta hoja no es fijo: el nombre del plato ocupa hasta dos lineas, la
        // descripcion hasta cuatro, y el error del nombre se va a tres cuando sale el de
        // "solo cosmetico". Con el alto maximo, el boton de guardar y el de borrar se
        // metian DEBAJO de la barra de navegacion y no habia forma de llegar a ellos
        // (visto en el Redmi, 2026-11-16). Por eso:
        //  - verticalScroll, para que el contenido que no cabe se pueda subir;
        //  - navigationBarsPadding, porque con enableEdgeToEdge() la hoja se dibuja por
        //    debajo de la barra y el padding de 32.dp era un numero inventado que no se
        //    corresponde con ninguna barra real;
        //  - imePadding, porque son dos campos de texto: sin el, el teclado tapa
        //    justamente el boton de guardar.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = FoodTheme.colors.orangeStrong)
                Text(
                    text = stringResource(R.string.prof_edit_plate, plate.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = FoodTheme.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // El nombre solo se puede corregir, no cambiar: el id del documento lleva
            // dentro su slug y en Firestore los ids no se tocan. El texto de ayuda lo dice
            // ANTES de que lo intente, porque descubrirlo con un error después de escribir
            // es peor. El servidor vuelve a comprobarlo de todas formas (renamePlate).
            OutlinedTextField(
                value = name,
                onValueChange = {
                    if (it.length <= maxLenNombre) {
                        name = it
                        onNameEdited()
                    }
                },
                label = { Text(stringResource(R.string.prof_plate_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = nameError != null,
                shape = MaterialTheme.shapes.small,
                supportingText = {
                    Text(
                        stringResource(nameError ?: R.string.prof_plate_name_help),
                        color = if (nameError != null) FoodTheme.colors.errorStrong else FoodTheme.colors.textSecondary,
                        fontSize = 11.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FoodTheme.colors.orangeStrong,
                    focusedLabelColor = FoodTheme.colors.orangeStrong)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= maxLen) description = it },
                label = { Text(stringResource(R.string.prof_plate_desc)) },
                placeholder = { Text(stringResource(R.string.prof_plate_desc_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = false, maxLines = 4,
                shape = MaterialTheme.shapes.small,
                supportingText = { Text("${description.length}/$maxLen", color = FoodTheme.colors.textSecondary, fontSize = 11.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FoodTheme.colors.orangeStrong,
                    focusedLabelColor = FoodTheme.colors.orangeStrong)
            )
            Button(
                onClick = { onSave(name, description) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.medium,
                // F19: solo se apaga porque falta el nombre. Gris de Material, y el Text
                // sin `color` para no pisarlo.
                colors = botonNaranjaColors(ocupado = false)
            ) { Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold) }

            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, Color(0xFFD32F2F).copy(alpha = 0.5f))
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    // contraste-ok: FALSO POSITIVO del checker. Esto es un OutlinedButton
                    // con borde rojo sobre la superficie del tema; el naranja contra el que
                    // lo mide viene de un botón anterior del mismo bloque. El rojo sobre la
                    // tarjeta clara cumple de sobra.
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                // contraste-ok: mismo falso positivo que el icono de arriba — el naranja
                // contra el que lo mide el checker es de otro botón del mismo bloque, no
                // el fondo de este.
                Text(stringResource(R.string.prof_delete_plate), fontWeight = FontWeight.Bold, color = Color(0xFFD32F2F))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlateGridItem(plate: Plate, modifier: Modifier = Modifier, showEditButton: Boolean = false, onEdit: () -> Unit = {}, onClick: () -> Unit = {}) {
    Card(
        // combinedClickable en vez del onClick nativo de Card: así se distingue un
        // toque normal (abre el plato) de una pulsación larga (abre editar/eliminar),
        // sin depender de acertar en el icono pequeño de la esquina. Solo se activa
        // en tus propios platos (showEditButton), igual que el icono.
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = if (showEditButton) onEdit else null,
            onLongClickLabel = if (showEditButton) stringResource(R.string.prof_edit_or_delete) else null
        ),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.card)
    ) {
        Column {
            Box(
                modifier = Modifier.fillMaxWidth().height(110.dp),
                contentAlignment = Alignment.Center
            ) {
                if (plate.imageUrl.isNotEmpty()) {
                    AsyncImage(
                        model = plate.imageUrl,
                        contentDescription = plate.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .background(Brush.verticalGradient(plate.categoryType.cardGradient())),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(plate.categoryType.emoji, fontSize = 32.sp)
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = OrangePrimary
                ) {
                    Text(
                        "⭐ ${"%.1f".format(plate.averageScore)}",
                        color = FoodTheme.colors.onOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                if (showEditButton) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                            .clickable { onEdit() },
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.5f)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.action_edit),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp).padding(4.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(plate.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = FoodTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${plate.city}, ${plate.country}", fontSize = 11.sp, color = FoodTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (plate.likes > 0) {
                    Text("❤️ ${plate.likes.formatCompact()}", fontSize = 11.sp, color = FoodTheme.colors.orangeStrong)
                }
            }
        }
    }
}

@Composable
private fun RivalCard(rivalName: String, rivalXp: Int, gap: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.accentSoft),
        border = BorderStroke(1.dp, FoodTheme.colors.accentSoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("⚔️", fontSize = 28.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.prof_rival),
                    fontSize = 11.sp,
                    color = FoodTheme.colors.onAccentSoftMuted,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    rivalName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = FoodTheme.colors.onAccentSoft
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(R.string.prof_xp_to_go, gap),
                    fontSize = 12.sp,
                    color = FoodTheme.colors.onAccentSoftMuted,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.prof_xp, rivalXp),
                    fontSize = 11.sp,
                    color = FoodTheme.colors.onAccentSoftMuted
                )
            }
        }
    }
}

/**
 * El idioma que el usuario ha elegido para la app, o `null` si la deja seguir al del móvil.
 *
 * Un `applicationLocales` **vacío** no es un error ni un "no se sabe": es exactamente lo que
 * deja Ajustes → Idioma de la aplicación → Predeterminado del sistema. Por eso aquí se
 * traduce a `null` y no hace falta guardar la preferencia por nuestra cuenta: la única
 * fuente de verdad es el sistema, y así la app y Ajustes nunca pueden discrepar.
 *
 * Se devuelve solo `language` ("es", "en") y no la etiqueta completa porque la app tiene
 * `values-es` y `values`, sin variantes regionales: un móvil en `es-419` o en `en-GB` tiene
 * que encajar igual en su opción.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun idiomaDeLaApp(context: Context): String? =
    context.getSystemService(LocaleManager::class.java)
        ?.applicationLocales
        ?.takeIf { !it.isEmpty }
        ?.get(0)
        ?.language

/**
 * Aplica el idioma de la app. Con `etiqueta` a `null` devuelve el control al idioma del móvil.
 *
 * No hay que reiniciar nada a mano ni avisar a nadie: el sistema recrea la Activity por su
 * cuenta en cuanto esto cambia, y persiste la elección entre arranques y actualizaciones.
 *
 * Los idiomas admitidos los decide `res/xml/locales_config.xml`, que es lo que Android lee.
 * Pedir aquí uno que no esté declarado allí no da error — simplemente no se aplica.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun aplicarIdiomaDeLaApp(context: Context, etiqueta: String?) {
    context.getSystemService(LocaleManager::class.java)?.applicationLocales =
        if (etiqueta == null) LocaleList.getEmptyLocaleList()
        else LocaleList.forLanguageTags(etiqueta)
}
