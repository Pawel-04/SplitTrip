package pl.pawelwoloszyn.splittrip.sync

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import pl.pawelwoloszyn.splittrip.domain.EventJson
import pl.pawelwoloszyn.splittrip.domain.LogEvent

/**
 * Szyfruje wpisy jednego wyjazdu, zanim trafią do internetu (NFR-05).
 * Klucz i nazwa miejsca w bazie powstają z losowego id wyjazdu, które znają tylko uczestnicy.
 * W bazie nie ma ani tego id, ani treści wpisów, więc nie odczyta ich nawet właściciel serwera.
 */
class EventCipher(tripId: String) {

    /** Nazwa miejsca wyjazdu w bazie. Nie da się z niej odtworzyć id ani klucza. */
    val roomName: String = sha256("room:$tripId").joinToString("") { "%02x".format(it) }

    private val key = SecretKeySpec(sha256("key:$tripId"), "AES")

    fun encrypt(event: LogEvent): String {
        // AES-GCM wymaga, żeby początek szyfru był za każdym razem inny; nie jest on tajny
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val json = EventJson.encodeToString(event).toByteArray()
        val data = cipher(Cipher.ENCRYPT_MODE, iv, event.id).doFinal(json)
        return Base64.getEncoder().encodeToString(iv + data)
    }

    /** Rzuca IllegalArgumentException, gdy wpis jest uszkodzony, podmieniony albo z innego wyjazdu. */
    fun decrypt(eventId: String, text: String): LogEvent {
        val bytes = Base64.getDecoder().decode(text)
        require(bytes.size > IV_BYTES) { "Wpis jest za krótki" }
        val json = try {
            cipher(Cipher.DECRYPT_MODE, bytes.copyOf(IV_BYTES), eventId)
                .doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Nie da się odszyfrować wpisu", e)
        }
        return EventJson.decodeFromString<LogEvent>(json.decodeToString())
    }

    /** Id wpisu jest częścią podpisu, więc zaszyfrowanej treści nie da się przenieść pod inne id. */
    private fun cipher(mode: Int, iv: ByteArray, eventId: String): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, iv))
            updateAAD(eventId.toByteArray())
        }

    private fun sha256(text: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    private companion object {
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
