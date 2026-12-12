package com.app.foodranker.data.model

/**
 * Qué versión de los términos hay vigente y cómo se registra que alguien la aceptó.
 *
 * ## Por qué hace falta registrarlo
 *
 * La app tenía la pantalla de términos y un enlace a ella desde el login, pero **no
 * guardaba en ningún sitio que nadie los hubiera aceptado**. Como constancia eso no vale:
 * no hay fecha, no hay versión, y no se puede responder a "¿cuándo aceptó esta persona
 * qué texto?".
 *
 * ## Qué se guarda
 *
 * Dos campos en `users/{uid}`: la versión aceptada y cuándo. La fecha la pone el
 * **servidor** (`FieldValue.serverTimestamp()` no se usa aquí porque el resto de fechas del
 * proyecto son `Long` en milisegundos; la regla de Firestore exige en su lugar que el valor
 * esté pegado a `request.time`, así que tampoco se puede antedatar).
 *
 * ## Por qué una versión y no un simple booleano
 *
 * Porque los términos cambian. Con un booleano, al publicar un texto nuevo no hay forma de
 * saber quién aceptó el viejo y quién el nuevo, y habría que elegir entre no preguntar a
 * nadie o volver a preguntar a todos. Con la versión, basta comparar.
 *
 * ⚠️ **Al cambiar el texto de los términos hay que subir `VERSION_ACTUAL` en el mismo
 * commit.** Si no, el texto cambia y nadie vuelve a aceptarlo, que es justo el agujero que
 * esto viene a cerrar.
 */
object Terminos {

    /**
     * Versión vigente.
     *
     * Formato año-mes a propósito: es legible en la base de datos sin consultar una tabla,
     * y ordena bien como texto.
     *
     * ⚠️ **No coincide con `tos_updated`, y es deliberado.** El cuerpo de los términos se
     * reescribió el 23 de noviembre de 2026 (`dd86e2c`: §8 Publicidad, §9 Suscripción →
     * Pagos, §12), antes de que existiera este registro. La etiqueta que se enseña se ha
     * corregido a "noviembre 2026", que es la verdad; este identificador se queda en
     * `2026-10` porque subirlo volvería a pedir la aceptación a quien ya la dio **por un
     * texto que no ha cambiado desde que lo aceptó**. Lo que identifica es "el texto
     * vigente desde que hay constancia", no el mes de la última edición.
     *
     * Al cambiar el texto DE VERDAD, subirlo en el mismo commit y mover `tos_updated` con
     * él: a partir de ahí los dos vuelven a ir juntos.
     */
    const val VERSION_ACTUAL = "2026-10"

    /** Nombres de los campos en Firestore. Deben coincidir con `firestore.rules`. */
    const val CAMPO_VERSION = "termsAcceptedVersion"
    const val CAMPO_FECHA = "termsAcceptedAt"

    /**
     * ¿Hay que pedirle que acepte?
     *
     * Sí cuando no ha aceptado nunca, y también cuando aceptó una versión anterior.
     *
     * ⚠️ Una versión **posterior** a la vigente NO se considera pendiente. Puede pasar de
     * verdad: alguien con la app actualizada acepta la versión nueva y luego abre una build
     * vieja del mismo móvil, o se reinstala una versión anterior desde Play. Tratarlo como
     * "pendiente" le haría aceptar hacia atrás un texto que ya superó, y además sobrescribiría
     * su registro bueno por uno peor.
     */
    fun debeAceptar(versionAceptada: String?): Boolean {
        val aceptada = versionAceptada?.trim().orEmpty()
        if (aceptada.isEmpty()) return true
        return aceptada < VERSION_ACTUAL
    }
}
