package com.ansh.prmaterial.feature.requests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.StatusTransition
import com.ansh.prmaterial.domain.repository.RequestRepository
import com.ansh.prmaterial.domain.usecase.CreateDraftUseCase
import com.ansh.prmaterial.domain.usecase.DeleteDraftUseCase
import com.ansh.prmaterial.domain.usecase.ExportRequestsToExcelUseCase
import com.ansh.prmaterial.domain.usecase.RequestModificationsUseCase
import com.ansh.prmaterial.domain.usecase.SaveDraftUseCase
import com.ansh.prmaterial.domain.usecase.SubmitRequestUseCase
import com.ansh.prmaterial.domain.usecase.UpdateRequestStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RequestUiState(
    val requests: List<InventoryRequest> = emptyList(),
    val history: List<StatusTransition> = emptyList(),
    val busy: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class RequestViewModel @Inject constructor(
    private val repository: RequestRepository,
    private val createDraft: CreateDraftUseCase,
    private val saveDraft: SaveDraftUseCase,
    private val submitRequest: SubmitRequestUseCase,
    private val updateStatus: UpdateRequestStatusUseCase,
    private val requestModifications: RequestModificationsUseCase,
    private val deleteDraft: DeleteDraftUseCase,
    private val exportExcel: ExportRequestsToExcelUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(RequestUiState())
    val state = _state.asStateFlow()
    private var requestJob: Job? = null
    private var historyJob: Job? = null
    private var observedKey: String? = null

    fun observe(groupId: String, userId: String, isOwner: Boolean) {
        val key = "$groupId:$userId:$isOwner"
        if (observedKey == key && requestJob?.isActive == true) return
        requestJob?.cancel()
        observedKey = key
        _state.update { it.copy(requests = emptyList(), loading = true) }
        requestJob = viewModelScope.launch {
            val requests = if (isOwner) repository.observeGroupRequests(groupId)
            else repository.observeMemberRequests(groupId, userId)
            requests.catch { error -> _state.update { it.copy(loading = false, error = error.message ?: "Couldn't load requests.") } }
                .collect { values -> _state.update { it.copy(requests = values, loading = false) } }
        }
    }

    fun observeRequestDetails(groupId: String, requestId: String) {
        val key = "detail:$groupId:$requestId"
        if (observedKey == key && requestJob?.isActive == true) return
        requestJob?.cancel()
        observedKey = key
        _state.update { it.copy(requests = emptyList(), loading = true, error = null) }
        requestJob = viewModelScope.launch {
            repository.observeRequest(groupId, requestId).catch { error ->
                _state.update { it.copy(loading = false, error = error.message ?: "Couldn't load request.") }
            }.collect { value -> _state.update { it.copy(requests = listOf(value), loading = false) } }
        }
    }

    fun observeHistory(groupId: String, requestId: String) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            repository.observeStatusHistory(groupId, requestId).catch { error ->
                _state.update { it.copy(error = error.message ?: "Couldn't load status history.") }
            }.collect { values -> _state.update { it.copy(history = values) } }
        }
    }

    fun create(groupId: String, title: String?, onCreated: (InventoryRequest) -> Unit) = perform(
        { createDraft(groupId, title) }, onCreated
    )
    fun save(request: InventoryRequest, onSaved: () -> Unit = {}) = perform({ saveDraft(request); Unit }, { onSaved() })
    fun submit(groupId: String, requestId: String, onSubmitted: () -> Unit = {}) = perform(
        { submitRequest(groupId, requestId); Unit }, { onSubmitted() }
    )
    fun setStatus(groupId: String, requestId: String, status: RequestStatus, note: String? = null, onDone: () -> Unit = {}) = perform(
        { updateStatus(groupId, requestId, status, note); Unit }, { onDone() }
    )
    fun requestEdits(groupId: String, requestId: String, note: String, onDone: () -> Unit = {}) = perform(
        { requestModifications(groupId, requestId, note); Unit }, { onDone() }
    )
    fun removeDraft(groupId: String, requestId: String, onDone: () -> Unit = {}) = perform(
        { deleteDraft(groupId, requestId); Unit }, { onDone() }
    )
    fun export(groupId: String, userId: String, organisationName: String, exportDate: String, onReady: (ByteArray) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                val requests = repository.loadRequestsForExport(groupId, userId)
                onReady(exportExcel(organisationName, exportDate, requests))
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Throwable) { _state.update { it.copy(error = error.message ?: "Excel export failed.") } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    fun clearError() = _state.update { it.copy(error = null) }

    private fun <T> perform(action: suspend () -> T, onSuccess: (T) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try { onSuccess(action()) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Throwable) { _state.update { it.copy(error = error.message ?: "Please retry.") } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
}
