package com.app.foodranker.ui.screens.privacy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.hilt.navigation.compose.hiltViewModel
import com.app.foodranker.R
import com.app.foodranker.ui.theme.*
import com.app.foodranker.viewmodel.TerminosViewModel

/**
 * La pantalla que hay que pasar para entrar: enseña los términos y registra que se han
 * aceptado, con su versión y su fecha.
 *
 * ## Por qué es bloqueante
 *
 * Porque su único propósito es dejar constancia. Una pantalla que se puede esquivar no
 * prueba nada, y entonces no merece la pena existir.
 *
 * ⚠️ **Pero bloqueante no quiere decir sin salida.** Quien no quiera aceptar puede cerrar
 * sesión, y es imprescindible que pueda: sin esa puerta, a quien no acepte se le queda la
 * app inservible y sin forma de salir más que desinstalándola. También se captura el botón
 * de atrás, que si no cerraría la app dejando la sensación de que se ha roto.
 *
 * ## El texto es el mismo, literalmente
 *
 * Se pinta desde [SECCIONES_TOS], la misma lista que usa la pantalla de consulta. Si
 * estuvieran duplicadas, un día se añadiría una cláusula a una sola y la gente estaría
 * aceptando un texto distinto del que puede leer luego en su perfil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AceptarTerminosScreen(
    onAceptado: () -> Unit,
    onCerrarSesion: () -> Unit,
    viewModel: TerminosViewModel = hiltViewModel()
) {
    val guardando by viewModel.guardando.collectAsState()
    val error by viewModel.error.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // Atrás no saca de aquí: la única forma de salir es aceptar o cerrar sesión.
    BackHandler(enabled = true) { }

    LaunchedEffect(error) {
        val msg = error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
    }

    Scaffold(
        containerColor = FoodTheme.colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                // Sin icono de volver, a propósito.
                title = {
                    Text(
                        stringResource(R.string.tos_accept_title),
                        fontWeight = FontWeight.Bold,
                        color = FoodTheme.colors.textPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FoodTheme.colors.surface)
            )
        },
        bottomBar = {
            // tonalElevation = 0 a proposito. La elevacion tonal de M3 tine la superficie
            // con `primary`, que en este tema es naranja: con 3.dp la barra salia #FFF3EE,
            // no blanca, y "No acepto - cerrar sesion" se quedaba en 4,44 (umbral 4,5).
            // Con la barra ya blanca hace falta la raya: blanco sobre el cuerpo #F8F9FA
            // contrasta 1,04, asi que sin ella la barra no se separa del fondo.
            // Mismo criterio que DiscoverScreen.kt (barra inferior) y ProfileScreen.kt (hoja).
            Surface(color = FoodTheme.colors.surface, tonalElevation = 0.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                  HorizontalDivider(color = FoodTheme.colors.divider)
                  Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    Button(
                        onClick = { viewModel.aceptar(onAceptado) },
                        enabled = !guardando,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        // Este boton solo se deshabilita mientras guarda, nunca por estar
                        // inactivo. Con el contenedor gris de M3 (#252525 medido en oscuro)
                        // el indicador, que va en onOrange = negro, quedaba en 1,37:
                        // invisible justo cuando hay que ver que esta trabajando. Dejandolo
                        // naranja, negro sobre naranja = 7,41 en los dos temas, y sigue sin
                        // poder pulsarse.
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OrangePrimary,
                            disabledContainerColor = OrangePrimary,
                            disabledContentColor = FoodTheme.colors.onOrange
                        )
                    ) {
                        if (guardando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = FoodTheme.colors.onOrange
                            )
                        } else {
                            Text(
                                stringResource(R.string.tos_accept_button),
                                fontWeight = FontWeight.Bold,
                                color = FoodTheme.colors.onOrange
                            )
                        }
                    }
                    TextButton(onClick = onCerrarSesion, enabled = !guardando) {
                        Text(
                            stringResource(R.string.tos_accept_signout),
                            color = FoodTheme.colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                  }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.tos_accept_intro),
                    fontSize = 14.sp,
                    color = FoodTheme.colors.textPrimary
                )
            }
            item {
                Text(
                    stringResource(R.string.tos_updated),
                    fontSize = 12.sp,
                    color = FoodTheme.colors.textSecondary
                )
            }
            items(SECCIONES_TOS) { (titulo, cuerpo) ->
                PrivacySection(stringResource(titulo), stringResource(cuerpo))
            }
        }
    }
}
