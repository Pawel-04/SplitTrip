package pl.pawelwoloszyn.splittrip.ui

import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.invite.InviteViewModel
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel

/** Ekran wyjazdu i ekran zaproszenia. */
@OptIn(ExperimentalCoroutinesApi::class)
class TripScreensViewModelTest {

    private val day = LocalDate.of(2026, 7, 1)
    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val service = TripService(FakeTripRepository(), noTransaction, identity.deviceId)
    private lateinit var trip: Trip
    private lateinit var invite: InviteViewModel

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        trip = service.createTrip("Mazury", "PLN", day, "Ania")
        identity.setParticipantIn(trip.id, trip.participants[0].id)
        invite = InviteViewModel(trip.id, service)
        invite.load()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun dodana_osoba_jest_na_liscie_a_pole_sie_czysci() {
        invite.onNameChange(" Bartek ")
        invite.addPerson()
        assertEquals(listOf("Ania", "Bartek"), invite.state.value.participants.map { it.displayName })
        assertEquals("", invite.state.value.newName)
    }

    @Test
    fun powtorzona_nazwa_jest_odrzucona() {
        invite.onNameChange("ania")
        invite.addPerson()
        assertEquals("Taka osoba już jest na liście", invite.state.value.nameError)
        assertEquals(1, invite.state.value.participants.size)
    }

    @Test
    fun ekran_wyjazdu_pokazuje_sume_i_salda_bez_usunietych_wydatkow() = runBlocking {
        val ania = trip.participants[0]
        val bartek = service.joinTrip(trip.inviteCode, "Bartek")
        val everyone = listOf(ania.id, bartek.id)
        service.addExpense(trip.id, "Obiad", 10000, ania.id, day) { it.splitEqually(everyone) }
        val mistake = service.addExpense(trip.id, "Pomyłka", 5000, bartek.id, day) { it.splitEqually(everyone) }
        service.deleteExpense(trip.id, mistake.id)

        val viewModel = TripViewModel(trip.id, service, SettlementPlanner(), identity)
        viewModel.load()

        val state = viewModel.state.value
        assertEquals(10000L, state.totalCents)
        assertEquals(listOf("Obiad"), state.expenses.map { it.description })
        assertEquals(listOf(5000L, -5000L), state.balances.map { it.cents })
        assertEquals(listOf(true, false), state.balances.map { it.isMe })
    }
}
