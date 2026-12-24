package pl.pawelwoloszyn.splittrip

import android.app.Application
import android.content.Context
import pl.pawelwoloszyn.splittrip.data.AppDatabase
import pl.pawelwoloszyn.splittrip.data.PrefsUserIdentity
import pl.pawelwoloszyn.splittrip.data.RoomTransactionRunner
import pl.pawelwoloszyn.splittrip.data.RoomTripRepository
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService

/** Składanie obiekty aplikacji. Ekrany dostają je gotowe. */
class AppContainer(context: Context) {
    private val db = AppDatabase.get(context)

    val identity: UserIdentity = PrefsUserIdentity(context)
    val planner = SettlementPlanner()
    val tripService = TripService(
        repository = RoomTripRepository(db),
        transaction = RoomTransactionRunner(db),
        deviceId = identity.deviceId
    )
}

class SplitTripApplication : Application() {
    val container by lazy { AppContainer(this) }
}
