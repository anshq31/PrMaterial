package com.ansh.prmaterial.data.firebase

import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.ModificationRequest
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.StatusTransition
import com.ansh.prmaterial.domain.model.UnitOfMeasure
import com.ansh.prmaterial.domain.repository.RequestRepository
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class FirebaseRequestRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : RequestRepository {
    override suspend fun createDraft(groupId: String, title: String?): InventoryRequest = try {
        val user = auth.currentUser ?: throw AppError("Sign in to create a request.")
        val profile = firestore.collection("users").document(user.uid).get().await()
        val ref = requests(groupId).document()
        val now = Instant.now()
        ref.set(mapOf(
            "requestId" to ref.id, "groupId" to groupId, "title" to title?.takeIf(String::isNotBlank),
            "createdBy" to user.uid, "createdByName" to (profile.getString("name") ?: user.email.orEmpty()),
            "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
            "status" to RequestStatus.DRAFT.name, "itemCount" to 0, "itemsById" to emptyMap<String, Map<String, Any?>>()
        )).await()
        InventoryRequest(ref.id, groupId, title, user.uid, profile.getString("name") ?: user.email.orEmpty(), now, now,
            RequestStatus.DRAFT, emptyList(), itemCount = 0)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) { throw error.toAppError() }

    override suspend fun saveDraft(request: InventoryRequest): Unit = safe {
        val parent = requestRef(request.groupId, request.requestId)
        val existing = parent.collection("items").get().await().documents.associateBy { it.id }
        val itemsById = linkedMapOf<String, Map<String, Any?>>()
        val itemWrites = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any?>>>()
        request.items.forEachIndexed { index, item ->
            val itemRef = parent.collection("items").document(item.itemId.ifBlank { UUID.randomUUID().toString() })
            val values = item.toMap(index + 1) + ("itemId" to itemRef.id)
            itemsById[itemRef.id] = values
            itemWrites += itemRef to values
        }
        val batch = firestore.batch()
        batch.update(parent, "title", request.title?.takeIf(String::isNotBlank),
            "itemCount", request.items.size, "itemsById", itemsById, "updatedAt", FieldValue.serverTimestamp())
        itemWrites.forEach { (reference, values) -> batch.set(reference, values) }
        existing.filterKeys { it !in itemsById.keys }.values.forEach { batch.delete(it.reference) }
        batch.commit().await()
        Unit
    }

    override suspend fun submitRequest(groupId: String, requestId: String) = safe {
        val userId = auth.currentUser?.uid ?: throw AppError("Sign in to submit this request.")
        val parent = requestRef(groupId, requestId)
        val history = parent.collection("statusHistory").document()
        val items = parent.collection("items").get().await().documents
        if (items.isEmpty()) throw AppError("Add at least one item before submitting.")
        if (items.any { it.getString("description").isNullOrBlank() || (it.getDouble("quantity") ?: 0.0) <= 0 }) {
            throw AppError("Each item needs a description and a quantity greater than zero.")
        }
        firestore.runTransaction { transaction ->
            val request = transaction.get(parent)
            if (request.getString("createdBy") != userId) throw AppError("You can only submit your own request.")
            if (request.getString("status") != RequestStatus.DRAFT.name) throw AppError("This request is no longer an editable draft.")
            transaction.update(parent, "status", RequestStatus.SUBMITTED.name, "updatedAt", FieldValue.serverTimestamp(),
                "modificationRequest", FieldValue.delete(), "lastTransitionId", history.id)
            transaction.set(history, transition(RequestStatus.DRAFT, RequestStatus.SUBMITTED, userId))
            null
        }.await()
    }

    override suspend fun requestModifications(groupId: String, requestId: String, note: String) = safe {
        val userId = auth.currentUser?.uid ?: throw AppError("Sign in to manage this request.")
        val parent = requestRef(groupId, requestId)
        val history = parent.collection("statusHistory").document()
        firestore.runTransaction { transaction ->
            val request = transaction.get(parent)
            val from = request.getString("status")?.toStatus() ?: throw AppError("Request status is unavailable.")
            if (from !in setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW, RequestStatus.APPROVED, RequestStatus.PR_RAISED, RequestStatus.REJECTED)) {
                throw AppError("This request cannot be reopened for edits.")
            }
            transaction.update(parent,
                "status", RequestStatus.DRAFT.name,
                "updatedAt", FieldValue.serverTimestamp(),
                "modificationRequest", mapOf("requestedBy" to userId, "note" to note, "requestedAt" to FieldValue.serverTimestamp()),
                "lastTransitionId", history.id
            )
            transaction.set(history, transition(from, RequestStatus.DRAFT, userId, note))
            null
        }.await()
    }

    override suspend fun updateStatus(groupId: String, requestId: String, status: RequestStatus, note: String?) = safe {
        val userId = auth.currentUser?.uid ?: throw AppError("Sign in to manage this request.")
        if (status == RequestStatus.COMPLETED) {
            val parent = requestRef(groupId, requestId)
            val history = parent.collection("statusHistory").document()
            val eventRef = firestore.collection("groups").document(groupId).collection("inventoryEvents").document()
            val actorName = firestore.collection("users").document(userId).get().await().getString("name") ?: "A group owner"
            val completedItems = parent.collection("items").orderBy("sequence").get().await().documents
            if (completedItems.isEmpty()) throw AppError("This request has no items to add to Inventory.")
            val itemsById = completedItems.mapIndexed { index, item ->
                item.id to (item.toItem(index + 1).toMap(index + 1) + ("itemId" to item.id))
            }.toMap()
            firestore.runTransaction { transaction ->
                val request = transaction.get(parent)
                if (request.getString("status") != RequestStatus.PR_RAISED.name) throw AppError("Only a PR Raised request can be completed.")
                completedItems.forEach { item ->
                    val inventoryId = "${request.id}_${item.id}"
                    val inventoryRef = firestore.collection("groups").document(groupId).collection("inventory").document(inventoryId)
                    transaction.set(inventoryRef, item.toInventoryMap(
                        inventoryId = inventoryId, groupId = groupId, requestId = requestId,
                        requestTitle = request.getString("title"),
                        requesterId = request.getString("createdBy").orEmpty(),
                        requesterName = request.getString("createdByName").orEmpty()
                    ))
                }
                transaction.update(parent, "status", status.name, "itemCount", itemsById.size,
                    "itemsById", itemsById, "updatedAt", FieldValue.serverTimestamp(), "lastTransitionId", history.id)
                transaction.set(history, transition(RequestStatus.PR_RAISED, status, userId, note))
                transaction.set(eventRef, mapOf(
                    "eventId" to eventRef.id,
                    "type" to "REQUEST_STOCK_ADDED",
                    "inventoryId" to null,
                    "itemName" to (request.getString("title") ?: "Request"),
                    "inventorySection" to "Multiple",
                    "quantity" to 0.0,
                    "itemCount" to itemsById.size,
                    "requestId" to requestId,
                    "actorId" to userId,
                    "actorName" to actorName.take(120),
                    "createdAt" to FieldValue.serverTimestamp()
                ))
                null
            }.await()
            return@safe Unit
        }
        val parent = requestRef(groupId, requestId)
        val history = parent.collection("statusHistory").document()
        firestore.runTransaction { transaction ->
            val request = transaction.get(parent)
            val from = request.getString("status")?.toStatus() ?: throw AppError("Request status is unavailable.")
            val valid = when (status) {
                RequestStatus.UNDER_REVIEW -> from == RequestStatus.SUBMITTED
                RequestStatus.APPROVED, RequestStatus.REJECTED -> from in setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW)
                RequestStatus.PR_RAISED -> from == RequestStatus.APPROVED
                RequestStatus.COMPLETED -> from == RequestStatus.PR_RAISED
                else -> false
            }
            if (!valid) throw AppError("That status change is not allowed.")
            transaction.update(parent, "status", status.name, "updatedAt", FieldValue.serverTimestamp(), "lastTransitionId", history.id)
            transaction.set(history, transition(from, status, userId, note))
            null
        }.await()
    }

    override suspend fun deleteDraft(groupId: String, requestId: String): Unit = safe {
        val parent = requestRef(groupId, requestId)
        val request = parent.get().await()
        if (request.getString("status") != RequestStatus.DRAFT.name || request.contains("lastTransitionId")) {
            throw AppError("Only a draft that has never been submitted can be deleted.")
        }
        val items = parent.collection("items").get().await()
        val batch = firestore.batch()
        items.documents.forEach { batch.delete(it.reference) }
        batch.delete(parent)
        batch.commit().await()
        Unit
    }

    override fun observeMemberRequests(groupId: String, userId: String) = observeRequests(
        requests(groupId).whereEqualTo("createdBy", userId)
    )

    override fun observeGroupRequests(groupId: String) = observeRequests(requests(groupId))

    override suspend fun loadRequestsForExport(groupId: String, userId: String?): List<InventoryRequest> = safe {
        val query = if (userId == null) requests(groupId) else requests(groupId).whereEqualTo("createdBy", userId)
        val documents = query.orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .get().await().documents
        coroutineScope {
            documents.map { request -> async {
                val items = request.reference.collection("items").orderBy("sequence").get().await().documents
                    .mapIndexed { i, item -> item.toItem(i + 1) }
                request.toRequest(items)
            } }.awaitAll()
        }
    }

    override fun observeRequest(groupId: String, requestId: String): Flow<InventoryRequest> = callbackFlow {
        var loadJob: Job? = null
        val registration = requestRef(groupId, requestId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toAppError())
            else if (snapshot != null && snapshot.exists()) {
                loadJob?.cancel()
                loadJob = launch {
                    try {
                        val items = snapshot.reference.collection("items").orderBy("sequence").get().await().documents
                            .mapIndexed { i, item -> item.toItem(i + 1) }
                        trySend(snapshot.toRequest(items))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        close(error.toAppError())
                    }
                }
            }
        }
        awaitClose { registration.remove(); loadJob?.cancel() }
    }

    override fun observeStatusHistory(groupId: String, requestId: String): Flow<List<StatusTransition>> = callbackFlow {
        val registration = requestRef(groupId, requestId).collection("statusHistory").orderBy("changedAt")
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error.toAppError())
                else if (snapshot != null) trySend(snapshot.documents.mapNotNull { doc ->
                    val from = doc.getString("fromStatus")?.let { runCatching { RequestStatus.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
                    val to = doc.getString("toStatus")?.let { runCatching { RequestStatus.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
                    StatusTransition(doc.id, from, to, doc.getString("changedBy").orEmpty(),
                        doc.getTimestamp("changedAt")?.toDate()?.toInstant() ?: Instant.EPOCH, doc.getString("note"))
                })
            }
        awaitClose { registration.remove() }
    }

    private fun observeRequests(query: com.google.firebase.firestore.Query): Flow<List<InventoryRequest>> = callbackFlow {
        val registration = query.orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error.toAppError())
                else if (snapshot != null) trySend(snapshot.documents.map { request -> request.toRequest(emptyList()) })
            }
        awaitClose { registration.remove() }
    }

    private fun requests(groupId: String) = firestore.collection("groups").document(groupId).collection("requests")
    private fun requestRef(groupId: String, requestId: String) = requests(groupId).document(requestId)

    private fun InventoryItem.toMap(sequenceNumber: Int) = mapOf(
        "itemId" to itemId, "sequence" to sequenceNumber, "date" to date, "description" to description.trim(),
        "model" to model?.takeIf(String::isNotBlank), "partNumber" to partNumber?.takeIf(String::isNotBlank),
        "uom" to uom.name, "quantity" to quantity, "remark" to remark?.takeIf(String::isNotBlank),
        "inventorySection" to inventorySection
    )

    private fun DocumentSnapshot.toInventoryMap(
        inventoryId: String,
        groupId: String,
        requestId: String,
        requestTitle: String?,
        requesterId: String,
        requesterName: String
    ) = mapOf(
        "inventoryId" to inventoryId, "groupId" to groupId,
        "sourceRequestId" to requestId, "sourceRequestTitle" to requestTitle,
        "sourceItemId" to id, "sequence" to (getLong("sequence") ?: 0L),
        "date" to getString("date").orEmpty(), "description" to getString("description").orEmpty(),
        "model" to getString("model"), "partNumber" to getString("partNumber"),
        "uom" to getString("uom").orEmpty(), "quantity" to (getDouble("quantity") ?: 0.0),
        "inventorySection" to (getString("inventorySection") ?: "PU Belts"), "entryType" to "REQUEST",
        "requesterId" to requesterId, "requesterName" to requesterName, "remark" to getString("remark"),
        "addedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
        "takenQuantity" to 0.0, "isTaken" to false, "takenByUid" to null, "takenAt" to null
    )

    private fun DocumentSnapshot.toItem(fallbackSequence: Int) = InventoryItem(
        itemId = id, sequence = getLong("sequence")?.toInt() ?: fallbackSequence,
        date = getString("date").orEmpty(), description = getString("description").orEmpty(),
        model = getString("model"), partNumber = getString("partNumber"),
        uom = runCatching { UnitOfMeasure.valueOf(getString("uom") ?: "NOS") }.getOrDefault(UnitOfMeasure.NOS),
        quantity = getDouble("quantity") ?: 0.0, remark = getString("remark"),
        inventorySection = getString("inventorySection") ?: "PU Belts"
    )

    private fun DocumentSnapshot.toRequest(items: List<InventoryItem>): InventoryRequest {
        val edit = get("modificationRequest") as? Map<*, *>
        return InventoryRequest(
            requestId = id, groupId = getString("groupId").orEmpty(), title = getString("title"),
            createdBy = getString("createdBy").orEmpty(), createdByName = getString("createdByName").orEmpty(),
            createdAt = getTimestamp("createdAt")?.toDate()?.toInstant() ?: Instant.EPOCH,
            updatedAt = getTimestamp("updatedAt")?.toDate()?.toInstant() ?: Instant.EPOCH,
            status = getString("status").toStatus(), items = items,
            itemCount = getLong("itemCount")?.toInt() ?: items.size.takeIf { items.isNotEmpty() },
            modificationRequest = edit?.let {
                ModificationRequest(it["requestedBy"] as? String ?: "", it["note"] as? String ?: "",
                    (it["requestedAt"] as? Timestamp)?.toDate()?.toInstant() ?: Instant.EPOCH)
            }
        )
    }

    private fun String?.toStatus() = runCatching { RequestStatus.valueOf(this ?: "DRAFT") }.getOrDefault(RequestStatus.DRAFT)

    private fun transition(from: RequestStatus, to: RequestStatus, user: String, note: String? = null) = mapOf(
        "fromStatus" to from.name, "toStatus" to to.name, "changedBy" to user,
        "changedAt" to FieldValue.serverTimestamp(), "note" to note?.takeIf(String::isNotBlank)
    )

    private suspend fun <T> safe(block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) { throw error.toAppError() }
}
