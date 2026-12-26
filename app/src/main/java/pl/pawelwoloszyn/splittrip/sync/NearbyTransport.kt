package pl.pawelwoloszyn.splittrip.sync

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import java.io.IOException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.tasks.await

/** Rozmowa z jednym telefonem przez Nearby Connections. Nearby samo szyfruje połączenie (NFR-05). */
class NearbyTransport(
    private val client: ConnectionsClient,
    private val endpointId: String
) : SyncTransport {

    /** Nearby oddaje dane przez callback; Channel zamienia to na receive(), które po prostu czeka. */
    private val incoming = Channel<String>(Channel.UNLIMITED)
    private val joiner = PartsJoiner()

    val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val part = payload.asBytes() ?: return
            joiner.add(part)?.let { incoming.trySend(it) }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    /** Woła NearbyPhoneFinder, gdy drugi telefon się rozłączy. */
    fun onDisconnected() {
        incoming.close(IOException("Drugi telefon się rozłączył"))
    }

    override suspend fun send(message: SyncMessage) {
        try {
            for (part in splitIntoParts(message.toJson())) {
                client.sendPayload(endpointId, Payload.fromBytes(part)).await()
            }
        } catch (e: ApiException) {
            throw IOException("Nie udało się wysłać danych", e)
        }
    }

    override suspend fun receive(): SyncMessage = parseSyncMessage(incoming.receive())
}
