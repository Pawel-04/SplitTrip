package pl.pawelwoloszyn.splittrip.logic

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.domain.Payment
import pl.pawelwoloszyn.splittrip.domain.Trip
import org.junit.Assert.assertTrue

class SettlementPlannerTest {

    private val planner = SettlementPlanner()
    private val day = LocalDate.of(2026, 7, 1)
    private lateinit var trip: Trip
    private lateinit var a: Participant
    private lateinit var b: Participant
    private lateinit var c: Participant

    @Before
    fun setUp() {
        trip = Trip("t1", "Mazury", "PLN", day)
        a = trip.join("Ania")
        b = trip.join("Bartek")
        c = trip.join("Celina")
    }

    private fun everyonePays(id: String, payer: Participant, cents: Long): Expense =
        Expense(id, "Wydatek $id", cents, payer.id, day).apply {
            splitEqually(listOf(a.id, b.id, c.id))
        }

    @Test
    fun fr09_a_placi_90zl_za_troje() {
        trip.addExpense(everyonePays("e1", a, 9000))
        val balances = planner.calculateBalances(trip)
        assertEquals(6000L, balances[a.id])
        assertEquals(-3000L, balances[b.id])
        assertEquals(-3000L, balances[c.id])
    }

    @Test
    fun suma_sald_zawsze_zero() {
        trip.addExpense(everyonePays("e1", a, 10000))
        trip.addExpense(everyonePays("e2", b, 3337))
        assertEquals(0L, planner.calculateBalances(trip).values.sum())
    }

    @Test
    fun fr11_splata_b_dla_a_zmienia_salda() {
        trip.addExpense(everyonePays("e1", a, 9000))
        trip.addPayment(Payment("p1", b.id, a.id, 3000, day))
        val balances = planner.calculateBalances(trip)
        assertEquals(3000L, balances[a.id])
        assertEquals(0L, balances[b.id])
        assertEquals(-3000L, balances[c.id])
    }

    @Test
    fun usuniety_wydatek_jest_pomijany() {
        val e = everyonePays("e1", a, 9000)
        trip.addExpense(e)
        e.markDeleted()
        assertEquals(0L, planner.calculateBalances(trip)[a.id])
    }

    @Test
    fun uczestnik_bez_wydatkow_ma_saldo_zero() {
        assertEquals(mapOf(a.id to 0L, b.id to 0L, c.id to 0L), planner.calculateBalances(trip))
    }

    @Test(expected = IllegalStateException::class)
    fun wydatek_bez_podzialu_po_edycji_rzuca_wyjatek() {
        val e = everyonePays("e1", a, 9000)
        trip.addExpense(e)
        e.edit("Kolacja", 5000)
        planner.calculateBalances(trip)
    }

    @Test
    fun plan_dla_przykladu_z_fr09() {
        val plan = planner.planTransfers(mapOf("A" to 6000L, "B" to -3000L, "C" to -3000L))
        assertEquals(listOf(Transfer("B", "A", 3000), Transfer("C", "A", 3000)), plan)
    }

    @Test
    fun plan_dla_pieciu_osob_ma_najwyzej_n_minus_1_przelewow() {
        val balances = mapOf("A" to 5000L, "B" to 1000L, "C" to -2500L, "D" to -2500L, "E" to -1000L)
        val plan = planner.planTransfers(balances)
        assertEquals(
            listOf(Transfer("C", "A", 2500), Transfer("D", "A", 2500), Transfer("E", "B", 1000)),
            plan
        )
        assertTrue(plan.size <= balances.size - 1)
    }

    @Test
    fun wszyscy_rozliczeni_daje_pusty_plan() {
        assertTrue(planner.planTransfers(mapOf("A" to 0L, "B" to 0L)).isEmpty())
    }

    @Test(expected = IllegalStateException::class)
    fun niezerowa_suma_sald_rzuca_wyjatek() {
        planner.planTransfers(mapOf("A" to 100L, "B" to -99L))
    }

    @Test
    fun po_wykonaniu_planu_wszystkie_salda_sa_zerowe() {
        trip.addExpense(everyonePays("e1", a, 10000))
        trip.addExpense(everyonePays("e2", b, 3337))
        val plan = planner.planTransfers(planner.calculateBalances(trip))

        plan.forEachIndexed { index, t ->
            trip.addPayment(Payment("pay$index", t.payerId, t.recipientId, t.amountCents, day))
        }

        assertTrue(planner.calculateBalances(trip).values.all { it == 0L })
    }

    @Test
    fun podsumowanie_do_udostepnienia_fr12() {
        val plan = listOf(Transfer(b.id, a.id, 3000), Transfer(c.id, a.id, 3000))
        assertEquals(
            "Rozliczenie wyjazdu: Mazury\nBartek → Ania: 30,00 zł\nCelina → Ania: 30,00 zł",
            planner.formatSummary(trip, plan)
        )
    }

    @Test
    fun podsumowanie_gdy_wszyscy_rozliczeni() {
        assertEquals(
            "Rozliczenie wyjazdu: Mazury\nWszyscy są rozliczeni.",
            planner.formatSummary(trip, emptyList())
        )
    }
}