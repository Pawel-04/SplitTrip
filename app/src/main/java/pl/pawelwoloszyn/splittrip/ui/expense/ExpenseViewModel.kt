package pl.pawelwoloszyn.splittrip.ui.expense

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.domain.parseMoney
import pl.pawelwoloszyn.splittrip.logic.TripService

enum class SplitMode(val label: String) {
    EQUAL("Równo"),
    AMOUNTS("Kwotami"),
    WEIGHTS("Udziałami")
}

/** Jedna osoba na liście „Kto brał udział”. */
data class PersonUi(
    val id: String,
    val name: String,
    val selected: Boolean = true,
    val amountText: String = "",
    val weight: Int = 1
)

/** To, co wpisuje użytkownik. */
data class ExpenseForm(
    val description: String = "",
    val amountText: String = "",
    val payerId: String = "",
    val date: LocalDate = LocalDate.now(),
    val mode: SplitMode = SplitMode.EQUAL,
    val people: List<PersonUi> = emptyList()
) {
    val amountCents: Long? get() = parseMoney(amountText)

    private val selected: List<PersonUi> get() = people.filter { it.selected }

    /** Puste pole przy osobie znaczy 0. Null, gdy któregoś pola nie da się odczytać. */
    private val amounts: Map<String, Long>?
        get() {
            val parsed = selected.associate { person ->
                person.id to (if (person.amountText.isBlank()) 0L else parseMoney(person.amountText))
            }
            if (parsed.values.any { it == null }) return null
            return parsed.mapValues { it.value ?: 0L }.filterValues { it > 0 }
        }

    /** Ile zostało do rozdzielenia przy podziale kwotami; ujemne, gdy rozdano za dużo. */
    val leftCents: Long?
        get() {
            val total = amountCents ?: return null
            val given = amounts ?: return null
            return total - given.values.sum()
        }

    /** Dzieli wydatek wybranym sposobem. Liczy klasa Expense, formularz tylko wybiera metodę. */
    fun split(expense: Expense) {
        when (mode) {
            SplitMode.EQUAL -> expense.splitEqually(selected.map { it.id })
            SplitMode.AMOUNTS -> expense.splitByAmounts(requireNotNull(amounts) { "Popraw kwoty przy osobach" })
            SplitMode.WEIGHTS -> expense.splitByWeights(selected.associate { it.id to it.weight })
        }
    }

    /** Podgląd: ile wypadnie na osobę. Pusty, gdy brakuje kwoty albo osób. */
    fun preview(): Map<String, Long> {
        val total = amountCents ?: return emptyMap()
        if (total <= 0 || selected.isEmpty() || mode == SplitMode.AMOUNTS) return emptyMap()
        val draft = Expense("podgląd", description, total, payerId, date)
        split(draft)
        return draft.shares.associate { it.participantId to it.amountCents }
    }
}

data class ExpenseUiState(
    val loading: Boolean = true,
    val editing: Boolean = false,
    val currency: String = "PLN",
    val form: ExpenseForm = ExpenseForm(),
    val changed: Boolean = false,
    val descriptionError: String? = null,
    val amountError: String? = null,
    val splitError: String? = null,
    val saving: Boolean = false,
    /** Zapisano albo usunięto, ekran ma się zamknąć. */
    val done: Boolean = false
)

/** Formularz nowego wydatku (expenseId == null) albo edycji istniejącego. */
class ExpenseViewModel(
    private val tripId: String,
    private val expenseId: String?,
    private val tripService: TripService,
    private val identity: UserIdentity
) : ViewModel() {

    private val _state = MutableStateFlow(ExpenseUiState(editing = expenseId != null))
    val state: StateFlow<ExpenseUiState> = _state.asStateFlow()

    init {
        // Tylko raz: ponowne wczytanie skasowałoby to, co użytkownik już wpisał
        viewModelScope.launch {
            val trip = tripService.getTrip(tripId) ?: return@launch
            val expense = trip.expenses.firstOrNull { it.id == expenseId && !it.deleted }
            val form = if (expense == null) newForm(trip) else editForm(trip, expense)
            _state.update { it.copy(loading = false, currency = trip.currency, form = form) }
        }
    }

    private fun newForm(trip: Trip) = ExpenseForm(
        payerId = identity.participantIn(tripId) ?: trip.participants.first().id,
        people = trip.participants.map { PersonUi(it.id, it.displayName) }
    )

    /** Baza pamięta same kwoty, więc podział inny niż równy otwieramy jako „Kwotami”. */
    private fun editForm(trip: Trip, expense: Expense): ExpenseForm {
        val shares = expense.shares.associate { it.participantId to it.amountCents }
        val equalForm = ExpenseForm(
            description = expense.description,
            amountText = moneyText(expense.amountCents),
            payerId = expense.payerId,
            date = expense.date,
            people = trip.participants.map { PersonUi(it.id, it.displayName, selected = it.id in shares) }
        )
        if (equalForm.preview() == shares) return equalForm
        return equalForm.copy(
            mode = SplitMode.AMOUNTS,
            people = equalForm.people.map { p -> p.copy(amountText = shares[p.id]?.let(::moneyText).orEmpty()) }
        )
    }

    fun onDescriptionChange(value: String) = change { it.copy(description = value) }
    fun onAmountChange(value: String) = change { it.copy(amountText = value) }
    fun onPayerChange(id: String) = change { it.copy(payerId = id) }
    fun onDateChange(value: LocalDate) = change { it.copy(date = value) }
    fun onModeChange(value: SplitMode) = change { it.copy(mode = value) }
    fun onPersonToggle(id: String) = changePerson(id) { it.copy(selected = !it.selected) }
    fun onPersonAmountChange(id: String, value: String) = changePerson(id) { it.copy(amountText = value) }
    fun onWeightChange(id: String, value: Int) = changePerson(id) { it.copy(weight = value.coerceIn(1, 99)) }

    /** Każda zmiana w formularzu kasuje stare komunikaty błędów. */
    private fun change(edit: (ExpenseForm) -> ExpenseForm) = _state.update {
        it.copy(
            form = edit(it.form),
            changed = true,
            descriptionError = null,
            amountError = null,
            splitError = null
        )
    }

    private fun changePerson(id: String, edit: (PersonUi) -> PersonUi) = change { form ->
        form.copy(people = form.people.map { if (it.id == id) edit(it) else it })
    }

    /** UC-04: przy błędzie komunikat trafia do właściwego pola i nic się nie zapisuje. */
    fun save() {
        val current = _state.value
        if (current.saving || current.loading) return
        val form = current.form
        val amount = form.amountCents ?: 0L

        val descriptionError = if (form.description.isBlank()) "Podaj opis" else null
        val amountError = if (amount <= 0) "Podaj kwotę większą od zera, np. 120,50" else null
        val splitError = if (amountError == null) splitError(form, current.currency) else null
        if (descriptionError != null || amountError != null || splitError != null) {
            _state.update {
                it.copy(
                    descriptionError = descriptionError,
                    amountError = amountError,
                    splitError = splitError
                )
            }
            return
        }

        write {
            if (expenseId == null) {
                tripService.addExpense(
                    tripId, form.description, amount, form.payerId, form.date, form::split
                )
            } else {
                tripService.editExpense(
                    tripId, expenseId, form.description, amount, form.payerId, form.date, form::split
                )
            }
        }
    }

    /** FR-07 */
    fun delete() {
        val id = expenseId ?: return
        if (!_state.value.saving) write { tripService.deleteExpense(tripId, id) }
    }

    private fun splitError(form: ExpenseForm, currency: String): String? {
        if (form.people.none { it.selected }) return "Wybierz co najmniej jedną osobę"
        if (form.mode != SplitMode.AMOUNTS) return null
        val left = form.leftCents ?: return "Popraw kwoty przy osobach"
        return when {
            left > 0 -> "Zostało do rozdzielenia ${formatMoney(left, currency)}"
            left < 0 -> "Rozdzielono za dużo o ${formatMoney(-left, currency)}"
            else -> null
        }
    }

    /** Wspólny zapis. Wyjazd mógł zostać w międzyczasie zamknięty (UC-04, 5b), stąd catch. */
    private fun write(action: suspend () -> Unit) {
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                action()
                _state.update { it.copy(done = true) }
            } catch (e: IllegalStateException) {
                _state.update { it.copy(saving = false, splitError = e.message) }
            } catch (e: IllegalArgumentException) {
                _state.update { it.copy(saving = false, splitError = e.message) }
            }
        }
    }

    /** 12050 -> "120,50", do wpisania w pole formularza. */
    private fun moneyText(cents: Long) = "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"
}
