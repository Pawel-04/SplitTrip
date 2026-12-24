package pl.pawelwoloszyn.splittrip.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Dane jednej karty na liście wyjazdów. */
data class TripCardUi(
    val id: String,
    val name: String,
    val startDate: LocalDate,
    val peopleCount: Int,
    val currency: String,
    val myBalanceCents: Long,
    val closed: Boolean
)

data class TripsUiState(
    val loading: Boolean = true,
    val trips: List<TripCardUi> = emptyList()
)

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
            val cards = tripService.getTrips().map { toCard(it) }
            _state.value = TripsUiState(loading = false, trips = cards)
        }
    }

    private fun toCard(trip: Trip): TripCardUi {
        val me = identity.participantIn(trip.id)
        return TripCardUi(
            id = trip.id,
            name = trip.name,
            startDate = trip.startDate,
            peopleCount = trip.participants.size,
            currency = trip.currency,
            myBalanceCents = planner.calculateBalances(trip)[me] ?: 0L,
            closed = trip.isClosed()
        )
    }
}
