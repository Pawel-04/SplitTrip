package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException
import kotlinx.coroutines.channels.Channel

class FakeTransport(
    private val outgoing: Channel<String>,
    private val incoming: Channel<String>,
    private var sendsBeforeBreak: Int = Int.MAX_VALUE
) : SyncTransport {
    val sent = mutableListOf<SyncMessage>()

    override suspend fun send(message: SyncMessage) {
        if (sendsBeforeBreak-- <= 0) {
            outgoing.close(IOException("zerwane"))
            incoming.close(IOException("zerwane"))
            throw IOException("zerwane")
        }
        sent.add(message)
        outgoing.send(message.toJson())
    }

    override suspend fun receive(): SyncMessage = parseSyncMessage(incoming.receive())
}
