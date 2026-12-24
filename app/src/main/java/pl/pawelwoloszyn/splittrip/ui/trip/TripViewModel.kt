package pl.pawelwoloszyn.splittrip.ui.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService

data class ExpenseRowUi(
    val id: String,
    val description: String,
    val payerId: String,
    val payerName: String,
    val date: LocalDate,
    val amountCents: Long,
    val participantIds: Set<String>
)

enum class FilterMode(val label: String) {
    PAYER("Zapłacone przez tę osobę"),
    PARTICIPANT("Z jej udziałem")
}

/** FR-08: personId == null znaczy „wszyscy”. */
data class ExpenseFilter(
    val personId: String? = null,
    val mode: FilterMode = FilterMode.PAYER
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
    val balances: List<BalanceRowUi> = emptyList(),
    val filter: ExpenseFilter = ExpenseFilter()
) {
    val visibleExpenses: List<ExpenseRowUi>
        get() = expenses.filter { expense ->
            when {
                filter.personId == null -> true
                filter.mode == FilterMode.PAYER -> expense.payerId == filter.personId
                else -> filter.personId in expense.participantIds
            }
        }
}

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
            // filtr zostaje taki, jaki był przed odświeżeniem
            _state.update { toState(trip).copy(filter = it.filter) }
        }
    }

    fun onFilterPerson(personId: String?) =
        _state.update { it.copy(filter = it.filter.copy(personId = personId)) }

    fun onFilterMode(mode: FilterMode) =
        _state.update { it.copy(filter = it.filter.copy(mode = mode)) }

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
            expenses = active.sortedByDescending { it.date }.map { expense ->
                ExpenseRowUi(
                    id = expense.id,
                    description = expense.description,
                    payerId = expense.payerId,
                    payerName = names[expense.payerId].orEmpty(),
                    date = expense.date,
                    amountCents = expense.amountCents,
                    participantIds = expense.shares.map { it.participantId }.toSet()
                )
            },
            balances = trip.participants.map {
                BalanceRowUi(it.id, it.displayName, it.id == me, balances[it.id] ?: 0L)
            }
        )
    }
}
