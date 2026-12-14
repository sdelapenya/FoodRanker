package com.app.foodranker.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.app.foodranker.ui.theme.*
import com.app.foodranker.viewmodel.FollowListViewModel
import androidx.compose.ui.res.stringResource
import com.app.foodranker.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListScreen(
    onNavigateBack: () -> Unit,
    onUserClick: (String) -> Unit,
    viewModel: FollowListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = FoodTheme.colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(uiState.titleRes), fontWeight = FontWeight.Bold, color = FoodTheme.colors.textPrimary)
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = FoodTheme.colors.textPrimary)
                    }
                },
                actions = {
                    // `enabled` no sobra: `load()` no tiene guardia de reentrada, así que
                    // cada toque de más era otra consulta a Firestore.
                    IconButton(onClick = { viewModel.load() }, enabled = !uiState.isLoading) {
                        // Mientras refresca, el icono deja su sitio al indicador. Antes el
                        // botón no cambiaba de aspecto (el `tint` explícito pisa el color
                        // de contenido deshabilitado), así que el refresco no se señalaba
                        // en ninguna parte: ahora que la lista ya no desaparece, este es el
                        // único aviso de que algo está pasando.
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = FoodTheme.colors.orangeStrong
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                                // Medido en pantalla: `OrangePrimary` daba 2,84 sobre la barra
                                // blanca, con umbral 3,0 de gráfico. `orangeStrong` da 4,91.
                                tint = FoodTheme.colors.orangeStrong
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        }
    ) { padding ->
        when {
            // El `users.isEmpty()` es lo que separa la PRIMERA carga de un refresco.
            // Sin él, al pulsar refrescar la lista entera desaparecía y quedaba un arco
            // naranja en mitad de una pantalla en blanco: el estado de carga sustituía al
            // contenido en vez de acompañarlo. Ahora el cuerpo solo se vacía cuando
            // todavía no hay nada que enseñar, y el refresco se avisa desde la barra.
            uiState.isLoading && uiState.users.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                // 2,69 sobre el fondo claro, con umbral 3,0. Cazado en el banco
                // disparando el refresco y capturando en el mismo golpe: con la caché
                // de Firestore no dura ni medio segundo.
                CircularProgressIndicator(color = FoodTheme.colors.orangeStrong)
            }

            uiState.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("⚠️", fontSize = 44.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(uiState.error ?: "", color = FoodTheme.colors.textSecondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { viewModel.load() }, colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }

            uiState.users.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("👥", fontSize = 48.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(
                            if (uiState.listType != "following") R.string.fl_no_followers
                            else R.string.fl_no_following
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = FoodTheme.colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.fl_will_appear),
                        fontSize = 13.sp,
                        color = FoodTheme.colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(uiState.users, key = { it.userId }) { row ->
                    FollowRowItem(row = row, onClick = { onUserClick(row.userId) })
                }
            }
        }
    }
}

@Composable
private fun FollowRowItem(
    row: com.app.foodranker.viewmodel.FollowListRow,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        color = FoodTheme.colors.surface,
        shadowElevation = 1.dp,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(FoodTheme.colors.divider),
                contentAlignment = Alignment.Center
            ) {
                if (row.photoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = row.photoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Default.Person, contentDescription = null, tint = FoodTheme.colors.textSecondary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                row.name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = FoodTheme.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            // 12sp Medium no es texto grande, así que el umbral es 4,5 y `OrangePrimary`
            // se quedaba en 2,84 sobre la tarjeta blanca. `orangeStrong` da 4,91.
            Text(
                stringResource(R.string.fl_view_profile),
                fontSize = 12.sp,
                color = FoodTheme.colors.orangeStrong,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
