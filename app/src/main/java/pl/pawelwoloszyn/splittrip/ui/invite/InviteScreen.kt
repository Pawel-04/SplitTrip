package pl.pawelwoloszyn.splittrip.ui.invite

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import pl.pawelwoloszyn.splittrip.domain.Participant
import pl.pawelwoloszyn.splittrip.ui.common.InitialAvatar
import pl.pawelwoloszyn.splittrip.ui.common.QrCode
import pl.pawelwoloszyn.splittrip.ui.common.shareText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteScreen(viewModel: InviteViewModel, onBack: () -> Unit, onGoToTrip: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Zaproś uczestników") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Button(
                onClick = onGoToTrip,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)
            ) { Text("Przejdź do wyjazdu") }
        }
    ) { innerPadding ->
        LazyColumn(
            // imePadding: lista kończy się nad klawiaturą, więc pole „Dodaj osobę” jest widoczne
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                CodeCard(
                    code = state.inviteCode,
                    onCopy = {
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipData.newPlainText("Kod wyjazdu", state.inviteCode).toClipEntry()
                            )
                            snackbar.showSnackbar(
                                message = "Skopiowano do schowka",
                                actionLabel = "OK",
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    onShare = {
                        shareText(
                            context,
                            "Dołącz do wyjazdu „${state.tripName}” w SplitTrip. Kod: ${state.inviteCode}"
                        )
                    }
                )
            }
            item {
                Text(
                    text = "Uczestnicy (${state.participants.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                )
            }
            items(state.participants, key = { it.id }) { person ->
                PersonRow(person)
                HorizontalDivider()
            }
            if (!state.closed) {
                item {
                    AddPersonField(
                        name = state.newName,
                        error = state.nameError,
                        onNameChange = viewModel::onNameChange,
                        onAdd = viewModel::addPerson
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeCard(code: String, onCopy: () -> Unit, onShare: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pokaż kod lub QR osobom, które mają dołączyć")
            // przy pierwszym rysowaniu kodu jeszcze nie ma
            if (code.isNotEmpty()) QrCode(code)
            Text(code, style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCopy) { Text("Kopiuj kod") }
                Button(onClick = onShare) { Text("Udostępnij kod") }
            }
        }
    }
}

@Composable
private fun PersonRow(person: Participant) {
    ListItem(
        leadingContent = { InitialAvatar(person.displayName) },
        headlineContent = { Text(person.displayName) },
        trailingContent = {
            if (person.isOrganizer) {
                AssistChip(onClick = {}, label = { Text("Organizator") })
            }
        }
    )
}

@Composable
private fun AddPersonField(
    name: String,
    error: String?,
    onNameChange: (String) -> Unit,
    onAdd: () -> Unit
) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text("Dodaj osobę") },
        singleLine = true,
        isError = error != null,
        supportingText = { Text(error ?: "Np. kogoś, kto nie ma aplikacji") },
        trailingIcon = {
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = "Dodaj osobę do wyjazdu")
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onAdd() }),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    )
}
