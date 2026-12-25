package pl.pawelwoloszyn.splittrip.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import pl.pawelwoloszyn.splittrip.AppContainer
import pl.pawelwoloszyn.splittrip.ui.expense.ExpenseScreen
import pl.pawelwoloszyn.splittrip.ui.expense.ExpenseViewModel
import pl.pawelwoloszyn.splittrip.ui.invite.InviteScreen
import pl.pawelwoloszyn.splittrip.ui.invite.InviteViewModel
import pl.pawelwoloszyn.splittrip.ui.join.JoinScreen
import pl.pawelwoloszyn.splittrip.ui.join.JoinViewModel
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripScreen
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripViewModel
import pl.pawelwoloszyn.splittrip.ui.trip.TripScreen
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel
import pl.pawelwoloszyn.splittrip.ui.trips.TripsScreen
import pl.pawelwoloszyn.splittrip.ui.trips.TripsViewModel

// Adresy ekranów. Kolejne ekrany dopisujemy tutaj.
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

/** Bez expenseId to nowy wydatek, z expenseId edycja. */
@Serializable
data class ExpenseRoute(val tripId: String, val expenseId: String? = null)

/** Mapa ekranów: który adres pokazuje który ekran. */
@Composable
fun AppNavigation(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = TripsRoute) {
        composable<TripsRoute> {
            TripsScreen(
                viewModel = viewModel {
                    TripsViewModel(container.tripService, container.planner, container.identity)
                },
                onNewTrip = { navController.navigate(NewTripRoute) { launchSingleTop = true } },
                onJoin = { navController.navigate(JoinRoute) { launchSingleTop = true } },
                onTripClick = { id -> navController.navigate(TripRoute(id)) { launchSingleTop = true } }
            )
        }
        composable<NewTripRoute> {
            NewTripScreen(
                viewModel = viewModel { NewTripViewModel(container.tripService, container.identity) },
                onClose = { navController.popBackStack(TripsRoute, inclusive = false) },
                // popUpTo zdejmuje formularz, więc „wstecz” wraca do listy, a nie do formularza
                onSaved = { id -> navController.navigate(InviteRoute(id)) { popUpTo(TripsRoute) } }
            )
        }
        composable<JoinRoute> {
            JoinScreen(
                viewModel = viewModel { JoinViewModel(container.tripService, container.identity) },
                onClose = { navController.popBackStack(TripsRoute, inclusive = false) },
                onJoined = { id -> navController.navigate(TripRoute(id)) { popUpTo(TripsRoute) } }
            )
        }
        composable<TripRoute> { entry ->
            val tripId = entry.toRoute<TripRoute>().tripId
            TripScreen(
                viewModel = viewModel {
                    TripViewModel(tripId, container.tripService, container.planner, container.identity)
                },
                onBack = { navController.popBackStack(TripsRoute, inclusive = false) },
                onInvite = { navController.navigate(InviteRoute(tripId)) { launchSingleTop = true } },
                onExpense = { expenseId ->
                    navController.navigate(ExpenseRoute(tripId, expenseId)) { launchSingleTop = true }
                }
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
                onClose = { navController.popBackStack<TripRoute>(inclusive = false) }
            )
        }
        composable<InviteRoute> { entry ->
            val tripId = entry.toRoute<InviteRoute>().tripId
            InviteScreen(
                viewModel = viewModel { InviteViewModel(tripId, container.tripService) },
                onBack = { navController.navigateUp() },
                onGoToTrip = { navController.navigate(TripRoute(tripId)) { popUpTo(TripsRoute) } }
            )
        }
    }
}
