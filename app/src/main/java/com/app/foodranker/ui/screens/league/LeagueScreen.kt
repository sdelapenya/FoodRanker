package com.app.foodranker.ui.screens.league

import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.app.foodranker.data.model.LeagueEntry
import com.app.foodranker.ui.theme.*
import com.app.foodranker.viewmodel.LeagueViewModel
import kotlinx.coroutines.delay

/**
 * El numero de semana de una clave tipo "2026-W41", o null si no la trae.
 *
 * Esta fuera del composable para poder probarla: aqui habia un `parts[1].takeIf { ... }`
 * y el receptor de takeIf se evalua ANTES que su condicion, asi que con weekKey vacia
 * —su valor inicial, antes de que cargue la liga— indexaba una lista de un elemento y
 * reventaba la pantalla al abrirla.
 */
internal fun numeroDeSemana(weekKey: String): String? =
    weekKey.split("-W").takeIf { it.size == 2 }?.get(1)?.takeIf { it.isNotBlank() }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeagueScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDiscover: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    viewModel: LeagueViewModel = hiltViewModel()
) {
    // Aqui NO va LightStatusBarIcons(), aunque la cabecera sea oscura: este Scaffold no
    // tiene topBar y el LazyColumn aplica su `padding`, asi que la cabecera empieza por
    // DEBAJO de la barra de estado. Esa franja es `background`, claro en tema claro, y
    // pedir iconos blancos los dejaba a 1,05 de contraste -- el reloj invisible. Lo decia
    // un comentario que afirmaba justo lo contrario. Sin la llamada, los iconos siguen al
    // tema: oscuros en claro, claros en oscuro, que es lo correcto sobre `background`.
    // Si algun dia la cabecera se sube bajo la barra de estado, hay que volver a ponerla.

    val uiState by viewModel.uiState.collectAsState()
    val currentUserId = viewModel.currentUserId

    // Recargar ranking cada vez que el usuario vuelve a esta pantalla (ej: después de votar)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.load()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.error) {
        val msg = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = FoodTheme.colors.background
    ) { padding ->

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 40.dp)
        ) {

            // ── Dark header ─────────────────────────────────────────────────
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF20241F), Color(0xFF2A3028))
                            )
                        )
                        .padding(horizontal = 16.dp)
                        .padding(top = 52.dp, bottom = 20.dp)
                ) {
                    Column {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.height(4.dp))

                        val numeroSemana = remember(uiState.weekKey) {
                            numeroDeSemana(uiState.weekKey)
                        }
                        val weekLabel = numeroSemana
                            ?.let { stringResource(R.string.lg_week_n, it) }
                            ?: uiState.weekKey
                        Text(
                            if (uiState.isGlobalLeague)
                                stringResource(R.string.lg_title_global, weekLabel)
                            else stringResource(
                                R.string.lg_title_city,
                                uiState.city.ifEmpty { stringResource(R.string.lg_local) },
                                weekLabel
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        LeagueCountdownLine()

                        if (uiState.entries.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            LeaguePodium(entries = uiState.entries.take(3))
                        }
                    }
                }
            }

            // ── Loading ──────────────────────────────────────────────────────
            if (uiState.isLoading) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(color = FoodTheme.colors.orangeStrong) }
                }
                return@LazyColumn
            }

            // ── Error de carga ───────────────────────────────────────────────
            // Va antes del estado "sin ciudad" a propósito: cuando load() falla, city
            // se queda vacío, y sin esto la pantalla diría "añade tu ciudad" a alguien
            // que sí la tiene.
            if (uiState.loadFailed) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("⚠️", fontSize = 52.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.lg_load_error),
                            color = FoodTheme.colors.textSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.load() },
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.lg_retry), fontWeight = FontWeight.Bold, color = FoodTheme.colors.onOrange)
                        }
                    }
                }
                return@LazyColumn
            }

            // ── No city ──────────────────────────────────────────────────────
            if (uiState.city.isBlank()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("📍", fontSize = 52.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.lg_add_city),
                            color = FoodTheme.colors.textSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onNavigateToProfile,
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.lg_go_profile), fontWeight = FontWeight.Bold, color = FoodTheme.colors.onOrange)
                        }
                    }
                }
                return@LazyColumn
            }

            // ── Empty league ──────────────────────────────────────────────────
            if (uiState.entries.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("⚔️", fontSize = 52.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.lg_nobody_voted, uiState.city),
                            color = FoodTheme.colors.textSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onNavigateToDiscover,
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.lg_vote_now), fontWeight = FontWeight.Bold, color = FoodTheme.colors.onOrange)
                        }
                    }
                }
                return@LazyColumn
            }

            // ── Fuera del top visible ────────────────────────────────────────
            if (uiState.userOutsideTop) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.accentSoft),
                        border = BorderStroke(1.dp, FoodTheme.colors.accentSoftBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("📍", fontSize = 22.sp)
                            Column {
                                Text(
                                    stringResource(R.string.league_out_of_top),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = FoodTheme.colors.onAccentSoft
                                )
                                Text(
                                    stringResource(R.string.league_out_hint),
                                    fontSize = 11.sp,
                                    color = FoodTheme.colors.onAccentSoftMuted
                                )
                            }
                        }
                    }
                }
            }

            // ── Progress card (user not in Top 3) ────────────────────────────
            val userEntry = uiState.currentUserEntry
            val userRank = uiState.currentUserRank
            if (userEntry != null && userRank > 3 && uiState.entries.size >= 3) {
                item {
                    val top3Xp = uiState.entries[2].xp
                    val gap = maxOf(1, top3Xp - userEntry.xp + 1)
                    val progress = (userEntry.xp.toFloat() / top3Xp.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.successSoft),
                        border = BorderStroke(1.dp, FoodTheme.colors.successSoftBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                stringResource(R.string.lg_gap_top3, gap),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = FoodTheme.colors.onSuccessSoft
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                stringResource(R.string.lg_vote_hint),
                                fontSize = 11.sp,
                                color = FoodTheme.colors.onSuccessSoftMuted,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = FoodTheme.colors.successStrong,
                                trackColor = FoodTheme.colors.successStrong.copy(alpha = 0.18f)
                            )
                        }
                    }
                }
            }

            // ── League rows ──────────────────────────────────────────────────
            itemsIndexed(uiState.entries, key = { _, e -> e.userId }) { index, entry ->
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(entry.userId) {
                    delay(index * 60L)
                    visible = true
                }
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInVertically(
                        initialOffsetY = { 40 },
                        animationSpec = tween(300)
                    ) + fadeIn(tween(300))
                ) {
                    LeagueRow(
                        rank = index + 1,
                        entry = entry,
                        isCurrentUser = entry.userId == currentUserId
                    )
                }
            }

            // ── CTA dinámico según estado del usuario ─────────────────────────
            item {
                val userEntry = uiState.currentUserEntry
                val votedToday = userEntry != null && isToday(userEntry.updatedAt)

                val ctaText = when {
                    userEntry == null -> stringResource(R.string.league_start_voting)
                    votedToday && uiState.currentUserRank <= 3 -> stringResource(R.string.lg_top3)
                    votedToday -> stringResource(R.string.lg_vote_climb)
                    else -> stringResource(R.string.lg_vote_keep)
                }
                val ctaColor = if (votedToday && uiState.currentUserRank <= 3)
                    FoodTheme.colors.successStrong else OrangePrimary

                Button(
                    onClick = onNavigateToDiscover,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ctaColor),
                    shape = RoundedCornerShape(16.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                ) {
                    Text(ctaText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

// ── Cuenta atrás ─────────────────────────────────────────────────────────────

/**
 * "Termina en X · Reinicia cada lunes", con su reloj dentro.
 *
 * Es un composable propio y no un String calculado en el cuerpo de LeagueScreen: leer un
 * estado en el cuerpo invalida ese ámbito ENTERO, así que cada tic volvía a componer la
 * pantalla entera y, con ella, la lambda del LazyColumn: cabecera, podio y todas las
 * filas visibles, una vez por segundo mientras la pantalla estuviera abierta. Mismo
 * arreglo que LeagueCountdownText() en DiscoverScreen.
 *
 * Un único Text, no tres dentro de un Row: con la fuente del sistema grande cada uno
 * envolvía por su cuenta y la frase salía descolocada ("· Reinicia" encima y "lunes"
 * suelto debajo). Así el salto de línea lo decide el texto, como cualquier párrafo.
 *
 * Aquí ponía "Top 3 gana badge 🏅": ese badge NO existe ni hay nada que cierre la
 * semana, así que la app prometía un premio que no entregaba (lo notó un tester). Hasta
 * que el cierre de liga esté hecho, se dice solo lo que es verdad.
 */
@Composable
private fun LeagueCountdownLine() {
    var remainingMs by remember { mutableLongStateOf(LeagueViewModel.millisUntilNextMonday()) }
    LaunchedEffect(Unit) {
        while (true) {
            // Latido adaptativo. Con más de una hora por delante no se enseñan segundos,
            // así que despertar cada segundo era repintar 59 veces lo mismo.
            delay(if (remainingMs > 3_600_000L) 60_000L else 1_000L)
            remainingMs = LeagueViewModel.millisUntilNextMonday()
        }
    }
    val totalSecs = (remainingMs / 1_000L).coerceAtLeast(0L)
    val days    = (totalSecs / 86_400L).toInt()
    val hours   = ((totalSecs % 86_400L) / 3_600L).toInt()
    val minutes = ((totalSecs % 3_600L) / 60L).toInt()
    val seconds = (totalSecs % 60L).toInt()
    // Antes ponía "3d 15:07:21": segundos que nadie mira a tres días vista, y lo único que
    // obligaba a latir cada segundo. Cada tramo enseña solo lo que se mueve.
    val countdownText = when {
        days > 0  -> stringResource(R.string.countdown_days_hours, days, hours)
        hours > 0 -> stringResource(R.string.countdown_hours_mins, hours, minutes)
        else      -> stringResource(R.string.countdown_mins_secs, minutes, seconds)
    }
    // OrangePrimary, NO orangeStrong, justo al revés que en DiscoverScreen. Allí el reloj
    // va sobre el fondo claro y el naranja de marca se queda en 2,84. Aquí va sobre la
    // cabecera oscura, que es un degradado FIJO en los dos temas: medido en el píxel, bajo
    // esta línea el fondo es #282D26, donde OrangePrimary da 5,16 y orangeStrong claro se
    // hunde a 2,98. Copiar aquí el token de Inicio sería cambiar un aprobado por un fallo.
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.72f))) {
                append(stringResource(R.string.lg_ends_in))
            }
            withStyle(SpanStyle(color = OrangePrimary, fontWeight = FontWeight.Bold)) {
                append(countdownText)
            }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.72f))) {
                append(stringResource(R.string.lg_restart))
            }
        },
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
}

// ── Podium ───────────────────────────────────────────────────────────────────

@Composable
private fun LeaguePodium(entries: List<LeagueEntry>) {
    val first = entries.getOrNull(0)
    val second = entries.getOrNull(1)
    val third = entries.getOrNull(2)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        if (second != null) {
            PodiumSlot(entry = second, medal = "🥈", height = 80.dp, modifier = Modifier.weight(1f))
        }
        if (first != null) {
            PodiumSlot(entry = first, medal = "🥇", height = 104.dp, modifier = Modifier.weight(1f),
                highlight = true)
        }
        if (third != null) {
            PodiumSlot(entry = third, medal = "🥉", height = 72.dp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumSlot(
    entry: LeagueEntry,
    medal: String,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Column(
        modifier = modifier
            // Altura MÍNIMA, no fija: mantiene el escalonado del podio pero deja crecer
            // el bloque si el contenido no cabe. Con altura fija, el "XP" de abajo salía
            // cortado en cuanto el móvil tenía la fuente del sistema ampliada.
            .heightIn(min = height)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(
                if (highlight)
                    Color(0xFFD79A1E).copy(alpha = 0.22f)
                else
                    Color.White.copy(alpha = 0.12f)
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(medal, fontSize = 18.sp)
        Spacer(Modifier.height(4.dp))
        if (entry.userPhotoUrl.isNotEmpty()) {
            AsyncImage(
                model = entry.userPhotoUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) { Text("👤", fontSize = 14.sp) }
        }
        Spacer(Modifier.height(4.dp))
        // Antes cortaba a 8 caracteres a pelo, así que "Sergio De La Peña" salía como
        // "Sergio D" incluso con la fuente normal. Se deja que sea el ancho disponible
        // quien decida, y lo que sobre se marca con puntos suspensivos.
        // contraste-ok: el checker arrastra el `Color.White @0.24` del circulo del avatar,
        // que es el bloque ANTERIOR, y da 1,04. Estos dos textos van sobre el fondo del
        // podio -- blanco al 12 % sobre la cabecera oscura (0xFF20241F) --, no sobre el avatar.
        Text(
            entry.userName,
            // contraste-ok: ver arriba. La marca va pegada al `color =` porque el checker
            // corta la busqueda en la primera linea que no es comentario.
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "${entry.xp} XP",
            // contraste-ok: mismo fondo que el nombre, el del podio sobre la cabecera oscura.
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun isToday(timestamp: Long): Boolean {
    val now = java.util.Calendar.getInstance()
    val then = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
    return now.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR) &&
           now.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR)
}

// ── League row ───────────────────────────────────────────────────────────────

@Composable
private fun LeagueRow(
    rank: Int,
    entry: LeagueEntry,
    isCurrentUser: Boolean
) {
    val bgColor = if (isCurrentUser) FoodTheme.colors.successSoft else FoodTheme.colors.surface
    val borderColor = if (isCurrentUser) FoodTheme.colors.successSoftBorder else FoodTheme.colors.divider

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isCurrentUser) 3.dp else 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Rank
            Text(
                when (rank) {
                    1 -> "🥇"
                    2 -> "🥈"
                    3 -> "🥉"
                    else -> "$rank"
                },
                fontWeight = FontWeight.Bold,
                fontSize = if (rank <= 3) 18.sp else 14.sp,
                color = FoodTheme.colors.textPrimary,
                modifier = Modifier.width(28.dp),
                textAlign = TextAlign.Center
            )

            // Avatar
            if (entry.userPhotoUrl.isNotEmpty()) {
                AsyncImage(
                    model = entry.userPhotoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(38.dp).clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape)
                        .background(FoodTheme.colors.divider),
                    contentAlignment = Alignment.Center
                ) { Text("👤", fontSize = 16.sp) }
            }

            // Name + subtitle
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.userName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = FoodTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = when {
                    isCurrentUser -> stringResource(R.string.league_your_position)
                    entry.updatedAt > 0L && isToday(entry.updatedAt) -> stringResource(R.string.league_voted_today)
                    else -> stringResource(R.string.league_active_week)
                }
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = if (isCurrentUser) FoodTheme.colors.successStrong else FoodTheme.colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }

            // XP
            Text(
                "${entry.xp} XP",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (isCurrentUser) FoodTheme.colors.successStrong else FoodTheme.colors.orangeStrong
            )
        }
    }
}
