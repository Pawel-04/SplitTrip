package pl.pawelwoloszyn.splittrip.domain

/** Część wydatku, która obciąża jednego uczestnika. */
data class Share(
    val participantId: String,
    val amountCents: Long
) {
    init {
        require(amountCents >= 0) { "Udział nie może być ujemny" }
    }
}