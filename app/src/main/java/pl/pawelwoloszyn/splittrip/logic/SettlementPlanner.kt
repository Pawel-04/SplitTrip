package pl.pawelwoloszyn.splittrip.logic

import pl.pawelwoloszyn.splittrip.domain.Trip

class SettlementPlanner {

    /** Saldo każdego uczestnika w groszach: + do odzyskania, − do oddania. */
    fun calculateBalances(trip: Trip): Map<String, Long> {
        val balances = trip.participants.associate { it.id to 0L }.toMutableMap()

        fun add(participantId: String, cents: Long) {
            balances[participantId] = (balances[participantId] ?: 0L) + cents
        }

        for (expense in trip.expenses) {
            if (expense.deleted) continue
            check(expense.shares.isNotEmpty()) { "Wydatek ${expense.id} nie ma podziału" }
            add(expense.payerId, expense.amountCents)
            for (share in expense.shares) {
                add(share.participantId, -share.amountCents)
            }
        }
        for (payment in trip.payments) {
            add(payment.payerId, payment.amountCents)
            add(payment.recipientId, -payment.amountCents)
        }
        return balances
    }
}