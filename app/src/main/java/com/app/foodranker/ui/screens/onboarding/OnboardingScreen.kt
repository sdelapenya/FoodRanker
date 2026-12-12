package com.app.foodranker.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import com.app.foodranker.ui.theme.LightStatusBarIcons
import com.app.foodranker.ui.theme.OrangeStrongLight
import kotlinx.coroutines.launch

data class OnboardingPage(
    val emoji: String,
    // Referencias, no texto: la lista de páginas se define fuera de un @Composable y ahí
    // no se puede leer un recurso. Se resuelven al pintar.
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val gradientStart: Color,
    val gradientEnd: Color
)

private val pages = listOf(
    OnboardingPage(
        emoji = "🍽️",
        titleRes = R.string.onb_1_title,
        descriptionRes = R.string.onb_1_body,
        gradientStart = Color(0xFF1A0A00),
        // Antes terminaba en `OrangePrimary` crudo, y sobre ese naranja "Saltar" no
        // llegaba al umbral NI EN BLANCO PURO: 3,32 de 4,5. No era cuestion de subir
        // el alfa, habia que oscurecer el fondo. Este tono ya estaba validado como
        // fondo en las cabeceras de perfil y de invitar, y en la pagina 3 de aqui.
        // Medido en el banco: Saltar 3,32 -> 6,14, punto inactivo 1,89 -> 3,73.
        gradientEnd = Color(0xFFBF3D10)
    ),
    OnboardingPage(
        emoji = "⭐",
        titleRes = R.string.onb_2_title,
        descriptionRes = R.string.onb_2_body,
        gradientStart = Color(0xFF0A1628),
        gradientEnd = Color(0xFF2D7AAF)
    ),
    OnboardingPage(
        emoji = "🏆",
        titleRes = R.string.onb_3_title,
        descriptionRes = R.string.onb_3_body,
        gradientStart = Color(0xFF1A0A00),
        gradientEnd = Color(0xFFBF3D10)
    )
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    // Los tres degradados arrancan en casi negro (#1A0A00 / #0A1628), asi que los
    // iconos OSCUROS del tema claro desaparecian sobre ellos: el reloj daba 1,09 de
    // contraste, medido en la captura. Esta es la primera pantalla que ve alguien que
    // se instala la app. `AuthScreen`, que viene justo despues, ya la llamaba; esta no.
    LightStatusBarIcons()

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { index ->
            OnboardingPage(page = pages[index])
        }

        // Controles inferiores
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                // El `vertical = 48.dp` NO estaba dando aire: con `enableEdgeToEdge()`
                // son exactamente los 96px que mide la barra de tres botones, asi que
                // se lo comia entero. En las paginas 1 y 2 el hueco lo daba el "Saltar";
                // en la 3, que no lo dibuja, el boton acababa a 1px de la barra (medido:
                // 1542 contra 1544). Aqui `navigationBarsPadding()` si funciona, igual
                // que en `SplashScreen`: lo de que no sirva es cosa de `ModalBottomSheet`.
                .navigationBarsPadding()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Dots indicadores
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(pages.size) { i ->
                    val isActive = pagerState.currentPage == i
                    val width by animateDpAsState(
                        targetValue = if (isActive) 24.dp else 8.dp,
                        animationSpec = tween(300),
                        label = "dotWidth"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .background(
                                // 0.4f daba 1,89 / 1,01 / 1,01 sobre los tres degradados,
                                // con umbral 3,0 de grafico: los puntos eran la unica
                                // pista de cuantas paginas hay y no se veian. Con 0.6f:
                                // 3,73 / 3,27 / 3,39. El activo sigue en blanco puro y
                                // la diferencia de ancho (24dp contra 8dp) no cambia.
                                if (isActive) Color.White else Color.White.copy(alpha = 0.6f),
                                RoundedCornerShape(4.dp)
                            )
                    )
                }
            }

            // Botón principal
            Button(
                onClick = {
                    if (pagerState.currentPage < pages.size - 1) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onFinish()
                    }
                },
                // `heightIn` y no `height`: con el alto clavado en 56dp, al 130% de
                // texto "!Empezar a descubrir! (cohete)" pasaba a dos lineas y la
                // segunda quedaba PARTIDA por el borde inferior del boton (tinta en
                // 1517-1543 contra un borde en 1543). Visto en el banco.
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    // La constante fija y NO `FoodTheme.colors.orangeStrong`, aunque sea
                    // lo que se ha hecho en el resto de la revision: el contenedor es un
                    // `Color.White` clavado, no una superficie del tema, asi que en modo
                    // oscuro el token resolveria a #FF8A50 y daria 2,33 -- PEOR que el
                    // 2,84 que viene a arreglar. Con OrangeStrongLight: 4,91.
                    contentColor = OrangeStrongLight
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
            ) {
                Text(
                    if (pagerState.currentPage < pages.size - 1) stringResource(R.string.onb_next)
                    else stringResource(R.string.onb_start),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    // Con el `heightIn` el boton ya crece, pero al 130% el cohete caia
                    // SOLO y pegado al margen izquierdo, como si se hubiera escapado.
                    textAlign = TextAlign.Center
                )
            }

            // Skip
            if (pagerState.currentPage < pages.size - 1) {
                TextButton(onClick = onFinish) {
                    // Blanco puro: con alpha 0.6f daba 2,10 en la pagina 1 y 3,03 en
                    // la 2, con umbral 4,5. Es la unica salida del onboarding.
                    Text(stringResource(R.string.onb_skip), color = Color.White, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun OnboardingPage(page: OnboardingPage) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(page.gradientStart, page.gradientEnd))),
        contentAlignment = Alignment.Center
    ) {
        // Círculos decorativos
        Box(modifier = Modifier.size(300.dp).offset(x = 100.dp, y = (-150).dp)
            .background(Color.White.copy(alpha = 0.04f), CircleShape))
        Box(modifier = Modifier.size(200.dp).offset(x = (-80).dp, y = 150.dp)
            .background(Color.White.copy(alpha = 0.04f), CircleShape))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp).offset(y = (-60).dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Emoji con círculo
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .background(Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(page.emoji, fontSize = 64.sp)
            }

            Text(
                stringResource(page.titleRes),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 36.sp
            )

            Text(
                stringResource(page.descriptionRes),
                fontSize = 16.sp,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
                lineHeight = 24.sp
            )
        }
    }
}
