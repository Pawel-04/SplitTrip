package pl.pawelwoloszyn.splittrip.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Treść pola LogEvent.payload dla każdego typu zdarzenia, zapisywana jako JSON.
 * Te same klasy odczyta LogEvent.apply przy synchronizacji.
 * Daty jako tekst "2026-07-01", kwoty w groszach, jak w bazie.
 */
val EventJson = Json { ignoreUnknownKeys = true }

/** TRIP_CREATED */
@Serializable
data class TripCreatedPayload(
    val tripId: String,
    val name: String,
    val currency: String,
    val startDate: String,
    val inviteCode: String
)

/** PARTICIPANT_JOINED */
@Serializable
data class ParticipantJoinedPayload(
    val participantId: String,
    val displayName: String,
    val isOrganizer: Boolean
)

@Serializable
data class SharePayload(
    val participantId: String,
    val amountCents: Long
)

/** EXPENSE_ADDED i EXPENSE_EDITED: pełny stan wydatku razem z podziałem. */
@Serializable
data class ExpensePayload(
    val expenseId: String,
    val description: String,
    val amountCents: Long,
    val payerId: String,
    val date: String,
    val shares: List<SharePayload>
)

/** EXPENSE_DELETED */
@Serializable
data class ExpenseDeletedPayload(
    val expenseId: String
)

/** PAYMENT_ADDED */
@Serializable
data class PaymentAddedPayload(
    val paymentId: String,
    val payerId: String,
    val recipientId: String,
    val amountCents: Long,
    val date: String
)

/** TRIP_CLOSED */
@Serializable
data class TripClosedPayload(
    val byParticipantId: String
)

// ---------- domena -> payload ----------

fun Trip.toCreatedPayload() =
    TripCreatedPayload(id, name, currency, startDate.toString(), inviteCode)

fun Participant.toJoinedPayload() =
    ParticipantJoinedPayload(id, displayName, isOrganizer)

fun Expense.toPayload() = ExpensePayload(
    expenseId = id,
    description = description,
    amountCents = amountCents,
    payerId = payerId,
    date = date.toString(),
    shares = shares.map { SharePayload(it.participantId, it.amountCents) }
)

fun Payment.toPayload() =
    PaymentAddedPayload(id, payerId, recipientId, amountCents, date.toString())