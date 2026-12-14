package com.app.foodranker.ui.screens.platedetail

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Brush
import com.app.foodranker.data.model.PlateCategory
import com.app.foodranker.data.model.categoryType
import com.app.foodranker.data.model.categoryName
import com.app.foodranker.data.model.Comment
import com.app.foodranker.data.model.Rating
import com.app.foodranker.data.model.User
import com.app.foodranker.ui.components.PlateDetailSkeleton
import com.app.foodranker.ui.screens.addplate.FoodTextField
import com.app.foodranker.ui.screens.addplate.ScoreSlider
import com.app.foodranker.ui.theme.*
import com.app.foodranker.ui.theme.categoryGradient
import com.app.foodranker.utils.ShareManager
import com.app.foodranker.utils.formatCompact
import com.app.foodranker.utils.votesLabel
import com.app.foodranker.viewmodel.PlateDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlateDetailScreen(
    plateId: String,
    onNavigateBack: () -> Unit,
    viewModel: PlateDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var showRatingSheet by remember { mutableStateOf(false) }
    var showEditRatingSheet by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var showShareCard by remember { mutableStateOf(false) }
    var showCollectionSheet by remember { mutableStateOf(false) }
    var showReportPlateDialog by remember { mutableStateOf(false) }
    var reportingCommentId by remember { mutableStateOf<String?>(null) }
    var reportingRatingId by remember { mutableStateOf<String?>(null) }
    var showEngagementSheet by remember { mutableStateOf(false) }
    var contentVisible by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }
    var showImageZoom by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.loadUserCollections() }

    LaunchedEffect(uiState.plate) { if (uiState.plate != null) contentVisible = true }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.error) {
        val msg = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
        viewModel.clearError()
    }
    LaunchedEffect(uiState.successMessage) {
        val msg = uiState.successMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
        viewModel.clearSuccessMessage()
    }

    // Recargar al volver a la pantalla (con protección de frescura de 60s)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.loadPlateIfStale(plateId)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = FoodTheme.colors.background,
        topBar = {
            TopAppBar(
                title = {
                    // ⚠️ F1. Esto no llevaba maxLines, y con un nombre largo --"Nachos con
                    // jalapenos, salsa de guacamole, verduras, carne picada y mas salsas"--
                    // la barra se iba a SEIS lineas. Y la barra esta ANCLADA: no se va al
                    // bajar. Medido en el banco ocupaba 298px de 1640, un 18% de la
                    // pantalla en TODAS las posiciones de scroll, para repetir un texto que
                    // esta entero en la tarjeta de justo debajo.
                    //
                    // De paso arregla un efecto feo: la flecha de volver y los iconos de
                    // guardar y compartir quedaban centrados contra ese bloque de seis
                    // lineas, flotando en mitad del texto.
                    Text(
                        uiState.plate?.name ?: stringResource(R.string.det_loading_title),
                        fontWeight = FontWeight.Bold,
                        color = FoodTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.det_back), tint = FoodTheme.colors.textPrimary)
                    }
                },
                actions = {
                    // Botón guardar
                    IconButton(onClick = { viewModel.toggleSave(plateId) }) {
                        Icon(
                            imageVector = if (uiState.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (uiState.isSaved) stringResource(R.string.det_saved) else stringResource(R.string.det_save),
                            tint = if (uiState.isSaved) FoodTheme.colors.orangeStrong else FoodTheme.colors.textPrimary
                        )
                    }
                    Box {
                        IconButton(onClick = { showShareMenu = true }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.det_share), tint = FoodTheme.colors.orangeStrong)
                        }
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.det_share_text)) },
                                onClick = {
                                    uiState.plate?.let { ShareManager.sharePlateText(context, it) }
                                    showShareMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.det_add_to_list)) },
                                onClick = {
                                    showShareMenu = false
                                    showCollectionSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.det_share_image)) },
                                onClick = {
                                    showShareMenu = false
                                    showShareCard = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.det_search_thefork)) },
                                onClick = {
                                    uiState.plate?.let { plate ->
                                        val query = "${plate.restaurantName} ${plate.city}"
                                        // TheFork tiene un dominio y una ruta por país: enviar a
                                        // un bar de Edimburgo al buscador español no encuentra
                                        // nada. Se elige por el país del LOCAL, no por el idioma
                                        // de quien mira, porque lo que se busca es ese sitio.
                                        val (dominio, ruta) = when (plate.countryCode.uppercase()) {
                                            "GB" -> "thefork.co.uk" to "search"
                                            "FR" -> "thefork.fr" to "recherche"
                                            "IT" -> "thefork.it" to "ricerca"
                                            "PT" -> "thefork.pt" to "pesquisa"
                                            "DE", "AT" -> "thefork.de" to "suche"
                                            else -> "thefork.es" to "busqueda"
                                        }
                                        val uri = Uri.parse("https://www.$dominio/$ruta?q=${Uri.encode(query)}")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }
                                    showShareMenu = false
                                }
                            )
                            // Aqui habia un "Ver ranking completo" que abria
                            // https://foodranker.web.app/plate/{id} con ACTION_VIEW. Nunca
                            // hizo nada: con el dominio muerto era un error de DNS en el
                            // navegador, y al arreglarlo pasa a ser peor, porque ese enlace
                            // lo captura la propia app (App Links verificados) y te devuelve
                            // al plato en el que ya estas. En la web no hay ningun ranking:
                            // hosting/public/open.html solo es una pagina de aterrizaje para
                            // quien no tiene la app. Quitada en la v19.
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.det_report_plate)) },
                                onClick = {
                                    showShareMenu = false
                                    showReportPlateDialog = true
                                }
                            )
                            // Antes esto pedía Premium. Al retirarlo (2026-11-22) lo ve
                            // cualquier autor sobre su propio plato. La regla de `saves`
                            // ya lo limitaba igual del lado del servidor: solo el autor
                            // del plato puede leer quién lo guardó.
                            if (uiState.plate?.addedByUserId == viewModel.currentUserId) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.det_who_interacted)) },
                                    onClick = {
                                        showShareMenu = false
                                        viewModel.loadEngagement(plateId)
                                        showEngagementSheet = true
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !uiState.hasUserRated && uiState.plate != null,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                FloatingActionButton(
                    onClick = { showRatingSheet = true },
                    containerColor = OrangePrimary,
                    contentColor = FoodTheme.colors.onOrange,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = stringResource(R.string.det_rate_this),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading) {
            PlateDetailSkeleton(modifier = Modifier.padding(paddingValues))
        } else {
            uiState.plate?.let { plate ->
                AnimatedVisibility(
                    visible = contentVisible,
                    enter = slideInVertically(
                        initialOffsetY = { 60 },
                        animationSpec = tween(400)
                    ) + fadeIn(tween(400))
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(paddingValues),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        // Imagen principal
                        item {
                            AnimatedVisibility(
                                visible = contentVisible,
                                enter = fadeIn(tween(400)) + slideInVertically(tween(400)) { -40 }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                        .background(FoodTheme.colors.divider),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (plate.imageUrl.isNotEmpty()) {
                                        AsyncImage(
                                            model = plate.imageUrl,
                                            contentDescription = plate.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clickable { showImageZoom = true }
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Brush.verticalGradient(plate.categoryType.categoryGradient())),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(plate.categoryType.emoji, fontSize = 72.sp)
                                                Spacer(Modifier.height(8.dp))
                                                // contraste-ok: va sobre `categoryGradient()`, que
                                                // el checker no sabe resolver, asi que lo empareja con
                                                // un `divider` anterior y da 1,19. El fondo de verdad
                                                // es el degradado saturado de la categoria.
                                                Text(plate.name, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                                        shape = RoundedCornerShape(20.dp),
                                        color = OrangePrimary
                                    ) {
                                        Text(
                                            "${plate.categoryType.emoji} " + plate.categoryType.categoryName(),
                                            color = FoodTheme.colors.onOrange,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Info principal
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        plate.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp,
                                        color = FoodTheme.colors.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.LocationOn,
                                            contentDescription = null,
                                            // contraste-ok: chincheta decorativa. El local y
                                            // la ciudad van escritos justo al lado, así que no
                                            // hay información que dependa de verla.
                                            tint = OrangePrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            "${plate.restaurantName} · ${plate.city}, ${plate.country}",
                                            fontSize = 14.sp,
                                            color = FoodTheme.colors.textSecondary
                                        )
                                    }
                                    // Botón Ver en mapa
                                    if (plate.restaurantName.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        TextButton(
                                            onClick = {
                                                val query = "${plate.restaurantName} ${plate.city}".trim()
                                                val uri = Uri.parse("geo:0,0?q=${Uri.encode(query)}")
                                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                                if (intent.resolveActivity(context.packageManager) != null) {
                                                    context.startActivity(intent)
                                                } else {
                                                    val webUri = Uri.parse("https://maps.google.com/?q=${Uri.encode(query)}")
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                                                }
                                            },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Icon(Icons.Default.Map, contentDescription = null, tint = FoodTheme.colors.orangeStrong, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.det_view_map), color = FoodTheme.colors.orangeStrong, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    if (plate.description.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        var descExpanded by remember { mutableStateOf(false) }
                                        var descOverflows by remember { mutableStateOf(false) }
                                        Text(
                                            plate.description,
                                            fontSize = 14.sp,
                                            color = FoodTheme.colors.textSecondary,
                                            maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                                            overflow = TextOverflow.Ellipsis,
                                            onTextLayout = { result ->
                                                if (!descExpanded) descOverflows = result.hasVisualOverflow
                                            }
                                        )
                                        if (descOverflows || descExpanded) {
                                            TextButton(
                                                onClick = { descExpanded = !descExpanded },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text(
                                                    if (descExpanded) stringResource(R.string.det_see_less) else stringResource(R.string.det_see_more),
                                                    color = FoodTheme.colors.orangeStrong,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = OrangePrimary
                                        ) {
                                            Text(
                                                "★ ${"%.1f".format(plate.averageScore)}  ·  ${plate.totalRatings.votesLabel()}",
                                                color = FoodTheme.colors.onOrange,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                        LikeBadge(
                                            likes = plate.likes,
                                            isLiked = uiState.isLiked,
                                            onLike = { viewModel.toggleLike(plateId) }
                                        )
                                    }

                                    // El % de repetición ACOMPAÑA a la nota, no la sustituye:
                                    // la nota dice cuánto de bueno es, el % cuánta gente lo
                                    // repetiría. Ver docs/RATINGS.md §1.4.
                                    val repeatLabel = repeatSummary(plate.wouldOrderAgainCount, plate.wouldOrderAgainResponses)
                                    val priceLabel = priceSummary(
                                        plate.priceMedianCents, plate.priceReportCount, plate.countryCode
                                    )
                                    if (repeatLabel != null || priceLabel != null) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            repeatLabel?.let {
                                                Text(it, color = FoodTheme.colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                            priceLabel?.let {
                                                Text(it, color = FoodTheme.colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Ya valorado
                        if (uiState.hasUserRated) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    // Los tokens del tema, no `SuccessGreen` con alpha: el
                                    // verde de marca sobre su propio tinte al 10 % da 2,21 de
                                    // contraste, y el alpha fijo encima se calcula contra el
                                    // fondo, asi que en oscuro salia otro color distinto.
                                    color = FoodTheme.colors.successSoft
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = FoodTheme.colors.successStrong)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            stringResource(R.string.det_already_rated),
                                            color = FoodTheme.colors.onSuccessSoft,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { showEditRatingSheet = true }) {
                                            Text(stringResource(R.string.det_edit), color = FoodTheme.colors.orangeStrong, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Sección comentarios
                        item {
                            Text(
                                stringResource(R.string.det_comments_count, uiState.comments.size),
                                fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = commentText,
                                        onValueChange = { new ->
                                            if (new.length <= com.app.foodranker.utils.InputLimits.COMMENT_TEXT) {
                                                commentText = new
                                            }
                                        },
                                        // Sin el `.copy(alpha = 0.5f)` que llevaba: `textSecondary` YA es el gris
                                        // atenuado del tema, y volver a bajarlo a la mitad dejaba
                                        // la instrucción del campo en 1,98 de contraste. Ahora 4,83.
                                        placeholder = { Text(stringResource(R.string.det_write_comment), color = FoodTheme.colors.textSecondary) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        shape = RoundedCornerShape(20.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = FoodTheme.colors.orangeStrong,
                                            unfocusedBorderColor = FoodTheme.colors.divider,
                                            // Esto era un parche: la Card de alrededor estaba
                                            // clavada en blanco y el color de texto por defecto
                                            // del campo sí seguía el tema, así que en modo oscuro
                                            // salía texto claro sobre fondo blanco, invisible
                                            // mientras se escribía (reportado por el usuario).
                                            // Desde el 2026-11-17 la Card también sigue el tema,
                                            // así que ya no hace falta forzarlo; se deja escrito
                                            // porque fijar el color del texto de un campo es
                                            // justo lo que hay que NO hacer, y sin esta nota el
                                            // siguiente que pase lo copiará a otro sitio.
                                            focusedTextColor = FoodTheme.colors.textPrimary,
                                            unfocusedTextColor = FoodTheme.colors.textPrimary,
                                            cursorColor = FoodTheme.colors.orangeStrong
                                        )
                                    )
                                    IconButton(
                                        onClick = {
                                            viewModel.addComment(plateId, commentText) {
                                                commentText = ""
                                                focusManager.clearFocus()
                                            }
                                        },
                                        enabled = commentText.isNotBlank() && !uiState.isSubmittingComment
                                    ) {
                                        if (uiState.isSubmittingComment) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = FoodTheme.colors.orangeStrong)
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.det_send), tint = FoodTheme.colors.orangeStrong)
                                        }
                                    }
                                }
                            }
                        }
                        if (uiState.comments.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.det_first_comment), color = FoodTheme.colors.textSecondary, fontSize = 14.sp)
                                }
                            }
                        } else {
                            itemsIndexed(uiState.comments, key = { _, c -> c.id }) { _, comment ->
                                val isOwn = comment.userId == viewModel.currentUserId
                                if (isOwn) {
                                    @OptIn(ExperimentalMaterial3Api::class)
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { value ->
                                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                                viewModel.deleteComment(comment.id); true
                                            } else false
                                        }
                                    )
                                    SwipeToDismissBox(
                                        state = dismissState,
                                        enableDismissFromStartToEnd = false,
                                        backgroundContent = {
                                            Box(
                                                modifier = Modifier.fillMaxSize()
                                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(ErrorRed),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.det_delete),
                                                    tint = Color.White, modifier = Modifier.padding(end = 16.dp))
                                            }
                                        }
                                    ) {
                                        CommentItem(comment = comment, isOwn = true, onDelete = { viewModel.deleteComment(comment.id) })
                                    }
                                } else {
                                    CommentItem(
                                        comment = comment, isOwn = false, onDelete = {},
                                        onReport = { reportingCommentId = comment.id }
                                    )
                                }
                            }
                        }

                        // Sección valoraciones
                        item {
                            Text(
                                stringResource(R.string.det_ratings_count, uiState.ratings.size),
                                fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }

                        // Lista valoraciones con animación escalonada
                        if (uiState.ratings.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(R.string.det_first_rating),
                                        color = FoodTheme.colors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(uiState.ratings, key = { _, r -> r.id }) { index, rating ->
                                var visible by remember { mutableStateOf(false) }
                                LaunchedEffect(rating.id) {
                                    kotlinx.coroutines.delay(index * 80L)
                                    visible = true
                                }
                                AnimatedVisibility(
                                    visible = visible,
                                    enter = slideInHorizontally(
                                        initialOffsetX = { 100 },
                                        animationSpec = tween(300)
                                    ) + fadeIn(tween(300))
                                ) {
                                    RatingItem(
                                        rating = rating,
                                        onEdit = if (rating.userId == viewModel.currentUserId) {
                                            { showEditRatingSheet = true }
                                        } else null,
                                        // La propia no se reporta a uno mismo.
                                        onReport = if (rating.userId != viewModel.currentUserId) {
                                            { reportingRatingId = rating.id }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Hoja de interacciones: quién ha dado like o guardado el plato
    if (showEngagementSheet) {
        // F12 - receta de "hoja que cabe". Faltaban las tres piezas, no una, y se vio
        // en el banco con ocho listas: la hoja salia a MEDIA pantalla (3 de 8 visibles),
        // la cuarta quedaba debajo de los botones de navegacion, y arrastrando hasta
        // arriba la ultima seguia sin alcanzarse porque no habia scroll.
        //   - `skipPartiallyExpanded`: que no se abra a medias. Lo de arrastrar para
        //     ver el resto no lo adivina nadie.
        //   - `verticalScroll`: lo que no entra, se sube.
        //   - el hueco de la barra va FUERA del scroll: metido dentro se convierte en
        //     espacio al final del contenido, la hoja se extiende igual hasta el fondo y
        //     el ultimo elemento cae otra vez bajo los botones. Y hay que leer el inset
        //     crudo con `asPaddingValues`, porque `ModalBottomSheet` ya lo consume y
        //     `navigationBarsPadding()` dentro de su contenido no anade nada.
        // `imePadding` NO va: aqui no hay ningun campo de texto.
        val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showEngagementSheet = false },
            sheetState = estadoHoja
        ) {
          Box(modifier = Modifier.padding(bottom = huecoBarra)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.det_who_interacted), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary)
                if (uiState.engagement.isLoading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
                    }
                } else if (uiState.engagement.likedByUsers.isEmpty() && uiState.engagement.savedByUsers.isEmpty()) {
                    Text(stringResource(R.string.det_nobody_yet), fontSize = 14.sp, color = FoodTheme.colors.textSecondary)
                } else {
                    if (uiState.engagement.likedByUsers.isNotEmpty()) {
                        Text(stringResource(R.string.det_liked_by, uiState.engagement.likedByUsers.size), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = FoodTheme.colors.textSecondary)
                        uiState.engagement.likedByUsers.forEach { EngagementUserRow(it) }
                    }
                    if (uiState.engagement.savedByUsers.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.det_saved_by,
                                uiState.engagement.savedByUsers.size
                            ),
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = FoodTheme.colors.textSecondary)
                        uiState.engagement.savedByUsers.forEach { EngagementUserRow(it) }
                    }
                }
            }
          }
        }
    }

    // Preview de la tarjeta antes de compartir
    // Sheet para seleccionar colección
    if (showCollectionSheet) {
        // F12: ver la nota de la hoja de interacciones, unas lineas mas arriba. Esta es
        // justo la que se reprodujo en el banco.
        val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val estadoHoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCollectionSheet = false },
            sheetState = estadoHoja
        ) {
          Box(modifier = Modifier.padding(bottom = huecoBarra)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.det_add_to_list), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = FoodTheme.colors.textPrimary)
                if (uiState.collections.isEmpty()) {
                    Text(stringResource(R.string.det_no_lists), fontSize = 14.sp, color = FoodTheme.colors.textSecondary)
                } else {
                    uiState.collections.forEach { col ->
                        val alreadyAdded = plateId in col.plateIds
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = !alreadyAdded) {
                                    viewModel.addToCollection(col.id, plateId)
                                    showCollectionSheet = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(col.emoji, fontSize = 24.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(col.name, fontWeight = FontWeight.Medium, color = if (alreadyAdded) FoodTheme.colors.textSecondary else FoodTheme.colors.textPrimary)
                                Text(pluralStringResource(R.plurals.det_list_plates, col.plateIds.size, col.plateIds.size), fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
                            }
                            if (alreadyAdded) {
                                Text(stringResource(R.string.det_already_added), fontSize = 12.sp, color = SuccessGreen, fontWeight = FontWeight.Medium)
                            } else {
                                Icon(Icons.Default.Add, contentDescription = null, tint = FoodTheme.colors.orangeStrong, modifier = Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = FoodTheme.colors.divider)
                    }
                }
            }
          }
        }
    }

    val shareCardPlate = uiState.plate
    if (showShareCard && shareCardPlate != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showShareCard = false }) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                com.app.foodranker.ui.components.ShareCard(plate = shareCardPlate, cityRank = uiState.cityRank)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { showShareCard = false },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(
                            brush = androidx.compose.ui.graphics.SolidColor(Color.White.copy(alpha = 0.5f))
                        )
                    ) { Text(stringResource(R.string.det_cancel)) }
                    Button(
                        onClick = {
                            showShareCard = false
                            uiState.plate?.let { plate ->
                                coroutineScope.launch {
                                    ShareManager.sharePlateWithImageUrl(context, plate)
                                }
                            }
                            com.app.foodranker.utils.AnalyticsManager.logPlateShared("image")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                    ) { Text(stringResource(R.string.det_share), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (showReportPlateDialog) {
        ReportReasonDialog(
            title = stringResource(R.string.det_report_plate),
            reasons = listOf(stringResource(R.string.det_reason_not_food), stringResource(R.string.det_reason_offensive), stringResource(R.string.det_reason_spam)),
            onDismiss = { showReportPlateDialog = false },
            onSelect = { reason ->
                showReportPlateDialog = false
                viewModel.reportPlate(plateId, reason)
            }
        )
    }

    reportingRatingId?.let { ratingId ->
        ReportReasonDialog(
            title = stringResource(R.string.det_report_rating),
            reasons = listOf(stringResource(R.string.det_reason_not_tasted), stringResource(R.string.det_reason_unfair), stringResource(R.string.det_reason_spam)),
            onDismiss = { reportingRatingId = null },
            onSelect = { reason ->
                reportingRatingId = null
                viewModel.reportRating(plateId, ratingId, reason)
            }
        )
    }

    reportingCommentId?.let { commentId ->
        ReportReasonDialog(
            title = stringResource(R.string.det_report_comment),
            reasons = listOf(stringResource(R.string.det_reason_offensive), stringResource(R.string.det_reason_spam)),
            onDismiss = { reportingCommentId = null },
            onSelect = { reason ->
                reportingCommentId = null
                viewModel.reportComment(plateId, commentId, reason)
            }
        )
    }

    val zoomImageUrl = uiState.plate?.imageUrl?.takeIf { it.isNotEmpty() }
    AnimatedVisibility(
        visible = showImageZoom && zoomImageUrl != null,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(200)),
        exit = scaleOut(tween(180)) + fadeOut(tween(180))
    ) {
        if (zoomImageUrl != null) {
            ImageZoomViewer(imageUrl = zoomImageUrl, onDismiss = { showImageZoom = false })
        }
    }

    if (showRatingSheet) {
        RatingBottomSheet(
            onDismiss = { showRatingSheet = false },
            onSubmit = { flavor, presentation, satisfaction, repeat, priceCents, comment ->
                viewModel.submitRating(plateId, flavor, presentation, satisfaction, repeat, priceCents, comment)
                showRatingSheet = false
            },
            isLoading = uiState.isSubmittingRating,
            currentScore = uiState.plate?.averageScore ?: 0.0,
            plateName = uiState.plate?.name ?: "",
            countryCode = uiState.plate?.countryCode ?: "",
            knownPriceCents = uiState.plate?.priceMedianCents
        )
    }

    if (showEditRatingSheet && uiState.userRating != null) {
        val ur = uiState.userRating!!
        RatingBottomSheet(
            onDismiss = { showEditRatingSheet = false },
            onSubmit = { flavor, presentation, satisfaction, repeat, priceCents, comment ->
                viewModel.editRating(plateId, flavor, presentation, satisfaction, repeat, priceCents, comment)
                showEditRatingSheet = false
            },
            isLoading = uiState.isSubmittingRating,
            currentScore = uiState.plate?.averageScore ?: 0.0,
            plateName = uiState.plate?.name ?: "",
            countryCode = uiState.plate?.countryCode ?: "",
            knownPriceCents = uiState.plate?.priceMedianCents,
            initialFlavor = ur.flavorScore,
            initialPresentation = ur.presentationScore,
            // Valoración anterior al rediseño: no tiene satisfacción, se arranca en el centro.
            initialSatisfaction = ur.satisfactionScore ?: 5f,
            initialWouldOrderAgain = ur.wouldOrderAgain,
            initialPriceCents = ur.pricePaidCents,
            initialComment = ur.comment,
            isEditMode = true
        )
    }
}

@Composable
private fun ImageZoomViewer(imageUrl: String, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offsetX += panChange.x
        offsetY += panChange.y
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() }
                .transformable(state = transformState),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    }
            )
            // Hint
            if (scale == 1f) {
                Text(
                    stringResource(R.string.det_pinch_zoom),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
                )
            }
        }
    }
}


@Composable
fun EngagementUserRow(user: User) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(32.dp).clip(CircleShape).background(FoodTheme.colors.divider),
            contentAlignment = Alignment.Center
        ) {
            if (user.photoUrl.isNotEmpty()) {
                AsyncImage(
                    model = user.photoUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.Default.Person, contentDescription = null, tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(user.name.ifBlank { stringResource(R.string.det_user_fallback) }, fontSize = 14.sp, color = FoodTheme.colors.textPrimary)
    }
}

@Composable
fun CommentItem(comment: Comment, isOwn: Boolean, onDelete: () -> Unit, onReport: () -> Unit = {}) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(FoodTheme.colors.divider),
                contentAlignment = Alignment.Center
            ) {
                if (comment.userPhotoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = comment.userPhotoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Default.Person, contentDescription = null, tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(comment.userName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = FoodTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(comment.text, fontSize = 14.sp, color = FoodTheme.colors.textSecondary)
            }
            if (isOwn) {
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.det_delete), tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            } else {
                IconButton(onClick = onReport, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Flag, contentDescription = stringResource(R.string.det_report), tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun ReportReasonDialog(
    title: String,
    reasons: List<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                reasons.forEach { reason ->
                    TextButton(onClick = { onSelect(reason) }, modifier = Modifier.fillMaxWidth()) {
                        Text(reason, color = FoodTheme.colors.textPrimary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                }
            }
        },
        confirmButton = {},
        // El Cancelar sin color salía en `primary`, o sea el naranja de marca: 2,69
        // sobre el fondo del diálogo en tema claro, con umbral 4,5. Y además dejaba
        // la jerarquía del revés -- los tres motivos en texto plano y el único texto
        // de color, el que parece EL botón, era el que no hace nada. En `textSecondary`
        // da 4,59 en claro y 4,80 en oscuro, igual que el Cancelar del diálogo de
        // bloquear. Este diálogo lo comparten las denuncias de plato y de comentario.
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.det_cancel), color = FoodTheme.colors.textSecondary)
            }
        }
    )
}

@Composable
fun LikeBadge(
    likes: Int,
    isLiked: Boolean,
    onLike: () -> Unit
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    var showHeart by remember { mutableStateOf(false) }
    val heartAlpha by animateFloatAsState(
        targetValue = if (showHeart) 1f else 0f,
        animationSpec = tween(150),
        finishedListener = { if (showHeart) showHeart = false },
        label = "heartAlpha"
    )
    val heartScale by animateFloatAsState(
        targetValue = if (showHeart) 1.6f else 0.5f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "heartScale"
    )
    val likeScale by animateFloatAsState(
        targetValue = if (pressed) 1.35f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        finishedListener = { pressed = false },
        label = "likeBadgeScale"
    )
    val heartColor by animateColorAsState(
        targetValue = if (isLiked) Color(0xFFE53935) else FoodTheme.colors.textSecondary,
        animationSpec = tween(200),
        label = "heartColor"
    )

    Box(contentAlignment = Alignment.Center) {
        // Heart burst overlay
        if (heartAlpha > 0f) {
            Text("❤️", fontSize = 48.sp,
                modifier = Modifier.graphicsLayer {
                    this.alpha = heartAlpha
                    this.scaleX = heartScale
                    this.scaleY = heartScale
                })
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable {
                pressed = true
                showHeart = true
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onLike()
            }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (isLiked) stringResource(R.string.det_unlike) else stringResource(R.string.det_like),
            tint = heartColor,
            modifier = Modifier
                .size(26.dp)
                .scale(likeScale)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = likes.formatCompact(),
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = if (isLiked) heartColor else FoodTheme.colors.textPrimary
        )
    }
    } // cierre Box
}

@Composable
fun RatingItem(rating: Rating, onEdit: (() -> Unit)? = null, onReport: (() -> Unit)? = null) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(FoodTheme.colors.divider),
                contentAlignment = Alignment.Center
            ) {
                if (rating.userPhotoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = rating.userPhotoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Default.Person, contentDescription = null, tint = FoodTheme.colors.textSecondary)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(rating.userName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = FoodTheme.colors.textPrimary)
                        // Distintivo de "valorado en el local". No pondera nada: es solo una
                        // señal de confianza. Ver docs/RATINGS.md §1.1.
                        if (rating.verifiedAtVenue) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.det_at_venue),
                                fontSize = 10.sp,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("★ ${"%.1f".format(rating.averageScore)}", fontWeight = FontWeight.Bold, color = FoodTheme.colors.orangeStrong, fontSize = 14.sp)
                        if (onEdit != null) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.det_edit_rating), tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (onReport != null) {
                            Spacer(Modifier.width(4.dp))
                            IconButton(onClick = onReport, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Flag, contentDescription = stringResource(R.string.det_report_rating), tint = FoodTheme.colors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniScore("😋", rating.flavorScore)
                    MiniScore("🎨", rating.presentationScore)
                    // El tercer eje solo existe desde el rediseño. En las valoraciones
                    // anteriores no se enseña nada: `valueScore` (Precio/Calidad) medía otra
                    // cosa y ya no se muestra, y en las nuevas vale 0. Ver docs/RATINGS.md §5.
                    rating.satisfactionScore?.let { MiniScore("🍽️", it) }
                }
                if (rating.comment.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    var commentExpanded by remember { mutableStateOf(false) }
                    var commentOverflows by remember { mutableStateOf(false) }
                    Text(
                        rating.comment,
                        fontSize = 13.sp,
                        color = FoodTheme.colors.textSecondary,
                        maxLines = if (commentExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            if (!commentExpanded) commentOverflows = result.hasVisualOverflow
                        }
                    )
                    if (commentOverflows || commentExpanded) {
                        TextButton(
                            onClick = { commentExpanded = !commentExpanded },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                if (commentExpanded) stringResource(R.string.det_see_less) else stringResource(R.string.det_see_more),
                                color = FoodTheme.colors.orangeStrong,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniScore(emoji: String, score: Float) {
    Text("$emoji ${"%.1f".format(score)}", fontSize = 11.sp, color = FoodTheme.colors.textSecondary)
}

/**
 * "El 87 % lo repetiría" a partir de 5 respuestas; por debajo, la fracción ("4 de 5 lo
 * repetirían"). Un porcentaje sacado de 3 votos aparenta una precisión que no existe, y
 * esconderlo del todo dejaría la función invisible con el volumen actual. Null si nadie ha
 * contestado todavía. Ver docs/RATINGS.md §1.4.
 */
@Composable
internal fun repeatSummary(count: Int, responses: Int): String? = when {
    responses <= 0 -> null
    // El singular lo decide el sistema de plurales, no un if: cada idioma tiene sus reglas.
    responses < 5 -> pluralStringResource(R.plurals.det_repeat_count, responses, count, responses)
    else -> stringResource(R.string.det_repeat_pct, Math.round(count * 100.0 / responses).toInt())
}

/**
 * El precio no promete más de lo que se sabe: con un solo reporte se dice quién lo pagó, no
 * cuánto "cuesta". Ver docs/RATINGS.md §1.3.
 */
@Composable
internal fun priceSummary(medianCents: Int?, reports: Int, countryCode: String = ""): String? {
    if (medianCents == null || medianCents <= 0 || reports <= 0) return null
    val price = "%.2f".format(medianCents / 100.0)
    // La moneda sale del país del local, no del móvil de quien mira: el precio es del sitio.
    val moneda = Rating.currencySymbol(countryCode)
    return if (reports == 1) stringResource(R.string.det_price_one, price, moneda)
    else stringResource(R.string.det_price_usual, price, moneda)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingBottomSheet(
    onDismiss: () -> Unit,
    onSubmit: (Float, Float, Float, Boolean, Int?, String) -> Unit,
    isLoading: Boolean,
    currentScore: Double = 0.0,
    plateName: String = "",
    /** ISO del país del local: decide en qué moneda se pide el precio. */
    countryCode: String = "",
    /** Precio que ya conoce el plato: se preselecciona para confirmarlo de un toque. */
    knownPriceCents: Int? = null,
    initialFlavor: Float = 5f,
    initialPresentation: Float = 5f,
    initialSatisfaction: Float = 5f,
    initialWouldOrderAgain: Boolean? = null,
    initialPriceCents: Int? = null,
    initialComment: String = "",
    isEditMode: Boolean = false
) {
    // Quien edita ya declaró haberlo probado cuando valoró por primera vez.
    var tastedConfirmed by remember { mutableStateOf(isEditMode) }
    var flavorScore by remember { mutableFloatStateOf(initialFlavor) }
    var presentationScore by remember { mutableFloatStateOf(initialPresentation) }
    var satisfactionScore by remember { mutableFloatStateOf(initialSatisfaction) }
    var wouldOrderAgain by remember { mutableStateOf(initialWouldOrderAgain) }
    var priceText by remember {
        mutableStateOf(Rating.formatPrice(initialPriceCents ?: knownPriceCents))
    }
    var comment by remember { mutableStateOf(initialComment) }

    val myScore = Rating.computeAverage(flavorScore, presentationScore, satisfactionScore).toFloat()
    val priceIsInvalid = priceText.isNotBlank() && Rating.parsePriceToCents(priceText) == null

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // F12: esta ya tenia `skipPartiallyExpanded` y scroll; le faltaba el hueco de la
    // barra de navegacion, y va FUERA del scroll por lo que explica la hoja de
    // interacciones. (No lleva `imePadding` y no le hace falta pese a tener campos:
    // `ModalBottomSheet` gestiona el teclado por su cuenta en la version que usamos,
    // comprobado en el banco con la hoja de "Nueva lista".)
    val huecoBarra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
      Box(modifier = Modifier.padding(bottom = huecoBarra)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                if (isEditMode) stringResource(R.string.det_edit_title)
                else if (plateName.isNotEmpty()) stringResource(R.string.det_rate_title, plateName)
                else stringResource(R.string.det_rate_generic),
                fontWeight = FontWeight.Bold, fontSize = 20.sp, color = FoodTheme.colors.textPrimary
            )

            // Puerta de entrada: la nota de un plato es la de quien se lo ha comido. Quien no
            // lo ha probado tiene el like para decir "me apetece". Ver docs/RATINGS.md §1.1.
            if (!tastedConfirmed) {
                Text(
                    stringResource(R.string.det_tasted_q),
                    fontWeight = FontWeight.Bold, fontSize = 16.sp, color = FoodTheme.colors.textPrimary
                )
                // Ojo: aquí ponía "dale like", y el like NO es una lista de pendientes — es
                // aprecio público, y no hay pantalla donde verlos. Lo que sí guarda para
                // después es el marcador, que tiene su pestaña en el perfil. Un tester se
                // quedó buscando una lista de likes que no existe (2026-09-21).
                Text(
                    stringResource(R.string.det_tasted_intro) + " " +
                    stringResource(R.string.det_tasted_hint),
                    color = FoodTheme.colors.textSecondary, fontSize = 13.sp
                )
                Button(
                    onClick = { tastedConfirmed = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text(stringResource(R.string.det_tasted_yes), fontWeight = FontWeight.Bold, color = FoodTheme.colors.onOrange)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.det_tasted_not_yet), color = FoodTheme.colors.textSecondary)
                }
                return@Column
            }

            ScoreSlider(stringResource(R.string.det_flavor), "😋", flavorScore) { flavorScore = it }
            ScoreSlider(stringResource(R.string.det_presentation), "🎨", presentationScore) { presentationScore = it }
            ScoreSlider(stringResource(R.string.det_satisfaction), "🍽️", satisfactionScore) { satisfactionScore = it }

            // Live preview card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                // tema-fijo: el marcador en vivo es oscuro a proposito en los dos temas,
                // para que parezca un marcador. Comprobado al revisar la pantalla 8: el
                // "8,5 / 10" naranja de encima contrasta de sobra sobre este casi negro.
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1F19))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.det_final_score), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                        Text(
                            "${"%.1f".format(myScore)} / 10",
                            color = OrangePrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        )
                    }
                    if (currentScore > 0.0) {
                        val diff = myScore - currentScore.toFloat()
                        val (impactIcon, impactText, impactColor) = when {
                            diff > 0.15f -> Triple("📈", stringResource(R.string.det_would_raise), Color(0xFF4CAF50))
                            diff < -0.15f -> Triple("📉", stringResource(R.string.det_would_lower), Color(0xFFE53935))
                            else -> Triple("➡️", stringResource(R.string.det_would_keep), Color(0xFF90A4AE))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(impactIcon, fontSize = 18.sp)
                            Text(impactText, color = impactColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // El precio es un DATO, no una opinión: por eso está fuera de los sliders y no
            // entra en la nota. Al valorar es opcional — si el plato ya tiene precio viene
            // puesto para confirmarlo de un toque. Ver docs/RATINGS.md §1.3.
            FoodTextField(
                value = priceText,
                onValueChange = { priceText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                label = stringResource(R.string.det_price_q),
                placeholder = "12,50",
                maxLength = 7,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                supportingText = when {
                    priceIsInvalid -> stringResource(
                        R.string.det_price_range,
                        Rating.currencySymbol(countryCode)
                    )
                    knownPriceCents != null && initialPriceCents == null ->
                        stringResource(R.string.det_price_others)
                    else -> stringResource(R.string.det_price_hint)
                }
            )

            Text(
                stringResource(R.string.det_order_again),
                fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FoodTheme.colors.textPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(true to stringResource(R.string.det_yes), false to stringResource(R.string.det_no)).forEach { (value, label) ->
                    val selected = wouldOrderAgain == value
                    Button(
                        onClick = { wouldOrderAgain = value },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) OrangePrimary else Color.Transparent,
                            contentColor = if (selected) Color.White else FoodTheme.colors.textSecondary
                        ),
                        border = if (selected) null
                                 else androidx.compose.foundation.BorderStroke(1.dp, FoodTheme.colors.textSecondary.copy(alpha = 0.4f))
                    ) {
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
            }

            FoodTextField(
                value = comment,
                onValueChange = { comment = it },
                label = stringResource(R.string.det_comment_optional),
                placeholder = stringResource(R.string.det_what_think),
                singleLine = false,
                maxLines = 3,
                maxLength = com.app.foodranker.utils.InputLimits.RATING_COMMENT,
                showCounter = true
            )
            Button(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onSubmit(
                        flavorScore, presentationScore, satisfactionScore,
                        wouldOrderAgain == true, Rating.parsePriceToCents(priceText), comment
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !isLoading && wouldOrderAgain != null && !priceIsInvalid,
                shape = RoundedCornerShape(14.dp),
                // F19: se apaga por dos motivos. Falta responder "lo volveria a pedir" o
                // el precio no vale -> gris, como cualquier boton apagado. Guardando ->
                // sigue naranja, para que el indicador (negro) se vea mientras escribe.
                colors = botonNaranjaColors(ocupado = isLoading)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FoodTheme.colors.onOrange)
                } else {
                    // Sin `color`: encendido resuelve a onPrimary (negro) y apagado al gris
                    // de Material, que es lo que debe verse cuando aun falta por rellenar.
                    Text(
                        if (isEditMode) stringResource(R.string.det_update_rating) else stringResource(R.string.det_publish_rating),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
      }
    }
}
