package pl.pawelwoloszyn.splittrip.data

import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

/**
 * Repozytorium w pamięci do testów bez emulatora. Trzyma wiersze (TripRows),
 * tak jak Room, więc każde loadTrip zwraca nową kopię wyjazdu.
 */
class FakeTripRepository : TripRepository {

    private val trips = linkedMapOf<String, TripRows>()
    private val events = mutableMapOf<String, MutableList<LogEvent>>()

    override suspend fun loadTrip(tripId: String): Trip? = trips[tripId]?.toDomain()

    override suspend fun loadAllTrips(): List<Trip> = trips.values.map { it.toDomain() }

    override suspend fun saveTrip(trip: Trip) {
        trips[trip.id] = trip.toRows()
    }

    override suspend fun saveExpense(tripId: String, expense: Expense) {
        val rows = checkNotNull(trips[tripId]) { "Nie ma wyjazdu $tripId" }
        val oldPosition = rows.expenses.indexOfFirst { it.id == expense.id }
        val position = if (oldPosition >= 0) oldPosition else rows.expenses.size
        trips[tripId] = rows.copy(
            expenses = rows.expenses.filter { it.id != expense.id } + expense.toEntity(tripId, position),
            shares = rows.shares.filter { it.expenseId != expense.id } + expense.toShareEntities()
        )
    }

    override suspend fun appendEvent(tripId: String, event: LogEvent) =
        appendEvents(tripId, listOf(event))

    /** Jak w Room: wyjazd musi być zapisany wcześniej, powtórzone zdarzenia są pomijane. */
    override suspend fun appendEvents(tripId: String, events: List<LogEvent>) {
        check(tripId in trips) { "Zdarzenie dla niezapisanego wyjazdu" }
        val log = this.events.getOrPut(tripId) { mutableListOf() }
        for (event in events) {
            if (log.none { it.id == event.id }) log.add(event)
        }
    }

    override suspend fun loadEventsSince(tripId: String, afterEventId: String?): List<LogEvent> {
        val log = events[tripId].orEmpty()
        // indexOfFirst zwraca -1, gdy nie znajdzie, więc wtedy bierzemy cały dziennik
        return log.drop(log.indexOfFirst { it.id == afterEventId } + 1)
    }
}