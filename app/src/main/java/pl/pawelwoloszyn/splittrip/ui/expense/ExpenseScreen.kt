package pl.pawelwoloszyn.splittrip.ui.expense

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.pawelwoloszyn.splittrip.domain.currencySymbol
import pl.pawelwoloszyn.splittrip.domain.formatMoney
import pl.pawelwoloszyn.splittrip.ui.common.DateField
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseScreen(viewModel: ExpenseViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.done) {
        if (state.done) onClose()
    }

    // UC-04, 4a: pytamy tylko wtedy, gdy jest co stracić
    val tryClose = { if (state.changed) askDiscard = true else onClose() }
    BackHandler(enabled = state.changed) { askDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.editing) "Edytuj wydatek" else "Nowy wydatek") },
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Default.Close, contentDescription = "Zamknij")
                    }
                },
                actions = {
                    if (state.editing) {
                        IconButton(onClick = { askDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Usuń wydatek")
                        }
                    }
                    TextButton(onClick = viewModel::save, enabled = !state.saving) { Text("Zapisz") }
                }
            )
        }
    ) { innerPadding ->
        if (!state.loading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MainFields(state, viewModel)
                SplitSection(state, viewModel)
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Zapisz wydatek") }
            }
        }
    }

    if (askDiscard) {
        ConfirmDialog(
            question = "Odrzucić wprowadzone dane?",
            confirmLabel = "Odrzuć",
            onConfirm = onClose,
            onDismiss = { askDiscard = false }
        )
    }
    if (askDelete) {
        ConfirmDialog(
            question = "Usunąć ten wydatek? Salda zostaną przeliczone.",
            confirmLabel = "Usuń",
            onConfirm = {
                askDelete = false
                viewModel.delete()
            },
            onDismiss = { askDelete = false }
        )
    }
}

@Composable
private fun MainFields(state: ExpenseUiState, viewModel: ExpenseViewModel) {
    val form = state.form
    OutlinedTextField(
        value = form.description,
        onValueChange = viewModel::onDescriptionChange,
        label = { Text("Opis") },
        singleLine = true,
        isError = state.descriptionError != null,
        supportingText = state.descriptionError?.let { message -> { Text(message) } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = form.amountText,
        onValueChange = viewModel::onAmountChange,
        label = { Text("Kwota") },
        suffix = { Text(currencySymbol(state.currency)) },
        singleLine = true,
        isError = state.amountError != null,
        supportingText = state.amountError?.let { message -> { Text(message) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
    PayerField(form, viewModel::onPayerChange)
    DateField("Data", form.date, viewModel::onDateChange, Modifier.fillMaxWidth())
}

/** Pole z rozwijaną listą osób. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayerField(form: ExpenseForm, onPayerChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = form.people.firstOrNull { it.id == form.payerId }?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text("Płatnik") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            form.people.forEach { person ->
                DropdownMenuItem(
                    text = { Text(person.name) },
                    onClick = {
                        onPayerChange(person.id)
                        open = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitSection(state: ExpenseUiState, viewModel: ExpenseViewModel) {
    val form = state.form
    Text("Podział", style = MaterialTheme.typography.titleMedium)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SplitMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = form.mode == mode,
                onClick = { viewModel.onModeChange(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, SplitMode.entries.size)
            ) { Text(mode.label, maxLines = 1) }
        }
    }

    Text("Kto brał udział", style = MaterialTheme.typography.titleMedium)
    val preview = form.preview()
    Column {
        form.people.forEach { person ->
            PersonRow(person, form.mode, preview[person.id], state.currency, viewModel)
            HorizontalDivider()
        }
    }

    val left = form.leftCents
    when {
        state.splitError != null -> Text(state.splitError, color = MaterialTheme.colorScheme.error)
        form.mode == SplitMode.AMOUNTS && left != null ->
            Text("Do rozdzielenia: ${formatMoney(left, state.currency)}")
    }
}

@Composable
private fun PersonRow(
    person: PersonUi,
    mode: SplitMode,
    shareCents: Long?,
    currency: String,
    viewModel: ExpenseViewModel
) {
    ListItem(
        // cały wiersz działa jak checkbox, łatwiej trafić palcem
        modifier = Modifier.toggleable(
            value = person.selected,
            role = Role.Checkbox,
            onValueChange = { viewModel.onPersonToggle(person.id) }
        ),
        leadingContent = { InitialAvatar(person.name) },
        headlineContent = { Text(person.name) },
        supportingContent = {
            when {
                !person.selected -> Text("nie bierze udziału")
                shareCents != null -> Text(formatMoney(shareCents, currency))
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (person.selected && mode == SplitMode.AMOUNTS) {
                    OutlinedTextField(
                        value = person.amountText,
                        onValueChange = { viewModel.onPersonAmountChange(person.id, it) },
                        placeholder = { Text("0,00") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .width(110.dp)
                            .semantics { contentDescription = "Kwota: ${person.name}" }
                    )
                }
                if (person.selected && mode == SplitMode.WEIGHTS) {
                    WeightStepper(person) { viewModel.onWeightChange(person.id, it) }
                }
                // null: kliknięcia obsługuje cały wiersz
                Checkbox(checked = person.selected, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
            }
        }
    )
}

@Composable
private fun WeightStepper(person: PersonUi, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = { onChange(person.weight - 1) },
            enabled = person.weight > 1,
            modifier = Modifier.semantics { contentDescription = "Mniej udziałów: ${person.name}" }
        ) { Text("−") }
        Text("${person.weight}", modifier = Modifier.padding(horizontal = 8.dp))
        FilledTonalIconButton(
            onClick = { onChange(person.weight + 1) },
            modifier = Modifier.semantics { contentDescription = "Więcej udziałów: ${person.name}" }
        ) { Text("+") }
    }
}

@Composable
private fun ConfirmDialog(
    question: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(question) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}
