package com.ansh.prmaterial.feature.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ansh.prmaterial.domain.model.AssetLine
import com.ansh.prmaterial.domain.model.AssetSection
import com.ansh.prmaterial.domain.model.MachineAsset
import com.ansh.prmaterial.domain.usecase.CreateAssetLineUseCase
import com.ansh.prmaterial.domain.usecase.DeleteMachineAssetUseCase
import com.ansh.prmaterial.domain.usecase.InitializeSharedAssetDirectoryUseCase
import com.ansh.prmaterial.domain.usecase.ObserveAssetLinesUseCase
import com.ansh.prmaterial.domain.usecase.ObserveAssetSectionsUseCase
import com.ansh.prmaterial.domain.usecase.ObserveLineMachinesUseCase
import com.ansh.prmaterial.domain.usecase.SaveMachineAssetUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AssetUiState(
    val sections: List<AssetSection> = emptyList(),
    val lines: List<AssetLine> = emptyList(),
    val machines: List<MachineAsset> = emptyList(),
    val sectionsLoading: Boolean = false,
    val linesLoading: Boolean = false,
    val machinesLoading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

@HiltViewModel
class AssetViewModel @Inject constructor(
    private val observeSections: ObserveAssetSectionsUseCase,
    private val observeLines: ObserveAssetLinesUseCase,
    private val observeMachines: ObserveLineMachinesUseCase,
    private val initializeSharedDirectory: InitializeSharedAssetDirectoryUseCase,
    private val createLine: CreateAssetLineUseCase,
    private val saveMachine: SaveMachineAssetUseCase,
    private val deleteMachine: DeleteMachineAssetUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(AssetUiState())
    val state = _state.asStateFlow()
    private var sectionsJob: Job? = null
    private var linesJob: Job? = null
    private var machinesJob: Job? = null
    private var observedSectionsUser: String? = null
    private var observedLinesKey: String? = null
    private var observedMachinesKey: String? = null
    private var initializedUser: String? = null

    fun initialize(userId: String, name: String) {
        if (initializedUser != userId) {
            viewModelScope.launch {
                try {
                    initializeSharedDirectory(userId, name)
                    initializedUser = userId
                }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Throwable) { _state.update { it.copy(error = failure.message ?: "Couldn't load shared asset folders.") } }
            }
        }
    }

    fun observeUserSections(userId: String) {
        if (observedSectionsUser == userId && sectionsJob?.isActive == true) return
        sectionsJob?.cancel(); observedSectionsUser = userId
        _state.update { it.copy(sections = emptyList(), sectionsLoading = true, error = null) }
        sectionsJob = viewModelScope.launch {
            observeSections(userId).catch { failure -> _state.update { it.copy(sectionsLoading = false, error = failure.message ?: "Couldn't load Sections.") } }
                .collect { sections -> _state.update { it.copy(sections = sections, sectionsLoading = false) } }
        }
    }

    fun observeSectionLines(userId: String, sectionId: String) {
        val key = "$userId:$sectionId"
        if (observedLinesKey == key && linesJob?.isActive == true) return
        linesJob?.cancel(); observedLinesKey = key
        _state.update { it.copy(lines = emptyList(), linesLoading = true, error = null) }
        linesJob = viewModelScope.launch {
            observeLines(userId, sectionId).catch { failure -> _state.update { it.copy(linesLoading = false, error = failure.message ?: "Couldn't load Lines.") } }
                .collect { lines -> _state.update { it.copy(lines = lines, linesLoading = false) } }
        }
    }

    fun observeLineMachines(userId: String, sectionId: String, lineId: String) {
        val key = "$userId:$sectionId:$lineId"
        if (observedMachinesKey == key && machinesJob?.isActive == true) return
        machinesJob?.cancel(); observedMachinesKey = key
        _state.update { it.copy(machines = emptyList(), machinesLoading = true, error = null) }
        machinesJob = viewModelScope.launch {
            observeMachines(userId, sectionId, lineId).catch { failure -> _state.update { it.copy(machinesLoading = false, error = failure.message ?: "Couldn't load machines.") } }
                .collect { machines -> _state.update { it.copy(machines = machines, machinesLoading = false) } }
        }
    }

    fun clearDetailObservers() {
        sectionsJob?.cancel(); linesJob?.cancel(); machinesJob?.cancel()
        observedSectionsUser = null; observedLinesKey = null; observedMachinesKey = null
        _state.update { it.copy(sections = emptyList(), lines = emptyList(), machines = emptyList(), sectionsLoading = false, linesLoading = false, machinesLoading = false) }
    }

    fun createLine(userId: String, section: AssetSection, line: String, onComplete: (AssetLine) -> Unit) = perform(
        action = { createLine(userId, section, line) }, onSuccess = onComplete
    )

    fun save(userId: String, sectionId: String, lineId: String, machine: MachineAsset, onSaved: (com.ansh.prmaterial.domain.model.AssetSaveResult) -> Unit) = perform(
        action = { saveMachine(userId, sectionId, lineId, machine) }, onSuccess = { result ->
            val message = if (result.duplicateMerged) {
                val detail = if (result.addedSpareNumbers == 0) "No new spare numbers were needed." else "${result.addedSpareNumbers} new spare number${if (result.addedSpareNumbers == 1) "" else "s"} added."
                "This machine already exists in this Line. $detail"
            } else "Machine saved."
            _state.update { it.copy(message = message) }
            onSaved(result)
        }
    )

    fun delete(userId: String, sectionId: String, lineId: String, machineId: String, onDeleted: () -> Unit) = perform(
        action = { deleteMachine(userId, sectionId, lineId, machineId) }, onSuccess = { onDeleted() }
    )

    fun clearError() = _state.update { it.copy(error = null) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun <T> perform(action: suspend () -> T, onSuccess: (T) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try { onSuccess(action()) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Throwable) { _state.update { it.copy(error = failure.message ?: "Couldn't save asset details.") } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
}
