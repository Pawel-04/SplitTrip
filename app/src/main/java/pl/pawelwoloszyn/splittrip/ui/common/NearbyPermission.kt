package pl.pawelwoloszyn.splittrip.ui.common

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import pl.pawelwoloszyn.splittrip.sync.nearbyPermissions

const val NEARBY_DENIED =
    "Bez tej zgody nie da się znaleźć drugiego telefonu. Możesz ją włączyć w ustawieniach aplikacji."

/**
 * Zwraca funkcję, która pyta o zgody potrzebne Nearby i oddaje wynik w onResult.
 * Gdy zgody już są, okienko się nie pojawia i od razu przychodzi true.
 */
@Composable
fun rememberNearbyPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { answers -> onResult(answers.values.all { it }) }
    return { launcher.launch(nearbyPermissions().toTypedArray()) }
}

/** Czy wszystkie zgody dla Nearby są już przyznane. */
fun hasNearbyPermission(context: Context): Boolean = nearbyPermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/** Otwiera systemową stronę ustawień SplitTrip. */
fun openAppSettings(context: Context) {
    val uri = Uri.fromParts("package", context.packageName, null)
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
}
