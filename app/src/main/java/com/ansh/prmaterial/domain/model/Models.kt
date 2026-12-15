package com.ansh.prmaterial.domain.model

import java.time.Instant

enum class MemberRole { OWNER, MEMBER }

enum class RequestStatus(val label: String) {
    DRAFT("Draft"),
    SUBMITTED("Submitted"),
    UNDER_REVIEW("Under review"),
    APPROVED("Approved"),
    PR_RAISED("PR Raised"),
    REJECTED("Rejected"),
    COMPLETED("Completed")
}

enum class UnitOfMeasure(val label: String) {
    NOS("Nos"), KG("Kg"), LITRE("Litre"), METER("Meter"), BOX("Box"),
    SET("Set"), PAIR("Pair"), OTHER("Other")
}

data class UserProfile(
    val uid: String,
    val name: String,
    val email: String,
    val createdAt: Instant
)

data class Group(
    val groupId: String,
    val organisationName: String,
    val description: String?,
    val ownerId: String,
    val joinCode: String,
    val createdAt: Instant,
    val isActive: Boolean
)

data class GroupMember(
    val userId: String,
    val name: String,
    val email: String,
    val role: MemberRole,
    val joinedAt: Instant
)

object InventorySections {
    const val PU_BELTS = "PU Belts"
    const val BEARING = "Bearing"
    const val SPARES = "Spares"
    val all = listOf(PU_BELTS, BEARING, SPARES)
}

data class InventoryItem(
    val itemId: String,
    val sequence: Int,
    val date: String,
    val description: String,
    val model: String? = null,
    val partNumber: String? = null,
    val uom: UnitOfMeasure = UnitOfMeasure.NOS,
    val quantity: Double,
    val remark: String? = null,
    val inventorySection: String = InventorySections.PU_BELTS
)

data class ModificationRequest(
    val requestedBy: String,
    val note: String,
    val requestedAt: Instant
)

data class InventoryRequest(
    val requestId: String,
    val groupId: String,
    val title: String?,
    val createdBy: String,
    val createdByName: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val status: RequestStatus,
    val items: List<InventoryItem>,
    val modificationRequest: ModificationRequest? = null,
    val itemCount: Int? = null
)

data class InventoryStockItem(
    val inventoryId: String,
    val groupId: String,
    val sourceRequestId: String,
    val sourceRequestTitle: String?,
    val sourceItemId: String,
    val sequence: Int,
    val date: String,
    val description: String,
    val model: String? = null,
    val partNumber: String? = null,
    val uom: UnitOfMeasure = UnitOfMeasure.NOS,
    val quantity: Double,
    val requesterId: String,
    val requesterName: String,
    val remark: String? = null,
    val addedAt: Instant,
    val takenQuantity: Double = 0.0,
    val inventorySection: String = InventorySections.PU_BELTS
)

data class AssetSection(
    val sectionId: String,
    val sectionName: String
)

data class AssetLine(
    val sectionId: String,
    val lineId: String,
    val lineNumber: String
)

data class MachineSpare(
    val spareId: String,
    val spareNumber: String
)

data class MachineAsset(
    val machineId: String,
    val modelNumber: String,
    val manufacturer: String,
    val manufacturingYear: Int,
    val serialNumber: String,
    val spares: List<MachineSpare> = emptyList()
)

data class AssetSaveResult(
    val duplicateMerged: Boolean,
    val addedSpareNumbers: Int
)

data class StatusTransition(
    val transitionId: String,
    val fromStatus: RequestStatus,
    val toStatus: RequestStatus,
    val changedBy: String,
    val changedAt: Instant,
    val note: String? = null
)
