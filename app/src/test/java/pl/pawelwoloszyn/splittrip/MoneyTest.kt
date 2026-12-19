package pl.pawelwoloszyn.splittrip

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.domain.splitEqually

class MoneyTest {

    @Test
    fun split_100zl_na_3_daje_3334_3333_3333() {
        assertEquals(listOf(3334L, 3333L, 3333L), splitEqually(10000, 3))
    }

    @Test
    fun suma_czesci_zawsze_rowna_sie_kwocie() {
        for (count in 1..12) {
            assertEquals(12345L, splitEqually(12345, count).sum())
        }
    }

    @Test
    fun split_bez_reszty_dzieli_po_rowno() {
        assertEquals(listOf(2500L, 2500L, 2500L, 2500L), splitEqually(10000, 4))
    }

    @Test
    fun formatowanie_kwot() {
        assertEquals("100,00 zł", formatMoney(10000))
        assertEquals("0,05 zł", formatMoney(5))
        assertEquals("-399,40 zł", formatMoney(-39940))
    }
}