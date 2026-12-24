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

/** Zamienia grosze na tekst, np. 10000 -> "100,00 zł", a dla EUR "100,00 €". */
fun formatMoney(cents: Long, currency: String = "PLN"): String {
    val sign = if (cents < 0) "-" else ""
    val absolute = abs(cents)
    val whole = absolute / 100
    val fraction = (absolute % 100).toString().padStart(2, '0')
    return "$sign$whole,$fraction ${currencySymbol(currency)}"
}

fun currencySymbol(currency: String): String = when (currency) {
    "PLN" -> "zł"
    "EUR" -> "€"
    "USD" -> "$"
    "CZK" -> "Kč"
    else -> currency
}

private val moneyPattern = Regex("""\d{1,9}([.,]\d{1,2})?""")

/** Zamienia wpisany tekst na grosze: "120" -> 12000, "12,5" -> 1250. Null, gdy to nie jest kwota. */
fun parseMoney(text: String): Long? {
    val clean = text.trim()
    if (!moneyPattern.matches(clean)) return null
    val parts = clean.split(',', '.')
    val fraction = parts.getOrElse(1) { "" }.padEnd(2, '0')
    return parts[0].toLong() * 100 + fraction.toLong()
}