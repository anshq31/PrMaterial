package com.ansh.prmaterial.domain.repository

import com.ansh.prmaterial.domain.model.Group
import com.ansh.prmaterial.domain.model.GroupMember
import com.ansh.prmaterial.domain.model.AssetSaveResult
import com.ansh.prmaterial.domain.model.AssetLine
import com.ansh.prmaterial.domain.model.AssetSection
import com.ansh.prmaterial.domain.model.MachineAsset
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.InventoryStockItem
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.StatusTransition
import com.ansh.prmaterial.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<UserProfile?>
    suspend fun signIn(email: String, password: String): UserProfile
    suspend fun signInWithGoogleIdToken(idToken: String): UserProfile
    suspend fun signUp(name: String, email: String, password: String): UserProfile
    suspend fun signOut()
}

interface GroupRepository {
    suspend fun createGroup(organisationName: String, description: String?): Group
    suspend fun joinGroup(joinCode: String): Group
    fun observeMyGroups(userId: String): Flow<List<Group>>
    fun observeGroup(groupId: String): Flow<Group>
    fun observeMembers(groupId: String): Flow<List<GroupMember>>
    suspend fun deleteGroup(groupId: String)
}

interface RequestRepository {
    suspend fun createDraft(groupId: String, title: String?): InventoryRequest
    suspend fun saveDraft(request: InventoryRequest)
    suspend fun submitRequest(groupId: String, requestId: String)
    suspend fun requestModifications(groupId: String, requestId: String, note: String)
    suspend fun updateStatus(groupId: String, requestId: String, status: RequestStatus, note: String?)
    suspend fun deleteDraft(groupId: String, requestId: String)
    fun observeMemberRequests(groupId: String, userId: String): Flow<List<InventoryRequest>>
    fun observeGroupRequests(groupId: String): Flow<List<InventoryRequest>>
    suspend fun loadRequestsForExport(groupId: String, userId: String? = null): List<InventoryRequest>
    fun observeRequest(groupId: String, requestId: String): Flow<InventoryRequest>
    fun observeStatusHistory(groupId: String, requestId: String): Flow<List<StatusTransition>>
}

interface InventoryRepository {
    fun observeGroupInventory(groupId: String): Flow<List<InventoryStockItem>>
    suspend fun adjustTakenQuantity(groupId: String, inventoryId: String, delta: Double)
    suspend fun addCustomInventoryItem(groupId: String, item: InventoryItem)
}

interface AssetRepository {
    fun observeSections(userId: String): Flow<List<AssetSection>>
    fun observeLines(userId: String, sectionId: String): Flow<List<AssetLine>>
    fun observeMachines(userId: String, sectionId: String, lineId: String): Flow<List<MachineAsset>>
    suspend fun initializeSharedDirectory(userId: String, name: String)
    suspend fun createLine(userId: String, section: AssetSection, lineNumber: String): AssetLine
    suspend fun saveMachine(userId: String, sectionId: String, lineId: String, machine: MachineAsset): AssetSaveResult
    suspend fun deleteMachine(userId: String, sectionId: String, lineId: String, machineId: String)
}

interface ExportRepository {
    suspend fun exportRequests(organisationName: String, exportDate: String, requests: List<InventoryRequest>): ByteArray
}
