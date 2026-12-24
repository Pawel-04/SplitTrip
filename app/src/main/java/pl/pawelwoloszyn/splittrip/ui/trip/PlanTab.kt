package pl.pawelwoloszyn.splittrip.ui.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.pawelwoloszyn.splittrip.domain.currencySymbol
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.ui.common.formatDate

/** Zakładka „Plan rozliczeń” (UC-10): kto komu ma przelać i co już zapłacono. */
@Composable
internal fun PlanTab(state: TripUiState, onPay: (TransferRowUi) -> Unit, onShare: () -> Unit) {
    if (state.expenses.isEmpty() && state.payments.isEmpty()) {
        CenteredBox {
            Text("Brak wydatków do rozliczenia", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.transfers.isEmpty()) {
            item { Text("Wszyscy są rozliczeni 🎉", style = MaterialTheme.typography.titleMedium) }
        }
        items(state.transfers) { transfer ->
            TransferCard(transfer, state.currency, onPay = { onPay(transfer) })
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Liczba przelewów: ${state.transfers.size}")
                OutlinedButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Text("Udostępnij podsumowanie", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (state.payments.isNotEmpty()) {
            item { Text("Zapisane spłaty", style = MaterialTheme.typography.titleMedium) }
        }
        items(state.payments, key = { it.id }) { payment -> PaymentCard(payment, state.currency) }
        item { TotalCard(state) }
    }
}

@Composable
private fun TransferCard(transfer: TransferRowUi, currency: String, onPay: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${transfer.payerName} → ${transfer.recipientName}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = formatMoney(transfer.amountCents, currency),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(onClick = onPay) { Text("Zapłacone") }
        }
    }
}

@Composable
private fun PaymentCard(payment: PaymentRowUi, currency: String) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${payment.payerName} → ${payment.recipientName}")
                Text(
                    text = formatDate(payment.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("✓ ${formatMoney(payment.amountCents, currency)}", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** FR-11: potwierdzenie spłaty. Kwotę można zmniejszyć, gdy ktoś oddaje tylko część. */
@Composable
internal fun PaymentDialog(
    form: PaymentForm,
    currency: String,
    onAmountChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zapisać spłatę?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${form.transfer.payerName} → ${form.transfer.recipientName}")
                OutlinedTextField(
                    value = form.amountText,
                    onValueChange = onAmountChange,
                    label = { Text("Kwota") },
                    suffix = { Text(currencySymbol(currency)) },
                    singleLine = true,
                    isError = form.error != null,
                    supportingText = form.error?.let { message -> { Text(message) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}
