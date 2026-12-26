package pl.pawelwoloszyn.splittrip.data

import android.content.Context
import androidx.core.content.edit
import pl.pawelwoloszyn.splittrip.domain.SyncTimes

class PrefsSyncTimes(context: Context) : SyncTimes {

    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    override fun lastSync(tripId: String): Long? =
        if (prefs.contains(tripId)) prefs.getLong(tripId, 0) else null

    override fun setLastSync(tripId: String, time: Long) = prefs.edit { putLong(tripId, time) }
}
