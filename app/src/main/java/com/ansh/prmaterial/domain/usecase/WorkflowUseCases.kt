package com.ansh.prmaterial.domain.usecase

import com.ansh.prmaterial.domain.model.Group
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.InventorySections
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.InventoryStockItem
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.UserProfile
import com.ansh.prmaterial.domain.repository.AuthRepository
import com.ansh.prmaterial.domain.repository.GroupRepository
import com.ansh.prmaterial.domain.repository.ExportRepository
import com.ansh.prmaterial.domain.repository.RequestRepository
import com.ansh.prmaterial.domain.repository.InventoryRepository
import com.ansh.prmaterial.domain.repository.AssetRepository
import com.ansh.prmaterial.domain.model.MachineAsset
import com.ansh.prmaterial.domain.model.AssetSection
import com.ansh.prmaterial.domain.model.AssetLine
import com.ansh.prmaterial.domain.model.AssetSaveResult
import kotlinx.coroutines.flow.Flow

class SignInUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke(email: String, password: String): UserProfile {
        require(email.isNotBlank()) { "Enter your email address." }
        require(password.isNotEmpty()) { "Enter your password." }
        return auth.signIn(email.trim(), password)
    }
}

class SignUpUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke(name: String, email: String, password: String): UserProfile {
        require(name.isNotBlank()) { "Enter your name." }
        require(name.trim().length <= 120) { "Names can be up to 120 characters." }
        require(email.isNotBlank()) { "Enter your email address." }
        require(password.length >= 6) { "Password must contain at least six characters." }
        return auth.signUp(name.trim(), email.trim(), password)
    }
}

class SignOutUseCase(private val auth: AuthRepository) {
    suspend operator fun invoke() = auth.signOut()
}

class CreateGroupUseCase(private val groups: GroupRepository) {
    suspend operator fun invoke(name: String, description: String?): Group {
        require(name.isNotBlank()) { "Enter an organisation name." }
        return groups.createGroup(name.trim(), description?.trim()?.takeIf(String::isNotEmpty))
    }
}

class JoinGroupUseCase(private val groups: GroupRepository) {
    suspend operator fun invoke(joinCode: String): Group {
        require(joinCode.isNotBlank()) { "Enter a join code." }
        return groups.joinGroup(joinCode.trim().uppercase())
    }
}

class DeleteGroupUseCase(private val groups: GroupRepository) {
    suspend operator fun invoke(groupId: String) {
        require(groupId.isNotBlank()) { "Choose an organisation to delete." }
        groups.deleteGroup(groupId)
    }
}

class CreateDraftUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(groupId: String, title: String?) = requests.createDraft(groupId, title)
}

class SaveDraftUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(request: InventoryRequest) {
        require(request.status == RequestStatus.DRAFT) { "Only a draft can be edited." }
        require(request.items.size <= 400) { "A request can contain up to 400 items." }
        require(request.title.isNullOrBlank() || request.title.length <= 120) { "Request titles can be up to 120 characters." }
        require(request.createdByName.isNotBlank() && request.createdByName.length <= 120) { "Your profile name must be between 1 and 120 characters." }
        require(request.items.all(::isValidItem)) { "Check each item: description (up to 500 characters), quantity (up to 1,000,000), date, and optional field limits." }
        val snapshotBytes = request.items.sumOf { item ->
            listOfNotNull(item.itemId, item.date, item.description, item.model, item.partNumber,
                item.uom.name, item.remark, item.inventorySection).sumOf { it.toByteArray(Charsets.UTF_8).size.toLong() } + 160L
        }
        require(snapshotBytes <= 650_000L) { "Shorten the item details so this request can be saved safely." }
        requests.saveDraft(request)
    }

    private fun isValidItem(item: InventoryItem) =
        item.description.isNotBlank() && item.description.length <= 500
            && item.date.length == 10
            && (item.model.isNullOrBlank() || item.model.length <= 100)
            && (item.partNumber.isNullOrBlank() || item.partNumber.length <= 100)
            && (item.remark.isNullOrBlank() || item.remark.length <= 500)
            && item.quantity.isFinite() && item.quantity > 0 && item.quantity <= 1_000_000.0
            && item.inventorySection in InventorySections.all
}

class SubmitRequestUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(groupId: String, requestId: String) = requests.submitRequest(groupId, requestId)
}

class UpdateRequestStatusUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(groupId: String, requestId: String, status: RequestStatus, note: String? = null) {
        require(status != RequestStatus.DRAFT && status != RequestStatus.SUBMITTED) {
            "Owners can move requests through review, approval, PR raised, rejection, and completion."
        }
        requests.updateStatus(groupId, requestId, status, note)
    }
}

class ObserveGroupInventoryUseCase(private val inventory: InventoryRepository) {
    operator fun invoke(groupId: String): Flow<List<InventoryStockItem>> = inventory.observeGroupInventory(groupId)
}

class AdjustInventoryQuantityUseCase(private val inventory: InventoryRepository) {
    suspend operator fun invoke(groupId: String, inventoryId: String, delta: Double) {
        require(groupId.isNotBlank() && inventoryId.isNotBlank()) { "Choose an inventory item." }
        require(delta.isFinite() && delta != 0.0) { "Choose a valid quantity adjustment." }
        inventory.adjustTakenQuantity(groupId, inventoryId, delta)
    }
}

class AddCustomInventoryItemUseCase(private val inventory: InventoryRepository) {
    suspend operator fun invoke(groupId: String, item: InventoryItem) {
        require(groupId.isNotBlank()) { "Choose an organisation." }
        require(item.inventorySection in InventorySections.all) { "Choose PU Belts, Bearing, or Spares." }
        require(item.description.isNotBlank()) { "Enter an item description." }
        require(item.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "Choose a valid date." }
        require(item.quantity.isFinite() && item.quantity > 0.0) { "Enter a quantity greater than zero." }
        inventory.addCustomInventoryItem(groupId, item)
    }
}

class ObserveAssetSectionsUseCase(private val assets: AssetRepository) {
    operator fun invoke(userId: String) = assets.observeSections(userId)
}

class ObserveAssetLinesUseCase(private val assets: AssetRepository) {
    operator fun invoke(userId: String, sectionId: String) = assets.observeLines(userId, sectionId)
}

class ObserveLineMachinesUseCase(private val assets: AssetRepository) {
    operator fun invoke(userId: String, sectionId: String, lineId: String) = assets.observeMachines(userId, sectionId, lineId)
}

class InitializeSharedAssetDirectoryUseCase(private val assets: AssetRepository) {
    suspend operator fun invoke(userId: String, name: String) = assets.initializeSharedDirectory(userId, name)
}

class CreateAssetLineUseCase(private val assets: AssetRepository) {
    suspend operator fun invoke(userId: String, section: AssetSection, lineNumber: String): AssetLine {
        require(userId.isNotBlank() && section.sectionId.isNotBlank() && lineNumber.isNotBlank()) { "Enter a Line number." }
        return assets.createLine(userId, section, lineNumber.trim())
    }
}

class SaveMachineAssetUseCase(private val assets: AssetRepository) {
    suspend operator fun invoke(userId: String, sectionId: String, lineId: String, machine: MachineAsset): AssetSaveResult {
        require(userId.isNotBlank() && sectionId.isNotBlank() && lineId.isNotBlank()) { "Choose a Section and Line." }
        require(machine.modelNumber.isNotBlank() && machine.manufacturer.isNotBlank()) { "Model number and Manufacturer are required." }
        require(machine.serialNumber.isNotBlank()) { "Serial number is required." }
        require(machine.manufacturingYear in 1800..java.time.Year.now().value) { "Enter a valid manufacturing year." }
        require(machine.spares.size <= 200) { "A machine can have at most 200 spare numbers." }
        require(machine.spares.all { it.spareNumber.isNotBlank() }) { "Spare numbers cannot be empty." }
        return assets.saveMachine(userId, sectionId, lineId, machine)
    }
}

class DeleteMachineAssetUseCase(private val assets: AssetRepository) {
    suspend operator fun invoke(userId: String, sectionId: String, lineId: String, machineId: String) {
        require(userId.isNotBlank() && sectionId.isNotBlank() && lineId.isNotBlank() && machineId.isNotBlank()) { "Choose a machine to delete." }
        assets.deleteMachine(userId, sectionId, lineId, machineId)
    }
}

class RequestModificationsUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(groupId: String, requestId: String, note: String) {
        require(note.isNotBlank()) { "Explain what needs to be changed." }
        requests.requestModifications(groupId, requestId, note.trim())
    }
}

class DeleteDraftUseCase(private val requests: RequestRepository) {
    suspend operator fun invoke(groupId: String, requestId: String) = requests.deleteDraft(groupId, requestId)
}

class ExportRequestsToExcelUseCase(private val exports: ExportRepository) {
    suspend operator fun invoke(organisationName: String, exportDate: String, requests: List<InventoryRequest>): ByteArray {
        val exportable = requests.filter {
            it.status != RequestStatus.DRAFT && it.status != RequestStatus.COMPLETED
        }
        require(exportable.any { it.items.isNotEmpty() }) {
            "There are no open inventory requests to export."
        }
        return exports.exportRequests(organisationName, exportDate, exportable)
    }
}
