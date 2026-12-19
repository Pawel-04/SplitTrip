package pl.pawelwoloszyn.splittrip.data

import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

/** Interfejs IRepozytorium reszta aplikacji nie wie, że pod spodem jest Room. */
interface TripRepository {
    suspend fun loadTrip(tripId: String): Trip?
    suspend fun loadAllTrips(): List<Trip>
    suspend fun saveTrip(trip: Trip)
    suspend fun saveExpense(tripId: String, expense: Expense)
    suspend fun appendEvent(tripId: String, event: LogEvent)
    suspend fun appendEvents(tripId: String, events: List<LogEvent>)

    /** Zdarzenia dopisane po afterEventId; null = cały dziennik. */
    suspend fun loadEventsSince(tripId: String, afterEventId: String?): List<LogEvent>
}