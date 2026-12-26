package pl.pawelwoloszyn.splittrip.sync

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Strategy
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Nazwa, pod którą telefon widać w pobliżu: losowy numer i początek id wyjazdu.
 * Kodu zaproszenia tu nie ma, bo tę nazwę może odczytać każdy telefon w okolicy.
 */
data class PhoneName(val number: String, val tripTag: String) {
    override fun toString() = "$number|$tripTag"

    /** Czy to telefon z tym samym wyjazdem. Pusty tag = dopiero dołączam, pasuje każdy. */
    fun matches(other: PhoneName) = tripTag.isEmpty() || tripTag == other.tripTag

    /** Oba telefony widzą się nawzajem, a połączyć ma się jeden: ten z mniejszym numerem. */
    fun startsBefore(other: PhoneName) = tripTag.isEmpty() || number < other.number

    companion object {
        fun forTrip(tripId: String?) =
            PhoneName(UUID.randomUUID().toString().take(8), tripId.orEmpty().take(8))

        fun parse(text: String) = PhoneName(text.substringBefore('|'), text.substringAfter('|', ""))
    }
}

/** Szuka telefonu przez Nearby Connections (Usługi Google Play). */
class NearbyPhoneFinder(private val context: Context) : PhoneFinder {

    override suspend fun <T> withPhone(tripId: String?, talk: suspend (PhoneLink) -> T): T = session {
        val link = withTimeoutOrNull(SEARCH_MILLIS) { connect(PhoneName.forTrip(tripId), search = true) }
            ?: throw NoPhoneException(
                if (tripId == null) {
                    "Nie znaleziono wyjazdu w pobliżu. Na drugim telefonie musi być otwarty ekran " +
                        "„Zaproś uczestników” tego wyjazdu."
                } else {
                    "Nie znaleziono telefonu w pobliżu. Na drugim telefonie też musi być otwarty " +
                        "ekran synchronizacji tego wyjazdu."
                }
            )
        talk(link)
    }

    override suspend fun <T> waitForPhone(tripId: String, talk: suspend (PhoneLink) -> T): T = session {
        talk(connect(PhoneName.forTrip(tripId), search = false))
    }

    /**
     * Sprawdza telefon, wykonuje [block] i zawsze sprząta po Nearby.
     * Callbacki Nearby przychodzą w głównym wątku, więc cała reszta też w nim działa.
     */
    private suspend fun <T> session(block: suspend () -> T): T =
        withContext(Dispatchers.Main.immediate) {
            checkPhone()
            val client = Nearby.getConnectionsClient(context)
            try {
                block()
            } catch (e: ApiException) {
                throw NoPhoneException("Nie udało się uruchomić Nearby (kod ${e.statusCode})")
            } finally {
                client.stopAdvertising()
                client.stopDiscovery()
                client.stopAllEndpoints()
            }
        }

    /** Nearby nie włącza już samo Bluetootha, więc sprawdzamy to wcześniej. */
    private fun checkPhone() {
        val google = GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context)
        if (google != ConnectionResult.SUCCESS) {
            throw NoPhoneException(
                "Szukanie w pobliżu wymaga aktualnych Usług Google Play, a na tym telefonie ich nie ma. " +
                    "Użyj internetu."
            )
        }
        val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (bluetooth?.isEnabled != true) {
            throw NoPhoneException("Włącz Bluetooth i spróbuj ponownie")
        }
        val location = context.getSystemService(LocationManager::class.java)
        if (Build.VERSION.SDK_INT <= 32 && !LocationManagerCompat.isLocationEnabled(location)) {
            throw NoPhoneException("Włącz lokalizację i spróbuj ponownie. Ten Android wymaga jej do szukania telefonów")
        }
    }

    private suspend fun connect(me: PhoneName, search: Boolean): PhoneLink = coroutineScope {
        val client = Nearby.getConnectionsClient(context)
        val connected = CompletableDeferred<PhoneLink>()
        val lifecycle = connectionCallback(connected)

        // Dołączający tylko szuka; nie pokazuje się innym, bo nie ma jeszcze czego im dać.
        if (me.tripTag.isNotEmpty()) {
            val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
            client.startAdvertising(me.toString(), SERVICE_ID, lifecycle, options).await()
        }
        if (search) {
            client.startDiscovery(
                SERVICE_ID,
                discoveryCallback(me, this, connected, lifecycle),
                DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            ).await()
        }

        val link = connected.await()
        coroutineContext.cancelChildren() // pozostałe próby połączenia nie są już potrzebne
        client.stopDiscovery()
        client.stopAdvertising()
        link
    }

    private fun discoveryCallback(
        me: PhoneName,
        scope: CoroutineScope,
        connected: CompletableDeferred<PhoneLink>,
        lifecycle: ConnectionLifecycleCallback
    ) = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val other = PhoneName.parse(info.endpointName)
            if (!me.matches(other)) return
            scope.launch {
                // Drugi telefon powinien połączyć się sam; gdy nas nie widzi, po chwili próbujemy my.
                if (!me.startsBefore(other)) delay(WAIT_FOR_OTHER_MILLIS)
                while (true) {
                    try {
                        Nearby.getConnectionsClient(context)
                            .requestConnection(me.toString(), endpointId, lifecycle).await()
                    } catch (_: ApiException) {
                        // chwilowy błąd radia albo drugi telefon właśnie łączy się z nami
                    }
                    withTimeoutOrNull(RETRY_MILLIS) { connected.join() }
                }
            }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    private fun connectionCallback(connected: CompletableDeferred<PhoneLink>) =
        object : ConnectionLifecycleCallback() {
            private val client = Nearby.getConnectionsClient(context)
            private val links = mutableMapOf<String, PhoneLink>()

            override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
                if (connected.isCompleted) {
                    client.rejectConnection(endpointId)
                    return
                }
                // Przyjmujemy każdego: dostęp do danych sprawdza dopiero SyncService, po kodzie.
                val transport = NearbyTransport(client, endpointId)
                links[endpointId] = PhoneLink(transport, isCaller = !info.isIncomingConnection)
                client.acceptConnection(endpointId, transport.payloadCallback)
            }

            override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
                val link = links[endpointId] ?: return
                if (!result.status.isSuccess) {
                    links.remove(endpointId)
                } else if (!connected.complete(link)) {
                    client.disconnectFromEndpoint(endpointId) // jesteśmy już połączeni z kimś innym
                }
            }

            override fun onDisconnected(endpointId: String) {
                (links.remove(endpointId)?.transport as? NearbyTransport)?.onDisconnected()
            }
        }

    private companion object {
        const val SERVICE_ID = "pl.pawelwoloszyn.splittrip"
        const val SEARCH_MILLIS = 60_000L
        const val WAIT_FOR_OTHER_MILLIS = 10_000L
        const val RETRY_MILLIS = 8_000L

        /** Każdy telefon może i szukać, i być szukanym. */
        val STRATEGY: Strategy = Strategy.P2P_CLUSTER
    }
}
