package com.app.foodranker.ui.screens.auth

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.app.foodranker.R
import android.app.Activity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.app.foodranker.ui.components.FoodRankerLogo
import com.app.foodranker.ui.theme.*
import com.app.foodranker.viewmodel.AuthState
import com.app.foodranker.viewmodel.AuthViewModel

@Composable
fun AuthScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToPrivacy: () -> Unit = {},
    onNavigateToTerms: () -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel()
) {
    // El degradado de la pantalla de login es oscuro arriba — ver LightStatusBarIcons.
    LightStatusBarIcons()

    val authState by viewModel.authState.collectAsState()
    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
        viewModel.checkPendingGoogleSignIn()
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var mostrarHojaCorreo by remember { mutableStateOf(false) }
    val resetEnviado by viewModel.passwordResetSent.collectAsState()

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Success -> onNavigateToHome()
            is AuthState.Error -> errorMessage = (authState as AuthState.Error).message
            else -> {}
        }
    }

    // Se resuelve aquí, en el ámbito @Composable: dentro de la función de abajo no se puede
    // leer un recurso, porque no es componible.
    val mensajeErrorLogin = stringResource(R.string.auth_error_google)

    fun launchGoogleSignIn() {
        val activity = context as? Activity
        if (activity == null) {
            errorMessage = mensajeErrorLogin
            return
        }
        viewModel.signInWithGoogle(activity)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                // ⚠️ EL ÚLTIMO TONO NO ES `OrangePrimary`, Y NO ES UN DESCUIDO.
                //
                // Lo era, y hacía ilegible todo el texto blanco de la mitad de abajo:
                // **sobre `OrangePrimary` (#FF6B35) ni el blanco sólido pasa de 2,84:1**,
                // por debajo incluso del 3:1 de texto grande. No es un problema de
                // opacidad —subirla tiene un techo—, es que ese naranja es demasiado
                // claro para llevar texto blanco encima.
                //
                // #CC4414 es el naranja más vivo que aguanta el 4,5:1 de texto normal
                // (4,77:1), y con él todas las posiciones pasan con margen:
                //
                //   subtítulo          #B83B0F   5,72:1
                //   pastillas          #C13E11   5,30:1
                //   "entrar con correo" #C64112   5,04:1
                //   enlaces legales    #C84213   4,95:1
                //   borde inferior     #CC4414   4,77:1
                //
                // ⚠️ **`OrangePrimary` NO se toca.** Es el color de marca de toda la app
                // y en el resto de sitios lleva texto NEGRO encima (la pastilla de nota,
                // el botón de subir), donde el contraste es correcto. Cambiar el token
                // global para arreglar una pantalla rompería las demás. El tono oscuro
                // vive solo aquí, que es el único sitio con blanco sobre naranja.
                Brush.verticalGradient(
                    listOf(Color(0xFF1A0A00), Color(0xFFBF3D10), Color(0xFFCC4414))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Círculos decorativos de fondo
        Box(
            modifier = Modifier
                .size(380.dp)
                .offset(x = 120.dp, y = (-180).dp)
                .background(Color.White.copy(alpha = 0.04f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(260.dp)
                .offset(x = (-100).dp, y = 220.dp)
                .background(Color.White.copy(alpha = 0.04f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(150.dp)
                .offset(x = 130.dp, y = 260.dp)
                .background(Color.White.copy(alpha = 0.03f), CircleShape)
        )

        // `verticalScroll` como red de seguridad. La columna va centrada en un `Box` sin
        // scroll, así que si el contenido no cabe se recorta por arriba y por abajo en
        // silencio: se perderían a la vez el botón de entrar y los enlaces legales. A
        // 720x1640 y densidad 320 sobran unos 120dp, pero con el texto del sistema en
        // grande ese margen se come solo. Con scroll, en el caso normal no cambia nada.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp)
        ) {
            // Marca principal
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
            ) + fadeIn(tween(600))
            ) {
                FoodRankerLogo(
                    markSize = 132.dp,
                    onDark = true,
                    showTagline = true
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Descripción
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 400))
            ) {
                Text(
                    text = stringResource(R.string.auth_tagline),
                    fontSize = 15.sp,
                    // 0,80 -> 0,95. Con el degradado ya oscurecido (ver la nota del
                    // `Brush`), a esta altura el fondo es #B83B0F y el 95% da 5,4:1.
                    color = Color.White.copy(alpha = 0.95f),
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Pills de features
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 550))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FeaturePill(icon = Icons.Outlined.Public, label = stringResource(R.string.auth_feature_global), modifier = Modifier.weight(1f))
                    FeaturePill(icon = Icons.Outlined.StarOutline, label = stringResource(R.string.auth_feature_rate), modifier = Modifier.weight(1f))
                    FeaturePill(icon = Icons.Outlined.Share, label = stringResource(R.string.auth_feature_share), modifier = Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(44.dp))

            // Botón Google
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { 60 },
                    animationSpec = tween(600, delayMillis = 650)
                ) + fadeIn(tween(600, delayMillis = 650))
            ) {
                val isLoading = authState is AuthState.Loading
                val btnScale by animateFloatAsState(
                    targetValue = if (isLoading) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "buttonScale"
                )
                Button(
                    onClick = { launchGoogleSignIn() },
                    modifier = Modifier
                        .fillMaxWidth()
                        // Altura MÍNIMA, no fija. Con `.height(56.dp)` el botón no podía
                        // crecer: con el texto del sistema al 130% "Continuar con Google"
                        // pasa a dos líneas y la segunda quedaba cortada por fuera del
                        // botón — el botón principal del login, ilegible. Visto en el
                        // emulador a 720x1640 con `font_scale 1.3` (2026-11-22). Con
                        // `heightIn` el aspecto al 100% es idéntico y crece solo cuando
                        // hace falta.
                        .heightIn(min = 56.dp)
                        .scale(btnScale),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        // Fijos los dos, y tienen que ir juntos: esta pantalla no sigue el
                        // tema (su fondo es el degradado naranja, igual en claro y en
                        // oscuro) y el boton es blanco siempre. Poner aqui el color de
                        // texto del tema dejaba el "Continue with Google" en gris claro
                        // sobre blanco, ilegible — visto en el emulador en oscuro al
                        // convertir la app a FoodTheme.colors (2026-11-17).
                        containerColor = Color.White,
                        contentColor = TextPrimary // tema-fijo: boton blanco sobre degradado
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 12.dp),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = OrangePrimary, strokeWidth = 2.dp)
                    } else {
                        // ⚠️ Era `Text("G", color = Color(0xFF4285F4))`: **la letra G de la
                        // tipografia de la app teñida de azul**, no el logotipo. Las
                        // directrices de *Sign in with Google* exigen el logotipo oficial
                        // de cuatro colores, y una imitacion es de las cosas por las que
                        // Google puede marcar la ficha.
                        //
                        // `Image` y no `Icon`: `Icon` aplica tinte por defecto y dejaria
                        // la G monocroma, que es incumplir otra vez. Ver el comentario del
                        // propio drawable.
                        Image(
                            painter = painterResource(R.drawable.ic_google_g),
                            contentDescription = null, // decorativo: el texto de al lado ya dice "Google"
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.auth_continue_google), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Con la hoja abierta el error se pinta DENTRO de ella: aquí quedaría
            // tapado y el usuario no vería por qué no ha entrado.
            errorMessage?.takeIf { !mostrarHojaCorreo }?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = msg,
                    color = Color(0xFFFFCDD2),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 750))
            ) {
                // ⚠️ Era un `TextButton` pelado: texto blanco al 85%, sin borde ni fondo,
                // centrado justo debajo del botón blanco macizo de Google. No parecía
                // pulsable, parecía el pie de ese botón.
                //
                // Importa más de lo que aparenta: **es el único camino que no pasa por
                // Google**. Lo usa el revisor de Play (una cuenta de Google no sirve, su
                // motor de riesgo tumbó tres seguidas) y lo necesita quien no tenga cuenta
                // de Google. Que fuese el menos visible lo ponía difícil justo a quien
                // menos alternativa tiene.
                //
                // `heightIn` y no `height`, por lo mismo que el botón de Google: con el
                // texto del sistema al 130% la etiqueta crece y una altura fija la
                // recortaría.
                OutlinedButton(
                    onClick = {
                        errorMessage = null
                        viewModel.clearPasswordResetNotice()
                        mostrarHojaCorreo = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.70f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        // Fijo, igual que el de Google: esta pantalla no sigue el tema, su
                        // fondo es el degradado naranja en claro y en oscuro.
                        contentColor = Color.White
                    ),
                    enabled = authState !is AuthState.Loading
                ) {
                    Text(
                        stringResource(R.string.auth_email_option),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 800))
            ) {
                // ⚠️ CONTRASTE: estaban en blanco al 55% a 12sp, y son los dos enlaces
                // que mira Play. Sobre el degradado viejo daban **1,98:1**, por debajo
                // incluso del 3:1 de texto grande.
                //
                // Subir la opacidad sola no bastaba —al 80% se quedaba en 2,71:1, y con
                // blanco sólido en 3,42:1, porque el naranja de abajo tenía un techo de
                // 2,84:1—, así que se arregló **la causa**: el último tono del degradado
                // (ver la nota del `Brush` arriba). Con el fondo ya oscurecido, blanco
                // sólido a 13sp aquí da **4,95:1**.
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onNavigateToTerms, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(
                            stringResource(R.string.auth_terms),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                    Text("·", fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.CenterVertically))
                    TextButton(onClick = onNavigateToPrivacy, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(
                            stringResource(R.string.auth_privacy),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        if (mostrarHojaCorreo) {
            EmailAuthSheet(
                cargando = authState is AuthState.Loading,
                mensajeError = errorMessage,
                avisoResetEnviado = resetEnviado,
                onEntrar = { correo, clave ->
                    errorMessage = null
                    viewModel.clearPasswordResetNotice()
                    viewModel.signInWithEmail(correo, clave)
                },
                onRegistrar = { nombre, correo, clave ->
                    errorMessage = null
                    viewModel.clearPasswordResetNotice()
                    viewModel.signUpWithEmail(nombre, correo, clave)
                },
                onRestablecer = { correo ->
                    errorMessage = null
                    viewModel.sendPasswordReset(correo)
                },
                onDismiss = {
                    mostrarHojaCorreo = false
                    errorMessage = null
                    viewModel.clearPasswordResetNotice()
                }
            )
        }
    }
}

@Composable
private fun FeaturePill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.12f)
    ) {
        // ⚠️ EL ICONO VA ENCIMA DEL TEXTO, NO AL LADO. No es una preferencia estética:
        // con los tres en fila y `weight(1f)`, cada pastilla mide un tercio del ancho
        // (91,5dp a 360dp de pantalla) y el icono, el separador y el relleno se comen
        // 44dp. Al texto le quedaban 47,5dp y "Compartir" pide unos 57, así que salía
        // recortado como "Compa". En inglés ("Share") no se notaba.
        //
        // Apretar los márgenes daba justo los 12dp que faltaban, y por eso se descartó:
        // volvería a romperse con el texto del sistema en grande, o en cuanto se añada
        // un idioma con una palabra más larga. Apilando, el texto dispone de los 79dp
        // completos de la pastilla y aguanta las dos cosas.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                // contraste-ok: la pastilla es translucida sobre el degradado oscuro del
                // login, no sobre `background`. El checker compone su alpha contra el fondo
                // del tema y saca 1,05, que es de otra pantalla.
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                // Red de seguridad: si algún idioma futuro no cupiera ni así, que corte
                // con puntos suspensivos y no a mitad de palabra. El defecto de Compose
                // es `Clip`, que es justo lo que producía "Compa".
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
