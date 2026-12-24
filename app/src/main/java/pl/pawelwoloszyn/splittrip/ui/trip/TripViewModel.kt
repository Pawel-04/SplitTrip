package pl.pawelwoloszyn.splittrip.ui.trip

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

data class ExpenseRowUi(
    val id: String,
    val description: String,
    val payerName: String,
    val date: LocalDate,
    val amountCents: Long
)

data class BalanceRowUi(
    val participantId: String,
    val name: String,
    val isMe: Boolean,
    val cents: Long
)

data class TripUiState(
    val loading: Boolean = true,
    val name: String = "",
    val currency: String = "PLN",
    val closed: Boolean = false,
    val totalCents: Long = 0,
    val expenses: List<ExpenseRowUi> = emptyList(),
    val balances: List<BalanceRowUi> = emptyList()
)

class TripViewModel(
    private val tripId: String,
    private val tripService: TripService,
    private val planner: SettlementPlanner,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(TripUiState())
    val state: StateFlow<TripUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val trip = tripService.getTrip(tripId) ?: return@launch
            _state.value = toState(trip)
        }
    }

    private fun toState(trip: Trip): TripUiState {
        val names = trip.participants.associate { it.id to it.displayName }
        val active = trip.expenses.filter { !it.deleted }
        val balances = planner.calculateBalances(trip)
        val me = identity.participantIn(trip.id)
        return TripUiState(
            loading = false,
            name = trip.name,
            currency = trip.currency,
            closed = trip.isClosed(),
            totalCents = active.sumOf { it.amountCents },
            // najnowsze na górze
            expenses = active.sortedByDescending { it.date }.map {
                ExpenseRowUi(it.id, it.description, names[it.payerId].orEmpty(), it.date, it.amountCents)
            },
            balances = trip.participants.map {
                BalanceRowUi(it.id, it.displayName, it.id == me, balances[it.id] ?: 0L)
            }
        )
    }
}
