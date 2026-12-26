package pl.pawelwoloszyn.splittrip.logic

import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.data.toRows
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

/** Scalanie zmian z dwóch telefonów (FR-15, NFR-02), bez prawdziwego połączenia. */
class TripSyncTest {

    /** Jeden telefon: własna baza, własny dziennik i własny zegar. */
    private class Phone(name: String) {
        var now = 1_000L
        private var nextId = 0
        val repo = FakeTripRepository()
        val service = TripService(
            repository = repo,
            transaction = object : TransactionRunner {
                override suspend fun run(block: suspend () -> Unit) = block()
            },
            deviceId = name,
            newId = { "$name-${++nextId}" },
            clock = { now }
        )
    }

    private val day = LocalDate.of(2026, 7, 1)
    private val phoneA = Phone("A")
    private val phoneB = Phone("B")
    private lateinit var tripId: String
    private lateinit var ania: String
    private lateinit var bartek: String

    @Before
    fun setUp() = runBlocking {
        val trip = phoneA.service.createTrip("Mazury", "PLN", day, "Ania")
        tripId = trip.id
        ania = trip.participants[0].id
        sync()
        bartek = phoneB.service.joinTrip(trip.inviteCode, "Bartek").id
        sync()
    }

    /** Telefony oddają sobie nawzajem wszystkie wpisy. */
    private suspend fun sync() {
        val fromA = phoneA.log()
        val fromB = phoneB.log()
        phoneA.service.applyEvents(tripId, fromB)
        phoneB.service.applyEvents(tripId, fromA)
    }

    private suspend fun Phone.log(): List<LogEvent> = repo.loadEventsSince(tripId, null)
    private suspend fun Phone.trip(): Trip = repo.loadTrip(tripId)!!
    private suspend fun Phone.balances() = SettlementPlanner().calculateBalances(trip())

    private suspend fun Phone.add(description: String, cents: Long, payer: String): Expense =
        service.addExpense(tripId, description, cents, payer, day) {
            it.splitEqually(listOf(ania, bartek))
        }

    private suspend fun Phone.edit(id: String, description: String, cents: Long) =
        service.editExpense(tripId, id, description, cents, ania, day) {
            it.splitEqually(listOf(ania, bartek))
        }

    private suspend fun assertSameTrip() =
        assertEquals(phoneA.trip().toRows(), phoneB.trip().toRows())

    @Test
    fun nowy_telefon_dostaje_caly_wyjazd() = runBlocking {
        assertEquals(listOf("Ania", "Bartek"), phoneB.trip().participants.map { it.displayName })
        assertEquals(phoneA.trip().inviteCode, phoneB.trip().inviteCode)
        assertSameTrip()
    }

    @Test
    fun wydatki_dodane_offline_sa_na_obu_telefonach_fr15() = runBlocking {
        phoneA.add("Paliwo", 10000, ania)
        phoneB.add("Obiad", 6000, bartek)
        sync()

        assertEquals(2, phoneA.trip().expenses.size)
        assertEquals(mapOf(ania to 2000L, bartek to -2000L), phoneA.balances())
        assertSameTrip()
    }

    @Test
    fun ponowna_synchronizacja_niczego_nie_duplikuje() = runBlocking {
        phoneA.add("Paliwo", 10000, ania)
        sync()

        assertEquals(emptyList<LogEvent>(), phoneB.service.applyEvents(tripId, phoneA.log()))
        assertEquals(1, phoneB.trip().expenses.size)
        assertEquals(phoneA.log().size, phoneB.log().size)
    }

    @Test
    fun z_dwoch_edycji_wygrywa_pozniejsza() = runBlocking {
        val id = phoneA.add("Paliwo", 10000, ania).id
        sync()
        phoneA.now = 5_000
        phoneB.now = 4_000
        phoneA.edit(id, "Paliwo i winiety", 12000)
        phoneB.edit(id, "Benzyna", 9000)
        sync()

        assertEquals("Paliwo i winiety", phoneB.trip().expenses.single().description)
        assertEquals(2, phoneA.log().count { it.type.name == "EXPENSE_EDITED" }) // obie zostają w historii
        assertSameTrip()
    }

    @Test
    fun usuniecie_wygrywa_z_pozniejsza_edycja() = runBlocking {
        val id = phoneA.add("Paliwo", 10000, ania).id
        sync()
        phoneA.now = 4_000
        phoneB.now = 5_000
        phoneA.service.deleteExpense(tripId, id)
        phoneB.edit(id, "Benzyna", 9000)
        sync()

        assertTrue(phoneB.trip().expenses.single().deleted)
        assertTrue(phoneB.balances().values.all { it == 0L })
        assertSameTrip()
    }

    @Test
    fun ten_sam_wydatek_mozna_usunac_na_obu_telefonach() = runBlocking {
        val id = phoneA.add("Paliwo", 10000, ania).id
        sync()
        phoneA.service.deleteExpense(tripId, id)
        phoneB.service.deleteExpense(tripId, id)
        sync()

        assertTrue(phoneA.trip().expenses.single().deleted)
        assertSameTrip()
    }

    @Test
    fun wydatek_dodany_offline_nie_ginie_gdy_wyjazd_zamknieto() = runBlocking {
        phoneA.service.closeTrip(tripId, ania)
        phoneB.add("Obiad", 6000, bartek)
        sync()

        assertTrue(phoneB.trip().isClosed())
        assertEquals(1, phoneA.trip().expenses.size)
        assertSameTrip()
    }

    @Test
    fun spozniony_zegar_nie_cofa_nowszej_edycji() = runBlocking {
        phoneA.now = 9_000
        val id = phoneA.add("Paliwo", 10000, ania).id
        phoneA.edit(id, "Benzyna", 9000)
        sync()
        phoneB.now = 10 // Bartek widzi edycję Ani i ją poprawia, ale jego zegar się spóźnia
        phoneB.edit(id, "Benzyna i winiety", 12000)
        sync()

        assertEquals("Benzyna i winiety", phoneA.trip().expenses.single().description)
        assertSameTrip()
    }

    @Test
    fun bledny_wpis_nie_zmienia_danych() = runBlocking {
        val before = phoneA.trip().toRows()
        val broken = phoneA.log().first().copy(id = "zly", type = phoneA.log().last().type)

        val result = runCatching { phoneA.service.applyEvents(tripId, listOf(broken)) }

        assertTrue(result.isFailure)
        assertEquals(before, phoneA.trip().toRows())
        assertTrue(phoneA.log().none { it.id == "zly" })
    }

    @Test
    fun nieznany_wyjazd_bez_zalozenia_jest_odrzucony() = runBlocking {
        val phoneC = Phone("C")
        val result = runCatching { phoneC.service.applyEvents(tripId, phoneA.log().drop(1)) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertNull(phoneC.repo.loadTrip(tripId))
    }

    @Test
    fun dowolna_kolejnosc_wpisow_daje_ten_sam_wyjazd_nfr02() = runBlocking {
        val first = phoneA.add("Paliwo", 10001, ania).id
        val second = phoneA.add("Nocleg", 30000, ania).id
        sync()
        phoneA.edit(first, "Benzyna", 9001)
        phoneB.edit(first, "Paliwo do auta", 11000)
        phoneB.service.deleteExpense(tripId, second)
        phoneB.add("Obiad", 6000, bartek)
        phoneB.service.registerPayment(tripId, bartek, ania, 2500, day)
        phoneA.service.closeTrip(tripId, ania)
        sync()
        val expected = phoneA.trip().toRows()

        repeat(200) { seed ->
            val random = Random(seed)
            val phone = Phone("nowy")
            // założenie wyjazdu przychodzi w pierwszej paczce, reszta w dowolnej kolejności i na raty
            val created = phoneA.log().first()
            val rest = phoneA.log().drop(1).shuffled(random)
            val people = rest.filter { it.type.name == "PARTICIPANT_JOINED" }
            phone.service.applyEvents(tripId, people + created)
            phone.service.applyEvents(tripId, rest)
            assertEquals(expected, phone.trip().toRows())
        }
    }
}
