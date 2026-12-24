package pl.pawelwoloszyn.splittrip.logic

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.ExpensePayload
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.TripStatus

class TripServiceTest {

    private val day = LocalDate.of(2026, 7, 1)
    private lateinit var repo: FakeTripRepository
    private lateinit var service: TripService
    private lateinit var trip: Trip
    private lateinit var ania: Participant
    private lateinit var bartek: Participant

    /** W testach "transakcja" po prostu wykonuje blok; prawdziwą daje Room. */
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }

    @Before
    fun setUp() = runBlocking {
        repo = FakeTripRepository()
        var nextId = 0
        service = TripService(
            repository = repo,
            transaction = noTransaction,
            deviceId = "telefon-ani",
            newId = { "id${++nextId}" },
            clock = { 1_750_000_000_000 }
        )
        trip = service.createTrip("Mazury", "PLN", day, "Ania")
        ania = trip.participants[0]
        bartek = service.joinTrip(trip.inviteCode, "Bartek")
    }

    private suspend fun events() = repo.loadEventsSince(trip.id, null)

    private suspend fun obiad() =
        service.addExpense(trip.id, "Obiad", 10000, ania.id, day) {
            it.splitEqually(listOf(ania.id, bartek.id))
        }

    @Test
    fun zalozenie_i_dolaczenie_zapisuja_wyjazd_i_trzy_zdarzenia() = runBlocking {
        val saved = repo.loadTrip(trip.id)!!
        assertEquals(listOf("Ania", "Bartek"), saved.participants.map { it.displayName })
        assertTrue(saved.participants[0].isOrganizer)
        assertEquals(
            listOf(EventType.TRIP_CREATED, EventType.PARTICIPANT_JOINED, EventType.PARTICIPANT_JOINED),
            events().map { it.type }
        )
        assertTrue(events().all { it.deviceId == "telefon-ani" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun zly_kod_zaproszenia_jest_odrzucony(): Unit = runBlocking {
        service.joinTrip("SPLIT-XXXX", "Celina")
    }

    @Test
    fun dodanie_wydatku_zapisuje_go_ze_zdarzeniem_json() = runBlocking {
        val expense = obiad()

        assertEquals(listOf(expense.id), repo.loadTrip(trip.id)!!.expenses.map { it.id })
        val last = events().last()
        assertEquals(EventType.EXPENSE_ADDED, last.type)
        val payload = EventJson.decodeFromString<ExpensePayload>(last.payload)
        assertEquals(10000L, payload.amountCents)
        assertEquals(listOf(5000L, 5000L), payload.shares.map { it.amountCents })
    }

    @Test
    fun edycja_zmienia_salda_fr06() = runBlocking {
        val expense = obiad()
        service.editExpense(trip.id, expense.id, "Kolacja", 6000, ania.id, day) {
            it.splitEqually(listOf(ania.id, bartek.id))
        }

        val saved = repo.loadTrip(trip.id)!!
        assertEquals("Kolacja", saved.expenses.single().description)
        assertEquals(-3000L, SettlementPlanner().calculateBalances(saved)[bartek.id])
        assertEquals(EventType.EXPENSE_EDITED, events().last().type)
    }

    @Test
    fun nieudana_edycja_nic_nie_zapisuje() = runBlocking {
        val expense = obiad()
        val eventsBefore = events().size

        val error = runCatching {
            service.editExpense(trip.id, expense.id, "Kolacja", 6000, ania.id, day) {
                it.splitByAmounts(mapOf(ania.id to 1000L)) // suma 10 zł zamiast 60 zł
            }
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertEquals(10000L, repo.loadTrip(trip.id)!!.expenses.single().amountCents)
        assertEquals(eventsBefore, events().size)
    }

    @Test
    fun usuniety_wydatek_nie_wplywa_na_salda_fr07() = runBlocking {
        val expense = obiad()
        service.deleteExpense(trip.id, expense.id)

        val saved = repo.loadTrip(trip.id)!!
        assertTrue(saved.expenses.single().deleted)
        assertTrue(SettlementPlanner().calculateBalances(saved).values.all { it == 0L })
        assertEquals(EventType.EXPENSE_DELETED, events().last().type)
    }

    @Test
    fun splata_zmienia_salda_fr11() = runBlocking {
        obiad()
        service.registerPayment(trip.id, bartek.id, ania.id, 5000, day)

        val saved = repo.loadTrip(trip.id)!!
        assertTrue(SettlementPlanner().calculateBalances(saved).values.all { it == 0L })
        assertEquals(EventType.PAYMENT_ADDED, events().last().type)
    }

    @Test
    fun po_zamknieciu_wydatki_sa_zablokowane_a_splaty_nie_fr13() = runBlocking {
        obiad()
        service.closeTrip(trip.id, ania.id)
        assertEquals(TripStatus.CLOSED, repo.loadTrip(trip.id)!!.status)
        assertEquals(EventType.TRIP_CLOSED, events().last().type)

        val error = runCatching { obiad() }.exceptionOrNull()
        assertTrue(error is IllegalStateException)

        service.registerPayment(trip.id, bartek.id, ania.id, 5000, day)
        assertEquals(1, repo.loadTrip(trip.id)!!.payments.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zamknac_moze_tylko_organizator(): Unit = runBlocking {
        service.closeTrip(trip.id, bartek.id)
    }
}