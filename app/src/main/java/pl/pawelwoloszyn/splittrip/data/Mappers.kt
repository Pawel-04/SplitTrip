package pl.pawelwoloszyn.splittrip.data

import java.time.LocalDate
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.Payment
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.TripStatus

/** Wszystkie wiersze jednego wyjazdu w bazie. */
data class TripRows(
    val trip: TripEntity,
    val participants: List<ParticipantEntity>,
    val expenses: List<ExpenseEntity>,
    val shares: List<ShareEntity>,
    val payments: List<PaymentEntity>
)

// ---------- domena -> baza ----------

fun Trip.toRows(): TripRows = TripRows(
    trip = TripEntity(id, name, currency, startDate.toString(), inviteCode, status.name),
    participants = participants.mapIndexed { i, p ->
        ParticipantEntity(p.id, id, p.displayName, p.isOrganizer, i)
    },
    expenses = expenses.mapIndexed { i, e -> e.toEntity(id, i) },
    shares = expenses.flatMap { e -> e.toShareEntities() },
    payments = payments.mapIndexed { i, p ->
        PaymentEntity(p.id, id, p.payerId, p.recipientId, p.amountCents, p.date.toString(), i)
    }
)

fun Expense.toEntity(tripId: String, position: Int) = ExpenseEntity(
    id, tripId, description, amountCents, payerId, date.toString(), deleted, position
)

fun Expense.toShareEntities(): List<ShareEntity> =
    shares.mapIndexed { i, s -> ShareEntity(id, s.participantId, s.amountCents, i) }

fun LogEvent.toEntity(tripId: String) = LogEventEntity(
    eventId = id,
    tripId = tripId,
    deviceId = deviceId,
    timestamp = timestamp,
    type = type.name,
    payload = payload
)

// ---------- baza -> domena ----------

fun TripRows.toDomain(): Trip {
    val sharesByExpense = shares.groupBy { it.expenseId }
    return Trip.restore(
        id = trip.id,
        name = trip.name,
        currency = trip.currency,
        startDate = LocalDate.parse(trip.startDate),
        inviteCode = trip.inviteCode,
        status = TripStatus.valueOf(trip.status),
        participants = participants.sortedBy { it.position }
            .map { Participant(it.id, it.displayName, it.isOrganizer) },
        expenses = expenses.sortedBy { it.position }
            .map { it.toDomain(sharesByExpense[it.id].orEmpty()) },
        payments = payments.sortedBy { it.position }
            .map { Payment(it.id, it.payerId, it.recipientId, it.amountCents, LocalDate.parse(it.date)) }
    )
}

fun ExpenseEntity.toDomain(shares: List<ShareEntity>): Expense {
    val expense = Expense(id, description, amountCents, payerId, LocalDate.parse(date))
    if (shares.isNotEmpty()) {
        expense.splitByAmounts(
            shares.sortedBy { it.position }.associate { it.participantId to it.amountCents }
        )
    }
    if (deleted) expense.markDeleted()
    return expense
}

fun LogEventEntity.toDomain() = LogEvent(
    id = eventId,
    deviceId = deviceId,
    timestamp = timestamp,
    type = EventType.valueOf(type),
    payload = payload
)