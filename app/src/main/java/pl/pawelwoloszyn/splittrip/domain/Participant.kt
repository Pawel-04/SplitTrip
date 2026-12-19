package pl.pawelwoloszyn.splittrip.domain

/** Uczestnik wyjazdu. Konta nie ma, jest tylko nazwa wyświetlana. */
data class Participant(
    val id: String,
    val displayName: String,
    val isOrganizer: Boolean = false
)