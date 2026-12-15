package com.ansh.prmaterial.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ansh.prmaterial.domain.model.InventoryStockItem
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.usecase.ObserveGroupInventoryUseCase
import com.ansh.prmaterial.domain.usecase.AdjustInventoryQuantityUseCase
import com.ansh.prmaterial.domain.usecase.AddCustomInventoryItemUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InventoryUiState(
    val items: List<InventoryStockItem> = emptyList(),
    val busyItemIds: Set<String> = emptySet(),
    val addingCustomItem: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val observeInventory: ObserveGroupInventoryUseCase,
    private val adjustInventoryQuantity: AdjustInventoryQuantityUseCase,
    private val addCustomInventoryItem: AddCustomInventoryItemUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(InventoryUiState())
    val state = _state.asStateFlow()
    private var inventoryJob: Job? = null
    private var observedGroupId: String? = null

    fun observe(groupId: String) {
        if (observedGroupId == groupId && inventoryJob?.isActive == true) return
        inventoryJob?.cancel()
        observedGroupId = groupId
        _state.update { it.copy(items = emptyList(), loading = true, error = null) }
        inventoryJob = viewModelScope.launch {
            observeInventory(groupId)
                .catch { error -> _state.update { it.copy(loading = false, error = error.message ?: "Couldn't load Inventory.") } }
                .collect { items -> _state.update { it.copy(items = items, loading = false, error = null) } }
        }
    }

    fun adjustTakenQuantity(
        groupId: String,
        item: InventoryStockItem,
        delta: Double,
        onSuccess: () -> Unit = {}
    ) {
        if (item.inventoryId in _state.value.busyItemIds) return
        viewModelScope.launch {
            _state.update { it.copy(busyItemIds = it.busyItemIds + item.inventoryId, error = null) }
            try {
                adjustInventoryQuantity(groupId, item.inventoryId, delta)
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(error = error.message ?: "Couldn't update this inventory item.") }
            } finally {
                _state.update { it.copy(busyItemIds = it.busyItemIds - item.inventoryId) }
            }
        }
    }

    fun addCustomItem(groupId: String, item: InventoryItem, onSuccess: () -> Unit = {}) {
        if (_state.value.addingCustomItem) return
        viewModelScope.launch {
            _state.update { it.copy(addingCustomItem = true, error = null) }
            try {
                addCustomInventoryItem(groupId, item)
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(error = error.message ?: "Couldn't add this inventory item.") }
            } finally {
                _state.update { it.copy(addingCustomItem = false) }
            }
        }
    }
}
