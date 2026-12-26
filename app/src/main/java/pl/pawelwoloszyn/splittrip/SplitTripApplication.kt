package pl.pawelwoloszyn.splittrip

import android.app.Application
import android.content.Context
import pl.pawelwoloszyn.splittrip.data.AppDatabase
import pl.pawelwoloszyn.splittrip.data.PrefsSyncTimes
import pl.pawelwoloszyn.splittrip.data.PrefsUserIdentity
import pl.pawelwoloszyn.splittrip.data.RoomTransactionRunner
import pl.pawelwoloszyn.splittrip.data.RoomTripRepository
import pl.pawelwoloszyn.splittrip.domain.SyncTimes
import pl.pawelwoloszyn.splittrip.domain.UserIdentity
import pl.pawelwoloszyn.splittrip.logic.SettlementPlanner
import pl.pawelwoloszyn.splittrip.logic.TripService
import pl.pawelwoloszyn.splittrip.sync.FirestoreSync
import pl.pawelwoloszyn.splittrip.sync.NearbyPhoneFinder
import pl.pawelwoloszyn.splittrip.sync.OnlineSync
import pl.pawelwoloszyn.splittrip.sync.PhoneFinder
import pl.pawelwoloszyn.splittrip.sync.SyncService

/** Jedyne miejsce, w którym składamy obiekty aplikacji. Ekrany dostają je gotowe. */
class AppContainer(context: Context) {
    private val db = AppDatabase.get(context)

    val identity: UserIdentity = PrefsUserIdentity(context)
    val planner = SettlementPlanner()
    val syncTimes: SyncTimes = PrefsSyncTimes(context)
    val phoneFinder: PhoneFinder = NearbyPhoneFinder(context.applicationContext)
    val onlineSync: OnlineSync = FirestoreSync(context.applicationContext)

    private val repository = RoomTripRepository(db)
    val tripService = TripService(
        repository = repository,
        transaction = RoomTransactionRunner(db),
        deviceId = identity.deviceId
    )
    val syncService = SyncService(repository, tripService)
}

/** Android tworzy ten obiekt raz, przy starcie aplikacji (wpis w AndroidManifest.xml). */
class SplitTripApplication : Application() {
    val container by lazy { AppContainer(this) }
}
