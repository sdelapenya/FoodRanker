package com.app.foodranker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.app.foodranker.ui.Screen
import com.app.foodranker.ui.screens.addplate.AddPlateScreen
import com.app.foodranker.ui.screens.auth.AuthScreen
import com.app.foodranker.ui.theme.FoodRankerTheme
import com.app.foodranker.viewmodel.AuthViewModel
import dagger.hilt.android.AndroidEntryPoint
import com.app.foodranker.ui.screens.profile.ProfileScreen
import com.app.foodranker.ui.screens.explore.ExploreScreen
import com.app.foodranker.ui.screens.platedetail.PlateDetailScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.app.foodranker.ui.screens.discover.DiscoverScreen
import com.app.foodranker.ui.screens.notifications.NotificationsScreen
import com.app.foodranker.ui.screens.onboarding.OnboardingScreen
import com.app.foodranker.utils.parseFoodRankerProfileUserId
import com.app.foodranker.utils.parseFoodRankerPlateId
import com.app.foodranker.utils.parseFoodRankerInviteCode
import com.app.foodranker.viewmodel.DiscoverViewModel
import com.app.foodranker.ui.screens.profile.FollowListScreen
import com.app.foodranker.utils.OnboardingManager
import com.app.foodranker.ui.screens.privacy.PrivacyPolicyScreen
import com.app.foodranker.ui.screens.privacy.TermsOfServiceScreen
import com.app.foodranker.ui.screens.splash.SplashScreen
import com.app.foodranker.ui.screens.nearby.NearbyDishesScreen
import com.app.foodranker.ui.screens.trending.TrendingScreen
import com.app.foodranker.ui.screens.league.LeagueScreen
import com.app.foodranker.ui.screens.referral.ReferralScreen
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.app.foodranker.utils.FoodRankerMessagingService
import kotlinx.coroutines.launch


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FoodRankerTheme {
                FoodRankerNavigation()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
fun FoodRankerNavigation() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()
    // Vive aquí arriba, y no dentro de una pantalla, porque lo consultan DOS caminos de
    // entrada: el arranque con sesión ya abierta (Splash) y el login recién hecho.
    val terminosViewModel: com.app.foodranker.viewmodel.TerminosViewModel = hiltViewModel()
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingProfileUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPlateId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingInviteCode by rememberSaveable { mutableStateOf<String?>(null) }
    val startDestination = if (!OnboardingManager.isDone(context))
        Screen.Onboarding.route else Screen.Splash.route

    // ⚠️ El permiso de avisos NO se pide hasta que el onboarding ha terminado.
    //
    // Antes se lanzaba en un `LaunchedEffect(Unit)` sin condición, así que a quien acababa
    // de instalar la app le caía el diálogo del sistema **encima de la página 1**, tapando
    // el emoji y el título antes de haber leído qué es esto. Reproducido en el banco.
    // Pedir un permiso antes de haber explicado para qué sirve la app es la forma más
    // segura de que lo denieguen, y POST_NOTIFICATIONS solo se puede pedir dos veces.
    //
    // Este estado arranca ya en true para quien tiene el onboarding hecho (el 99% de los
    // arranques), así que no retrasa nada salvo en la primera instalación.
    var onboardingTerminado by rememberSaveable { mutableStateOf(OnboardingManager.isDone(context)) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { /* result is informational — the system handles the denial UI */ }
        LaunchedEffect(onboardingTerminado) {
            if (onboardingTerminado) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Deep links (cold start / onNewIntent) + notificación plateId
    DisposableEffect(lifecycleOwner, navController) {
        val activity = context as ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val uri = activity.intent?.data
            if (uri != null) {
                uri.parseFoodRankerProfileUserId()?.let { pendingProfileUserId = it }
                uri.parseFoodRankerPlateId()?.let { pendingPlateId = it }
                uri.parseFoodRankerInviteCode()?.let { pendingInviteCode = it }
                activity.intent.setData(null)
            }

            // `isNotBlank`, no solo `!= null`. El extra llegaba como cadena VACÍA en los
            // avisos que no cuelgan de ningún plato (level_up, badge, follow,
            // league_result): el `?:` no saltaba, se navegaba a la ruta "plate/" y
            // Navigation lanzaba IllegalArgumentException llevándose la app por delante.
            // Visto en Crashlytics el 2026-11-16, presente desde la 1.2.
            //
            // El servidor ya no manda la clave vacía, pero este guard se queda: protege
            // de las notificaciones que sigan en la bandeja desde antes del arreglo, y de
            // cualquiera que vuelva a meter un extra vacío sin darse cuenta.
            val notifPlateId = activity.intent?.getStringExtra("plateId")
                ?.takeIf { it.isNotBlank() } ?: return@LifecycleEventObserver
            pendingPlateId = notifPlateId
            activity.intent.removeExtra("plateId")
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(200, easing = EaseOutCubic)
            )
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(200, easing = EaseOutCubic)
            )
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(200, easing = EaseOutCubic)
            )
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(200, easing = EaseOutCubic)
            )
        }
    ) {

        composable(Screen.Onboarding.route) {
            OnboardingScreen(
                onFinish = {
                    com.app.foodranker.utils.AnalyticsManager.logOnboardingCompleted()
                    OnboardingManager.markDone(context)
                    // Dispara el permiso de avisos, que esperaba a este momento.
                    onboardingTerminado = true
                    navController.navigate(Screen.Splash.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Splash.route) {
            SplashScreen(
                awaitAuthReady = { authViewModel.awaitAuthReady() },
                debeAceptarTerminos = { terminosViewModel.debeAceptar() },
                onNavigateToAuth = {
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToTerminos = {
                    navController.navigate(Screen.AceptarTerminos.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    navController.navigate(Screen.Discover.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.AceptarTerminos.route) {
            com.app.foodranker.ui.screens.privacy.AceptarTerminosScreen(
                viewModel = terminosViewModel,
                onAceptado = {
                    navController.navigate(Screen.Discover.route) {
                        popUpTo(Screen.AceptarTerminos.route) { inclusive = true }
                    }
                },
                // Quien no acepte tiene que poder salir. Sin esto la app se le queda
                // inservible y sin más salida que desinstalarla.
                onCerrarSesion = {
                    authViewModel.signOut()
                    // `popUpTo(0)` vacía la pila ENTERA, igual que el cierre de sesión
                    // del perfil. No basta con quitar esta pantalla: al llegar aquí desde
                    // el login puede quedar algo detrás, y entonces el botón de atrás
                    // devolvería a una pantalla que da por hecha una sesión que ya no hay.
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Discover.route) {
            val discoverViewModel: DiscoverViewModel = hiltViewModel()
            val pending = pendingProfileUserId
            LaunchedEffect(pending, authViewModel.isLoggedIn) {
                val uid = pending ?: return@LaunchedEffect
                if (!authViewModel.isLoggedIn) return@LaunchedEffect
                pendingProfileUserId = null
                navController.navigate(Screen.Profile.createRoute(uid)) {
                    launchSingleTop = true
                }
            }
            val pendingPlate = pendingPlateId
            LaunchedEffect(pendingPlate, authViewModel.isLoggedIn) {
                val pid = pendingPlate ?: return@LaunchedEffect
                if (!authViewModel.isLoggedIn) return@LaunchedEffect
                pendingPlateId = null
                navController.navigate(Screen.PlateDetail.createRoute(pid)) {
                    launchSingleTop = true
                }
            }
            val pendingInvite = pendingInviteCode
            LaunchedEffect(pendingInvite, authViewModel.isLoggedIn) {
                val code = pendingInvite ?: return@LaunchedEffect
                if (!authViewModel.isLoggedIn) return@LaunchedEffect
                pendingInviteCode = null
                discoverViewModel.applyInviteCode(code)
            }
            DiscoverScreen(
                onNavigateToExplore = { navController.navigate(Screen.Explore.route) },
                onNavigateToExploreUsers = { navController.navigate(Screen.ExploreUsers.route) },
                onNavigateToAddPlate = { navController.navigate(Screen.AddPlate.createRoute()) },
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                },
                onNavigateToPlateDetail = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                },
                onNavigateToNotifications = {
                    navController.navigate(Screen.Notifications.route)
                },
                onNavigateToLeague = {
                    navController.navigate(Screen.League.route)
                },
                onNavigateToNearby = {
                    navController.navigate(Screen.Nearby.route)
                }
            )
        }

        composable(Screen.Nearby.route) {
            NearbyDishesScreen(
                onNavigateBack = { navController.popBackStack() },
                onVenueClick = { placeId ->
                    navController.navigate(Screen.AddPlate.createRoute(placeId))
                },
                onPlateClick = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                }
            )
        }

        composable(Screen.Trending.route) {
            TrendingScreen(
                onNavigateBack = { navController.popBackStack() },
                onPlateClick = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                }
            )
        }


        composable(
            route = Screen.Profile.route,
            arguments = listOf(
                androidx.navigation.navArgument("userId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId") ?: ""
            ProfileScreen(
                userId = userId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPlate = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                },
                onSignOut = {
                    navController.navigate(Screen.Auth.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToFollowList = { uid, followers ->
                    navController.navigate(Screen.FollowList.createRoute(uid, followers))
                },
                onNavigateToPrivacy = { navController.navigate(Screen.Privacy.route) },
                onNavigateToBloqueados = { navController.navigate(Screen.Bloqueados.route) },
                onNavigateToTerms = { navController.navigate(Screen.Terms.route) },
                onNavigateToReferral = { navController.navigate(Screen.Referral.route) }
            )
        }

        composable(
            route = Screen.FollowList.route,
            arguments = listOf(
                androidx.navigation.navArgument("userId") { type = NavType.StringType },
                androidx.navigation.navArgument("listType") { type = NavType.StringType }
            )
        ) {
            FollowListScreen(
                onNavigateBack = { navController.popBackStack() },
                onUserClick = { uid ->
                    navController.navigate(Screen.Profile.createRoute(uid)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.Explore.route) {
            ExploreScreen(
                onNavigateBack = { navController.popBackStack() },
                onPlateClick = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                },
                onUserClick = { uid ->
                    navController.navigate(Screen.Profile.createRoute(uid)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.ExploreUsers.route) {
            ExploreScreen(
                startInUsersMode = true,
                onNavigateBack = { navController.popBackStack() },
                onPlateClick = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                },
                onUserClick = { uid ->
                    navController.navigate(Screen.Profile.createRoute(uid)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.PlateDetail.route) { backStackEntry ->
            val plateId = backStackEntry.arguments?.getString("plateId") ?: ""
            PlateDetailScreen(
                plateId = plateId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Auth.route) {
            AuthScreen(
                onNavigateToPrivacy = { navController.navigate(Screen.Privacy.route) },
                onNavigateToTerms = { navController.navigate(Screen.Terms.route) },
                onNavigateToHome = {
                    FoodRankerMessagingService.saveCurrentToken()
                    FoodRankerMessagingService.saveCurrentLanguage()
                    // Ya hay sesión: es aquí donde el recordatorio diario empieza a
                    // programarse (FoodRankerApp solo lo hace si ya había sesión al arrancar).
                    com.app.foodranker.utils.DailyReminderWorker.schedule(context)
                    // ⚠️ El login TAMBIÉN comprueba los términos, no solo el arranque. Sin
                    // esto, cerrar sesión y volver a entrar sería la forma de saltarse la
                    // pantalla, y una pantalla que se puede esquivar no deja constancia de
                    // nada. Los dos caminos de entrada pasan por la misma comprobación.
                    alcance.launch {
                        val destino = if (terminosViewModel.debeAceptar())
                            Screen.AceptarTerminos.route else Screen.Discover.route
                        navController.navigate(destino) {
                            popUpTo(Screen.Auth.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Screen.Notifications.route) {
            NotificationsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPlate = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                },
                onNavigateToProfile = { userId ->
                    navController.navigate(Screen.Profile.createRoute(userId))
                }
            )
        }

        composable(Screen.Privacy.route) {
            PrivacyPolicyScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Screen.Bloqueados.route) {
            com.app.foodranker.ui.screens.profile.BloqueadosScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Terms.route) {
            TermsOfServiceScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(
            Screen.AddPlate.route,
            arguments = listOf(navArgument("placeId") {
                type = NavType.StringType; nullable = true; defaultValue = null
            })
        ) { backStackEntry ->
            AddPlateScreen(
                preselectedPlaceId = backStackEntry.arguments?.getString("placeId"),
                onNavigateBack = { navController.popBackStack() },
                onSuccess = {
                    navController.navigate(Screen.Discover.route) {
                        popUpTo(Screen.Discover.route) { inclusive = false }
                    }
                },
                // El plato ya existía en ese local: en vez de crear un duplicado se
                // va a valorarlo. Ver docs/VENUES.md.
                onNavigateToPlate = { plateId ->
                    navController.navigate(Screen.PlateDetail.createRoute(plateId))
                }
            )
        }

        composable(Screen.League.route) {
            LeagueScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDiscover = { navController.popBackStack() },
                onNavigateToProfile = {
                    val uid = authViewModel.currentUser?.uid ?: return@LeagueScreen
                    navController.navigate(Screen.Profile.createRoute(uid)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.Referral.route) {
            ReferralScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}