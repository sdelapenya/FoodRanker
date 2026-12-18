package com.app.foodranker.data.repository

import com.app.foodranker.data.repository.PresupuestoDeReenganche.Reaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El fallo que cubren estos tests NO se vio compilando ni en la primera revisión del código:
 * apareció al releer el arreglo un día después, y es el mismo que `GuardiaDeAvisosTest`
 * fija para los avisos — la llamada de la caché gastando algo que solo el servidor debería
 * poder tocar. Aquí lo que se gastaba era el presupuesto de reenganches, y el resultado era
 * un bucle de suscripción-rechazo contra Firestore que no paraba nunca.
 */
class PresupuestoDeReengancheTest {

    private val cache = true
    private val servidor = false

    /** Esperas cortas y distinguibles: el test no espera de verdad, solo lee el valor. */
    private fun nuevo() = PresupuestoDeReenganche(longArrayOf(10, 20, 30))

    @Test
    fun `el primer fallo reintenta, no se rinde`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        assertEquals(Reaccion.Esperar(10), p.anteUnFallo())
    }

    @Test
    fun `las esperas se dan en orden y crecen`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        assertEquals(Reaccion.Esperar(10), p.anteUnFallo())
        p.esperaCumplida(); p.enganche(esReintento = true)
        assertEquals(Reaccion.Esperar(20), p.anteUnFallo())
        p.esperaCumplida(); p.enganche(esReintento = true)
        assertEquals(Reaccion.Esperar(30), p.anteUnFallo())
    }

    @Test
    fun `agotado el presupuesto se rinde`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        repeat(3) {
            assertTrue(p.anteUnFallo() is Reaccion.Esperar)
            p.esperaCumplida(); p.enganche(esReintento = true)
        }
        assertEquals(Reaccion.Rendirse, p.anteUnFallo())
    }

    @Test
    fun `rendirse no es una sola vez, se mantiene`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        repeat(3) { p.anteUnFallo(); p.esperaCumplida(); p.enganche(esReintento = true) }
        assertEquals(Reaccion.Rendirse, p.anteUnFallo())
        assertEquals(Reaccion.Rendirse, p.anteUnFallo())
    }

    /**
     * Las dos escuchas de bloqueo fallan casi siempre a la vez, porque comparten la causa.
     * Sin esto cada una programaría su reintento y el presupuesto se gastaría al doble.
     */
    @Test
    fun `la escucha hermana no programa un segundo reintento`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        assertEquals(Reaccion.Esperar(10), p.anteUnFallo())
        assertEquals(Reaccion.Nada, p.anteUnFallo())
        assertEquals(Reaccion.Nada, p.anteUnFallo())
    }

    @Test
    fun `un snapshot del servidor devuelve el presupuesto entero`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        p.anteUnFallo(); p.esperaCumplida(); p.enganche(esReintento = true)
        p.anteUnFallo(); p.esperaCumplida(); p.enganche(esReintento = true)

        p.snapshot(servidor)

        // Si el presupuesto volvió a cero, la primera espera es otra vez la más corta.
        assertEquals(Reaccion.Esperar(10), p.anteUnFallo())
    }

    /**
     * **El test del fallo de verdad.** La caché persistente está encendida, así que al
     * engancharse el listener dispara dos veces: caché primero, servidor después. Si la
     * caché devuelve el presupuesto, el rechazo que llega detrás no lo agota nunca y el
     * ciclo engancha-caché-rechazo gira para siempre. Si alguien vuelve a poner un
     * `intentos = 0` que la caché pueda tocar, esto se pone rojo.
     */
    @Test
    fun `el ciclo cache-rechazo se agota en vez de girar para siempre`() {
        val p = nuevo()
        var reintentos = 0
        var esReintento = false

        repeat(20) {
            p.enganche(esReintento = esReintento)
            // Lo que de verdad llega primero al engancharse: el snapshot de la caché.
            p.snapshot(cache)
            when (p.anteUnFallo()) {
                is Reaccion.Esperar -> {
                    reintentos++
                    p.esperaCumplida()
                    esReintento = true
                }
                Reaccion.Rendirse -> return@repeat
                Reaccion.Nada -> return@repeat
            }
        }

        assertEquals("la cache no puede devolver el presupuesto", 3, reintentos)
        assertEquals(Reaccion.Rendirse, p.anteUnFallo())
    }

    @Test
    fun `una sesion nueva reinicia el presupuesto`() {
        val p = nuevo()
        p.enganche(esReintento = false)
        repeat(3) { p.anteUnFallo(); p.esperaCumplida(); p.enganche(esReintento = true) }
        assertEquals(Reaccion.Rendirse, p.anteUnFallo())

        // Otro login: vuelve a tener derecho a sus tres intentos.
        p.enganche(esReintento = false)
        assertEquals(Reaccion.Esperar(10), p.anteUnFallo())
    }

    @Test
    fun `el tope es el tamano de la lista de esperas`() {
        assertEquals(3, nuevo().tope)
        assertEquals(3, PresupuestoDeReenganche().tope)
    }
}
