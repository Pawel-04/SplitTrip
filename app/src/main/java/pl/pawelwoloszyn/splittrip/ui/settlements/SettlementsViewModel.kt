package pl.pawelwoloszyn.splittrip.ui.settlements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Mój przelew: komu oddaję albo kto oddaje mnie. */
data class MyTransferUi(
    val tripId: String,
    val tripName: String,
    val personName: String,
    val iPay: Boolean,
    val amountCents: Long,
    val currency: String
)

data class SettlementsUiState(
    val loading: Boolean = true,
    val transfers: List<MyTransferUi> = emptyList()
) {
    val toPay: List<MyTransferUi> get() = transfers.filter { it.iPay }
    val toReceive: List<MyTransferUi> get() = transfers.filter { !it.iPay }
}

/** Zbiera moje przelewy z planów rozliczeń wszystkich wyjazdów. */
class SettlementsViewModel(
    private val tripService: TripService,
    private val planner: SettlementPlanner,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(SettlementsUiState())
    val state: StateFlow<SettlementsUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val transfers = tripService.getTrips().flatMap { myTransfers(it) }
            _state.value = SettlementsUiState(loading = false, transfers = transfers)
        }
    }

    private fun myTransfers(trip: Trip): List<MyTransferUi> {
        val me = identity.participantIn(trip.id) ?: return emptyList()
        val names = trip.participants.associate { it.id to it.displayName }
        return planner.planTransfers(planner.calculateBalances(trip))
            .filter { it.payerId == me || it.recipientId == me }
            .map {
                val iPay = it.payerId == me
                MyTransferUi(
                    tripId = trip.id,
                    tripName = trip.name,
                    personName = names[if (iPay) it.recipientId else it.payerId].orEmpty(),
                    iPay = iPay,
                    amountCents = it.amountCents,
                    currency = trip.currency
                )
            }
    }
}
