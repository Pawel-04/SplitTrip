package pl.pawelwoloszyn.splittrip.data

import android.content.Context
import androidx.core.content.edit
import java.util.UUID
import pl.pawelwoloszyn.splittrip.domain.UserIdentity

/** Trzyma dane użytkownika w SharedPreferences. */
class PrefsUserIdentity(context: Context) : UserIdentity {

    private val prefs = context.getSharedPreferences("identity", Context.MODE_PRIVATE)

    override val deviceId: String =
        prefs.getString("deviceId", null)
            ?: UUID.randomUUID().toString().also { id -> prefs.edit { putString("deviceId", id) } }

    override var displayName: String
        get() = prefs.getString("displayName", null).orEmpty()
        set(value) = prefs.edit { putString("displayName", value) }

    override fun participantIn(tripId: String): String? =
        prefs.getString("participant_$tripId", null)

    override fun setParticipantIn(tripId: String, participantId: String) =
        prefs.edit { putString("participant_$tripId", participantId) }
}
