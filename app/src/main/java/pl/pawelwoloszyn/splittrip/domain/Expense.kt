package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate
import pl.pawelwoloszyn.splittrip.domain.splitEqually as splitCents

/** Wydatek: kto zapłacił, ile i jak kwota dzieli się na uczestników. */
class Expense(
    val id: String,
    description: String,
    amountCents: Long,
    val payerId: String,
    val date: LocalDate
) {
    var description: String = description
        private set
    var amountCents: Long = amountCents
        private set
    var deleted: Boolean = false
        private set
    var shares: List<Share> = emptyList()
        private set

    init {
        require(amountCents > 0) { "Kwota wydatku musi być dodatnia" }
    }

    /** Po równo; reszta po 1 gr dla pierwszych osób z listy. */
    fun splitEqually(ids: List<String>): List<Share> {
        require(ids.isNotEmpty()) { "Wybierz co najmniej jedną osobę" }
        val parts = splitCents(amountCents, ids.size)
        shares = ids.zip(parts) { id, cents -> Share(id, cents) }
        return shares
    }

    /** Konkretne kwoty dla osób; muszą sumować się do kwoty wydatku. */
    fun splitByAmounts(amounts: Map<String, Long>): List<Share> {
        require(amounts.isNotEmpty()) { "Wybierz co najmniej jedną osobę" }
        require(amounts.values.sum() == amountCents) {
            "Suma udziałów (${amounts.values.sum()}) różni się od kwoty ($amountCents)"
        }
        shares = amounts.map { (id, cents) -> Share(id, cents) }
        return shares
    }

    /** Proporcjonalnie do wag, np. 2:1:1; reszta po 1 gr dla pierwszych osób. */
    fun splitByWeights(weights: Map<String, Int>): List<Share> {
        require(weights.isNotEmpty()) { "Wybierz co najmniej jedną osobę" }
        require(weights.values.all { it > 0 }) { "Wagi muszą być dodatnie" }
        val totalWeight = weights.values.sum()
        val base = weights.mapValues { (_, weight) -> amountCents * weight / totalWeight }
        var remainder = amountCents - base.values.sum()
        shares = base.map { (id, cents) ->
            val extra = if (remainder > 0) 1L else 0L
            remainder -= extra
            Share(id, cents + extra)
        }
        return shares
    }

    /** Zmiana opisu i kwoty kasuje podział; trzeba go wybrać ponownie. */
    fun edit(description: String, amountCents: Long) {
        require(amountCents > 0) { "Kwota wydatku musi być dodatnia" }
        this.description = description
        this.amountCents = amountCents
        shares = emptyList()
    }

    fun markDeleted() {
        deleted = true
    }
}