package com.app.foodranker.ui

sealed class Screen(val route: String) {
    object Onboarding : Screen("onboarding")
    object Splash    : Screen("splash")
    object Auth      : Screen("auth")
    object Discover : Screen("discover")
    object Explore : Screen("explore")
    object ExploreUsers : Screen("explore_users")
    // placeId opcional: al llegar desde "Qué pido aquí" el local ya viene elegido,
    // así no se obliga a buscarlo otra vez en una lista que se acaba de ver.
    object AddPlate : Screen("add_plate?placeId={placeId}") {
        // Se codifica aunque los placeId de Google suelen ser seguros: un solo carácter
        // raro partiría la ruta y la navegación fallaría sin decir nada.
        fun createRoute(placeId: String? = null) =
            if (placeId.isNullOrBlank()) "add_plate"
            else "add_plate?placeId=" + android.net.Uri.encode(placeId)
    }
    object Profile : Screen("profile/{userId}") {
        fun createRoute(userId: String) = "profile/$userId"
    }
    object FollowList : Screen("follow_list/{userId}/{listType}") {
        fun createRoute(userId: String, followers: Boolean) =
            "follow_list/$userId/${if (followers) LIST_FOLLOWERS else LIST_FOLLOWING}"

        const val LIST_FOLLOWERS = "followers"
        const val LIST_FOLLOWING = "following"
    }
    object PlateDetail : Screen("plate/{plateId}") {
        fun createRoute(plateId: String) = "plate/$plateId"
    }
    object Trending : Screen("trending")
    object Nearby : Screen("nearby")
    object Privacy : Screen("privacy")
    object Bloqueados : Screen("bloqueados")
    object Terms         : Screen("terms")
    /**
     * La aceptación bloqueante, distinta de [Terms], que es solo de consulta. Son dos
     * rutas y no una porque se llega a ellas por motivos opuestos: a esta te manda el
     * arranque y no se puede esquivar; a la otra entras tú desde el perfil y tiene su
     * botón de volver.
     */
    object AceptarTerminos : Screen("aceptar_terminos")
    object Notifications : Screen("notifications")
    object League : Screen("league")
    object Referral : Screen("referral")
}