package com.app.foodranker.ui.screens.referral

import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.app.foodranker.ui.theme.FoodTheme
import com.app.foodranker.ui.theme.OrangePrimary
import com.app.foodranker.viewmodel.ReferralViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferralScreen(
    onNavigateBack: () -> Unit,
    viewModel: ReferralViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.copiedFeedback) {
        val msg = uiState.copiedFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearCopiedFeedback()
    }

    LaunchedEffect(uiState.error) {
        val msg = uiState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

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
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ref_title), fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        },
        containerColor = FoodTheme.colors.background
    ) { padding ->
        // ⚠️ El `verticalScroll` no es cosmético: sin él esta pantalla NO cabía. Visto
        // en el banco con la geometría del Redmi (720x1640, 320dpi): al 100% la tarjeta
        // "Cómo funciona" entera quedaba fuera -- asomaba su borde blanco y ahí se
        // acababa, así que los tres pasos que explican el mecanismo (incluido "tú ganas
        // 100 XP y tu amigo 50") no se podían leer de ninguna manera. Y al 130% de
        // fuente se partia por la mitad el botón "Compartir mi código", que es LA
        // acción de la pantalla. Comprobado que no desplazaba: la captura antes y
        // después de deslizar era la misma salvo el reloj.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            // Hero card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFFF8C00), Color(0xFFFF5722))
                            )
                        )
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🍽️", fontSize = 48.sp)
                        // ⚠️ La tinta era BLANCA y el degradado es naranja claro: medido
                        // en pantalla daba 2,87 con umbral 3,0 el titular y 2,69 con
                        // umbral 4,5 la frase. Y falla en los DOS temas, porque estos
                        // colores están escritos a pelo y no siguen al tema.
                        //
                        // No se toca el degradado: la tinta pasa a `onOrange` (negro),
                        // que es lo que ya hacen el botón "Compartir" de esta misma
                        // pantalla y los chips de Publicar plato. Sobre esta gama da
                        // 9,00 arriba y 6,64 abajo; la frase al 88%, 7,91 y 6,02.
                        Text(
                            stringResource(R.string.ref_headline),
                            color = FoodTheme.colors.onOrange,
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center
                        )
                        // Decía "y sube posiciones en la liga", y es falso: onReferralCreated
                        // solo llama a awardXP (XP global), nunca a addLeagueXP. Invitar no
                        // mueve la clasificación — y tampoco debería: sería subir en la liga
                        // sin comer ni valorar nada.
                        Text(
                            stringResource(R.string.ref_sub),
                            color = FoodTheme.colors.onOrange.copy(alpha = 0.88f),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    emoji = "👥",
                    value = uiState.referralCount.toString(),
                    label = stringResource(R.string.ref_friends),
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    emoji = "⭐",
                    value = "${uiState.referralCount * 100} XP",
                    label = stringResource(R.string.ref_xp_earned),
                    modifier = Modifier.weight(1f)
                )
            }

            // Code card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.ref_your_code),
                        fontSize = 13.sp,
                        color = FoodTheme.colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    )

                    if (uiState.isLoading) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = FoodTheme.colors.orangeStrong,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                uiState.referralCode.ifEmpty { "—" },
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Black,
                                // 26sp Black es texto grande, así que el umbral es 3,0 de
                                // gráfico -- y `OrangePrimary` se quedaba en 2,84 sobre la
                                // tarjeta blanca. No es un 0,16 cualquiera: el código es
                                // LO que se viene a leer a esta pantalla. 4,91.
                                color = FoodTheme.colors.orangeStrong,
                                letterSpacing = 4.sp
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("codigo_referido", uiState.referralCode))
                                    viewModel.onCodeCopied()
                                },
                                enabled = uiState.referralCode.isNotEmpty()
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = stringResource(R.string.ref_copy),
                                    tint = FoodTheme.colors.orangeStrong
                                )
                            }
                        }
                    }
                }
            }

            // Share button
            // El titulo se lee aqui, en ambito componible: dentro del onClick no se puede.
            val tituloCompartir = stringResource(R.string.ref_share_app)
            Button(
                onClick = {
                    val shareText = uiState.shareText
                    if (shareText.isNotEmpty()) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, tituloCompartir))
                    }
                },
                enabled = uiState.referralCode.isNotEmpty() && !uiState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.ref_share_mine), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            // How it works
            HowItWorksCard()

            // Con `spacedBy(20.dp)` no hay hueco DESPUÉS del último hijo, y la tarjeta
            // acababa pegada al borde al llegar abajo del todo.
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun StatCard(emoji: String, value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(emoji, fontSize = 24.sp)
            Text(value, fontWeight = FontWeight.Black, fontSize = 18.sp, color = FoodTheme.colors.textPrimary)
            Text(label, fontSize = 11.sp, color = FoodTheme.colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HowItWorksCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FoodTheme.colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.ref_how), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FoodTheme.colors.textPrimary)

            listOf(
                Triple(
                    "1️⃣",
                    stringResource(R.string.ref_share_code),
                    stringResource(R.string.ref_step1_d)
                ),
                Triple(
                    "2️⃣",
                    stringResource(R.string.ref_step2_t),
                    stringResource(R.string.ref_step2_d)
                ),
                Triple(
                    "3️⃣",
                    stringResource(R.string.ref_both_xp),
                    stringResource(R.string.ref_step3_d)
                )
            ).forEach { (emoji, title, desc) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(OrangePrimary.copy(alpha = 0.10f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 16.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = FoodTheme.colors.textPrimary)
                        Text(desc, fontSize = 12.sp, color = FoodTheme.colors.textSecondary)
                    }
                }
            }
        }
    }
}
