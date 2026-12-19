package pl.pawelwoloszyn.splittrip.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

@RunWith(AndroidJUnit4::class)
class RoomTripRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: TripRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()
        repo = RoomTripRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleTrip(): Trip {
        val trip = Trip("t1", "Mazury", "PLN", LocalDate.of(2026, 7, 1))
        val ania = trip.join("Ania")
        val bartek = trip.join("Bartek")
        val obiad = Expense("e1", "Obiad", 10000, ania.id, LocalDate.of(2026, 7, 2))
        obiad.splitEqually(listOf(ania.id, bartek.id))
        trip.addExpense(obiad)
        return trip
    }

    private fun event(id: String, type: EventType) =
        LogEvent(id, "telefon-ani", 1_750_000_000_000, type, "{}")

    @Test
    fun zapisany_wyjazd_mozna_wczytac() = runBlocking {
        val trip = sampleTrip()
        repo.saveTrip(trip)

        val loaded = repo.loadTrip("t1")!!
        assertEquals(trip.participants, loaded.participants)
        assertEquals(listOf("e1"), loaded.expenses.map { it.id })
        assertEquals(1, repo.loadAllTrips().size)
        assertNull(repo.loadTrip("brak"))
    }

    @Test
    fun nowy_wydatek_trafia_na_koniec_listy() = runBlocking {
        val trip = sampleTrip()
        repo.saveTrip(trip)
        val (ania, bartek) = trip.participants

        val paliwo = Expense("e2", "Paliwo", 3000, bartek.id, LocalDate.of(2026, 7, 3))
        paliwo.splitEqually(listOf(ania.id, bartek.id))
        repo.saveExpense("t1", paliwo)

        val loaded = repo.loadTrip("t1")!!
        assertEquals(listOf("e1", "e2"), loaded.expenses.map { it.id })
        assertEquals(3000L, loaded.expenses[1].shares.sumOf { it.amountCents })
    }

    @Test
    fun edytowany_wydatek_zostaje_na_miejscu_z_nowym_podzialem() = runBlocking {
        val trip = sampleTrip()
        repo.saveTrip(trip)
        val ania = trip.participants[0]

        val obiad = repo.loadTrip("t1")!!.expenses[0]
        obiad.edit("Kolacja", 6000)
        obiad.splitEqually(listOf(ania.id))
        repo.saveExpense("t1", obiad)

        val loaded = repo.loadTrip("t1")!!.expenses
        assertEquals(1, loaded.size)
        assertEquals("Kolacja", loaded[0].description)
        assertEquals(listOf(ania.id), loaded[0].shares.map { it.participantId })
    }

    @Test
    fun dziennik_zwraca_zdarzenia_od_ostatnio_wyslanego() = runBlocking {
        repo.saveTrip(sampleTrip())
        repo.appendEvent("t1", event("ev1", EventType.TRIP_CREATED))
        repo.appendEvents(
            "t1",
            listOf(event("ev2", EventType.PARTICIPANT_JOINED), event("ev3", EventType.EXPENSE_ADDED))
        )

        val since = repo.loadEventsSince("t1", "ev1")
        assertEquals(listOf("ev2", "ev3"), since.map { it.id })
        assertEquals(EventType.EXPENSE_ADDED, since[1].type)
        assertEquals(3, repo.loadEventsSince("t1", null).size)
    }
}