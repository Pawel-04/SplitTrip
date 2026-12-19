package pl.pawelwoloszyn.splittrip.domain

import java.time.LocalDate

/** Spłata: payerId oddaje pieniądze recipientId. */
data class Payment(
    val id: String,
    val payerId: String,
    val recipientId: String,
    val amountCents: Long,
    val date: LocalDate
) {
    init {
        require(amountCents > 0) { "Kwota spłaty musi być dodatnia" }
        require(payerId != recipientId) { "Nie można spłacić samego siebie" }
    }
}