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
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.domain.parseMoney
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.common.moneyText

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

/** Przelew do wykonania. */
data class TransferRowUi(
    val payerId: String,
    val payerName: String,
    val recipientId: String,
    val recipientName: String,
    val amountCents: Long
)

/** Zapisana spłata. */
data class PaymentRowUi(
    val id: String,
    val payerName: String,
    val recipientName: String,
    val date: LocalDate,
    val amountCents: Long
)

/** Okienko „Zapisać spłatę?”. */
data class PaymentForm(
    val transfer: TransferRowUi,
    val amountText: String,
    val error: String? = null
)

data class TripUiState(
    val loading: Boolean = true,
    val name: String = "",
    val currency: String = "PLN",
    val closed: Boolean = false,
    val totalCents: Long = 0,
    val expenses: List<ExpenseRowUi> = emptyList(),
    val balances: List<BalanceRowUi> = emptyList(),
    val transfers: List<TransferRowUi> = emptyList(),
    val payments: List<PaymentRowUi> = emptyList(),
    /** Tekst do udostępnienia (FR-12). */
    val summary: String = "",
    /** Tylko organizator otwartego wyjazdu (FR-13). */
    val canClose: Boolean = false,
    val filter: ExpenseFilter = ExpenseFilter(),
    val paymentForm: PaymentForm? = null,
    /** Komunikat na dole ekranu. */
    val message: String? = null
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
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val trip = tripService.getTrip(tripId) ?: return
        // z bazy odświeżamy dane wyjazdu, a to, co wybrał użytkownik, zostaje
        _state.update {
            toState(trip).copy(filter = it.filter, paymentForm = it.paymentForm, message = it.message)
        }
    }

    fun onFilterPerson(personId: String?) =
        _state.update { it.copy(filter = it.filter.copy(personId = personId)) }

    fun onFilterMode(mode: FilterMode) =
        _state.update { it.copy(filter = it.filter.copy(mode = mode)) }

    // ---------- spłaty (FR-11) ----------

    fun onPayClick(transfer: TransferRowUi) =
        _state.update { it.copy(paymentForm = PaymentForm(transfer, moneyText(transfer.amountCents))) }

    fun onPaymentAmountChange(value: String) =
        _state.update { it.copy(paymentForm = it.paymentForm?.copy(amountText = value, error = null)) }

    fun onPaymentCancel() = _state.update { it.copy(paymentForm = null) }

    fun confirmPayment() {
        val form = _state.value.paymentForm ?: return
        val currency = _state.value.currency
        val transfer = form.transfer
        val amount = parseMoney(form.amountText) ?: 0L
        val error = when {
            amount <= 0 -> "Podaj kwotę większą od zera"
            amount > transfer.amountCents -> "Najwyżej ${formatMoney(transfer.amountCents, currency)}"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(paymentForm = form.copy(error = error)) }
            return
        }

        // okienko znika od razu, więc drugie kliknięcie nie zapisze spłaty dwa razy
        _state.update { it.copy(paymentForm = null) }
        runAction("Zapisano spłatę: ${transfer.payerName} → ${transfer.recipientName} ${formatMoney(amount, currency)}") {
            tripService.registerPayment(
                tripId, transfer.payerId, transfer.recipientId, amount, LocalDate.now()
            )
        }
    }

    // ---------- zamknięcie wyjazdu (FR-13) ----------

    fun closeTrip() {
        val me = identity.participantIn(tripId) ?: return
        runAction("Wyjazd został zamknięty") { tripService.closeTrip(tripId, me) }
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    /** Wykonuje akcję, odświeża ekran i pokazuje komunikat albo powód błędu. */
    private fun runAction(success: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            val message = try {
                action()
                success
            } catch (e: IllegalStateException) {
                e.message
            } catch (e: IllegalArgumentException) {
                e.message
            }
            refresh()
            _state.update { it.copy(message = message) }
        }
    }

    private fun toState(trip: Trip): TripUiState {
        val names = trip.participants.associate { it.id to it.displayName }
        val active = trip.expenses.filter { !it.deleted }
        val balances = planner.calculateBalances(trip)
        val transfers = planner.planTransfers(balances)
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
            },
            transfers = transfers.map {
                TransferRowUi(
                    payerId = it.payerId,
                    payerName = names[it.payerId].orEmpty(),
                    recipientId = it.recipientId,
                    recipientName = names[it.recipientId].orEmpty(),
                    amountCents = it.amountCents
                )
            },
            payments = trip.payments.map {
                PaymentRowUi(
                    id = it.id,
                    payerName = names[it.payerId].orEmpty(),
                    recipientName = names[it.recipientId].orEmpty(),
                    date = it.date,
                    amountCents = it.amountCents
                )
            },
            summary = planner.formatSummary(trip, transfers),
            canClose = !trip.isClosed() && trip.participants.any { it.id == me && it.isOrganizer }
        )
    }
}
