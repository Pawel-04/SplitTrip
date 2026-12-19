package pl.pawelwoloszyn.splittrip.data

import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

class RoomTripRepository(db: AppDatabase) : TripRepository {

    private val tripDao = db.tripDao()
    private val eventDao = db.logEventDao()

    override suspend fun loadTrip(tripId: String): Trip? =
        tripDao.loadTripRows(tripId)?.toDomain()

    override suspend fun loadAllTrips(): List<Trip> =
        tripDao.findAllTrips().mapNotNull { loadTrip(it.id) }

    override suspend fun saveTrip(trip: Trip) =
        tripDao.saveTripRows(trip.toRows())

    /** Nowy wydatek trafia na koniec listy, edytowany zostaje na swoim miejscu. */
    override suspend fun saveExpense(tripId: String, expense: Expense) {
        require(expense.shares.isNotEmpty()) { "Wydatek nie ma podziału" }
        val position = tripDao.findExpensePosition(expense.id) ?: tripDao.countExpenses(tripId)
        tripDao.saveExpenseRows(expense.toEntity(tripId, position), expense.toShareEntities())
    }

    override suspend fun appendEvent(tripId: String, event: LogEvent) =
        appendEvents(tripId, listOf(event))

    /** Wyjazd musi już być w bazie (klucz obcy). Powtórzone zdarzenia są pomijane. */
    override suspend fun appendEvents(tripId: String, events: List<LogEvent>) =
        eventDao.insert(events.map { it.toEntity(tripId) })

    override suspend fun loadEventsSince(tripId: String, afterEventId: String?): List<LogEvent> =
        eventDao.findAfter(tripId, afterEventId).map { it.toDomain() }
}