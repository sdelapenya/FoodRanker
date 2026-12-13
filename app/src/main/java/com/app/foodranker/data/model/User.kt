package com.app.foodranker.data.model

data class User(
    val id: String = "",
    val name: String = "",
    /**
     * `name` en minusculas, solo para buscar. F13: Firestore ordena las cadenas por bytes,
     * asi que con `orderBy("name")` la `S` (0x53) va antes que la `s` (0x73) y el prefijo
     * no casa nunca: escribir "ros" no encontraba a "Rosa". El teclado de Android pone
     * mayuscula a la primera letra y eso lo disimulaba.
     *
     * OJO con lo que esto NO arregla: la consulta es un prefijo sobre el nombre ENTERO,
     * asi que "jimenez" sigue sin encontrar a "Rosa Jimenez", igual que antes. Comprobado
     * contra produccion. Buscar por apellido necesitaria otra cosa (un array de palabras,
     * o un buscador de verdad), y eso no es este arreglo.
     *
     * Lo escribe quien escribe `name` (AuthRepository.syncUserDocument y el alta perezosa
     * de ProfileViewModel). NO se valida en firestore.rules a proposito: ver la nota de la
     * regla.
     */
    val nameLower: String = "",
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
