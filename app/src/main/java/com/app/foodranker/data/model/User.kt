package com.app.foodranker.data.model

data class User(
    val id: String = "",
    val name: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val city: String = "",
    val website: String = "",
    val xp: Int = 0,
    val level: Int = 1,
    val badges: List<String> = emptyList(),
    val referralCount: Int = 0,
    val referredByUserId: String = "",
    val createdAt: Long = 0L,
    // Solo Admin SDK puede escribirlo (ver firestore.rules). Sin prefijo "is" a propósito:
    // Firestore le quita el prefijo a los getters booleanos de Kotlin (isPremium -> premium),
    // y nombrarlo así evita repetir ese bug con un campo nuevo.
    val banned: Boolean = false,
    /**
     * Versión de los términos que aceptó, y cuándo. Los escribe el propio usuario al
     * aceptar (son su declaración, no una decisión de moderación), pero la regla de
     * Firestore exige que la fecha vaya pegada a la del servidor, así que no se puede
     * antedatar. Ver [Terminos].
     */
    val termsAcceptedVersion: String = "",
    val termsAcceptedAt: Long = 0L
)
