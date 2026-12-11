package com.app.foodranker.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// ── Tokens de color dinámicos accesibles desde cualquier Composable ──────
data class FoodRankerColorTokens(
    val background: Color,
    val surface:    Color,
    val surfaceMuted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider:    Color,
    // Pares (fondo, texto) de las tarjetas destacadas. Ver Color.kt.
    val accentSoft:         Color,
    val accentSoftBorder:   Color,
    val onAccentSoft:       Color,
    val onAccentSoftMuted:  Color,
    val successSoft:        Color,
    val successSoftBorder:  Color,
    val onSuccessSoft:      Color,
    val onSuccessSoftMuted: Color,
    val successStrong:      Color,
    // Error: el par suave de la tarjeta de aviso, y el rojo legible como LETRA.
    val errorSoft:          Color,
    val onErrorSoft:        Color,
    val errorStrong:        Color,
    val orangeStrong:       Color,
    // Oro, plata y bronce del ranking (ver Color.kt: el oro no llegaba ni a 3,0).
    val rankGold:           Color,
    val rankSilver:         Color,
    val rankBronze:         Color,
    // Texto e iconos SOBRE el naranja de marca. Negro, no blanco: blanco da 2,84.
    // Circulos de icono de la lista de avisos -- ver Color.kt.
    val notifLikeSoft:      Color,
    val notifRatingSoft:    Color,
    val notifCommentSoft:   Color,
    val notifFollowSoft:    Color,
    val notifPlateSoft:     Color,

    val onOrange:           Color,
    val isDark:     Boolean
)

val LocalFoodColors = staticCompositionLocalOf {
    FoodRankerColorTokens(
        background   = BackgroundLight,
        surface      = SurfaceWhite,
        surfaceMuted = SurfaceMuted,
        textPrimary  = TextPrimary,
        textSecondary = TextSecondary,
        divider      = DividerColor,
        accentSoft         = AccentSoftLight,
        accentSoftBorder   = AccentSoftBorderLight,
        onAccentSoft       = OnAccentSoftLight,
        onAccentSoftMuted  = OnAccentSoftMutedLight,
        successSoft        = SuccessSoftLight,
        successSoftBorder  = SuccessSoftBorderLight,
        onSuccessSoft      = OnSuccessSoftLight,
        onSuccessSoftMuted = OnSuccessSoftMutedLight,
        successStrong      = SuccessStrongLight,
        errorSoft          = ErrorSoftLight,
        onErrorSoft        = OnErrorSoftLight,
        errorStrong        = ErrorStrongLight,
        orangeStrong       = OrangeStrongLight,
        rankGold           = RankGoldLight,
        rankSilver         = RankSilverLight,
        rankBronze         = RankBronzeLight,
        notifLikeSoft      = NotifLikeSoftLight,
        notifRatingSoft    = NotifRatingSoftLight,
        notifCommentSoft   = NotifCommentSoftLight,
        notifFollowSoft    = NotifFollowSoftLight,
        notifPlateSoft     = NotifPlateSoftLight,
        onOrange           = Color.Black,
        isDark       = false
    )
}

/** Acceso rápido desde cualquier Composable: `FoodTheme.colors.textPrimary` */
object FoodTheme {
    val colors: FoodRankerColorTokens
        @Composable get() = LocalFoodColors.current
}

// ── Esquemas Material3 ────────────────────────────────────────────────────
private val LightColorScheme = lightColorScheme(
    primary          = OrangePrimary,
    // Blanco sobre el naranja de marca da 2,84 de contraste: no llega ni al 3,0 que se
    // exige al texto grande. El esquema OSCURO ya usaba negro aqui, asi que los botones
    // primarios salian con letra oscura en oscuro y blanca en claro -- y la mala era la
    // clara. Se iguala. El naranja no se toca: es la marca. Contraste 7,41.
    onPrimary        = Color.Black,
    primaryContainer = OrangeLight,
    secondary        = OrangeDark,
    background       = BackgroundLight,
    surface          = SurfaceWhite,
    onBackground     = TextPrimary,
    onSurface        = TextPrimary,
    // ⚠️ `error` NO puede ser `ErrorRed`. En `Color.kt` se decidió que ErrorRed se
    // quedaba para este hueco "pero NO vale como letra", y esa decisión era correcta e
    // incompleta: `OutlinedTextField(isError = true)` pinta la etiqueta flotante y el
    // texto de apoyo con ESTE color, así que Material lo convierte en letra sin que
    // nadie pueda evitarlo salvo pasando colores a mano campo por campo. Medido en el
    // banco, en la hoja de editar perfil: la etiqueta en rojo daba 3,76 sobre blanco,
    // con umbral 4,5. Con `ErrorStrongLight` da 5,62.
    // Nada usa `error` como CONTENEDOR ni usa `onError`, así que esto solo afecta a
    // textos, bordes e iconos de error.
    error            = ErrorStrongLight,
    // ⚠️ F15 — EL LILA DE MATERIAL, OTRA VEZ, POR OTROS CUATRO TOKENS.
    //
    // Aqui no se ponia ninguno de los cuatro, asi que Material generaba los suyos, y los
    // suyos son morados. Medido en el pixel sobre el banco, en la pantalla de publicar:
    //
    //     etiqueta de un campo de texto   0x49454F   (onSurfaceVariant de Material)
    //     borde de un campo de texto      0x79747E   (outline de Material)
    //
    // Lo delator es que en la MISMA tarjeta conviven "Nombre del plato" en el gris morado
    // de Material y "Categoria" en nuestro 0x6B7280, que es un gris azulado. No es un
    // problema de contraste -- los dos de Material pasan de sobra (9,34 y 4,55) -- es que
    // son de otra familia de color.
    //
    // ⚠️ La barra inferior NO se ve afectada, aunque lo parezca: `onSurfaceVariant` es el
    // color por defecto de un icono no seleccionado, pero "Liga" y "Perfil" ya fijaban su
    // `unselectedIconColor` a mano en DiscoverScreen.kt. Comprobado midiendo el pixel
    // antes y despues del cambio: 0x6B7280 las dos veces. Lo que SI cambia son los bordes
    // y las etiquetas sin foco de los campos de texto de toda la app.
    surfaceVariant   = SurfaceMuted,
    onSurfaceVariant = TextSecondary,
    outline          = TextSecondary,
    outlineVariant   = DividerColor,
    // ⚠️ F14 — LA FAMILIA surfaceContainer* NO SE PODIA DEJAR SIN PONER.
    //
    // `surface` y `background` no le valen a todo: desde Material3 1.2, `ModalBottomSheet`
    // saca su fondo de `surfaceContainerLow` y `DropdownMenu` de `surfaceContainer`. Como
    // aqui no se daba ninguno de los dos, Material generaba los suyos, y los suyos son el
    // MORADO de referencia. Medido en el pixel sobre el banco:
    //
    //     fondo del menu de orden      0xF3EDF7   (deberia ser blanco)
    //     fondo de "Editar perfil"     0xF7F2FA   (deberia ser blanco)
    //
    // Las 8 hojas inferiores de la app y el menu de orden llevaban toda la vida saliendo
    // en lila dentro de una app blanca y naranja. Es sutil, y por eso nadie lo vio.
    surfaceContainerLowest  = SurfaceWhite,
    surfaceContainerLow     = SurfaceWhite,   // hojas inferiores
    surfaceContainer        = SurfaceWhite,   // menus desplegables
    surfaceContainerHigh    = BackgroundLight,
    surfaceContainerHighest = SurfaceMuted,
    surfaceBright           = SurfaceWhite,
    surfaceDim              = SurfaceMuted
)

private val DarkColorScheme = darkColorScheme(
    primary          = OrangePrimary,
    onPrimary        = Color.Black,
    primaryContainer = OrangeDark,
    secondary        = OrangeLight,
    background       = BackgroundDark,
    surface          = SurfaceDark,
    onBackground     = TextPrimaryDark,
    onSurface        = TextPrimaryDark,
    // Misma razón que en claro: ver el comentario de ahí arriba. En oscuro ErrorRed
    // llegaba por los pelos (4,52 sobre `surface`); `ErrorStrongDark` da 7,50.
    error            = ErrorStrongDark,
    surfaceVariant   = SurfaceMutedDark,
    // ⚠️ `outline` estaba puesto, pero a un color de SEPARADOR, y eso en oscuro dejaba
    // los campos de texto SIN BORDE: 0x2C2C2E sobre 0x1C1C1E da 1,2 de contraste. Visto
    // en el banco. `outline` es el borde de un control, no una linea divisoria -- lo que
    // divide es `outlineVariant`, que es quien se queda con DividerDark. El propio
    // Material usa aqui un 5,37; con TextSecondaryDark quedan 5,86.
    onSurfaceVariant = TextSecondaryDark,
    outline          = TextSecondaryDark,
    outlineVariant   = DividerDark,
    // Misma escalera que en claro: ver el comentario de F14 ahi arriba.
    surfaceContainerLowest  = BackgroundDark,
    surfaceContainerLow     = SurfaceDark,     // hojas inferiores
    surfaceContainer        = SurfaceDark,     // menus desplegables
    surfaceContainerHigh    = SurfaceMutedDark,
    surfaceContainerHighest = SurfaceMutedDark,
    surfaceBright           = SurfaceMutedDark,
    surfaceDim              = BackgroundDark
)

// ── Tema principal ────────────────────────────────────────────────────────
@Composable
fun FoodRankerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val foodColors = if (darkTheme) FoodRankerColorTokens(
        background    = BackgroundDark,
        surface       = SurfaceDark,
        surfaceMuted  = SurfaceMutedDark,
        textPrimary   = TextPrimaryDark,
        textSecondary = TextSecondaryDark,
        divider       = DividerDark,
        accentSoft         = AccentSoftDark,
        accentSoftBorder   = AccentSoftBorderDark,
        onAccentSoft       = OnAccentSoftDark,
        onAccentSoftMuted  = OnAccentSoftMutedDark,
        successSoft        = SuccessSoftDark,
        successSoftBorder  = SuccessSoftBorderDark,
        onSuccessSoft      = OnSuccessSoftDark,
        onSuccessSoftMuted = OnSuccessSoftMutedDark,
        successStrong      = SuccessStrongDark,
        errorSoft          = ErrorSoftDark,
        onErrorSoft        = OnErrorSoftDark,
        errorStrong        = ErrorStrongDark,
        orangeStrong       = OrangeStrongDark,
        rankGold           = RankGoldDark,
        rankSilver         = RankSilverDark,
        rankBronze         = RankBronzeDark,
        notifLikeSoft      = NotifLikeSoftDark,
        notifRatingSoft    = NotifRatingSoftDark,
        notifCommentSoft   = NotifCommentSoftDark,
        notifFollowSoft    = NotifFollowSoftDark,
        notifPlateSoft     = NotifPlateSoftDark,
        onOrange           = Color.Black,
        isDark        = true
    ) else FoodRankerColorTokens(
        background    = BackgroundLight,
        surface       = SurfaceWhite,
        surfaceMuted  = SurfaceMuted,
        textPrimary   = TextPrimary,
        textSecondary = TextSecondary,
        divider       = DividerColor,
        accentSoft         = AccentSoftLight,
        accentSoftBorder   = AccentSoftBorderLight,
        onAccentSoft       = OnAccentSoftLight,
        onAccentSoftMuted  = OnAccentSoftMutedLight,
        successSoft        = SuccessSoftLight,
        successSoftBorder  = SuccessSoftBorderLight,
        onSuccessSoft      = OnSuccessSoftLight,
        onSuccessSoftMuted = OnSuccessSoftMutedLight,
        successStrong      = SuccessStrongLight,
        errorSoft          = ErrorSoftLight,
        onErrorSoft        = OnErrorSoftLight,
        errorStrong        = ErrorStrongLight,
        orangeStrong       = OrangeStrongLight,
        rankGold           = RankGoldLight,
        rankSilver         = RankSilverLight,
        rankBronze         = RankBronzeLight,
        notifLikeSoft      = NotifLikeSoftLight,
        notifRatingSoft    = NotifRatingSoftLight,
        notifCommentSoft   = NotifCommentSoftLight,
        notifFollowSoft    = NotifFollowSoftLight,
        notifPlateSoft     = NotifPlateSoftLight,
        onOrange           = Color.Black,
        isDark        = false
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // Nada de window.statusBarColor: está deprecado y en Android 15+ se ignora
            // (Play Console lo marca como "API obsoleta para la vista de extremo a
            // extremo"). Con enableEdgeToEdge() la barra es transparente y el color lo
            // pone el propio contenido; aquí solo se elige el tono de los iconos.
            //
            // ⚠️ El `if` no sobra. Este bloque es un SideEffect y `LightStatusBarIcons()`
            // usa un DisposableEffect: en una misma composición Compose despacha primero
            // los DisposableEffect y DESPUÉS los SideEffect, así que el tema se pisaba la
            // elección de la pantalla. Se veía en cualquier recreación de la Activity
            // estando en Perfil, Liga o Entrada -- cambiar el tamaño de letra, girar, o
            // cambiar el idioma desde la propia pantalla de Perfil: los iconos se
            // quedaban OSCUROS sobre la cabecera oscura, medido en 1,14 de contraste, y
            // solo se arreglaban saliendo y volviendo. Solo pasaba en tema claro, porque
            // en oscuro los dos piden lo mismo.
            if (darkStatusBarRequests.get() == 0) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFoodColors provides foodColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            shapes      = FoodRankerShapes,
            content     = content
        )
    }
}

// Cuántas pantallas de cabecera oscura están montadas a la vez. El NavHost anima las
// transiciones (slide), así que la pantalla que se va y la que entra conviven un
// instante en la composición: si cada una restaurase "lo que había antes" al salir,
// la que se va podría machacar el ajuste de la que acaba de entrar (p.ej. Perfil →
// Liga, las dos con cabecera oscura). Solo se restaura el valor por defecto del tema
// cuando la última pantalla que lo pidió se desmonta de verdad.
private val darkStatusBarRequests = java.util.concurrent.atomic.AtomicInteger(0)

/**
 * Fuerza iconos claros en la barra de estado mientras la pantalla está visible, y
 * restaura los del tema al salir.
 *
 * Hace falta en las pantallas cuya cabecera es oscura (perfil, liga, login): con
 * `enableEdgeToEdge()` la barra de estado es transparente y el contenido se dibuja
 * debajo, así que los iconos oscuros del tema claro quedan ilegibles sobre ellas.
 */
@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    // rememberUpdatedState, no un val suelto: DisposableEffect(Unit) no se reinicia si
    // el tema del sistema cambia mientras la pantalla está abierta, así que sin esto el
    // onDispose restauraría el valor de cuando se montó, no el actual.
    val darkTheme by rememberUpdatedState(isSystemInDarkTheme())
    DisposableEffect(Unit) {
        val controller = WindowCompat.getInsetsController(
            (view.context as Activity).window, view
        )
        controller.isAppearanceLightStatusBars = false
        darkStatusBarRequests.incrementAndGet()
        onDispose {
            if (darkStatusBarRequests.decrementAndGet() == 0) {
                controller.isAppearanceLightStatusBars = !darkTheme
            }
        }
    }
}
