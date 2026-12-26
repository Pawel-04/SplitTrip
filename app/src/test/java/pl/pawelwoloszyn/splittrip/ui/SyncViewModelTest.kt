package pl.pawelwoloszyn.splittrip.ui

import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
import pl.pawelwoloszyn.splittrip.domain.SyncTimes
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.FakeOnlineSync
import pl.pawelwoloszyn.splittrip.sync.FakePhoneFinder
import pl.pawelwoloszyn.splittrip.sync.PhoneFinder
import pl.pawelwoloszyn.splittrip.sync.PhoneLink
import pl.pawelwoloszyn.splittrip.sync.SyncService
import pl.pawelwoloszyn.splittrip.ui.sync.SyncStep
import pl.pawelwoloszyn.splittrip.ui.sync.SyncViewModel

class FakeSyncTimes : SyncTimes {
    private val times = mutableMapOf<String, Long>()
    override fun lastSync(tripId: String) = times[tripId]
    override fun setLastSync(tripId: String, time: Long) {
        times[tripId] = time
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {

    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val repo = FakeTripRepository()
    private val service = TripService(repo, noTransaction, "ja")
    private val sync = SyncService(repo, service)
    private val otherRepo = FakeTripRepository()
    private val otherService = TripService(otherRepo, noTransaction, "drugi")
    private val finder = FakePhoneFinder(SyncService(otherRepo, otherService))
    private val online = FakeOnlineSync(isOnline = false)
    private val times = FakeSyncTimes()
    private lateinit var trip: Trip

    @Before
    fun setUp(): Unit = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        trip = service.createTrip("Mazury", "PLN", LocalDate.of(2026, 7, 1), "Ania")
        otherService.applyEvents(trip.id, repo.loadEventsSince(trip.id, null))
        Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun screen(phoneFinder: PhoneFinder = finder) =
        SyncViewModel(trip.id, service, sync, phoneFinder, online, times, clock = { 123 })

    @Test
    fun udana_synchronizacja_pokazuje_liczbe_zmian_i_godzine() = runBlocking {
        otherService.joinTrip(trip.inviteCode, "Bartek")
        service.joinTrip(trip.inviteCode, "Celina")
        val screen = screen()
        assertNull(screen.state.value.lastSync)

        screen.onPermission(true)

        assertEquals(SyncStep.Finished(received = 1, sent = 1), screen.state.value.step)
        assertEquals(123L, screen.state.value.lastSync)
        assertEquals(3, service.getTrip(trip.id)!!.participants.size)
    }

    @Test
    fun brak_telefonu_i_brak_zgody_nie_zapisuja_godziny() {
        finder.host = null
        val screen = screen()
        screen.onPermission(true)
        assertEquals(SyncStep.Error("Nie znaleziono telefonu"), screen.state.value.step)

        screen.onPermission(false)
        assertTrue((screen.state.value.step as SyncStep.Error).permissionDenied)
        assertNull(times.lastSync(trip.id))
    }

    @Test
    fun z_internetem_nie_szuka_telefonu_a_bez_niego_pyta_o_zgody() = runBlocking {
        val screen = screen()
        screen.synchronize()
        assertTrue(screen.state.value.askPermission)
        screen.onPermission(false)

        online.online = true
        screen.synchronize()
        assertFalse(screen.state.value.askPermission)
        assertEquals(SyncStep.Finished(received = 0, sent = 2, online = true), screen.state.value.step)
        assertEquals(123L, screen.state.value.lastSync)
    }

    @Test
    fun blad_internetu_nie_zapisuje_godziny() {
        online.online = true
        online.broken = true
        val screen = screen()
        screen.synchronize()
        assertEquals(SyncStep.Error("Połączenie zostało przerwane. Spróbuj ponownie"), screen.state.value.step)
        assertNull(screen.state.value.lastSync)
    }

    @Test
    fun szukanie_mozna_przerwac() {
        val endless = object : PhoneFinder {
            override suspend fun <T> withPhone(tripId: String?, talk: suspend (PhoneLink) -> T): T =
                awaitCancellation()

            override suspend fun <T> waitForPhone(tripId: String, talk: suspend (PhoneLink) -> T): T =
                awaitCancellation()
        }
        val screen = screen(endless)
        screen.onPermission(true)
        assertEquals(SyncStep.Searching, screen.state.value.step)

        screen.stop()
        assertEquals(SyncStep.Ready, screen.state.value.step)
    }
}
