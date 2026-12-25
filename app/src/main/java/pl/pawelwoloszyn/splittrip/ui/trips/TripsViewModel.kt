package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService

enum class TripsFilter(val label: String) {
    ACTIVE("Aktywne"),
    CLOSED("Zamknięte"),
    ALL("Wszystkie")
}

data class TripsUiState(
    val loading: Boolean = true,
    val trips: List<TripCardUi> = emptyList(),
    val query: String = "",
    val filter: TripsFilter = TripsFilter.ACTIVE
) {
    val visibleTrips: List<TripCardUi>
        get() = trips.filter { trip ->
            val matchesFilter = when (filter) {
                TripsFilter.ACTIVE -> !trip.closed
                TripsFilter.CLOSED -> trip.closed
                TripsFilter.ALL -> true
            }
            matchesFilter && trip.name.contains(query.trim(), ignoreCase = true)
        }
}

class TripsViewModel(
    private val tripService: TripService,
    private val planner: SettlementPlanner,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(TripsUiState())
    val state: StateFlow<TripsUiState> = _state.asStateFlow()

    /** Wołane przy każdym wejściu na ekran, żeby lista była aktualna. */
    fun load() {
        viewModelScope.launch {
            val cards = tripService.getTrips().map { it.toCard(planner, identity) }
            _state.update { it.copy(loading = false, trips = cards) }
        }
    }

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    fun onFilterChange(value: TripsFilter) = _state.update { it.copy(filter = value) }
}
