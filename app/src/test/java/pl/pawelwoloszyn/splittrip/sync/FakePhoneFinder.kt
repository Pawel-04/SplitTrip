package pl.pawelwoloszyn.splittrip.sync

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope

/** Udaje telefon w pobliżu, na którym działa [host]. host == null: nikogo nie ma w pobliżu. */
class FakePhoneFinder(var host: SyncService?) : PhoneFinder {
    var isCaller = true

    override suspend fun <T> withPhone(tripId: String?, talk: suspend (PhoneLink) -> T): T = coroutineScope {
        val other = host ?: throw NoPhoneException("Nie znaleziono telefonu")
        val there = Channel<String>(Channel.UNLIMITED)
        val back = Channel<String>(Channel.UNLIMITED)
        val otherSide = async { other.answer(FakeTransport(back, there)) }
        val result = talk(PhoneLink(FakeTransport(there, back), isCaller))
        there.close(IOException("rozłączono"))
        otherSide.await()
        result
    }
}
