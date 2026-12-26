package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Jeden wpis w dzienniku zmian. Telefony wymieniają się wpisami, a nie całymi wyjazdami. */
@Serializable
data class LogEvent(
    val id: String,
    val deviceId: String,
    val timestamp: Long,
    val type: EventType,
    val payload: String
) {
    /**
     * Wykonuje na wyjeździe zmianę zapisaną w tym wpisie. Reguł pilnuje klasa Trip.
     * Zakłada kolejność z [rebuildTrip], np. usunięcia są wykonywane po wszystkich edycjach.
     */
    fun apply(trip: Trip) {
        when (type) {
            EventType.TRIP_CREATED -> Unit // z tego wpisu rebuildTrip tworzy sam wyjazd
            EventType.PARTICIPANT_JOINED ->
                trip.addParticipant(EventJson.decodeFromString<ParticipantJoinedPayload>(payload).toDomain())
            EventType.EXPENSE_ADDED ->
                trip.addExpense(EventJson.decodeFromString<ExpensePayload>(payload).toDomain())
            EventType.EXPENSE_EDITED ->
                trip.editExpense(EventJson.decodeFromString<ExpensePayload>(payload).toDomain())
            EventType.EXPENSE_DELETED -> {
                val expenseId = EventJson.decodeFromString<ExpenseDeletedPayload>(payload).expenseId
                // Dwie osoby mogły usunąć ten sam wydatek; drugie usunięcie nic już nie zmienia.
                val alreadyDeleted = trip.expenses.any { it.id == expenseId && it.deleted }
                if (!alreadyDeleted) trip.deleteExpense(expenseId)
            }
            EventType.PAYMENT_ADDED ->
                trip.addPayment(EventJson.decodeFromString<PaymentAddedPayload>(payload).toDomain())
            EventType.TRIP_CLOSED -> trip.close()
        }
    }
}

/**
 * Kolejność odtwarzania dziennika, taka sama na każdym telefonie.
 * Najpierw rodzaj wpisu (kolejność z EventType: osoby, wydatki, edycje, usunięcia, spłaty, zamknięcie),
 * dopiero potem czas. Dzięki temu usunięcie wygrywa z edycją, a z dwóch edycji wygrywa późniejsza.
 */
private val replayOrder =
    compareBy<LogEvent>({ it.type }, { it.timestamp }, { it.deviceId }, { it.id })

/** Buduje wyjazd od zera z pełnego dziennika. Ten sam zbiór wpisów zawsze daje ten sam wyjazd. */
fun rebuildTrip(events: List<LogEvent>): Trip {
    val sorted = events.distinctBy { it.id }.sortedWith(replayOrder)
    val created = requireNotNull(sorted.firstOrNull { it.type == EventType.TRIP_CREATED }) {
        "Dziennik nie zawiera założenia wyjazdu"
    }
    val trip = EventJson.decodeFromString<TripCreatedPayload>(created.payload).toDomain()
    sorted.forEach { it.apply(trip) }
    return trip
}

// ---------- payload -> domena ----------

private fun TripCreatedPayload.toDomain() = Trip.restore(
    id = tripId,
    name = name,
    currency = currency,
    startDate = LocalDate.parse(startDate),
    inviteCode = inviteCode,
    status = TripStatus.OPEN,
    participants = emptyList(),
    expenses = emptyList(),
    payments = emptyList()
)

private fun ParticipantJoinedPayload.toDomain() =
    Participant(participantId, displayName, isOrganizer)

private fun ExpensePayload.toDomain(): Expense {
    val expense = Expense(expenseId, description, amountCents, payerId, LocalDate.parse(date))
    expense.splitByAmounts(shares.associate { it.participantId to it.amountCents })
    return expense
}

private fun PaymentAddedPayload.toDomain() =
    Payment(paymentId, payerId, recipientId, amountCents, LocalDate.parse(date))
