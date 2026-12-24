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
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.parseMoney
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.ui.expense.ExpenseViewModel
import pl.pawelwoloszyn.splittrip.ui.expense.SplitMode
import pl.pawelwoloszyn.splittrip.ui.trip.FilterMode
import pl.pawelwoloszyn.splittrip.ui.trip.TripViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModelTest {

    private val day = LocalDate.of(2026, 7, 1)
    private val identity = FakeUserIdentity()
    private val noTransaction = object : TransactionRunner {
        override suspend fun run(block: suspend () -> Unit) = block()
    }
    private val service = TripService(FakeTripRepository(), noTransaction, identity.deviceId)
    private lateinit var trip: Trip
    private lateinit var ania: Participant
    private lateinit var bartek: Participant
    private lateinit var celina: Participant

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        trip = service.createTrip("Mazury", "PLN", day, "Ania")
        ania = trip.participants[0]
        bartek = service.joinTrip(trip.inviteCode, "Bartek")
        celina = service.joinTrip(trip.inviteCode, "Celina")
        identity.setParticipantIn(trip.id, ania.id)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun form(expenseId: String? = null) = ExpenseViewModel(trip.id, expenseId, service, identity)

    private suspend fun expenses(): List<Expense> = service.getTrip(trip.id)!!.expenses

    @Test
    fun nowy_wydatek_domyslnie_place_ja_i_dzielimy_rowno_fr04() = runBlocking {
        val form = form()
        form.onDescriptionChange("Kolacja")
        form.onAmountChange("100")
        assertEquals(listOf(3334L, 3333L, 3333L), form.state.value.form.preview().values.toList())
        form.save()

        val saved = expenses().single()
        assertTrue(form.state.value.done)
        assertEquals(ania.id, saved.payerId)
        assertEquals(listOf(3334L, 3333L, 3333L), saved.shares.map { it.amountCents })
    }

    @Test
    fun bledne_dane_daja_komunikaty_i_nic_nie_zapisuja() = runBlocking {
        val form = form()
        form.onAmountChange("0")
        form.save()
        assertEquals("Podaj opis", form.state.value.descriptionError)
        assertEquals("Podaj kwotę większą od zera, np. 120,50", form.state.value.amountError)

        form.onDescriptionChange("Kolacja")
        form.onAmountChange("50")
        trip.participants.forEach { form.onPersonToggle(it.id) }
        listOf(bartek, celina).forEach { form.onPersonToggle(it.id) }
        form.save()
        assertEquals("Wybierz co najmniej jedną osobę", form.state.value.splitError)
        assertTrue(expenses().isEmpty())
    }

    @Test
    fun podzial_kwotami_wymaga_zgodnej_sumy_fr05() = runBlocking {
        val form = form()
        form.onDescriptionChange("Paliwo")
        form.onAmountChange("90,00")
        form.onModeChange(SplitMode.AMOUNTS)
        form.onPersonAmountChange(ania.id, "50")
        form.onPersonAmountChange(bartek.id, "30,50")
        form.save()
        assertEquals("Zostało do rozdzielenia 9,50 zł", form.state.value.splitError)

        form.onPersonAmountChange(celina.id, "9.5")
        form.save()
        assertEquals(listOf(5000L, 3050L, 950L), expenses().single().shares.map { it.amountCents })
    }

    @Test
    fun podzial_udzialami_2_1_1_fr05() = runBlocking {
        val form = form()
        form.onDescriptionChange("Nocleg")
        form.onAmountChange("400")
        form.onModeChange(SplitMode.WEIGHTS)
        form.onWeightChange(ania.id, 2)
        form.save()
        assertEquals(listOf(20000L, 10000L, 10000L), expenses().single().shares.map { it.amountCents })
    }

    @Test
    fun edycja_wczytuje_wydatek_i_podmienia_go_fr06() = runBlocking {
        val all = listOf(ania.id, bartek.id, celina.id)
        val old = service.addExpense(trip.id, "Obiad", 9000, bartek.id, day) { it.splitEqually(all) }

        val form = form(old.id)
        assertEquals("90,00", form.state.value.form.amountText)
        assertEquals(SplitMode.EQUAL, form.state.value.form.mode)
        assertFalse(form.state.value.changed)
        form.onAmountChange("60")
        form.save()

        val saved = expenses().single()
        assertEquals(old.id, saved.id)
        assertEquals(6000L, saved.amountCents)
        assertEquals(bartek.id, saved.payerId)
    }

    @Test
    fun edycja_nierownego_podzialu_otwiera_sie_z_kwotami() = runBlocking {
        val old = service.addExpense(trip.id, "Bilety", 9000, ania.id, day) {
            it.splitByWeights(mapOf(ania.id to 2, bartek.id to 1))
        }
        val state = form(old.id).state.value.form
        assertEquals(SplitMode.AMOUNTS, state.mode)
        assertEquals(listOf("60,00", "30,00", ""), state.people.map { it.amountText })
        assertEquals(listOf(true, true, false), state.people.map { it.selected })
        assertEquals(0L, state.leftCents)
    }

    @Test
    fun usuniecie_i_zamkniety_wyjazd() = runBlocking {
        val all = listOf(ania.id, bartek.id)
        val first = service.addExpense(trip.id, "Obiad", 9000, ania.id, day) { it.splitEqually(all) }
        val second = service.addExpense(trip.id, "Lody", 2000, ania.id, day) { it.splitEqually(all) }
        form(first.id).delete()
        assertEquals(listOf(true, false), expenses().map { it.deleted })

        val form = form(second.id)
        service.closeTrip(trip.id, ania.id)
        form.delete()
        assertEquals("Wyjazd jest zamknięty", form.state.value.splitError)
        assertFalse(form.state.value.done)
    }

    @Test
    fun filtr_po_platniku_i_uczestniku_fr08() = runBlocking {
        service.addExpense(trip.id, "Obiad", 9000, ania.id, day) { it.splitEqually(listOf(ania.id, bartek.id)) }
        service.addExpense(trip.id, "Lody", 2000, bartek.id, day) { it.splitEqually(listOf(ania.id)) }
        val screen = TripViewModel(trip.id, service, SettlementPlanner(), identity)
        screen.load()

        screen.onFilterPerson(bartek.id)
        assertEquals(listOf("Lody"), screen.state.value.visibleExpenses.map { it.description })
        screen.onFilterMode(FilterMode.PARTICIPANT)
        assertEquals(listOf("Obiad"), screen.state.value.visibleExpenses.map { it.description })
        screen.onFilterPerson(null)
        assertEquals(2, screen.state.value.visibleExpenses.size)
    }

    @Test
    fun odczyt_wpisanej_kwoty() {
        assertEquals(12000L, parseMoney("120"))
        assertEquals(1250L, parseMoney(" 12,5 "))
        assertEquals(5L, parseMoney("0.05"))
        listOf("", "abc", "-5", "1,234", "12,", "1 000").forEach { assertNull(it, parseMoney(it)) }
    }
}
