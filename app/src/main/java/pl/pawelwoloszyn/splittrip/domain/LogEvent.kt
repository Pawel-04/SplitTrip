package pl.pawelwoloszyn.splittrip.domain

/**
 * Jeden wpis w dzienniku zdarzeń wyjazdu.
 * payload to dane zdarzenia jako tekst (JSON), np. {"expenseId":"e1"}.
 * apply(trip) dodany przy synchronizacji, razem z formatem payload.
 */
data class LogEvent(
    val id: String,
    val deviceId: String,
    val timestamp: Long,
    val type: EventType,
    val payload: String
)