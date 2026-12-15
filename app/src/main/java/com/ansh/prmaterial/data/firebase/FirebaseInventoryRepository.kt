package com.ansh.prmaterial.data.firebase

import com.ansh.prmaterial.domain.model.InventoryStockItem
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.UnitOfMeasure
import com.ansh.prmaterial.domain.repository.InventoryRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class FirebaseInventoryRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : InventoryRepository {
    override fun observeGroupInventory(groupId: String): Flow<List<InventoryStockItem>> = callbackFlow {
        val registration = inventory(groupId).orderBy("addedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error.toAppError())
                else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toStockItem() })
            }
        awaitClose { registration.remove() }
    }

    override suspend fun adjustTakenQuantity(groupId: String, inventoryId: String, delta: Double) = safe {
        val user = auth.currentUser ?: throw AppError("Sign in to update Inventory.")
        val userId = user.uid
        val profile = firestore.collection("users").document(userId).get().await()
        val actorName = profile.getString("name") ?: user.displayName ?: "A member"
        val itemRef = inventory(groupId).document(inventoryId)
        val memberRef = firestore.collection("groups").document(groupId).collection("members").document(userId)
        val eventRef = inventoryEvents(groupId).document()
        firestore.runTransaction { transaction ->
            val item = transaction.get(itemRef)
            if (!item.exists()) throw AppError("This inventory item is no longer available.")
            val member = transaction.get(memberRef)
            if (!member.exists()) throw AppError("You are not a member of this organisation.")

            val totalQuantity = item.get("quantity") as? Number
                ?: throw AppError("This inventory item has an invalid total quantity.")
            val currentTaken = (item.get("takenQuantity") as? Number)?.toDouble()
                ?: if (item.getBoolean("isTaken") == true) totalQuantity.toDouble() else 0.0
            val boundedTaken = (currentTaken + delta).coerceIn(0.0, totalQuantity.toDouble())
            if (kotlin.math.abs(boundedTaken - currentTaken) <= QUANTITY_EPSILON) return@runTransaction null

            transaction.update(itemRef, mapOf(
                "takenQuantity" to boundedTaken,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            transaction.set(eventRef, mapOf(
                "eventId" to eventRef.id,
                "type" to if (boundedTaken > currentTaken) "STOCK_TAKEN" else "STOCK_RETURNED",
                "inventoryId" to inventoryId,
                "itemName" to item.getString("description").orEmpty(),
                "inventorySection" to (item.getString("inventorySection") ?: "PU Belts"),
                "quantity" to kotlin.math.abs(boundedTaken - currentTaken),
                "itemCount" to 1,
                "requestId" to null,
                "actorId" to userId,
                "actorName" to actorName.take(120),
                "createdAt" to FieldValue.serverTimestamp()
            ))
            null
        }.await()
    }

    override suspend fun addCustomInventoryItem(groupId: String, item: InventoryItem) = safe {
        val user = auth.currentUser ?: throw AppError("Sign in to add Inventory items.")
        val profile = firestore.collection("users").document(user.uid).get().await()
        val requesterName = profile.getString("name").orEmpty().ifBlank { user.email.orEmpty() }
        if (requesterName.isBlank()) throw AppError("Your profile name is unavailable.")
        val itemId = item.itemId.ifBlank { UUID.randomUUID().toString() }
        val inventoryId = "custom_$itemId"
        val inventoryRef = inventory(groupId).document(inventoryId)
        val eventRef = inventoryEvents(groupId).document()
        firestore.runTransaction { transaction ->
            transaction.set(inventoryRef, mapOf(
            "inventoryId" to inventoryId,
            "groupId" to groupId,
            "sourceRequestId" to "custom",
            "sourceRequestTitle" to null,
            "sourceItemId" to itemId,
            "sequence" to 1,
            "date" to item.date,
            "description" to item.description.trim(),
            "model" to item.model?.trim()?.takeIf(String::isNotBlank),
            "partNumber" to item.partNumber?.trim()?.takeIf(String::isNotBlank),
            "uom" to item.uom.name,
            "quantity" to item.quantity,
            "requesterId" to user.uid,
            "requesterName" to requesterName,
            "remark" to item.remark?.trim()?.takeIf(String::isNotBlank),
            "addedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
            "takenQuantity" to 0.0,
            "isTaken" to false,
            "takenByUid" to null,
            "takenAt" to null,
            "inventorySection" to item.inventorySection,
            "entryType" to "CUSTOM"
            ))
            transaction.set(eventRef, mapOf(
                "eventId" to eventRef.id,
                "type" to "STOCK_ADDED",
                "inventoryId" to inventoryId,
                "itemName" to item.description.trim().take(120),
                "inventorySection" to item.inventorySection,
                "quantity" to item.quantity,
                "itemCount" to 1,
                "requestId" to null,
                "actorId" to user.uid,
                "actorName" to requesterName.take(120),
                "createdAt" to FieldValue.serverTimestamp()
            ))
            null
        }.await()
        Unit
    }

    private fun inventory(groupId: String) =
        firestore.collection("groups").document(groupId).collection("inventory")

    private fun inventoryEvents(groupId: String) =
        firestore.collection("groups").document(groupId).collection("inventoryEvents")

    private fun DocumentSnapshot.toStockItem(): InventoryStockItem? {
        val quantity = getDouble("quantity") ?: getLong("quantity")?.toDouble() ?: return null
        val addedAt = getTimestamp("addedAt")?.toDate()?.toInstant() ?: Instant.EPOCH
        return InventoryStockItem(
            inventoryId = id,
            groupId = getString("groupId").orEmpty(),
            sourceRequestId = getString("sourceRequestId").orEmpty(),
            sourceRequestTitle = getString("sourceRequestTitle"),
            sourceItemId = getString("sourceItemId").orEmpty(),
            sequence = getLong("sequence")?.toInt() ?: 0,
            date = getString("date").orEmpty(),
            description = getString("description").orEmpty(),
            model = getString("model"),
            partNumber = getString("partNumber"),
            uom = runCatching { UnitOfMeasure.valueOf(getString("uom") ?: "NOS") }.getOrDefault(UnitOfMeasure.NOS),
            quantity = quantity,
            requesterId = getString("requesterId").orEmpty(),
            requesterName = getString("requesterName").orEmpty(),
            remark = getString("remark"),
            addedAt = addedAt,
            takenQuantity = (get("takenQuantity") as? Number)?.toDouble()
                ?: if (getBoolean("isTaken") == true) quantity else 0.0,
            inventorySection = getString("inventorySection") ?: "PU Belts"
        )
    }

    private companion object {
        const val QUANTITY_EPSILON = 0.000000001
    }

    private suspend fun <T> safe(block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        throw error.toAppError()
    }
}
