package pl.pawelwoloszyn.splittrip.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import pl.pawelwoloszyn.splittrip.AppContainer
import pl.pawelwoloszyn.splittrip.ui.common.MainBottomBar
import pl.pawelwoloszyn.splittrip.ui.common.MainTab
import pl.pawelwoloszyn.splittrip.ui.expense.ExpenseScreen
import pl.pawelwoloszyn.splittrip.ui.expense.ExpenseViewModel
import pl.pawelwoloszyn.splittrip.ui.home.HomeScreen
import pl.pawelwoloszyn.splittrip.ui.home.HomeViewModel
import pl.pawelwoloszyn.splittrip.ui.invite.InviteScreen
import pl.pawelwoloszyn.splittrip.ui.invite.InviteViewModel
import pl.pawelwoloszyn.splittrip.ui.join.JoinScreen
import pl.pawelwoloszyn.splittrip.ui.join.JoinViewModel
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripScreen
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripViewModel
import pl.pawelwoloszyn.splittrip.ui.settings.SettingsScreen
import pl.pawelwoloszyn.splittrip.ui.settlements.SettlementsScreen
import pl.pawelwoloszyn.splittrip.ui.settlements.SettlementsViewModel
import pl.pawelwoloszyn.splittrip.ui.sync.SyncScreen
import pl.pawelwoloszyn.splittrip.ui.sync.SyncViewModel
import pl.pawelwoloszyn.splittrip.ui.trip.TripScreen
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel
import pl.pawelwoloszyn.splittrip.ui.trips.TripsScreen
import pl.pawelwoloszyn.splittrip.ui.trips.TripsViewModel

// Adresy ekranów. Trzy pierwsze to zakładki dolnej nawigacji.
@Serializable
object HomeRoute

@Serializable
object SettlementsRoute

@Serializable
object SettingsRoute

@Serializable
object TripsRoute

@Serializable
object NewTripRoute

@Serializable
object JoinRoute

/** Adres z parametrem: który wyjazd pokazać. */
@Serializable
data class TripRoute(val tripId: String)

@Serializable
data class InviteRoute(val tripId: String)

@Serializable
data class SyncRoute(val tripId: String)

/** Bez expenseId to nowy wydatek, z expenseId edycja. */
@Serializable
data class ExpenseRoute(val tripId: String, val expenseId: String? = null)

/** Mapa ekranów: który adres pokazuje który ekran. */
@Composable
fun AppNavigation(container: AppContainer) {
    val navController = rememberNavController()

    // Bez launchSingleTop szybkie dwa kliknięcia otworzyłyby ekran dwa razy
    fun open(route: Any) = navController.navigate(route) { launchSingleTop = true }

    /** Zakładki nie układają się w stos: „wstecz” z każdej wraca na Start. */
    fun openTab(tab: MainTab) {
        val route: Any = when (tab) {
            MainTab.TRIPS -> HomeRoute
            MainTab.SETTLEMENTS -> SettlementsRoute
            MainTab.SETTINGS -> SettingsRoute
        }
        navController.navigate(route) {
            popUpTo(HomeRoute)
            launchSingleTop = true
        }
    }

    // Domyślne przejście prześwituje białym tłem okna, a zakładki mrugają całym ekranem.
    // Dlatego pod spodem jest tło motywu, zakładki zmieniają się od razu, a reszta szybko się przenika.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            enterTransition = {
                if (betweenTabs()) EnterTransition.None else fadeIn(tween(FADE_MILLIS))
            },
            exitTransition = {
                if (betweenTabs()) ExitTransition.None else fadeOut(tween(FADE_MILLIS))
            }
        ) {
            screens(container, navController, ::open, ::openTab)
        }
    }
}

private const val FADE_MILLIS = 150

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs(): Boolean =
    initialState.isTab() && targetState.isTab()

private fun NavBackStackEntry.isTab(): Boolean =
    destination.hasRoute<HomeRoute>() || destination.hasRoute<SettlementsRoute>() ||
        destination.hasRoute<SettingsRoute>()

private fun NavGraphBuilder.screens(
    container: AppContainer,
    navController: NavController,
    open: (Any) -> Unit,
    openTab: (MainTab) -> Unit
) {
    composable<HomeRoute> {
        HomeScreen(
            viewModel = viewModel {
                HomeViewModel(container.tripService, container.planner, container.identity)
            },
            bottomBar = { MainBottomBar(MainTab.TRIPS, openTab) },
            onNewTrip = { open(NewTripRoute) },
            onJoin = { open(JoinRoute) },
            onAllTrips = { open(TripsRoute) },
            onTripClick = { id -> open(TripRoute(id)) }
        )
    }
    composable<SettlementsRoute> {
        SettlementsScreen(
            viewModel = viewModel {
                SettlementsViewModel(container.tripService, container.planner, container.identity)
            },
            bottomBar = { MainBottomBar(MainTab.SETTLEMENTS, openTab) },
            onTripClick = { id -> open(TripRoute(id)) }
        )
    }
    composable<SettingsRoute> {
        SettingsScreen(
            identity = container.identity,
            bottomBar = { MainBottomBar(MainTab.SETTINGS, openTab) }
        )
    }
    composable<TripsRoute> {
        TripsScreen(
            viewModel = viewModel {
                TripsViewModel(container.tripService, container.planner, container.identity)
            },
            onBack = { navController.popBackStack<TripsRoute>(inclusive = true) },
            onNewTrip = { open(NewTripRoute) },
            onJoin = { open(JoinRoute) },
            onTripClick = { id -> open(TripRoute(id)) }
        )
    }
    composable<NewTripRoute> {
        NewTripScreen(
            viewModel = viewModel { NewTripViewModel(container.tripService, container.identity) },
            onClose = { navController.popBackStack<NewTripRoute>(inclusive = true) },
            // popUpTo zdejmuje formularz, więc „wstecz” nie wraca do wypełnionych pól
            onSaved = { id ->
                navController.navigate(InviteRoute(id)) { popUpTo<NewTripRoute> { inclusive = true } }
            }
        )
    }
    composable<JoinRoute> {
        JoinScreen(
            viewModel = viewModel {
                JoinViewModel(
                    container.tripService, container.identity, container.syncService,
                    container.phoneFinder, container.syncTimes
                )
            },
            onClose = { navController.popBackStack<JoinRoute>(inclusive = true) },
            onJoined = { id ->
                navController.navigate(TripRoute(id)) { popUpTo<JoinRoute> { inclusive = true } }
            }
        )
    }
    composable<TripRoute> { entry ->
        val tripId = entry.toRoute<TripRoute>().tripId
        TripScreen(
            viewModel = viewModel {
                TripViewModel(tripId, container.tripService, container.planner, container.identity)
            },
            onBack = { navController.popBackStack<TripRoute>(inclusive = true) },
            onInvite = { open(InviteRoute(tripId)) },
            onSync = { open(SyncRoute(tripId)) },
            onExpense = { expenseId -> open(ExpenseRoute(tripId, expenseId)) }
        )
    }
    composable<SyncRoute> { entry ->
        val tripId = entry.toRoute<SyncRoute>().tripId
        SyncScreen(
            viewModel = viewModel {
                SyncViewModel(
                    tripId, container.tripService, container.syncService,
                    container.phoneFinder, container.syncTimes
                )
            },
            onBack = { navController.popBackStack<SyncRoute>(inclusive = true) }
        )
    }
    composable<ExpenseRoute> { entry ->
        val route = entry.toRoute<ExpenseRoute>()
        ExpenseScreen(
            viewModel = viewModel {
                ExpenseViewModel(
                    route.tripId, route.expenseId, container.tripService, container.identity
                )
            },
            onClose = { navController.popBackStack<ExpenseRoute>(inclusive = true) }
        )
    }
    composable<InviteRoute> { entry ->
        val tripId = entry.toRoute<InviteRoute>().tripId
        InviteScreen(
            viewModel = viewModel {
                InviteViewModel(
                    tripId, container.tripService, container.syncService,
                    container.phoneFinder, container.syncTimes
                )
            },
            onBack = { navController.popBackStack<InviteRoute>(inclusive = true) },
            onGoToTrip = {
                // z menu wyjazdu wracamy do niego, a po założeniu nowego dopiero go otwieramy
                if (!navController.popBackStack<TripRoute>(inclusive = false)) {
                    navController.navigate(TripRoute(tripId)) {
                        popUpTo<InviteRoute> { inclusive = true }
                    }
                }
            }
        )
    }
}
