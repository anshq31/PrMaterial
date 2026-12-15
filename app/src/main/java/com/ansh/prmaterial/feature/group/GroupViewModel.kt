package com.ansh.prmaterial.feature.group

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ansh.prmaterial.domain.model.Group
import com.ansh.prmaterial.domain.model.GroupMember
import com.ansh.prmaterial.domain.repository.GroupRepository
import com.ansh.prmaterial.domain.usecase.CreateGroupUseCase
import com.ansh.prmaterial.domain.usecase.JoinGroupUseCase
import com.ansh.prmaterial.domain.usecase.DeleteGroupUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GroupUiState(
    val groups: List<Group> = emptyList(),
    val selectedGroup: Group? = null,
    val members: List<GroupMember> = emptyList(),
    val busy: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class GroupViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val createGroup: CreateGroupUseCase,
    private val joinGroup: JoinGroupUseCase,
    private val deleteGroup: DeleteGroupUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(GroupUiState())
    val state = _state.asStateFlow()
    private var groupsJob: Job? = null
    private var membersJob: Job? = null
    private var groupJob: Job? = null
    private var observedGroupId: String? = null
    private var observedMembersKey: String? = null

    fun observeGroups(userId: String) {
        if (groupsJob?.isActive == true) return
        groupsJob = viewModelScope.launch {
            repository.observeMyGroups(userId).catch { error ->
                _state.update { it.copy(loading = false, error = error.message ?: "Couldn't load organisations.") }
            }.collect { groups ->
                _state.update { it.copy(groups = groups, loading = false) }
            }
        }
    }

    fun observeMembers(groupId: String, enabled: Boolean = true) {
        val key = "$groupId:$enabled"
        if (observedMembersKey == key && membersJob?.isActive == true) return
        membersJob?.cancel()
        observedMembersKey = key
        if (!enabled) {
            _state.update { it.copy(members = emptyList()) }
            return
        }
        _state.update { it.copy(members = emptyList()) }
        membersJob = viewModelScope.launch {
            repository.observeMembers(groupId).catch { error ->
                _state.update { it.copy(error = error.message ?: "Couldn't load group members.") }
            }.collect { members -> _state.update { it.copy(members = members) } }
        }
    }

    fun observeGroup(groupId: String) {
        if (observedGroupId == groupId && groupJob?.isActive == true) return
        groupJob?.cancel()
        observedGroupId = groupId
        _state.update { it.copy(selectedGroup = null, members = emptyList()) }
        groupJob = viewModelScope.launch {
            repository.observeGroup(groupId).catch { error ->
                _state.update { it.copy(error = error.message ?: "Couldn't load this organisation.") }
            }.collect { group -> _state.update { it.copy(selectedGroup = group) } }
        }
    }

    fun create(name: String, description: String?, onCreated: (Group) -> Unit) = perform(
        action = { createGroup(name, description) }, onSuccess = onCreated
    )

    fun join(code: String, onJoined: (Group) -> Unit) = perform(
        action = { joinGroup(code) }, onSuccess = onJoined
    )

    fun delete(groupId: String, onDeleted: () -> Unit = {}) = perform(
        action = { deleteGroup(groupId) }, onSuccess = { onDeleted() }
    )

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
