package pl.pawelwoloszyn.splittrip.ui.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import pl.pawelwoloszyn.splittrip.domain.formatMoney

private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

private val dateTimeFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

fun formatDate(date: LocalDate): String = date.format(dateFormat)

/** Czas w milisekundach -> "26.12.2026, 20:15" w strefie telefonu. */
fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateTimeFormat)

/** 12050 -> "120,50", do wpisania w pole formularza. */
fun moneyText(cents: Long): String = "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"

/** Polska odmiana: 1 osoba, 2 osoby, 5 osób, 12 osób, 22 osoby. */
private fun plural(count: Int, one: String, few: String, many: String): String {
    val form = when {
        count == 1 -> one
        count % 10 in 2..4 && count % 100 !in 12..14 -> few
        else -> many
    }
    return "$count $form"
}

fun peopleLabel(count: Int): String = plural(count, "osoba", "osoby", "osób")

fun expensesLabel(count: Int): String = plural(count, "wydatek", "wydatki", "wydatków")

fun changesLabel(count: Int): String = plural(count, "zmiana", "zmiany", "zmian")

/** Saldo: zielone z plusem, gdy ktoś jest mi winien, czerwone, gdy ja jestem winien. */
@Composable
fun BalanceText(cents: Long, currency: String, modifier: Modifier = Modifier) {
    val color = when {
        cents > 0 -> if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)
        cents < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val plus = if (cents > 0) "+" else ""
    Text(
        text = plus + formatMoney(cents, currency),
        modifier = modifier,
        color = color,
        style = MaterialTheme.typography.titleMedium
    )
}
