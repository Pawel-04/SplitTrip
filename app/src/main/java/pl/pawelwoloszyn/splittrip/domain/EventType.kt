package pl.pawelwoloszyn.splittrip.domain

/** Rodzaje zdarzeń w dzienniku wyjazdu */
enum class EventType {
    TRIP_CREATED,
    PARTICIPANT_JOINED,
    EXPENSE_ADDED,
    EXPENSE_EDITED,
    EXPENSE_DELETED,
    PAYMENT_ADDED,
    TRIP_CLOSED
}