package pl.pawelwoloszyn.splittrip.sync

import java.io.ByteArrayOutputStream

/** Nearby przyjmuje tylko niewielkie paczki bajtów, a dziennik długiego wyjazdu bywa większy. */
private const val MAX_PART = 30_000
private const val MORE: Byte = 0
private const val LAST: Byte = 1

/** Tnie wiadomość na paczki. Pierwszy bajt każdej mówi, czy to już ostatnia. */
fun splitIntoParts(message: String, maxPart: Int = MAX_PART): List<ByteArray> {
    val bytes = message.toByteArray()
    val starts = 0..bytes.lastIndex.coerceAtLeast(0) step maxPart
    return starts.map { start ->
        val end = minOf(start + maxPart, bytes.size)
        val flag = if (end == bytes.size) LAST else MORE
        byteArrayOf(flag) + bytes.copyOfRange(start, end)
    }
}

/** Skleja paczki z powrotem. */
class PartsJoiner {
    private val buffer = ByteArrayOutputStream()

    /** Zwraca całą wiadomość po ostatniej paczce, a wcześniej null. */
    fun add(part: ByteArray): String? {
        if (part.isEmpty()) return null
        buffer.write(part, 1, part.size - 1)
        if (part[0] == MORE) return null
        // dopiero całość zamieniamy na tekst, bo cięcie mogło trafić w środek polskiej litery
        return buffer.toByteArray().decodeToString().also { buffer.reset() }
    }
}
