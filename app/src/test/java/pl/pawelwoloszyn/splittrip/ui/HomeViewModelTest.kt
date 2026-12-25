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
import pl.pawelwoloszyn.splittrip.ui.common.MoneyUi
import pl.pawelwoloszyn.splittrip.ui.home.HomeViewModel
import pl.pawelwoloszyn.splittrip.ui.settlements.SettlementsViewModel
import pl.pawelwoloszyn.splittrip.ui.trips.TripsFilter
import pl.pawelwoloszyn.splittrip.ui.trips.TripsViewModel

/** Ekrany główne: Start, Rozliczenia i Moje wyjazdy. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val day = LocalDate.of(2026, 7, 1)
    private val identity = FakeUserIdentity()
    private val planner = SettlementPlanner()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private var time = 0L
    private val service =
        TripService(FakeTripRepository(), noTransaction, identity.deviceId, clock = { ++time })

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        identity.displayName = "Paweł"
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Wyjazd dwóch osób z jednym wydatkiem po połowie: płacę ja albo Ola. */
    private suspend fun trip(name: String, currency: String, cents: Long, iPay: Boolean): Trip {
        val trip = service.createTrip(name, currency, day, "Paweł")
        val me = trip.participants[0]
        val ola = service.joinTrip(trip.inviteCode, "Ola")
        identity.setParticipantIn(trip.id, me.id)
        service.addExpense(trip.id, "Obiad", cents, if (iPay) me.id else ola.id, day) {
            it.splitEqually(listOf(me.id, ola.id))
        }
        return trip
    }

    @Test
    fun start_sumuje_dlugi_osobno_dla_kazdej_waluty() = runBlocking {
        trip("Tatry", "PLN", 10000, iPay = true)
        trip("Mazury", "PLN", 6000, iPay = true)
        trip("Bieszczady", "PLN", 4000, iPay = false)
        trip("Włochy", "EUR", 2000, iPay = false)

        val home = HomeViewModel(service, planner, identity)
        home.load()
        val state = home.state.value
        assertEquals("Paweł", state.userName)
        assertEquals(listOf(MoneyUi(8000, "PLN")), state.toReceive)
        assertEquals(setOf(MoneyUi(-2000, "PLN"), MoneyUi(-1000, "EUR")), state.owed.toSet())
        assertEquals(3, state.activeTrips.size)
    }

    @Test
    fun ostatnie_aktywnosci_sa_od_najnowszej() = runBlocking {
        val trip = trip("Tatry", "PLN", 10000, iPay = true)
        val (me, ola) = trip.participants[0] to service.getTrip(trip.id)!!.participants[1]
        service.registerPayment(trip.id, ola.id, me.id, 5000, day)
        service.closeTrip(trip.id, me.id)

        val home = HomeViewModel(service, planner, identity)
        home.load()
        assertEquals(
            listOf("Zamknięto wyjazd", "Spłata: Ola → Paweł", "Nowy wydatek: Obiad", "Nowa osoba: Ola", "Nowa osoba: Paweł"),
            home.state.value.activity.map { it.title }
        )
        assertEquals("50,00 zł", home.state.value.activity[1].amount)
    }

    @Test
    fun rozliczenia_zbieraja_moje_przelewy_z_wielu_wyjazdow() = runBlocking {
        trip("Tatry", "PLN", 10000, iPay = true)
        trip("Mazury", "PLN", 4000, iPay = false)

        val screen = SettlementsViewModel(service, planner, identity)
        screen.load()
        assertEquals(listOf("Mazury" to 2000L), screen.state.value.toPay.map { it.tripName to it.amountCents })
        assertEquals(listOf("Tatry" to 5000L), screen.state.value.toReceive.map { it.tripName to it.amountCents })
    }

    @Test
    fun lista_wyjazdow_filtr_i_wyszukiwanie() = runBlocking {
        trip("Tatry", "PLN", 10000, iPay = true)
        val closed = trip("Mazury", "PLN", 4000, iPay = false)
        service.closeTrip(closed.id, closed.participants[0].id)

        val screen = TripsViewModel(service, planner, identity)
        screen.load()
        fun names() = screen.state.value.visibleTrips.map { it.name }
        assertEquals(listOf("Tatry"), names())
        screen.onFilterChange(TripsFilter.CLOSED)
        assertEquals(listOf("Mazury"), names())
        screen.onFilterChange(TripsFilter.ALL)
        screen.onQueryChange(" tat")
        assertEquals(listOf("Tatry"), names())
    }
}
