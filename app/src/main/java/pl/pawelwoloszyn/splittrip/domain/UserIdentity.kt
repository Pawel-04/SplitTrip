package pl.pawelwoloszyn.splittrip.domain

/** Kim jest użytkownik tego telefonu. Aplikacja nie ma kont, więc pamięta to lokalnie. */
interface UserIdentity {
    /** Stały identyfikator telefonu, trafia do dziennika zdarzeń. */
    val deviceId: String

    /** Ostatnio użyta nazwa, żeby nie wpisywać jej przy każdym wyjeździe. */
    var displayName: String

    /** Id uczestnika, którym jestem w danym wyjeździe; null, gdy nie dołączyłem. */
    fun participantIn(tripId: String): String?

    fun setParticipantIn(tripId: String, participantId: String)
}
