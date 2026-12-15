package com.ansh.prmaterial.data.firebase

import com.ansh.prmaterial.domain.model.AssetLine
import com.ansh.prmaterial.domain.model.AssetSection
import com.ansh.prmaterial.domain.model.MachineAsset
import com.ansh.prmaterial.domain.model.MachineSpare
import com.ansh.prmaterial.domain.repository.AssetRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import javax.inject.Inject

class FirebaseAssetRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : AssetRepository {
    private val sharedSectionNames = listOf("Soap Section", "Cream Section", "Liquid Section")

    override fun observeSections(userId: String): Flow<List<AssetSection>> = callbackFlow {
        val registration = sharedSections().addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toAppError())
            else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toAssetSection() }.sortedBy { it.sectionName.lowercase() })
        }
        awaitClose { registration.remove() }
    }

    override fun observeLines(userId: String, sectionId: String): Flow<List<AssetLine>> = callbackFlow {
        val registration = lines(sectionId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toAppError())
            else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toAssetLine(sectionId) }.sortedBy { it.lineNumber.lowercase() })
        }
        awaitClose { registration.remove() }
    }

    override fun observeMachines(userId: String, sectionId: String, lineId: String): Flow<List<MachineAsset>> = callbackFlow {
        val lock = Any()
        val machineDocuments = linkedMapOf<String, DocumentSnapshot>()
        val spareDocuments = mutableMapOf<String, List<MachineSpare>>()
        val spareRegistrations = mutableMapOf<String, ListenerRegistration>()
        fun publishMachines() {
            val current = synchronized(lock) {
                machineDocuments.values.map { document -> document.toMachineAsset(spareDocuments[document.id].orEmpty()) }
                    .sortedBy { it.modelNumber.lowercase() }
            }
            trySend(current)
        }
        val registration = machines(sectionId, lineId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toAppError())
            else if (snapshot != null) {
                val currentIds = snapshot.documents.map { it.id }.toSet()
                val removedRegistrations = synchronized(lock) {
                    machineDocuments.keys.filter { it !in currentIds }.forEach { id ->
                        machineDocuments.remove(id)
                        spareDocuments.remove(id)
                    }
                    val removed = spareRegistrations.filterKeys { it !in currentIds }.values.toList()
                    spareRegistrations.keys.removeAll { it !in currentIds }
                    machineDocuments.putAll(snapshot.documents.associateBy { it.id })
                    removed
                }
                removedRegistrations.forEach { it.remove() }
                snapshot.documents.forEach { machine ->
                    val needsSpareListener = synchronized(lock) { machine.id !in spareRegistrations }
                    if (needsSpareListener) {
                        val spareRegistration = machine.reference.collection("spares").addSnapshotListener { spareSnapshot, spareError ->
                            if (spareError != null) close(spareError.toAppError())
                            else if (spareSnapshot != null) {
                                synchronized(lock) { spareDocuments[machine.id] = spareSnapshot.documents.mapNotNull { it.toMachineSpare() } }
                                publishMachines()
                            }
                        }
                        synchronized(lock) {
                            if (machineDocuments.containsKey(machine.id)) spareRegistrations[machine.id] = spareRegistration
                            else spareRegistration.remove()
                        }
                    }
                }
                publishMachines()
            }
        }
        awaitClose {
            registration.remove()
            val childRegistrations = synchronized(lock) { spareRegistrations.values.toList().also { spareRegistrations.clear() } }
            childRegistrations.forEach { it.remove() }
        }
    }

    override suspend fun initializeSharedDirectory(userId: String, name: String) = safe {
        requireCurrentUser(userId)
        sharedSectionNames.forEach { createSection(userId, it) }

        val migrationRef = firestore.collection("assetDirectoryMigrations").document("shared")
        if (!migrationRef.get().await().exists()) {
            val profiles = firestore.collection("assetProfiles").get().await().documents
            profiles.forEach { profile ->
                sections(profile.id).get().await().documents.forEach sectionLoop@ { oldSection ->
                    val sectionName = oldSection.getString("sectionName")?.trim().orEmpty()
                    val canonicalSectionName = sharedSectionNames.firstOrNull { it.equals(sectionName, ignoreCase = true) }
                        ?: return@sectionLoop
                    val sharedSection = createSection(userId, canonicalSectionName)
                    legacyLines(profile.id, oldSection.id).get().await().documents.forEach lineLoop@ { oldLine ->
                        val lineNumber = oldLine.getString("lineNumber")?.trim().orEmpty()
                        if (lineNumber.isBlank()) return@lineLoop
                        val sharedLine = createLine(userId, sharedSection, lineNumber)
                        legacyMachines(profile.id, oldSection.id, oldLine.id).get().await().documents.forEach { oldMachine ->
                            val spares = oldMachine.reference.collection("spares").get().await().documents.mapNotNull { it.toMachineSpare() }
                            val legacyMachine = oldMachine.toMachineAsset(spares).copy(machineId = "")
                            if (legacyMachine.manufacturer.isNotBlank() && legacyMachine.modelNumber.isNotBlank() && legacyMachine.serialNumber.isNotBlank() && legacyMachine.manufacturingYear in 1800..2100) {
                                saveMachine(userId, sharedSection.sectionId, sharedLine.lineId, legacyMachine)
                            }
                        }
                    }
                }
            }
            firestore.runTransaction { transaction ->
                val marker = transaction.get(migrationRef)
                if (!marker.exists()) {
                    transaction.set(migrationRef, mapOf("userId" to userId, "migratedAt" to FieldValue.serverTimestamp()))
                }
                null
            }.await()
        }
    }

    private suspend fun createSection(userId: String, sectionName: String): AssetSection = safe {
        requireSignedIn()
        val normalizedName = sharedSectionNames.firstOrNull { it.equals(sectionName.trim(), ignoreCase = true) }
            ?: throw AppError("Only Soap Section, Cream Section, and Liquid Section folders are available.")
        val sectionId = stableId(normalizedName)
        val sectionRef = sharedSections().document(sectionId)
        firestore.runTransaction { transaction ->
            val existing = transaction.get(sectionRef)
            if (!existing.exists()) {
                val now = FieldValue.serverTimestamp()
                transaction.set(sectionRef, mapOf(
                    "sectionId" to sectionId,
                    "sectionName" to normalizedName,
                    "createdAt" to now,
                    "updatedAt" to now
                ))
            }
            null
        }.await()
        AssetSection(sectionId, normalizedName)
    }

    override suspend fun createLine(userId: String, section: AssetSection, lineNumber: String): AssetLine = safe {
        requireSignedIn()
        val normalizedNumber = lineNumber.trim()
        val lineId = stableId(normalizedNumber)
        val lineRef = lines(section.sectionId).document(lineId)
        firestore.runTransaction { transaction ->
            val existing = transaction.get(lineRef)
            if (!existing.exists()) {
                val now = FieldValue.serverTimestamp()
                transaction.set(lineRef, mapOf(
                    "lineId" to lineId,
                    "sectionId" to section.sectionId,
                    "lineNumber" to normalizedNumber,
                    "createdAt" to now,
                    "updatedAt" to now
                ))
            }
            null
        }.await()
        AssetLine(section.sectionId, lineId, normalizedNumber)
    }

    override suspend fun saveMachine(userId: String, sectionId: String, lineId: String, machine: MachineAsset) = safe {
        requireSignedIn()
        val manufacturer = machine.manufacturer.trim()
        val model = machine.modelNumber.trim()
        val serial = machine.serialNumber.trim()
        val identity = listOf(manufacturer, model, machine.manufacturingYear.toString(), serial)
            .joinToString("|") { it.trim().lowercase(java.util.Locale.ROOT) }
        val targetRef = machines(sectionId, lineId).document(stableId(identity))
        val sourceRef = machine.machineId.takeIf { it.isNotBlank() && !it.startsWith("new-") }
            ?.let { machines(sectionId, lineId).document(it) }
        val incomingSpares = machine.spares.map { it.spareNumber.trim() }
            .filter(String::isNotBlank).distinctBy { it.lowercase(java.util.Locale.ROOT) }

        firestore.runTransaction { transaction ->
            val target = transaction.get(targetRef)
            val source = if (sourceRef != null && sourceRef.id != targetRef.id) transaction.get(sourceRef) else target
            val duplicateMerged = target.exists() && (sourceRef == null || sourceRef.id != targetRef.id)
            val existingSpares = if (duplicateMerged) target.getStringList("spareNumbers") + source.getStringList("spareNumbers") else emptyList()
            val mergedSpares = (existingSpares + incomingSpares).distinctBy { it.trim().lowercase(java.util.Locale.ROOT) }
            if (mergedSpares.size > 200) throw AppError("These spare numbers exceed the 200-number limit for one machine.")
            val now = FieldValue.serverTimestamp()
            transaction.set(targetRef, mapOf(
                "machineId" to targetRef.id, "modelNumber" to model, "manufacturer" to manufacturer,
                "manufacturingYear" to machine.manufacturingYear, "serialNumber" to serial,
                "spareNumbers" to mergedSpares, "createdAt" to (target.get("createdAt") ?: now), "updatedAt" to now
            ))
            mergedSpares.forEach { spareNumber ->
                val spareId = stableId(spareNumber)
                transaction.set(targetRef.collection("spares").document(spareId), mapOf(
                    "spareId" to spareId, "spareNumber" to spareNumber,
                    "createdAt" to now, "updatedAt" to now
                ))
            }
            if (sourceRef != null && sourceRef.id != targetRef.id && source.exists()) {
                source.getStringList("spareNumbers").forEach { number ->
                    transaction.delete(sourceRef.collection("spares").document(stableId(number)))
                }
                transaction.delete(sourceRef)
            }
            com.ansh.prmaterial.domain.model.AssetSaveResult(
                duplicateMerged,
                if (duplicateMerged) mergedSpares.size - existingSpares.distinctBy { it.lowercase(java.util.Locale.ROOT) }.size else 0
            )
        }.await()
    }

    override suspend fun deleteMachine(userId: String, sectionId: String, lineId: String, machineId: String): Unit = safe {
        requireSignedIn()
        val machineRef = machines(sectionId, lineId).document(machineId)
        val spares = machineRef.collection("spares").get().await().documents
        if (spares.size > 499) throw AppError("This machine has too many spare records to delete at once.")
        val batch = firestore.batch()
        spares.forEach { batch.delete(it.reference) }
        batch.delete(machineRef)
        batch.commit().await()
        Unit
    }

    private fun requireCurrentUser(userId: String) {
        if (auth.currentUser?.uid != userId) throw AppError("You can only edit your own asset details.")
    }

    private fun requireSignedIn() {
        if (auth.currentUser == null) throw AppError("Sign in to edit asset details.")
    }

    private fun publicProfile(userId: String) = firestore.collection("assetProfiles").document(userId)
    private fun sections(userId: String) = publicProfile(userId).collection("sections")
    private fun legacyLines(userId: String, sectionId: String) = sections(userId).document(sectionId).collection("lines")
    private fun legacyMachines(userId: String, sectionId: String, lineId: String) =
        legacyLines(userId, sectionId).document(lineId).collection("machines")
    private fun sharedSections() = firestore.collection("sharedAssetSections")
    private fun lines(sectionId: String) = sharedSections().document(sectionId).collection("lines")
    private fun machines(sectionId: String, lineId: String) =
        lines(sectionId).document(lineId).collection("machines")

    private fun stableId(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.trim().lowercase(java.util.Locale.ROOT).toByteArray(Charsets.UTF_8))
        .take(16)
        .joinToString("") { byte -> "%02x".format(byte) }

    private fun DocumentSnapshot.toAssetSection() = AssetSection(id, getString("sectionName").orEmpty())
    private fun DocumentSnapshot.toAssetLine(sectionId: String) = AssetLine(sectionId, id, getString("lineNumber").orEmpty())
    private fun DocumentSnapshot.toMachineAsset(spares: List<MachineSpare>) = MachineAsset(
        machineId = id,
        modelNumber = getString("modelNumber").orEmpty(),
        manufacturer = getString("manufacturer").orEmpty(),
        manufacturingYear = getLong("manufacturingYear")?.toInt() ?: 0,
        serialNumber = getString("serialNumber").orEmpty(),
        spares = spares
    )
    private fun DocumentSnapshot.toMachineSpare() = MachineSpare(id, getString("spareNumber").orEmpty())
    private fun DocumentSnapshot.getStringList(field: String): List<String> =
        (get(field) as? List<*>)?.filterIsInstance<String>().orEmpty()
    private suspend fun <T> safe(block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        throw error.toAppError()
    }
}
