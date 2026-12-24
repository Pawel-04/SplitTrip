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
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel

/** Plan rozliczeń, spłaty i zamykanie wyjazdu.*/
@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModelTest {

    private val day = LocalDate.of(2026, 7, 1)
    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val service = TripService(FakeTripRepository(), noTransaction, identity.deviceId)
    private lateinit var trip: Trip
    private lateinit var screen: TripViewModel
    private val state get() = screen.state.value

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        trip = service.createTrip("Mazury", "PLN", day, "Ania")
        val ania = trip.participants[0]
        val bartek = service.joinTrip(trip.inviteCode, "Bartek")
        service.addExpense(trip.id, "Obiad", 9000, ania.id, day) {
            it.splitEqually(listOf(ania.id, bartek.id))
        }
        identity.setParticipantIn(trip.id, ania.id)
        screen = TripViewModel(trip.id, service, SettlementPlanner(), identity)
        screen.load()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun splata_calosci_zeruje_salda_i_plan_fr11() {
        assertEquals("Rozliczenie wyjazdu: Mazury\nBartek → Ania: 45,00 zł", state.summary)
        screen.onPayClick(state.transfers.single())
        assertEquals("45,00", state.paymentForm?.amountText)
        screen.confirmPayment()

        assertTrue(state.transfers.isEmpty())
        assertTrue(state.balances.all { it.cents == 0L })
        assertEquals(4500L, state.payments.single().amountCents)
        assertEquals("Zapisano spłatę: Bartek → Ania 45,00 zł", state.message)
        assertNull(state.paymentForm)
    }

    @Test
    fun splata_czesci_zmniejsza_przelew_o_te_kwote() {
        screen.onPayClick(state.transfers.single())
        screen.onPaymentAmountChange("30")
        screen.confirmPayment()
        assertEquals(1500L, state.transfers.single().amountCents)
    }

    @Test
    fun za_duza_albo_zerowa_splata_jest_odrzucona() {
        screen.onPayClick(state.transfers.single())
        screen.onPaymentAmountChange("45,01")
        screen.confirmPayment()
        assertEquals("Najwyżej 45,00 zł", state.paymentForm?.error)
        screen.onPaymentAmountChange("0")
        screen.confirmPayment()
        assertEquals("Podaj kwotę większą od zera", state.paymentForm?.error)
        assertTrue(state.payments.isEmpty())
    }

    @Test
    fun organizator_zamyka_wyjazd_a_splaty_dalej_dzialaja_fr13() {
        assertTrue(state.canClose)
        screen.closeTrip()
        assertTrue(state.closed)
        assertFalse(state.canClose)

        screen.onPayClick(state.transfers.single())
        screen.confirmPayment()
        assertEquals(1, state.payments.size)
    }

    @Test
    fun zwykly_uczestnik_nie_moze_zamknac_wyjazdu_fr13() = runBlocking {
        val bartek = service.getTrip(trip.id)!!.participants[1]
        identity.setParticipantIn(trip.id, bartek.id)
        screen.load()
        assertFalse(state.canClose)
        screen.closeTrip()
        assertEquals("Wyjazd może zamknąć tylko organizator", state.message)
        assertFalse(state.closed)
    }
}
