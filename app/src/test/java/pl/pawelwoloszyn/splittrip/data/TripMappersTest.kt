package pl.pawelwoloszyn.splittrip.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.pawelwoloszyn.splittrip.domain.EventType
import pl.pawelwoloszyn.splittrip.domain.Expense
import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Payment
import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.TripStatus
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner

class TripMappersTest {

    /** Wyjazd z dwoma wydatkami (jeden usunięty), spłatą, zamknięty. */
    private fun sampleTrip(): Trip {
        val trip = Trip("t1", "Mazury", "PLN", LocalDate.of(2026, 7, 1))
        val ania = trip.join("Ania")
        val bartek = trip.join("Bartek")

        val obiad = Expense("e1", "Obiad", 10000, ania.id, LocalDate.of(2026, 7, 2))
        obiad.splitEqually(listOf(ania.id, bartek.id))
        trip.addExpense(obiad)

        val paliwo = Expense("e2", "Paliwo", 5001, bartek.id, LocalDate.of(2026, 7, 3))
        paliwo.splitByWeights(mapOf(ania.id to 2, bartek.id to 1))
        trip.addExpense(paliwo)
        paliwo.markDeleted()

        trip.addPayment(Payment("pay1", bartek.id, ania.id, 2000, LocalDate.of(2026, 7, 4)))
        trip.close()
        return trip
    }

    @Test
    fun wyjazd_po_zapisie_i_odczycie_jest_taki_sam() {
        val original = sampleTrip()
        val restored = original.toRows().toDomain()

        assertEquals(original.id, restored.id)
        assertEquals(original.name, restored.name)
        assertEquals(original.startDate, restored.startDate)
        assertEquals(original.inviteCode, restored.inviteCode)
        assertEquals(TripStatus.CLOSED, restored.status)
        assertEquals(original.participants, restored.participants)
        assertEquals(original.payments, restored.payments)
        assertEquals(original.expenses.map { it.id }, restored.expenses.map { it.id })
        assertEquals(original.expenses.map { it.shares }, restored.expenses.map { it.shares })
        assertEquals(listOf(false, true), restored.expenses.map { it.deleted })
    }

    @Test
    fun salda_po_odczycie_sa_takie_same() {
        val original = sampleTrip()
        val planner = SettlementPlanner()
        assertEquals(
            planner.calculateBalances(original),
            planner.calculateBalances(original.toRows().toDomain())
        )
    }

    @Test
    fun zdarzenie_z_dziennika_po_zapisie_i_odczycie_jest_takie_samo() {
        val event = LogEvent(
            "ev1", "telefon-ani", 1_750_000_000_000, EventType.EXPENSE_ADDED,
            """{"expenseId":"e1"}"""
        )
        assertEquals(event, event.toEntity("t1").toDomain())
    }
}