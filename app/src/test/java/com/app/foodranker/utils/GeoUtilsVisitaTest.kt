package com.app.foodranker.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de `GeoUtils.visitaFiable`, la regla que decide si se puede AFIRMAR que alguien
 * estuvo dentro de un local.
 *
 * Esto no es cosmético: de ello depende el distintivo de "valorado en el local", que es una
 * afirmación de veracidad que ven los demás usuarios. Un falso positivo es peor que no
 * enseñar nada, porque convierte el distintivo en ruido.
 *
 * El radio real son 200 m (`Rating.VENUE_RADIUS_METERS`), y se pasa como parámetro para que
 * estas pruebas no dependan de esa constante.
 */
class GeoUtilsVisitaTest {

    private val radio = 200.0

    private fun fiable(
        distancia: Double,
        precision: Float = 10f,
        antiguedadMs: Long = 1000L
    ) = GeoUtils.visitaFiable(distancia, precision, antiguedadMs, radio)

    // ── El caso bueno ──────────────────────────────────────────────────────

    @Test
    fun `dentro del local con lectura buena y reciente`() {
        assertTrue(fiable(distancia = 20.0, precision = 8f, antiguedadMs = 5_000L))
    }

    @Test
    fun `justo en el borde cuenta`() {
        // 190 + 10 = 200, exactamente el radio.
        assertTrue(fiable(distancia = 190.0, precision = 10f))
    }

    // ── La precisión se suma, que es lo que faltaba ────────────────────────

    @Test
    fun `cerca pero con tanto error que podria ser otro local`() {
        // 150 m de distancia con 90 m de error: en el peor caso estás a 240 m. Antes esto
        // se daba por bueno porque solo se miraba la distancia.
        assertFalse(fiable(distancia = 150.0, precision = 90f))
    }

    @Test
    fun `un metro de pasarse ya no cuenta`() {
        assertFalse(fiable(distancia = 190.5, precision = 10f))
    }

    // ── La ubicación aproximada ────────────────────────────────────────────

    @Test
    fun `ubicacion aproximada de barrio no sirve ni estando encima`() {
        // Android concede la aproximada con errores de 1-3 km. Aunque el local salga a 0 m,
        // esa lectura no permite afirmar nada.
        assertFalse(fiable(distancia = 0.0, precision = 2000f))
    }

    @Test
    fun `el tope de precision se respeta`() {
        assertTrue(fiable(distancia = 10.0, precision = GeoUtils.MAX_ACCURACY_METERS - 1f))
        assertFalse(fiable(distancia = 10.0, precision = GeoUtils.MAX_ACCURACY_METERS + 1f))
    }

    @Test
    fun `precision desconocida no se asume buena`() {
        assertFalse(fiable(distancia = 10.0, precision = 0f))
        assertFalse(fiable(distancia = 10.0, precision = -1f))
    }

    // ── La antigüedad ──────────────────────────────────────────────────────

    @Test
    fun `una lectura cacheada de hace horas no vale`() {
        // El caso real: `lastLocation` devuelve dónde estabas a mediodía y abres la app en
        // casa por la noche.
        assertFalse(fiable(distancia = 10.0, antiguedadMs = 6L * 60 * 60 * 1000))
    }

    @Test
    fun `el limite de antiguedad se respeta`() {
        assertTrue(fiable(distancia = 10.0, antiguedadMs = GeoUtils.MAX_AGE_MS - 1))
        assertFalse(fiable(distancia = 10.0, antiguedadMs = GeoUtils.MAX_AGE_MS + 1))
    }

    @Test
    fun `una antiguedad negativa es un reloj raro, no una lectura fresca`() {
        // Puede pasar si el reloj del móvil se ajusta entre la lectura y la comprobación.
        // Tratarla como "muy reciente" sería colarse por la puerta de atrás.
        assertFalse(fiable(distancia = 10.0, antiguedadMs = -1000L))
    }

    // ── Lejos ──────────────────────────────────────────────────────────────

    @Test
    fun `lejos no cuenta aunque la lectura sea perfecta`() {
        assertFalse(fiable(distancia = 5000.0, precision = 3f))
    }
}
