package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TripTest {

    private val day = LocalDate.of(2026, 7, 1)
    private lateinit var trip: Trip
    private lateinit var ania: Participant
    private lateinit var bartek: Participant

    @Before
    fun setUp() {
        trip = Trip("t1", "Mazury", "PLN", day)
        ania = trip.join("Ania")
        bartek = trip.join("Bartek")
        trip.addExpense(obiad(10000))
    }

    /** Wydatek "e1" zapłacony przez Anię, podzielony po równo na dwoje. */
    private fun obiad(amountCents: Long, description: String = "Obiad") =
        Expense("e1", description, amountCents, ania.id, day).apply {
            splitEqually(listOf(ania.id, bartek.id))
        }

    @Test
    fun edycja_podmienia_wydatek_na_tym_samym_miejscu() {
        trip.addExpense(Expense("e2", "Paliwo", 3000, bartek.id, day).apply {
            splitEqually(listOf(ania.id, bartek.id))
        })

        trip.editExpense(obiad(6000, "Kolacja"))

        assertEquals(listOf("e1", "e2"), trip.expenses.map { it.id })
        assertEquals("Kolacja", trip.expenses[0].description)
        assertEquals(listOf(Share(ania.id, 3000), Share(bartek.id, 3000)), trip.expenses[0].shares)
    }

    @Test
    fun edycja_bez_podzialu_zostawia_stary_wydatek() {
        val before = trip.expenses[0]
        val bezPodzialu = Expense("e1", "Kolacja", 6000, ania.id, day)

        val error = runCatching { trip.editExpense(bezPodzialu) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertSame(before, trip.expenses[0])
        assertEquals(10000L, trip.expenses[0].amountCents)
    }

    @Test(expected = IllegalStateException::class)
    fun edycja_w_zamknietym_wyjezdzie_jest_zablokowana() {
        trip.close()
        trip.editExpense(obiad(6000))
    }

    @Test
    fun usuniecie_oznacza_wydatek_jako_usuniety() {
        val deleted = trip.deleteExpense("e1")
        assertTrue(deleted.deleted)
        assertEquals(1, trip.expenses.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun usunietego_wydatku_nie_mozna_usunac_drugi_raz() {
        trip.deleteExpense("e1")
        trip.deleteExpense("e1")
    }

    @Test(expected = IllegalStateException::class)
    fun usuniecie_w_zamknietym_wyjezdzie_jest_zablokowane() {
        trip.close()
        trip.deleteExpense("e1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun drugi_wydatek_o_tym_samym_id_jest_odrzucony() {
        trip.addExpense(obiad(5000))
    }
}