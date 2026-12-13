package com.app.foodranker.ui.theme

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Colores del botón naranja de la app, con la distinción que Material no sabe hacer:
 * **un botón apagado porque aún no toca no es lo mismo que uno apagado porque está
 * trabajando.**
 *
 * - *Apagado porque aún no toca* (el formulario no es válido todavía): se queda con el gris
 *   de Material. WCAG 1.4.3 exime a los controles inactivos del requisito de contraste, y
 *   ese gris es justo la señal convencional de "esto todavía no".
 * - *Apagado porque está trabajando* (guardando, subiendo): **sigue naranja**. Eso no es un
 *   control inactivo, es realimentación: el indicador o el "Subiendo 45%" tienen que verse.
 *   Negro sobre naranja da 7,41 en los dos temas.
 *
 * ## Por qué hace falta esto, y no basta con poner el color en el hijo
 *
 * El idioma de la casa es escribir `color = FoodTheme.colors.onOrange` en el `Text` o en el
 * `CircularProgressIndicator` de dentro. Un color explícito en el hijo **pisa el
 * `disabledContentColor`** del botón, así que la tinta se quedaba negra cuando el contenedor
 * pasaba a gris. Medido en la pantalla 24: contenedor `#252525` en oscuro con tinta negra
 * encima, **1,37** — el indicador desaparecía justo mientras guardaba. En claro el gris es
 * `#E2E3E6` y no se nota, que es por lo que sobrevivió tanto tiempo.
 *
 * Los dos valores del caso inactivo (12% y 38% de `onSurface`) son los mismos que usa
 * `ButtonDefaults.buttonColors()` por dentro. Van escritos aquí porque el caso *ocupado*
 * obliga a construir los colores a mano y, mezclando, lo importante es que el caso inactivo
 * siga pareciéndose a cualquier otro botón apagado de Android.
 *
 * @param ocupado true si el botón está apagado **porque hay una operación en curso**.
 */
@Composable
fun botonNaranjaColors(ocupado: Boolean): ButtonColors {
    val apagado = MaterialTheme.colorScheme.onSurface
    return ButtonDefaults.buttonColors(
        containerColor = OrangePrimary,
        disabledContainerColor = if (ocupado) OrangePrimary else apagado.copy(alpha = 0.12f),
        disabledContentColor = if (ocupado) FoodTheme.colors.onOrange else apagado.copy(alpha = 0.38f)
    )
}
