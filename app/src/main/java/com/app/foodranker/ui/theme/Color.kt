package com.app.foodranker.ui.theme

import androidx.compose.ui.graphics.Color

// Naranja principal (igual en ambos modos)
val OrangePrimary = Color(0xFFFF6B35)
val OrangeLight   = Color(0xFFFF8E53)
val OrangeDark    = Color(0xFFE85520)

// ── Modo claro ────────────────────────────────
val BackgroundLight = Color(0xFFF8F9FA)
val SurfaceWhite    = Color(0xFFFFFFFF)
val SurfaceMuted    = Color(0xFFEEF0F4)
val TextPrimary     = Color(0xFF1A1A2E)
val TextSecondary   = Color(0xFF6B7280)
val DividerColor    = Color(0xFFE5E7EB)

// ── Modo oscuro ───────────────────────────────
val BackgroundDark  = Color(0xFF0D0D0D)
val SurfaceDark     = Color(0xFF1C1C1E)
val SurfaceMutedDark = Color(0xFF2C2C2E)
val TextPrimaryDark = Color(0xFFF2F2F7)
val TextSecondaryDark = Color(0xFF9098A6)
val DividerDark     = Color(0xFF2C2C2E)

// Acento y estado (iguales en ambos modos)
val StarYellow  = Color(0xFFFFC107)
val SuccessGreen = Color(0xFF10B981)
val ErrorRed    = Color(0xFFEF4444)

// ── Acentos suaves ────────────────────────────────
// Las tarjetas "destacadas" (invitar a un amigo, el aviso de la liga, el podio) van
// sobre un fondo de color muy claro. Estaban escritas a mano en cada pantalla, y por
// eso no cambiaban con el tema: en oscuro quedaba un rectangulo crema con el texto
// del tema encima, casi blanco sobre casi blanco. Ahora son pares (fondo, texto) con
// un valor por modo. Comprobados con tools/ui/check_contrast.py.
val AccentSoftLight        = Color(0xFFFFF3E0)
val AccentSoftDark         = Color(0xFF3A2A1C)
val AccentSoftBorderLight  = Color(0xFFFFCC80)
val AccentSoftBorderDark   = Color(0xFF5C4327)
val OnAccentSoftLight      = Color(0xFF5D3A00)
val OnAccentSoftDark       = Color(0xFFF3DCC4)
val OnAccentSoftMutedLight = Color(0xFF7A5020)
val OnAccentSoftMutedDark  = Color(0xFFD2B394)

val SuccessSoftLight        = Color(0xFFEAF7EE)
val SuccessSoftDark         = Color(0xFF17291F)
val SuccessSoftBorderLight  = Color(0xFFB9DEC6)
val SuccessSoftBorderDark   = Color(0xFF2F4F3C)
val OnSuccessSoftLight      = Color(0xFF153B2A)
val OnSuccessSoftDark       = Color(0xFFD5EEE0)
val OnSuccessSoftMutedLight = Color(0xFF516D5E)
val OnSuccessSoftMutedDark  = Color(0xFF9EC6B0)

// El rojo de error, en las mismas tres piezas que el naranja y el verde.
//
// ⚠️ No existía, y por eso la tarjeta de "no hemos detectado comida en esta foto" estaba
// escrita a pelo en claro (0xFFFFEDED con 0xFFB00020) dentro de AddPlateScreen. Visto en
// el banco: en modo OSCURO era un bloque casi blanco, lo único claro de una pantalla
// negra. Los valores claros se conservan tal cual —median 6,48 entre sí y estaban bien—,
// solo les falta la pareja oscura.
//
// `ErrorRed` (0xFFEF4444) se queda para `colorScheme.error`, pero NO vale como letra:
// da 3,76 sobre blanco y 3,70 sobre el fondo de los diálogos en oscuro (0xFF2C2C2E, que
// es `surfaceContainerHigh`, no el `surface` de las tarjetas — medirlo contra el fondo
// equivocado era lo que lo hacía parecer aprobado en oscuro). Para texto va `errorStrong`:
// 0xFFC62828 da 5,62 sobre blanco y 0xFFFF8A8A da 7,50 sobre el oscuro.
val ErrorSoftLight   = Color(0xFFFFEDED)
val ErrorSoftDark    = Color(0xFF3A1E1E)
val OnErrorSoftLight = Color(0xFFB00020)
val OnErrorSoftDark  = Color(0xFFF3C9C4)
val ErrorStrongLight = Color(0xFFC62828)
val ErrorStrongDark  = Color(0xFFFF8A8A)

// El verde "fuerte" de los acentos (XP ganado, el usuario actual en la liga). El de
// modo claro no vale en oscuro: 0xFF168963 sobre fondo oscuro se queda en 3,4.
// Circulos de icono de la lista de avisos. Estaban escritos a pelo en
// NotificationsScreen y SOLO en claro: en tema oscuro eran discos casi blancos sobre
// #0D0D0D (medido entre 16,45 y 18,29 de contraste, lo mas deslumbrante posible).
//
// Solo hay cinco pares porque los otros cuatro colores del switch ya existian en el
// tema con diferencia imperceptible y se reutilizan: #FFF4E0 -> accentSoft (1 por
// canal), #E8F5E9 -> successSoft (5), #FDECEA -> errorSoft (3), #EEEEEE ->
// surfaceMuted (6).
//
// Los oscuros conservan el TONO del claro y llevan la luminancia a la banda de los
// soft que ya habia (1,27-1,41 contra el fondo oscuro); los cinco quedan en 1,33.
// Se separan entre si por tono y no por claridad, igual que los claros, que tienen
// 1,010 de contraste minimo entre ellos.
val NotifLikeSoftLight    = Color(0xFFFFEBEE)
val NotifLikeSoftDark     = Color(0xFF3E2024)
val NotifRatingSoftLight  = Color(0xFFFFF8E1)
val NotifRatingSoftDark   = Color(0xFF2E2918)
val NotifCommentSoftLight = Color(0xFFE8F4FD)
val NotifCommentSoftDark  = Color(0xFF1C2A36)
val NotifFollowSoftLight  = Color(0xFFF3E8FD)
val NotifFollowSoftDark   = Color(0xFF322241)
val NotifPlateSoftLight   = Color(0xFFFFF1E6)
val NotifPlateSoftDark    = Color(0xFF34261B)

val SuccessStrongLight = Color(0xFF117A56)
val SuccessStrongDark  = Color(0xFF3FD69B)

// El naranja "fuerte", y es SOLO para texto. Mismo problema y misma solución que el verde
// de arriba: `OrangePrimary` (0xFFFF6B35) es el naranja de marca y vale como fondo, como
// icono y como logo, pero como LETRA sobre fondo claro se queda en 2,84 y WCAG AA pide
// 4,5. No se toca el de marca —cambiarlo sería cambiar la identidad de la app—, se añade
// una variante legible al lado.
//
// ⚠️ Hacen falta los dos, uno por tema: el oscurecido para claro no vale en oscuro ni al
// revés. Medido: 0xFFC64600 da 4,91 sobre blanco, y 0xFFFF8A50 da 8,03 sobre el fondo
// oscuro. Al cambiar cualquiera de los dos, pasar tools/ui/check_contrast.py.
val OrangeStrongLight = Color(0xFFC64600)
val OrangeStrongDark  = Color(0xFFFF8A50)

// Oro, plata y bronce del ranking. Vivian sueltos y privados dentro de PlateCard.kt, que
// es exactamente como acaban los colores que nadie mide: el oro daba 2,42 sobre la tarjeta
// blanca -- por debajo incluso del 3,0 que WCAG pide al texto grande-- mientras la plata y
// el bronce se quedaban justos por encima. Pasan a ser tokens para que check_contrast.py
// los vea y para que cada tema pueda tener el suyo.
//
// Medido sobre `surface` (blanco en claro, 0xFF1C1C1E en oscuro):
//   oro     0xFFAA8500 -> 3,46 claro   |  0xFFC9A227 -> 7,03 oscuro
//   plata   0xFF7A8699 -> 3,69 claro   |             -> 4,62 oscuro
//   bronce  0xFFB87333 -> 3,79 claro   |             -> 4,49 oscuro
//
// El umbral es 3,0 y no 4,5 porque el numero del puesto va a 18-19sp en negrita, que es
// texto grande. Solo el oro necesitaba cambiar; se oscurecio lo justo para entrar en la
// misma banda que los otros dos y seguir pareciendo oro. Plata y bronce valen igual en los
// dos temas, pero se dejan como par Light/Dark para que el dia que haya que separarlos el
// sitio ya exista. Al tocar cualquiera, pasar tools/ui/check_contrast.py.
val RankGoldLight   = Color(0xFFAA8500)
val RankGoldDark    = Color(0xFFC9A227)
val RankSilverLight = Color(0xFF7A8699)
val RankSilverDark  = Color(0xFF7A8699)
val RankBronzeLight = Color(0xFFB87333)
val RankBronzeDark  = Color(0xFFB87333)
