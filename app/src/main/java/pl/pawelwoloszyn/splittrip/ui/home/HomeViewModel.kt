package pl.pawelwoloszyn.splittrip.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.ExpenseDeletedPayload
import pl.pawelwoloszyn.splittrip.domain.ExpensePayload
import pl.pawelwoloszyn.splittrip.domain.ParticipantJoinedPayload
import pl.pawelwoloszyn.splittrip.domain.PaymentAddedPayload
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripEvent
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.common.MoneyUi
import pl.pawelwoloszyn.splittrip.ui.trips.TripCardUi
import pl.pawelwoloszyn.splittrip.ui.trips.toCard

/** Jeden wiersz listy „Ostatnie aktywności”. */
data class ActivityUi(
    val id: String,
    val title: String,
    val tripName: String,
    val amount: String? = null
)

data class HomeUiState(
    val loading: Boolean = true,
    val userName: String = "",
    val owed: List<MoneyUi> = emptyList(),
    val toReceive: List<MoneyUi> = emptyList(),
    val activeTrips: List<TripCardUi> = emptyList(),
    val hasAnyTrip: Boolean = false,
    val activity: List<ActivityUi> = emptyList()
)

class HomeViewModel(
    private val tripService: TripService,
    private val planner: SettlementPlanner,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val cards = tripService.getTrips().map { it.toCard(planner, identity) }
            val activity = tripService.getRecentActivity(limit = 5).map { toActivity(it) }
            _state.value = HomeUiState(
                loading = false,
                userName = identity.displayName,
                // długi liczymy też z zamkniętych wyjazdów, bo zamknięcie ich nie spłaca
                owed = sumByCurrency(cards.filter { it.myBalanceCents < 0 }),
                toReceive = sumByCurrency(cards.filter { it.myBalanceCents > 0 }),
                activeTrips = cards.filter { !it.closed }.take(3),
                hasAnyTrip = cards.isNotEmpty(),
                activity = activity
            )
        }
    }

    private fun sumByCurrency(cards: List<TripCardUi>): List<MoneyUi> =
        cards.groupBy { it.currency }
            .map { (currency, group) -> MoneyUi(group.sumOf { it.myBalanceCents }, currency) }

    /** Zamienia wpis z dziennika na zdanie. Treść wpisu jest w payload jako JSON. */
    private fun toActivity(item: TripEvent): ActivityUi {
        val (trip, event) = item
        val names = trip.participants.associate { it.id to it.displayName }
        fun money(cents: Long) = formatMoney(cents, trip.currency)

        var amount: String? = null
        val title = when (event.type) {
            EventType.TRIP_CREATED -> "Założono wyjazd"
            EventType.PARTICIPANT_JOINED -> {
                val payload = EventJson.decodeFromString<ParticipantJoinedPayload>(event.payload)
                "Nowa osoba: ${payload.displayName}"
            }
            EventType.EXPENSE_ADDED, EventType.EXPENSE_EDITED -> {
                val payload = EventJson.decodeFromString<ExpensePayload>(event.payload)
                amount = money(payload.amountCents)
                val verb = if (event.type == EventType.EXPENSE_ADDED) "Nowy wydatek" else "Zmieniony wydatek"
                "$verb: ${payload.description}"
            }
            EventType.EXPENSE_DELETED -> {
                val payload = EventJson.decodeFromString<ExpenseDeletedPayload>(event.payload)
                val expense = trip.expenses.firstOrNull { it.id == payload.expenseId }
                "Usunięty wydatek: ${expense?.description.orEmpty()}"
            }
            EventType.PAYMENT_ADDED -> {
                val payload = EventJson.decodeFromString<PaymentAddedPayload>(event.payload)
                amount = money(payload.amountCents)
                "Spłata: ${names[payload.payerId]} → ${names[payload.recipientId]}"
            }
            EventType.TRIP_CLOSED -> "Zamknięto wyjazd"
        }
        return ActivityUi(event.id, title, trip.name, amount)
    }
}
