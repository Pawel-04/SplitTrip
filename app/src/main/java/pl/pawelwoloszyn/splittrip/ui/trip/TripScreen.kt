package pl.pawelwoloszyn.splittrip.ui.trip

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.ui.common.BalanceText
import pl.pawelwoloszyn.splittrip.ui.common.ConfirmDialog
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar
import pl.pawelwoloszyn.splittrip.ui.common.expensesLabel
import pl.pawelwoloszyn.splittrip.ui.common.formatDate
import pl.pawelwoloszyn.splittrip.ui.common.shareText

private enum class TripTab(val title: String) {
    EXPENSES("Wydatki"),
    BALANCES("Salda"),
    PLAN("Plan rozliczeń")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(
    viewModel: TripViewModel,
    onBack: () -> Unit,
    onInvite: () -> Unit,
    onSync: () -> Unit,
    onExpense: (expenseId: String?) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    val pager = rememberPagerState { TripTab.entries.size }
    val tab = TripTab.entries[pager.targetPage]
    val scope = rememberCoroutineScope()
    var askClose by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbar.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                },
                actions = { TripMenu(onSync, onInvite, onCloseTrip = { askClose = true }.takeIf { state.canClose }) }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (tab == TripTab.EXPENSES && !state.loading && !state.closed) {
                ExtendedFloatingActionButton(
                    onClick = { onExpense(null) },
                    icon = { Icon(Icons.Default.Add, contentDescription = "Dodaj wydatek") },
                    text = { Text("Dodaj wydatek") }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                TripTab.entries.forEach { item ->
                    Tab(
                        selected = tab == item,
                        onClick = { scope.launch { pager.animateScrollToPage(item.ordinal) } },
                        text = { Text(item.title) }
                    )
                }
            }
            if (state.loading) {
                CenteredBox { CircularProgressIndicator() }
                return@Column
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                when (TripTab.entries[page]) {
                    TripTab.EXPENSES -> ExpensesTab(
                        state = state,
                        onFilterPerson = viewModel::onFilterPerson,
                        onFilterMode = viewModel::onFilterMode,
                        onExpenseClick = onExpense
                    )
                    TripTab.BALANCES -> BalancesTab(state)
                    TripTab.PLAN -> PlanTab(
                        state = state,
                        onPay = viewModel::onPayClick,
                        onShare = { shareText(context, state.summary) }
                    )
                }
            }
        }
    }

    state.paymentForm?.let { form ->
        PaymentDialog(
            form = form,
            currency = state.currency,
            onAmountChange = viewModel::onPaymentAmountChange,
            onConfirm = viewModel::confirmPayment,
            onDismiss = viewModel::onPaymentCancel
        )
    }
    if (askClose) {
        ConfirmDialog(
            question = "Zamknąć wyjazd? Nie będzie już można dodawać ani zmieniać wydatków. " +
                "Spłaty nadal będzie można zapisywać.",
            confirmLabel = "Zamknij wyjazd",
            onConfirm = {
                askClose = false
                viewModel.closeTrip()
            },
            onDismiss = { askClose = false }
        )
    }
}

/** Menu z trzema kropkami. onCloseTrip == null: nie wolno zamknąć, więc nie ma tej pozycji. */
@Composable
private fun TripMenu(onSync: () -> Unit, onInvite: () -> Unit, onCloseTrip: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Więcej opcji")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Synchronizuj") },
                onClick = {
                    open = false
                    onSync()
                }
            )
            DropdownMenuItem(
                text = { Text("Zaproś uczestników") },
                onClick = {
                    open = false
                    onInvite()
                }
            )
            if (onCloseTrip != null) {
                DropdownMenuItem(
                    text = { Text("Zamknij wyjazd") },
                    onClick = {
                        open = false
                        onCloseTrip()
                    }
                )
            }
        }
    }
}

@Composable
private fun ExpensesTab(
    state: TripUiState,
    onFilterPerson: (String?) -> Unit,
    onFilterMode: (FilterMode) -> Unit,
    onExpenseClick: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TotalCard(state, Modifier.padding(16.dp))
        if (state.expenses.isNotEmpty()) {
            FilterChips(state, onFilterPerson, onFilterMode)
        }
        if (state.visibleExpenses.isEmpty()) {
            CenteredBox {
                Text(
                    text = if (state.expenses.isEmpty()) "Brak wydatków" else "Brak wydatków dla tego filtru",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // dolny margines, żeby przycisk nie zasłaniał ostatniego wydatku
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(state.visibleExpenses, key = { it.id }) { expense ->
                    ExpenseRow(
                        expense = expense,
                        currency = state.currency,
                        // w zamkniętym wyjeździe wydatków nie można edytować (FR-13)
                        modifier = Modifier.clickable(enabled = !state.closed) { onExpenseClick(expense.id) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun ExpenseRow(expense: ExpenseRowUi, currency: String, modifier: Modifier) {
    ListItem(
        modifier = modifier,
        leadingContent = { InitialAvatar(expense.payerName) },
        headlineContent = { Text(expense.description) },
        supportingContent = { Text("Płatnik: ${expense.payerName} · ${formatDate(expense.date)}") },
        trailingContent = {
            Text(formatMoney(expense.amountCents, currency), style = MaterialTheme.typography.titleMedium)
        }
    )
}

/** FR-08: najpierw osoba, potem czy chodzi o płacenie, czy o udział. */
@Composable
private fun FilterChips(
    state: TripUiState,
    onFilterPerson: (String?) -> Unit,
    onFilterMode: (FilterMode) -> Unit
) {
    val filter = state.filter
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = filter.personId == null,
                onClick = { onFilterPerson(null) },
                label = { Text("Wszyscy") }
            )
        }
        items(state.balances, key = { it.participantId }) { person ->
            FilterChip(
                selected = filter.personId == person.participantId,
                onClick = { onFilterPerson(person.participantId) },
                label = { Text(person.name) }
            )
        }
    }
    if (filter.personId != null) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = filter.mode == mode,
                    onClick = { onFilterMode(mode) },
                    label = { Text(mode.label) }
                )
            }
        }
    }
}

@Composable
internal fun TotalCard(state: TripUiState, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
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
internal fun CenteredBox(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
