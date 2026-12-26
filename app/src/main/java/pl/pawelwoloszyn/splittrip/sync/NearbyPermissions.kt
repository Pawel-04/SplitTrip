package pl.pawelwoloszyn.splittrip.sync

import android.Manifest
import android.os.Build

/** Zgody, o które trzeba zapytać użytkownika, zanim Nearby zacznie szukać. Zależą od wersji Androida. */
fun nearbyPermissions(sdk: Int = Build.VERSION.SDK_INT): List<String> = buildList {
    if (sdk <= 32) add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (sdk in 29..32) add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (sdk >= 31) {
        add(Manifest.permission.BLUETOOTH_ADVERTISE)
        add(Manifest.permission.BLUETOOTH_CONNECT)
        add(Manifest.permission.BLUETOOTH_SCAN)
    }
    if (sdk >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
    if (sdk >= 37) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
}
