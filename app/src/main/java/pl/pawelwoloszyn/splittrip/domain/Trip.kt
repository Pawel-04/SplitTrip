package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate
import java.util.UUID

enum class TripStatus { OPEN, CLOSED }

/** Wyjazd: uczestnicy, wydatki i spłaty. */
class Trip(
    val id: String,
    val name: String,
    val currency: String,
    val startDate: LocalDate
) {
    private val _participants = mutableListOf<Participant>()
    private val _expenses = mutableListOf<Expense>()
    private val _payments = mutableListOf<Payment>()

    val participants: List<Participant> get() = _participants
    val expenses: List<Expense> get() = _expenses
    val payments: List<Payment> get() = _payments

    var inviteCode: String = ""
        private set
    var status: TripStatus = TripStatus.OPEN
        private set

    init {
        require(name.isNotBlank()) { "Podaj nazwę wyjazdu" }
        generateInviteCode()
    }

    /** Pierwsza osoba, która dołącza, zostaje organizatorem. */
    fun join(displayName: String): Participant {
        require(displayName.isNotBlank()) { "Podaj nazwę uczestnika" }
        val participant = Participant(
            id = UUID.randomUUID().toString(),
            displayName = displayName.trim(),
            isOrganizer = _participants.isEmpty()
        )
        _participants.add(participant)
        return participant
    }

    /** Osoba, która dołączyła na innym telefonie: ma już swoje id, więc nic nie losujemy. */
    fun addParticipant(participant: Participant) {
        require(!hasParticipant(participant.id)) { "Uczestnik ${participant.id} już istnieje" }
        _participants.add(participant)
    }

    /** Kod w stylu SPLIT-4F7K (bez mylących znaków 0/O, 1/I). */
    fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        inviteCode = "SPLIT-" + (1..4).map { chars.random() }.joinToString("")
        return inviteCode
    }

    fun addExpense(expense: Expense) {
        check(!isClosed()) { "Wyjazd jest zamknięty" }
        require(_expenses.none { it.id == expense.id }) { "Wydatek ${expense.id} już istnieje" }
        requireValid(expense)
        _expenses.add(expense)
    }

    /**
     * FR-06: podmienia wydatek o tym samym id na nową wersję.
     * Nową wersję buduje się jako osobny obiekt, więc gdy podział jest błędny,
     * stary wydatek zostaje bez zmian.
     */
    fun editExpense(edited: Expense) {
        check(!isClosed()) { "Wyjazd jest zamknięty" }
        val index = indexOfActive(edited.id)
        requireValid(edited)
        _expenses[index] = edited
    }

    /** FR-07: wydatek zostaje na liście jako usunięty, żeby inne telefony wiedziały, który usunąć. */
    fun deleteExpense(expenseId: String): Expense {
        check(!isClosed()) { "Wyjazd jest zamknięty" }
        val expense = _expenses[indexOfActive(expenseId)]
        expense.markDeleted()
        return expense
    }

    /** Spłaty są dozwolone także po zamknięciu (FR-13 blokuje tylko wydatki). */
    fun addPayment(payment: Payment) {
        require(hasParticipant(payment.payerId) && hasParticipant(payment.recipientId)) {
            "Spłata dotyczy osoby spoza wyjazdu"
        }
        _payments.add(payment)
    }

    fun close() {
        status = TripStatus.CLOSED
    }

    fun isClosed(): Boolean = status == TripStatus.CLOSED

    private fun hasParticipant(id: String): Boolean = _participants.any { it.id == id }

    /** Pozycja nieusuniętego wydatku o danym id. */
    private fun indexOfActive(expenseId: String): Int {
        val index = _expenses.indexOfFirst { it.id == expenseId && !it.deleted }
        require(index >= 0) { "Nie ma wydatku $expenseId" }
        return index
    }

    private fun requireValid(expense: Expense) {
        require(expense.shares.isNotEmpty()) { "Wydatek nie ma podziału" }
        require(hasParticipant(expense.payerId)) { "Płatnik nie należy do wyjazdu" }
        require(expense.shares.all { hasParticipant(it.participantId) }) {
            "Udział dla osoby spoza wyjazdu"
        }
    }
    companion object {
        /** Odtwarza zapisany wyjazd (np. z bazy) bez losowania nowych id i kodu. */
        fun restore(
            id: String,
            name: String,
            currency: String,
            startDate: LocalDate,
            inviteCode: String,
            status: TripStatus,
            participants: List<Participant>,
            expenses: List<Expense>,
            payments: List<Payment>
        ): Trip {
            val trip = Trip(id, name, currency, startDate)
            trip.inviteCode = inviteCode
            trip.status = status
            trip._participants.addAll(participants)
            trip._expenses.addAll(expenses)
            trip._payments.addAll(payments)
            return trip
        }
    }
}