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
import pl.pawelwoloszyn.splittrip.domain.Payment
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()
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
        trip.addPayment(Payment("pay1", bartek.id, ania.id, 2000, LocalDate.of(2026, 7, 4)))
        return trip
    }

    private fun event(id: String) =
        LogEvent(id, "telefon-ani", 1_750_000_000_000, EventType.EXPENSE_ADDED, "{}").toEntity("t1")

    @Test
    fun zapisany_wyjazd_wczytuje_sie_z_bazy() = runBlocking {
        val trip = sampleTrip()
        db.tripDao().saveTripRows(trip.toRows())

        val loaded = db.tripDao().loadTripRows("t1")!!.toDomain()

        assertEquals(trip.inviteCode, loaded.inviteCode)
        assertEquals(trip.participants, loaded.participants)
        assertEquals(trip.expenses.map { it.shares }, loaded.expenses.map { it.shares })
        assertEquals(trip.payments, loaded.payments)
        assertEquals(
            SettlementPlanner().calculateBalances(trip),
            SettlementPlanner().calculateBalances(loaded)
        )
    }

    @Test
    fun nieistniejacy_wyjazd_zwraca_null() = runBlocking {
        assertNull(db.tripDao().loadTripRows("brak"))
    }

    @Test
    fun ponowny_zapis_wyjazdu_nie_kasuje_dziennika() = runBlocking {
        val trip = sampleTrip()
        db.tripDao().saveTripRows(trip.toRows())
        db.logEventDao().insert(listOf(event("ev1")))

        trip.generateInviteCode()
        db.tripDao().saveTripRows(trip.toRows())

        assertEquals(1, db.logEventDao().findAfter("t1", null).size)
        assertEquals(trip.inviteCode, db.tripDao().findTrip("t1")!!.inviteCode)
    }

    @Test
    fun zdarzenia_po_ostatnio_wyslanym() = runBlocking {
        db.tripDao().saveTripRows(sampleTrip().toRows())
        db.logEventDao().insert(listOf(event("ev1"), event("ev2"), event("ev3")))

        assertEquals(listOf("ev2", "ev3"), db.logEventDao().findAfter("t1", "ev1").map { it.eventId })
        assertEquals(3, db.logEventDao().findAfter("t1", null).size)
    }

    @Test
    fun to_samo_zdarzenie_drugi_raz_jest_pomijane() = runBlocking {
        db.tripDao().saveTripRows(sampleTrip().toRows())
        db.logEventDao().insert(listOf(event("ev1")))
        db.logEventDao().insert(listOf(event("ev1")))

        assertEquals(1, db.logEventDao().findAfter("t1", null).size)
    }
}