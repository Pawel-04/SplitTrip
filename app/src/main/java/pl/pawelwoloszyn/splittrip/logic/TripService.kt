package pl.pawelwoloszyn.splittrip.logic

import java.time.LocalDate
import java.util.UUID
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.data.TripRepository
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.ExpenseDeletedPayload
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.Payment
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.TripClosedPayload
import pl.pawelwoloszyn.splittrip.domain.toCreatedPayload
import pl.pawelwoloszyn.splittrip.domain.toJoinedPayload
import pl.pawelwoloszyn.splittrip.domain.toPayload

/**
 * Interfejs IWyjazdy. Każda akcja:
 * 1) wczytuje wyjazd i zmienia go metodą klasy Trip (ona pilnuje reguł),
 * 2) w jednej transakcji zapisuje zmianę i dopisuje zdarzenie do dziennika.
 * Gdy reguła zostanie złamana, wyjątek leci przed transakcją, więc baza zostaje bez zmian.
 */
class TripService(
    private val repository: TripRepository,
    private val transaction: TransactionRunner,
    private val deviceId: String,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    /** Wszystkie wyjazdy na tym telefonie, od najnowszego. */
    suspend fun getTrips(): List<Trip> = repository.loadAllTrips()

    /** Jeden wyjazd albo null, gdy nie ma go na tym telefonie. */
    suspend fun getTrip(tripId: String): Trip? = repository.loadTrip(tripId)

    /** Ostatnie wpisy z dzienników wszystkich wyjazdów, od najnowszego. */
    suspend fun getRecentActivity(limit: Int): List<TripEvent> =
        repository.loadAllTrips()
            .flatMap { trip ->
                // asReversed: przy tym samym czasie nowszy jest wpis dopisany później
                repository.loadEventsSince(trip.id, null).asReversed().map { TripEvent(trip, it) }
            }
            .sortedByDescending { it.event.timestamp }
            .take(limit)

    /** FR-01: nowy wyjazd; zakładający od razu dołącza jako organizator. */
    suspend fun createTrip(
        name: String,
        currency: String,
        startDate: LocalDate,
        organizerName: String
    ): Trip {
        val trip = Trip(newId(), name.trim(), currency, startDate)
        val organizer = trip.join(organizerName)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvents(
                trip.id,
                listOf(
                    event(EventType.TRIP_CREATED, trip.toCreatedPayload()),
                    event(EventType.PARTICIPANT_JOINED, organizer.toJoinedPayload())
                )
            )
        }
        return trip
    }

    /** FR-03: dołączenie po kodzie zaproszenia. Wyjazd musi już być na tym telefonie. */
    suspend fun joinTrip(inviteCode: String, displayName: String): Participant {
        val code = inviteCode.trim().uppercase()
        val trip = repository.loadAllTrips().firstOrNull { it.inviteCode == code }
            ?: throw IllegalArgumentException("Nieprawidłowy kod zaproszenia")
        check(!trip.isClosed()) { "Wyjazd jest zamknięty" }
        val participant = trip.join(displayName)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvent(
                trip.id,
                event(EventType.PARTICIPANT_JOINED, participant.toJoinedPayload())
            )
        }
        return participant
    }

    /**
     * FR-04/FR-05: split wybiera sposób podziału, np.
     * `addExpense(...) { it.splitEqually(ids) }`.
     */
    suspend fun addExpense(
        tripId: String,
        description: String,
        amountCents: Long,
        payerId: String,
        date: LocalDate,
        split: (Expense) -> Unit
    ): Expense {
        val trip = load(tripId)
        val expense = Expense(newId(), description.trim(), amountCents, payerId, date)
        split(expense)
        trip.addExpense(expense)
        transaction.run {
            repository.saveExpense(tripId, expense)
            repository.appendEvent(tripId, event(EventType.EXPENSE_ADDED, expense.toPayload()))
        }
        return expense
    }

    /** FR-06: nowa wersja wydatku o tym samym id. Przy błędnym podziale stara zostaje. */
    suspend fun editExpense(
        tripId: String,
        expenseId: String,
        description: String,
        amountCents: Long,
        payerId: String,
        date: LocalDate,
        split: (Expense) -> Unit
    ): Expense {
        val trip = load(tripId)
        val edited = Expense(expenseId, description.trim(), amountCents, payerId, date)
        split(edited)
        trip.editExpense(edited)
        transaction.run {
            repository.saveExpense(tripId, edited)
            repository.appendEvent(tripId, event(EventType.EXPENSE_EDITED, edited.toPayload()))
        }
        return edited
    }

    /** FR-07 */
    suspend fun deleteExpense(tripId: String, expenseId: String) {
        val trip = load(tripId)
        val expense = trip.deleteExpense(expenseId)
        transaction.run {
            repository.saveExpense(tripId, expense)
            repository.appendEvent(
                tripId,
                event(EventType.EXPENSE_DELETED, ExpenseDeletedPayload(expenseId))
            )
        }
    }

    /** FR-11: spłata; dozwolona także po zamknięciu wyjazdu. */
    suspend fun registerPayment(
        tripId: String,
        payerId: String,
        recipientId: String,
        amountCents: Long,
        date: LocalDate
    ): Payment {
        val trip = load(tripId)
        val payment = Payment(newId(), payerId, recipientId, amountCents, date)
        trip.addPayment(payment)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvent(tripId, event(EventType.PAYMENT_ADDED, payment.toPayload()))
        }
        return payment
    }

    /** FR-13: zamknąć może tylko organizator. */
    suspend fun closeTrip(tripId: String, byParticipantId: String) {
        val trip = load(tripId)
        check(!trip.isClosed()) { "Wyjazd jest już zamknięty" }
        require(trip.participants.any { it.id == byParticipantId && it.isOrganizer }) {
            "Wyjazd może zamknąć tylko organizator"
        }
        trip.close()
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvent(
                tripId,
                event(EventType.TRIP_CLOSED, TripClosedPayload(byParticipantId))
            )
        }
    }

    private suspend fun load(tripId: String): Trip =
        repository.loadTrip(tripId) ?: throw IllegalArgumentException("Nie ma wyjazdu $tripId")

    /** Tworzy wpis do dziennika; payload zamieniany na JSON. */
    private inline fun <reified T> event(type: EventType, payload: T) = LogEvent(
        id = newId(),
        deviceId = deviceId,
        timestamp = clock(),
        type = type,
        payload = EventJson.encodeToString(payload)
    )
}