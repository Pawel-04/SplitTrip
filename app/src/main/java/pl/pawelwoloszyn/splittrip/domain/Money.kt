package pl.pawelwoloszyn.splittrip.domain

import kotlin.math.abs

/**
 * Dzieli kwotę (w groszach) na [count] części.
 * Reszta trafia po 1 groszu do pierwszych osób,
 * więc suma części zawsze równa się kwocie wejściowej.
 */
fun splitEqually(totalCents: Long, count: Int): List<Long> {
    require(totalCents >= 0) { "Kwota nie może być ujemna" }
    require(count > 0) { "Liczba osób musi być dodatnia" }
    val base = totalCents / count
    val remainder = (totalCents % count).toInt()
    return List(count) { index -> if (index < remainder) base + 1 else base }
}

/** Zamienia grosze na tekst, np. 10000 -> "100,00 zł", -39940 -> "-399,40 zł". */
fun formatMoney(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    val absolute = abs(cents)
    val zloty = absolute / 100
    val grosze = (absolute % 100).toString().padStart(2, '0')
    return "$sign$zloty,$grosze zł"
}