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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.data.FakeTripRepository
import pl.pawelwoloszyn.splittrip.data.TransactionRunner
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.FakeOnlineSync
import pl.pawelwoloszyn.splittrip.sync.FakePhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.sync.SyncTransport
import pl.pawelwoloszyn.splittrip.ui.invite.InviteViewModel
import pl.pawelwoloszyn.splittrip.ui.invite.OnlineInvite
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel

/** Ekran wyjazdu i ekran zaproszenia. */
@OptIn(ExperimentalCoroutinesApi::class)
class TripScreensViewModelTest {

    private val day = LocalDate.of(2026, 7, 1)
    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val repo = FakeTripRepository()
    private val service = TripService(repo, noTransaction, identity.deviceId)
    private val finder = FakePhoneFinder(host = null)
    private val online = FakeOnlineSync(isOnline = false)
    private lateinit var trip: Trip
    private lateinit var invite: InviteViewModel

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        trip = service.createTrip("Mazury", "PLN", day, "Ania")
        identity.setParticipantIn(trip.id, trip.participants[0].id)
        invite = InviteViewModel(trip.id, service, SyncService(repo, service), finder, online, FakeSyncTimes())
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

    /** Telefon osoby, która dołącza kodem: pobiera wyjazd, dopisuje się i odsyła swój wpis. */
    private fun guest(name: String): suspend (SyncTransport) -> Unit = { transport ->
        val guestRepo = FakeTripRepository()
        val guestService = TripService(guestRepo, noTransaction, "telefon-$name")
        val guestSync = SyncService(guestRepo, guestService)
        guestSync.synchronize(trip.inviteCode, transport)
        guestService.joinTrip(trip.inviteCode, name)
        guestSync.synchronize(trip.inviteCode, transport)
    }

    @Test
    fun kolejne_osoby_dolaczaja_gdy_ekran_z_kodem_jest_otwarty() {
        invite.startWaiting()
        assertTrue(invite.state.value.waiting)

        finder.guests.trySend(guest("Bartek"))
        assertEquals("Nowa osoba w wyjeździe: Bartek", invite.state.value.message)
        finder.guests.trySend(guest("Celina"))

        assertEquals(
            listOf("Ania", "Bartek", "Celina"),
            invite.state.value.participants.map { it.displayName }
        )
        assertTrue(invite.state.value.waiting)
        invite.stopWaiting()
        assertFalse(invite.state.value.waiting)
    }

    @Test
    fun otwarty_ekran_wysyla_wyjazd_i_pokazuje_osobe_z_internetu() = runBlocking {
        invite.startOnline()
        assertEquals(OnlineInvite.NO_INTERNET, invite.state.value.online)
        invite.stopOnline()

        online.online = true
        invite.startOnline()
        assertEquals(OnlineInvite.READY, invite.state.value.online)
        assertNull(invite.state.value.message)
        invite.stopOnline()

        guest("Bartek")(online.transport(trip.id))
        invite.startOnline()
        assertEquals("Nowa osoba w wyjeździe: Bartek", invite.state.value.message)
        assertEquals(2, invite.state.value.participants.size)
        invite.stopOnline()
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
