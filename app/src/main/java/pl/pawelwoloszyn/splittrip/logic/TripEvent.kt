package pl.pawelwoloszyn.splittrip.logic

import pl.pawelwoloszyn.splittrip.domain.LogEvent
import pl.pawelwoloszyn.splittrip.domain.Trip

/** Wpis z dziennika razem z wyjazdem, którego dotyczy. */
data class TripEvent(val trip: Trip, val event: LogEvent)
