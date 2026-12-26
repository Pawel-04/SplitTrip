package pl.pawelwoloszyn.splittrip.logic

import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import pl.pawelwoloszyn.splittrip.domain.rebuildTrip
import pl.pawelwoloszyn.splittrip.domain.toCreatedPayload
import pl.pawelwoloszyn.splittrip.domain.toJoinedPayload
import pl.pawelwoloszyn.splittrip.domain.toPayload

/**
 * Interfejs IWyjazdy z dokumentacji. Każda akcja:
 * 1) wczytuje wyjazd i zmienia go metodą klasy Trip (ona pilnuje reguł),
 * 2) w jednej transakcji zapisuje zmianę i dopisuje zdarzenie do dziennika.
 * Akcje wykonują się po kolei ([lock]), żeby synchronizacja i zapis z ekranu nie nadpisały się nawzajem.
 * Gdy reguła zostanie złamana, wyjątek leci przed transakcją, więc baza zostaje bez zmian.
 */
class TripService(
    private val repository: TripRepository,
    private val transaction: TransactionRunner,
    private val deviceId: String,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    /** Pilnuje, żeby naraz działała tylko jedna akcja zapisu. */
    private val lock = Mutex()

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
    ): Trip = lock.withLock {
        val trip = Trip(newId(), name.trim(), currency, startDate)
        val organizer = trip.join(organizerName)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvents(
                trip.id,
                listOf(
                    event(trip.id, EventType.TRIP_CREATED, trip.toCreatedPayload()),
                    event(trip.id, EventType.PARTICIPANT_JOINED, organizer.toJoinedPayload())
                )
            )
        }
        trip
    }

    /** FR-03: dołączenie po kodzie zaproszenia. Wyjazd musi już być na tym telefonie. */
    suspend fun joinTrip(inviteCode: String, displayName: String): Participant = lock.withLock {
        val code = inviteCode.trim().uppercase()
        val trip = repository.loadAllTrips().firstOrNull { it.inviteCode == code }
            ?: throw IllegalArgumentException("Nieprawidłowy kod zaproszenia")
        check(!trip.isClosed()) { "Wyjazd jest zamknięty" }
        val participant = trip.join(displayName)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvent(
                trip.id,
                event(trip.id, EventType.PARTICIPANT_JOINED, participant.toJoinedPayload())
            )
        }
        participant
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
    ): Expense = lock.withLock {
        val trip = load(tripId)
        val expense = Expense(newId(), description.trim(), amountCents, payerId, date)
        split(expense)
        trip.addExpense(expense)
        transaction.run {
            repository.saveExpense(tripId, expense)
            repository.appendEvent(tripId, event(tripId, EventType.EXPENSE_ADDED, expense.toPayload()))
        }
        expense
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
    ): Expense = lock.withLock {
        val trip = load(tripId)
        val edited = Expense(expenseId, description.trim(), amountCents, payerId, date)
        split(edited)
        trip.editExpense(edited)
        transaction.run {
            repository.saveExpense(tripId, edited)
            repository.appendEvent(tripId, event(tripId, EventType.EXPENSE_EDITED, edited.toPayload()))
        }
        edited
    }

    /** FR-07 */
    suspend fun deleteExpense(tripId: String, expenseId: String) = lock.withLock {
        val trip = load(tripId)
        val expense = trip.deleteExpense(expenseId)
        transaction.run {
            repository.saveExpense(tripId, expense)
            repository.appendEvent(
                tripId,
                event(tripId, EventType.EXPENSE_DELETED, ExpenseDeletedPayload(expenseId))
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
    ): Payment = lock.withLock {
        val trip = load(tripId)
        val payment = Payment(newId(), payerId, recipientId, amountCents, date)
        trip.addPayment(payment)
        transaction.run {
            repository.saveTrip(trip)
            repository.appendEvent(tripId, event(tripId, EventType.PAYMENT_ADDED, payment.toPayload()))
        }
        payment
    }

    /** FR-13: zamknąć może tylko organizator. */
    suspend fun closeTrip(tripId: String, byParticipantId: String) = lock.withLock {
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
                event(tripId, EventType.TRIP_CLOSED, TripClosedPayload(byParticipantId))
            )
        }
    }

    /**
     * FR-15: dopisuje wpisy z innego telefonu i buduje wyjazd od nowa z całego dziennika.
     * Działa też dla wyjazdu, którego jeszcze tu nie ma. Gdy któryś wpis jest błędny,
     * leci wyjątek i w bazie nic się nie zmienia. Zwraca wpisy, których wcześniej nie było.
     */
    suspend fun applyEvents(tripId: String, events: List<LogEvent>): List<LogEvent> = lock.withLock {
        val known = repository.loadEventsSince(tripId, null)
        val knownIds = known.map { it.id }.toSet()
        val added = events.distinctBy { it.id }.filter { it.id !in knownIds }
        if (added.isNotEmpty()) {
            val trip = rebuildTrip(known + added)
            require(trip.id == tripId) { "Zdarzenia dotyczą innego wyjazdu" }
            transaction.run {
                repository.saveTrip(trip) // najpierw wyjazd, bo dziennik ma do niego klucz obcy
                repository.appendEvents(tripId, added)
            }
        }
        added
    }

    private suspend fun load(tripId: String): Trip =
        repository.loadTrip(tripId) ?: throw IllegalArgumentException("Nie ma wyjazdu $tripId")

    /** Tworzy wpis do dziennika; payload zamieniany na JSON. */
    private suspend inline fun <reified T> event(tripId: String, type: EventType, payload: T) = LogEvent(
        id = newId(),
        deviceId = deviceId,
        timestamp = nextTimestamp(tripId),
        type = type,
        payload = EventJson.encodeToString(payload)
    )

    /**
     * Czas nowego wpisu, zawsze późniejszy niż wpisy, które ten telefon już zna.
     * Bez tego telefon ze spóźnionym zegarem przegrywałby każdą edycję.
     */
    private suspend fun nextTimestamp(tripId: String): Long {
        val last = repository.loadEventsSince(tripId, null).maxOfOrNull { it.timestamp } ?: 0
        return maxOf(clock(), last + 1)
    }
}
