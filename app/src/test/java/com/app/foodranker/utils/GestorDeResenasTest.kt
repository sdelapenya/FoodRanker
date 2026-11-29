package com.app.foodranker.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El criterio para pedir una reseña.
 *
 * Es lo unico comprobable de [GestorDeResenas]: el dialogo lo decide y lo pinta Google,
 * la API no dice si se mostro ni si el usuario valoro, y no hay forma de verlo desde una
 * prueba. Lo que si puede estar mal es CUANDO se pide, y eso es lo que hay aqui.
 *
 * Importa que no se pase de pesado: insistir con las reseñas es motivo de retirada en
 * Play, y ademas quema la cuota que Google da por usuario.
 */
class GestorDeResenasTest {

    private val DIA = 24L * 60 * 60 * 1000
    private val AHORA = 1_800_000_000_000L   // un instante cualquiera, fijo

    @Test
    fun `no se pide al primer plato publicado`() {
        // Quien acaba de subir su primer plato aun no sabe si la app le sirve.
        assertFalse(GestorDeResenas.debePedirse(1, 0L, AHORA))
    }

    @Test
    fun `no se pide sin haber publicado nada`() {
        assertFalse(GestorDeResenas.debePedirse(0, 0L, AHORA))
    }

    @Test
    fun `se pide al segundo plato si no se pidio nunca`() {
        assertTrue(GestorDeResenas.debePedirse(2, 0L, AHORA))
    }

    @Test
    fun `se pide tambien con muchos platos`() {
        assertTrue(GestorDeResenas.debePedirse(50, 0L, AHORA))
    }

    @Test
    fun `no se repite al dia siguiente de haberla pedido`() {
        assertFalse(GestorDeResenas.debePedirse(10, AHORA - DIA, AHORA))
    }

    @Test
    fun `no se repite a los 59 dias`() {
        assertFalse(GestorDeResenas.debePedirse(10, AHORA - 59 * DIA, AHORA))
    }

    @Test
    fun `se vuelve a pedir a los 60 dias justos`() {
        assertTrue(GestorDeResenas.debePedirse(10, AHORA - 60 * DIA, AHORA))
    }

    @Test
    fun `se vuelve a pedir pasados los 60 dias`() {
        assertTrue(GestorDeResenas.debePedirse(10, AHORA - 90 * DIA, AHORA))
    }

    @Test
    fun `el minimo de platos manda sobre el tiempo transcurrido`() {
        // Aunque haga anos de la ultima, con un solo plato no se pide.
        assertFalse(GestorDeResenas.debePedirse(1, AHORA - 365 * DIA, AHORA))
    }

    @Test
    fun `una marca de tiempo en el futuro no dispara la peticion`() {
        // Puede pasar si el usuario cambia la hora del movil hacia atras. Sin esto, la
        // resta sale negativa, nunca llega al umbral y simplemente no se pide: correcto,
        // pero conviene dejarlo fijado para que nadie lo "arregle" con un abs().
        assertFalse(GestorDeResenas.debePedirse(10, AHORA + 30 * DIA, AHORA))
    }
}
