package pl.pawelwoloszyn.splittrip.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Kwota w jednej walucie. Różnych walut nie da się dodać, więc każda ma swoją linijkę. */
data class MoneyUi(val cents: Long, val currency: String)

/** Karta „Do oddania | Do odzyskania”. */
@Composable
fun DebtSummaryCard(owed: List<MoneyUi>, toReceive: List<MoneyUi>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp).height(IntrinsicSize.Min)) {
            AmountColumn("Do oddania", owed, Modifier.weight(1f))
            VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            AmountColumn("Do odzyskania", toReceive, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AmountColumn(title: String, amounts: List<MoneyUi>, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (amounts.isEmpty()) BalanceText(0, "PLN")
        amounts.forEach { BalanceText(it.cents, it.currency) }
    }
}
