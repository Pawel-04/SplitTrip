package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseTest {

    private fun expense(amountCents: Long) =
        Expense("e1", "Obiad", amountCents, "p1", LocalDate.of(2026, 7, 1))

    @Test
    fun podzial_rowny_100zl_na_3() {
        val shares = expense(10000).splitEqually(listOf("p1", "p2", "p3"))
        assertEquals(
            listOf(Share("p1", 3334), Share("p2", 3333), Share("p3", 3333)),
            shares
        )
    }

    @Test
    fun podzial_kwotami() {
        val shares = expense(10000).splitByAmounts(mapOf("p1" to 7000L, "p2" to 3000L))
        assertEquals(listOf(Share("p1", 7000), Share("p2", 3000)), shares)
    }

    @Test(expected = IllegalArgumentException::class)
    fun podzial_kwotami_ze_zla_suma_rzuca_wyjatek() {
        expense(10000).splitByAmounts(mapOf("p1" to 7000L, "p2" to 2000L))
    }

    @Test
    fun podzial_wagami_2_1_1() {
        val shares = expense(10000).splitByWeights(mapOf("p1" to 2, "p2" to 1, "p3" to 1))
        assertEquals(
            listOf(Share("p1", 5000), Share("p2", 2500), Share("p3", 2500)),
            shares
        )
    }

    @Test
    fun podzial_wagami_z_reszta_sumuje_sie_do_kwoty() {
        val shares = expense(10001).splitByWeights(mapOf("p1" to 2, "p2" to 1))
        assertEquals(listOf(Share("p1", 6668), Share("p2", 3333)), shares)
        assertEquals(10001L, shares.sumOf { it.amountCents })
    }

    @Test
    fun edycja_zmienia_kwote_i_kasuje_podzial() {
        val e = expense(10000)
        e.splitEqually(listOf("p1", "p2"))
        e.edit("Kolacja", 5000)
        assertEquals("Kolacja", e.description)
        assertEquals(5000L, e.amountCents)
        assertTrue(e.shares.isEmpty())
    }

    @Test
    fun usuniecie_oznacza_wydatek() {
        val e = expense(10000)
        e.markDeleted()
        assertTrue(e.deleted)
    }
}