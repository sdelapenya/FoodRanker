package com.app.foodranker.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.util.Calendar
import java.util.TimeZone
import org.junit.Test

/**
 * Pruebas del reloj de la liga: `currentWeekKey()` y `millisUntilNextMonday()`.
 *
 * Esto no es cosmético. La clave de semana que calcula el cliente tiene que dar
 * **exactamente lo mismo** que la del servidor (`currentWeekKey()` de `functions/`), que
 * usa otro algoritmo: el truco del jueves en vez de `Calendar`. Si los dos se separan aunque
 * sea un día, la pantalla anuncia una semana y el servidor reparte el XP en otra, y eso no
 * se ve en una captura: se ve cuando alguien se queda sin sus puntos.
 *
 * El peligro está en los bordes de año, donde el 1 de enero puede pertenecer a la semana 52
 * o 53 del año ANTERIOR, y el 31 de diciembre a la semana 1 del SIGUIENTE. Por eso el
 * barrido cubre años con 52 y con 53 semanas ISO.
 *
 * La comprobación de abajo **no copia** la implementación: reimplementa ISO 8601 con el
 * truco del jueves, que es el mismo camino que sigue el servidor en JavaScript. Comparar
 * dos caminos distintos es lo que le da valor; comparar una copia no probaría nada.
 */
class RelojDeLigaTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    /** Instante UTC de un día concreto a mediodía (lejos de cualquier borde horario). */
    private fun dia(anio: Int, mes: Int, dia: Int, hora: Int = 12, min: Int = 0): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(anio, mes - 1, dia, hora, min, 0)
        }.timeInMillis

    /**
     * ISO 8601 por el truco del jueves, el mismo camino que `functions/`:
     * la semana de una fecha es la que contiene al jueves de esa semana, y el año de la
     * clave es el año de ESE jueves, no el de la fecha.
     */
    private fun claveIsoIndependiente(ms: Long): String {
        val c = Calendar.getInstance(utc).apply { timeInMillis = ms }
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        // lunes=0 … domingo=6
        val dowLunes0 = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
        c.add(Calendar.DAY_OF_YEAR, 3 - dowLunes0)          // jueves de esta semana
        val anioDelJueves = c.get(Calendar.YEAR)
        val jueves = c.timeInMillis
        val ene4 = Calendar.getInstance(utc).apply {
            clear(); set(anioDelJueves, 0, 4, 0, 0, 0)
        }
        val dowEne4 = (ene4.get(Calendar.DAY_OF_WEEK) + 5) % 7
        ene4.add(Calendar.DAY_OF_YEAR, -dowEne4)             // lunes de la semana 1
        val semana = ((jueves - ene4.timeInMillis) / 604_800_000L).toInt() + 1
        return "$anioDelJueves-W${semana.toString().padStart(2, '0')}"
    }

    // ── currentWeekKey ────────────────────────────────────────────────────────

    @Test
    fun `la clave tiene la forma que espera el servidor`() {
        val clave = LeagueViewModel.currentWeekKey(dia(2026, 12, 16))
        assertTrue("clave con forma rara: $clave", Regex("""^\d{4}-W\d{2}$""").matches(clave))
    }

    @Test
    fun `coincide con ISO 8601 en cada dia de cuatro anios seguidos`() {
        // 2026 tiene 53 semanas ISO; 2024 es bisiesto. Entre los cuatro caen todos los
        // casos raros de borde de anio.
        var ms = dia(2024, 1, 1)
        val fin = dia(2027, 12, 31)
        var comprobados = 0
        while (ms <= fin) {
            val esperado = claveIsoIndependiente(ms)
            val obtenido = LeagueViewModel.currentWeekKey(ms)
            assertEquals("discrepancia el ${java.util.Date(ms)}", esperado, obtenido)
            comprobados++
            ms += 86_400_000L
        }
        assertTrue("el barrido no recorrio nada", comprobados > 1_400)
    }

    @Test
    fun `el 1 de enero puede caer en la ultima semana del anio anterior`() {
        // 1-ene-2027 es viernes: pertenece a la semana 53 de 2026, no a la 1 de 2027.
        assertEquals("2026-W53", LeagueViewModel.currentWeekKey(dia(2027, 1, 1)))
    }

    @Test
    fun `el 31 de diciembre puede caer en la primera semana del siguiente`() {
        // 31-dic-2024 es martes: pertenece a la semana 1 de 2025.
        assertEquals("2025-W01", LeagueViewModel.currentWeekKey(dia(2024, 12, 31)))
    }

    @Test
    fun `la semana va con dos digitos siempre`() {
        assertEquals("2026-W02", LeagueViewModel.currentWeekKey(dia(2026, 1, 8)))
    }

    // ── millisUntilNextMonday ─────────────────────────────────────────────────

    @Test
    fun `nunca devuelve cero ni mas de siete dias, ningun dia del anio`() {
        val semana = 7 * 86_400_000L
        var ms = dia(2026, 1, 1, hora = 0, min = 0)
        val fin = dia(2026, 12, 31, hora = 23, min = 59)
        while (ms <= fin) {
            val falta = LeagueViewModel.millisUntilNextMonday(ms)
            assertTrue("dio 0 o menos el ${java.util.Date(ms)}", falta > 0L)
            assertTrue("dio mas de una semana el ${java.util.Date(ms)}", falta <= semana)
            ms += 3_600_000L   // cada hora de todo el anio
        }
    }

    @Test
    fun `aterriza exactamente en un lunes a las cero horas UTC`() {
        var ms = dia(2026, 3, 1)
        repeat(60) {
            val destino = Calendar.getInstance(utc).apply {
                timeInMillis = ms + LeagueViewModel.millisUntilNextMonday(ms)
            }
            assertEquals(Calendar.MONDAY, destino.get(Calendar.DAY_OF_WEEK))
            assertEquals(0, destino.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, destino.get(Calendar.MINUTE))
            assertEquals(0, destino.get(Calendar.SECOND))
            assertEquals(0, destino.get(Calendar.MILLISECOND))
            ms += 86_400_000L + 3_600_000L   // avanza un dia y una hora cada vuelta
        }
    }

    @Test
    fun `un lunes recien empezado espera la semana entera, no cero`() {
        // 2026-12-14 fue lunes. A las 00:00:00 en punto quedan 7 dias, no 0: si diera 0,
        // la pantalla ensenaria "00m 00s" fijo durante todo el lunes.
        val lunesAMedianoche = dia(2026, 12, 14, hora = 0, min = 0)
        assertEquals(7 * 86_400_000L, LeagueViewModel.millisUntilNextMonday(lunesAMedianoche))
    }

    @Test
    fun `un domingo a las once y media de la noche quedan treinta minutos`() {
        // 2026-12-13 fue domingo.
        val casiLunes = dia(2026, 12, 13, hora = 23, min = 30)
        assertEquals(30 * 60_000L, LeagueViewModel.millisUntilNextMonday(casiLunes))
    }
}
