package pl.pawelwoloszyn.splittrip.logic

import pl.pawelwoloszyn.splittrip.domain.Trip
import pl.pawelwoloszyn.splittrip.domain.formatMoney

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

    /** Plan przelewów zerujący wszystkie salda; najwyżej n − 1 przelewów. */
    fun planTransfers(balances: Map<String, Long>): List<Transfer> {
        check(balances.values.sum() == 0L) { "Suma sald różni się od zera: dane są niespójne" }

        val debtors = sortedByAmount(balances.filter { it.value < 0 }.map { Open(it.key, -it.value) })
        val creditors = sortedByAmount(balances.filter { it.value > 0 }.map { Open(it.key, it.value) })

        val transfers = mutableListOf<Transfer>()
        var i = 0
        var j = 0
        while (i < debtors.size && j < creditors.size) {
            val debtor = debtors[i]
            val creditor = creditors[j]
            val amount = minOf(debtor.cents, creditor.cents)
            transfers.add(Transfer(debtor.id, creditor.id, amount))
            debtor.cents -= amount
            creditor.cents -= amount
            if (debtor.cents == 0L) i++
            if (creditor.cents == 0L) j++
        }
        return transfers
    }

    /** FR-12: tekst podsumowania do wysłania innymi aplikacjami. */
    fun formatSummary(trip: Trip, transfers: List<Transfer>): String {
        val names = trip.participants.associate { it.id to it.displayName }
        return buildString {
            appendLine("Rozliczenie wyjazdu: ${trip.name}")
            if (transfers.isEmpty()) {
                append("Wszyscy są rozliczeni.")
            } else {
                append(transfers.joinToString("\n") { t ->
                    "${names[t.payerId]} → ${names[t.recipientId]}: ${formatMoney(t.amountCents, trip.currency)}"
                })
            }
        }
    }

    /** Osoba z jeszcze nierozliczoną kwotą (zawsze dodatnią). */
    private class Open(val id: String, var cents: Long)

    private fun sortedByAmount(list: List<Open>): List<Open> =
        list.sortedWith(compareByDescending<Open> { it.cents }.thenBy { it.id })
}