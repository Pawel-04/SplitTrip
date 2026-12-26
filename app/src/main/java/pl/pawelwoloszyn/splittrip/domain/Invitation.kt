package pl.pawelwoloszyn.splittrip.domain

/**
 * Zaproszenie do wyjazdu, w kodzie QR i w udostępnianej wiadomości zapisane jako „SPLIT-4F7K/id-wyjazdu”.
 * Krótki kod łatwo wpisać, ale też łatwo zgadnąć, więc wystarcza tylko w pobliżu.
 * Przez internet potrzebne jest długie, losowe id wyjazdu.
 */
data class Invitation(val code: String, val tripId: String) {

    override fun toString() = "$code/$tripId"

    companion object {
        private val pattern =
            Regex("(SPLIT-[A-Z0-9]{4})/([0-9A-F]{8}(?:-[0-9A-F]{4}){3}-[0-9A-F]{12})", RegexOption.IGNORE_CASE)

        /** Szuka zaproszenia w tekście, np. w całej wklejonej wiadomości. */
        fun find(text: String): Invitation? = pattern.find(text)?.let { match ->
            val (code, tripId) = match.destructured
            Invitation(code.uppercase(), tripId.lowercase())
        }
    }
}
