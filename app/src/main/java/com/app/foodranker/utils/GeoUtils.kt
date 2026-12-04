package com.app.foodranker.utils

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** Distancia real entre dos coordenadas, en metros (fórmula de Haversine). */
    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Grados de latitud que corresponden aproximadamente a `meters` — para acotar una
     * consulta de Firestore por rango antes de filtrar con haversineMeters. 1° de latitud
     * son ~111.320 m en cualquier punto del planeta (a diferencia de la longitud, que se
     * estrecha con cos(latitud), por eso solo se usa para filtrar por latitud).
     */
    fun metersToLatDegrees(meters: Double): Double = meters / 111_320.0

    /** Precisión peor que esto y la lectura no sirve para dar por hecho que estás dentro. */
    const val MAX_ACCURACY_METERS = 100f

    /** Una lectura más vieja que esto puede ser de otro barrio. */
    const val MAX_AGE_MS = 5L * 60 * 1000

    /**
     * ¿Se puede dar por hecho que el usuario está DENTRO de ese local?
     *
     * Se usa solo para registrar la visita que luego concede el distintivo de "valorado en
     * el local". No decide qué platos se enseñan: descubrir sitios cercanos vale con una
     * ubicación mala, afirmar que alguien estuvo en un restaurante concreto no.
     *
     * ## Las tres condiciones, y por qué cada una
     *
     * ⚠️ **La precisión se SUMA a la distancia, no se compara aparte.** Una lectura dice
     * "estás aquí, con un error de hasta N metros", así que en el peor caso estás a
     * `distancia + precision` del local. Comparar solo la distancia da por buena una
     * posición a 150 m con 300 m de error, que podría ser el bar de enfrente — o el de la
     * otra punta de la calle.
     *
     * ⚠️ **La antigüedad importa tanto como la precisión.** `currentLocation()` usa
     * `lastLocation`, que devuelve lo último que el sistema tenga en caché: puede ser de
     * hace horas y de otro sitio. Sin este límite, abrir "Qué pido aquí" en casa podía
     * registrar una visita al restaurante donde estuviste a mediodía.
     *
     * ⚠️ **Y el tope de precisión absoluto**, porque desde Android 12 el usuario puede
     * conceder solo la ubicación **aproximada**, que llega a errar kilómetros. Con ella se
     * descubren platos igual de bien (el radio de búsqueda son kilómetros), pero no se
     * puede afirmar en qué local concreto está nadie.
     *
     * @param precisionMetros `Location.accuracy`: radio del 68 % de confianza, en metros.
     * @param antiguedadMs cuánto hace que se tomó la lectura.
     */
    fun visitaFiable(
        distanciaMetros: Double,
        precisionMetros: Float,
        antiguedadMs: Long,
        radioMetros: Double
    ): Boolean {
        if (precisionMetros <= 0f) return false       // desconocida: no se asume buena
        if (precisionMetros > MAX_ACCURACY_METERS) return false
        if (antiguedadMs < 0L || antiguedadMs > MAX_AGE_MS) return false
        return distanciaMetros + precisionMetros <= radioMetros
    }
}
