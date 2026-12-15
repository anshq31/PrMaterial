package com.ansh.prmaterial.feature.assets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.ansh.prmaterial.domain.model.AssetLine
import com.ansh.prmaterial.domain.model.AssetSection
import com.ansh.prmaterial.domain.model.MachineAsset
import com.ansh.prmaterial.domain.model.MachineSpare
import java.time.Year
import java.util.UUID

private enum class AssetPage { SECTIONS, LINES, MACHINES, ADD_LINE, MACHINE_EDITOR }

@Composable
fun AssetsScreen(userId: String, userName: String) {
    val viewModel: AssetViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    var page by rememberSaveable { mutableStateOf(AssetPage.SECTIONS) }
    var selectedSection by remember { mutableStateOf<AssetSection?>(null) }
    var selectedLine by remember { mutableStateOf<AssetLine?>(null) }
    var editingMachine by remember { mutableStateOf<MachineAsset?>(null) }

    LaunchedEffect(userId, userName) { viewModel.initialize(userId, userName) }
    LaunchedEffect(page, userId) { viewModel.observeUserSections(userId) }
    LaunchedEffect(page, userId, selectedSection?.sectionId) {
        if (page == AssetPage.LINES || page == AssetPage.ADD_LINE || page == AssetPage.MACHINES || page == AssetPage.MACHINE_EDITOR) {
            selectedSection?.let { viewModel.observeSectionLines(userId, it.sectionId) }
        }
    }
    LaunchedEffect(page, userId, selectedSection?.sectionId, selectedLine?.lineId) {
        if (page == AssetPage.MACHINES || page == AssetPage.MACHINE_EDITOR) {
            val section = selectedSection
            val line = selectedLine
            if (section != null && line != null) viewModel.observeLineMachines(userId, section.sectionId, line.lineId)
        }
    }

    fun back() {
        viewModel.clearError()
        page = when (page) {
            AssetPage.SECTIONS -> AssetPage.SECTIONS
            AssetPage.ADD_LINE -> AssetPage.LINES
            AssetPage.LINES -> AssetPage.SECTIONS
            AssetPage.MACHINES -> AssetPage.LINES
            AssetPage.MACHINE_EDITOR -> AssetPage.MACHINES
        }
        if (page == AssetPage.SECTIONS) { selectedSection = null; selectedLine = null }
        if (page == AssetPage.LINES) selectedLine = null
        if (page != AssetPage.MACHINE_EDITOR) editingMachine = null
    }

    BackHandler(enabled = page != AssetPage.SECTIONS) { back() }

    when (page) {
        AssetPage.SECTIONS -> SectionsPage(
            sections = state.sections,
            loading = state.sectionsLoading,
            error = state.error,
            onSelect = { selectedSection = it; page = AssetPage.LINES }
        )
        AssetPage.ADD_LINE -> AddLinePage(
            section = selectedSection ?: return,
            lines = state.lines,
            busy = state.busy,
            error = state.error,
            onCancel = ::back,
            onContinue = { lineNumber ->
                val section = selectedSection ?: return@AddLinePage
                viewModel.createLine(userId, section, lineNumber) { line ->
                    selectedLine = line
                    page = AssetPage.MACHINES
                }
            }
        )
        AssetPage.LINES -> LinesPage(
            section = selectedSection ?: return,
            lines = state.lines,
            loading = state.linesLoading,
            error = state.error,
            onBack = ::back,
            onAddLine = { selectedLine = null; viewModel.clearMessage(); page = AssetPage.ADD_LINE },
            onSelect = { line -> selectedLine = line; page = AssetPage.MACHINES }
        )
        AssetPage.MACHINES -> MachinesPage(
            section = selectedSection ?: return,
            line = selectedLine ?: return,
            machines = state.machines,
            loading = state.machinesLoading,
            error = state.error,
            message = state.message,
            onBack = ::back,
            onAddMachine = { viewModel.clearMessage(); editingMachine = newMachine(); page = AssetPage.MACHINE_EDITOR },
            onEditMachine = { viewModel.clearMessage(); editingMachine = it; page = AssetPage.MACHINE_EDITOR }
        )
        AssetPage.MACHINE_EDITOR -> MachineEditorPage(
            initial = editingMachine ?: newMachine(),
            state = state,
            onBack = ::back,
            onSave = { machine ->
                val section = selectedSection ?: return@MachineEditorPage
                val line = selectedLine ?: return@MachineEditorPage
                viewModel.save(userId, section.sectionId, line.lineId, machine) { page = AssetPage.MACHINES; editingMachine = null }
            },
            onDelete = { machineId, deleted ->
                val section = selectedSection ?: return@MachineEditorPage
                val line = selectedLine ?: return@MachineEditorPage
                viewModel.delete(userId, section.sectionId, line.lineId, machineId) { deleted(); back() }
            }
        )
    }
}

@Composable
private fun SectionsPage(sections: List<AssetSection>, loading: Boolean, error: String?, onSelect: (AssetSection) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("Assets", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium)
        Text("Choose a section", color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
        else if (sections.isEmpty()) Text("No asset folders are available. Retry after checking your connection.", Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sections, key = { it.sectionId }) { section -> AssetListRow(section.sectionName, "Open lines", onClick = { onSelect(section) }) }
        }
    }
}

@Composable
private fun LinesPage(section: AssetSection, lines: List<AssetLine>, loading: Boolean, error: String?, onBack: () -> Unit, onAddLine: () -> Unit, onSelect: (AssetLine) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TextButton(onClick = onBack, Modifier.padding(top = 4.dp)) { Text("Assets") }
        Text(section.sectionName, style = MaterialTheme.typography.headlineMedium)
        Text("Line numbers", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onAddLine, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Add another line") }
        error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
        else if (lines.isEmpty()) Text("No Lines in this Section yet.", Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(lines, key = { it.lineId }) { line -> AssetListRow("Line ${line.lineNumber}", "Open machines", onClick = { onSelect(line) }) }
        }
    }
}

@Composable
private fun MachinesPage(section: AssetSection, line: AssetLine, machines: List<MachineAsset>, loading: Boolean, error: String?, message: String?, onBack: () -> Unit, onAddMachine: () -> Unit, onEditMachine: (MachineAsset) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TextButton(onClick = onBack, Modifier.padding(top = 4.dp)) { Text("Lines") }
        Text("Line ${line.lineNumber}", style = MaterialTheme.typography.headlineMedium)
        Text(section.sectionName, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onAddMachine, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Add machine") }
        message?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.secondary) }
        error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
        if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
        else if (machines.isEmpty()) Text("No machines added to this Line yet.", Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(machines, key = { it.machineId }) { machine -> MachineCard(machine, editable = true) { onEditMachine(machine) } }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun AddLinePage(section: AssetSection, lines: List<AssetLine>, busy: Boolean, error: String?, onCancel: () -> Unit, onContinue: (String) -> Unit) {
    var line by rememberSaveable(section.sectionId) { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val matchingLine = lines.firstOrNull { it.lineNumber.equals(line.trim(), ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TextButton(onClick = onCancel, Modifier.padding(top = 4.dp)) { Text("Cancel") }
        Text("Add a line", style = MaterialTheme.typography.headlineMedium)
        Text(section.sectionName, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        AssetTextField(line, { line = it; validationError = null }, "Line number", modifier = Modifier.padding(top = 16.dp))
        if (matchingLine != null) Text("This line already exists. Continue to open it.", Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.secondary)
        validationError?.let { Text(it, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error) }
        error?.let { Text(it, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.weight(1f))
        Button(onClick = {
            validationError = if (line.isBlank()) "Enter a Line number." else null
            if (validationError == null) onContinue(line.trim())
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            if (busy) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp) else Text(if (matchingLine == null) "Continue to machines" else "Open line")
        }
    }
}

@Composable
private fun AssetListRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MachineCard(machine: MachineAsset, editable: Boolean, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth().then(if (editable) Modifier.clickable(onClick = onEdit) else Modifier), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text("${machine.manufacturer} · ${machine.modelNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Year ${machine.manufacturingYear} · Serial ${machine.serialNumber}", Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (machine.spares.isNotEmpty()) {
                Text("Spares", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
                machine.spares.forEach { spare -> Text(spare.spareNumber, Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (editable) Text("Tap to edit", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MachineEditorPage(initial: MachineAsset, state: AssetUiState, onBack: () -> Unit, onSave: (MachineAsset) -> Unit, onDelete: (String, () -> Unit) -> Unit) {
    var model by rememberSaveable(initial.machineId) { mutableStateOf(initial.modelNumber) }
    var manufacturer by rememberSaveable(initial.machineId) { mutableStateOf(initial.manufacturer) }
    var year by rememberSaveable(initial.machineId) { mutableStateOf(initial.manufacturingYear.takeIf { it > 0 }?.toString().orEmpty()) }
    var serial by rememberSaveable(initial.machineId) { mutableStateOf(initial.serialNumber) }
    var spares by remember(initial.machineId) { mutableStateOf(initial.spares) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TextButton(onClick = onBack, Modifier.padding(top = 4.dp)) { Text("Cancel") }
        Text(if (initial.modelNumber.isBlank() && initial.serialNumber.isBlank()) "Add machine" else "Edit machine", style = MaterialTheme.typography.headlineSmall)
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AssetTextField(model, { model = it }, "Model number") }
            item { AssetTextField(manufacturer, { manufacturer = it }, "Manufacturer") }
            item { AssetTextField(year, { year = it.filter(Char::isDigit).take(4) }, "Year of manufacturing", KeyboardType.Number) }
            item { AssetTextField(serial, { serial = it }, "Serial number") }
            item { Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Spares", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { if (spares.size < 200) spares = spares + MachineSpare(UUID.randomUUID().toString(), "") }, enabled = spares.size < 200) { Text("Add spare") }
            } }
            items(spares, key = { it.spareId }) { spare -> Row(verticalAlignment = Alignment.CenterVertically) {
                AssetTextField(spare.spareNumber, { value -> spares = spares.map { if (it.spareId == spare.spareId) it.copy(spareNumber = value) else it } }, "Spare number", modifier = Modifier.weight(1f))
                TextButton(onClick = { spares = spares.filterNot { it.spareId == spare.spareId } }) { Text("Remove") }
            } }
            validationError?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
            state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        }
        Button(onClick = {
            val parsedYear = year.toIntOrNull()
            validationError = when {
                model.isBlank() || manufacturer.isBlank() -> "Model number and Manufacturer are required."
                parsedYear == null || parsedYear !in 1800..Year.now().value -> "Enter a valid manufacturing year."
                serial.isBlank() -> "Serial number is required."
                spares.any { it.spareNumber.isBlank() } -> "Enter a spare number or remove the empty row."
                else -> null
            }
            if (validationError == null && parsedYear != null) onSave(initial.copy(modelNumber = model.trim(), manufacturer = manufacturer.trim(), manufacturingYear = parsedYear, serialNumber = serial.trim(), spares = spares.map { it.copy(spareNumber = it.spareNumber.trim()) }))
        }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
            if (state.busy) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp) else Text("Save machine")
        }
        if (initial.modelNumber.isNotBlank() || initial.serialNumber.isNotBlank()) OutlinedButton(onClick = { confirmDelete = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text("Delete machine") }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete this machine?") }, text = { Text("Its spare-number records will also be removed.") }, confirmButton = { TextButton(enabled = !state.busy, onClick = { onDelete(initial.machineId) { confirmDelete = false } }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}

@Composable
private fun AssetTextField(value: String, onValueChange: (String) -> Unit, label: String, keyboardType: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        })
    )
}

private fun newMachine() = MachineAsset("new-${UUID.randomUUID()}", "", "", 0, "")
