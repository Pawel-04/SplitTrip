package pl.pawelwoloszyn.splittrip.logic

/** Jeden przelew z planu rozliczeń: payerId przelewa recipientId kwotę amountCents. */
data class Transfer(
    val payerId: String,
    val recipientId: String,
    val amountCents: Long
)