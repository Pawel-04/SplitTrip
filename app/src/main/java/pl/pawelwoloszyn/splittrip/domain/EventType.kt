package pl.pawelwoloszyn.splittrip.domain

/**
 * Rodzaje wpisów w dzienniku. Kolejność ma znaczenie: w takiej [rebuildTrip] odtwarza wpisy,
 * więc jej zmiana zmieniłaby wynik synchronizacji.
 */
enum class EventType {
    TRIP_CREATED,
    PARTICIPANT_JOINED,
    EXPENSE_ADDED,
    EXPENSE_EDITED,
    EXPENSE_DELETED,
    PAYMENT_ADDED,
    TRIP_CLOSED
}
