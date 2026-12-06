package com.app.foodranker.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de [Terminos.debeAceptar].
 *
 * Es una comparación de dos cadenas, pero decide si a alguien se le planta una pantalla
 * bloqueante al abrir la app. Equivocarse por un lado deja el registro sin cerrar; por el
 * otro, le pide a la misma persona que acepte una y otra vez.
 */
class TerminosTest {

    @Test
    fun `quien no ha aceptado nunca tiene que aceptar`() {
        assertTrue(Terminos.debeAceptar(null))
        assertTrue(Terminos.debeAceptar(""))
    }

    @Test
    fun `un campo con solo espacios cuenta como vacio`() {
        // Firestore puede devolver un string en blanco si alguien lo escribió a mano.
        assertTrue(Terminos.debeAceptar("   "))
    }

    @Test
    fun `quien acepto la version vigente no vuelve a ver la pantalla`() {
        assertFalse(Terminos.debeAceptar(Terminos.VERSION_ACTUAL))
    }

    @Test
    fun `los espacios alrededor no cuentan`() {
        assertFalse(Terminos.debeAceptar(" " + Terminos.VERSION_ACTUAL + " "))
    }

    @Test
    fun `quien acepto una version anterior tiene que volver a aceptar`() {
        assertTrue(Terminos.debeAceptar("2025-01"))
        assertTrue(Terminos.debeAceptar("2026-09"))
    }

    @Test
    fun `una version POSTERIOR no se considera pendiente`() {
        // Pasa de verdad: aceptas la versión nueva y luego abres una build vieja, o
        // reinstalas una versión anterior desde Play. Pedirle aceptar hacia atrás
        // sobrescribiría su registro bueno por uno peor.
        assertFalse(Terminos.debeAceptar("2027-05"))
    }

    @Test
    fun `el formato ano-mes ordena bien como texto`() {
        // La comparación es de cadenas, así que esto es lo que la hace válida: con
        // "2026-9" en vez de "2026-09" el orden se rompería. Si alguien cambia el formato
        // de VERSION_ACTUAL, esta prueba es la que avisa.
        assertTrue(Terminos.VERSION_ACTUAL.matches(Regex("""\d{4}-\d{2}""")))
        assertTrue("2026-09" < "2026-10")
        assertTrue("2026-10" < "2027-01")
    }
}
