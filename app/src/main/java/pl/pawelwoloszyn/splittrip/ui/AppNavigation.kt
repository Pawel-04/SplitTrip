package pl.pawelwoloszyn.splittrip.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.serialization.Serializable
import pl.pawelwoloszyn.splittrip.AppContainer
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripScreen
import pl.pawelwoloszyn.splittrip.ui.newtrip.NewTripViewModel
import pl.pawelwoloszyn.splittrip.ui.trips.TripsScreen
import pl.pawelwoloszyn.splittrip.ui.trips.TripsViewModel

// Adresy ekranów.
@Serializable
object TripsRoute

@Serializable
object NewTripRoute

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
                onNewTrip = { navController.navigate(NewTripRoute) { launchSingleTop = true } }
            )
        }
        composable<NewTripRoute> {
            NewTripScreen(
                viewModel = viewModel { NewTripViewModel(container.tripService, container.identity) },
                onClose = { navController.popBackStack(TripsRoute, inclusive = false) }
            )
        }
    }
}
