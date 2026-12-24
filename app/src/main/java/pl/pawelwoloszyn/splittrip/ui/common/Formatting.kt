package pl.pawelwoloszyn.splittrip.ui.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import pl.pawelwoloszyn.splittrip.domain.formatMoney

private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

fun formatDate(date: LocalDate): String = date.format(dateFormat)

/** Polska odmiana: 1 osoba, 2 osoby, 5 osób, 12 osób, 22 osoby. */
fun peopleLabel(count: Int): String {
    val form = when {
        count == 1 -> "osoba"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "osoby"
        else -> "osób"
    }
    return "$count $form"
}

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
