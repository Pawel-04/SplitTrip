package pl.pawelwoloszyn.splittrip.ui.trip

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.ui.common.BalanceText
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar
import pl.pawelwoloszyn.splittrip.ui.common.expensesLabel
import pl.pawelwoloszyn.splittrip.ui.common.formatDate

private enum class TripTab(val title: String) {
    EXPENSES("Wydatki"),
    BALANCES("Salda")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(viewModel: TripViewModel, onBack: () -> Unit, onInvite: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    var tab by rememberSaveable { mutableStateOf(TripTab.EXPENSES) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                },
                actions = { TripMenu(onInvite) }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                TripTab.entries.forEach { item ->
                    Tab(
                        selected = tab == item,
                        onClick = { tab = item },
                        text = { Text(item.title) }
                    )
                }
            }
            when {
                state.loading -> CenteredBox { CircularProgressIndicator() }
                tab == TripTab.EXPENSES -> ExpensesTab(state)
                else -> BalancesTab(state)
            }
        }
    }
}

/** Menu z trzema kropkami.*/
@Composable
private fun TripMenu(onInvite: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Więcej opcji")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Zaproś uczestników") },
                onClick = {
                    open = false
                    onInvite()
                }
            )
        }
    }
}

@Composable
private fun ExpensesTab(state: TripUiState) {
    Column(modifier = Modifier.fillMaxSize()) {
        TotalCard(state)
        if (state.expenses.isEmpty()) {
            CenteredBox {
                Text("Brak wydatków", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn {
                items(state.expenses, key = { it.id }) { expense ->
                    ListItem(
                        leadingContent = { InitialAvatar(expense.payerName) },
                        headlineContent = { Text(expense.description) },
                        supportingContent = {
                            Text("Płatnik: ${expense.payerName} · ${formatDate(expense.date)}")
                        },
                        trailingContent = {
                            Text(
                                text = formatMoney(expense.amountCents, state.currency),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun TotalCard(state: TripUiState) {
    Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Łącznie", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = formatMoney(state.totalCents, state.currency),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Text(if (state.closed) "Wyjazd zamknięty" else expensesLabel(state.expenses.size))
        }
    }
}

/** FR-09: saldo każdego uczestnika. */
@Composable
private fun BalancesTab(state: TripUiState) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.balances, key = { it.participantId }) { person ->
            ListItem(
                leadingContent = { InitialAvatar(person.name) },
                headlineContent = { Text(if (person.isMe) "${person.name} (Ty)" else person.name) },
                supportingContent = {
                    Text(
                        when {
                            person.cents > 0 -> "do odzyskania"
                            person.cents < 0 -> "do oddania"
                            else -> "rozliczone"
                        }
                    )
                },
                trailingContent = { BalanceText(person.cents, state.currency) }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
