package com.ansh.prmaterial.data.firebase

import com.ansh.prmaterial.domain.model.Group
import com.ansh.prmaterial.domain.model.GroupMember
import com.ansh.prmaterial.domain.model.MemberRole
import com.ansh.prmaterial.domain.repository.GroupRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.security.SecureRandom
import javax.inject.Inject

class FirebaseGroupRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : GroupRepository {
    override suspend fun createGroup(organisationName: String, description: String?): Group = try {
        val user = auth.currentUser ?: throw AppError("Sign in before creating an organisation.")
        val profileRef = firestore.collection("users").document(user.uid)
        val profile = profileRef.get().await()
        val name = profile.getString("name") ?: user.displayName ?: "Group owner"
        val email = profile.getString("email") ?: user.email.orEmpty()
        var createdGroup: Group? = null
        repeat(5) {
            if (createdGroup != null) return@repeat
            val groupRef = firestore.collection("groups").document()
            val joinCode = generateJoinCode()
            val codeRef = firestore.collection("joinCodes").document(joinCode)
            try {
                firestore.runTransaction { transaction ->
                    val code = transaction.get(codeRef)
                    if (code.exists()) throw JoinCodeCollision()
                    val now = FieldValue.serverTimestamp()
                    transaction.set(groupRef, mapOf(
                        "groupId" to groupRef.id, "organisationName" to organisationName,
                        "description" to description, "ownerId" to user.uid,
                        "createdAt" to now, "isActive" to true
                    ))
                    transaction.set(groupRef.collection("private").document("settings"), mapOf("joinCode" to joinCode))
                    transaction.set(codeRef, mapOf("groupId" to groupRef.id, "isActive" to true, "createdAt" to now))
                    transaction.set(groupRef.collection("members").document(user.uid), mapOf(
                        "userId" to user.uid, "name" to name, "email" to email,
                        "role" to "OWNER", "joinedAt" to now
                    ))
                    transaction.set(profileRef.collection("groupRefs").document(groupRef.id), mapOf(
                        "groupId" to groupRef.id, "joinedAt" to now
                    ))
                    null
                }.await()
                createdGroup = Group(groupRef.id, organisationName, description, user.uid, joinCode, Instant.now(), true)
            } catch (_: JoinCodeCollision) {
                Unit
            }
        }
        createdGroup ?: throw AppError("Could not create a unique join code. Please try again.")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) { throw error.toAppError() }

    override suspend fun joinGroup(joinCode: String): Group = try {
        val user = auth.currentUser ?: throw AppError("Sign in before joining an organisation.")
        val codeRef = firestore.collection("joinCodes").document(joinCode.trim().uppercase())
        val profileRef = firestore.collection("users").document(user.uid)
        val joinedId = firestore.runTransaction { transaction ->
            val code = transaction.get(codeRef)
            if (!code.exists() || code.getBoolean("isActive") != true) throw AppError("That join code is invalid or no longer active.")
            val groupId = code.getString("groupId") ?: throw AppError("That join code is invalid or no longer active.")
            val groupRef = firestore.collection("groups").document(groupId)
            val group = transaction.get(groupRef)
            val memberRef = groupRef.collection("members").document(user.uid)
            val member = transaction.get(memberRef)
            val profile = transaction.get(profileRef)
            if (!group.exists() || group.getBoolean("isActive") != true) throw AppError("That organisation is no longer active.")
            if (!member.exists()) {
                val now = FieldValue.serverTimestamp()
                transaction.set(memberRef, mapOf(
                    "userId" to user.uid, "name" to (profile.getString("name") ?: user.displayName ?: "Member"),
                    "email" to (profile.getString("email") ?: user.email.orEmpty()),
                    "role" to "MEMBER", "joinedAt" to now, "joinedWithCode" to joinCode.trim().uppercase()
                ))
                transaction.set(profileRef.collection("groupRefs").document(groupId), mapOf("groupId" to groupId, "joinedAt" to now))
            }
            groupId
        }.await()
        firestore.collection("groups").document(joinedId).get().await().toGroup()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) { throw error.toAppError() }

    override fun observeMyGroups(userId: String): Flow<List<Group>> = callbackFlow {
        val registration = firestore.collection("users").document(userId).collection("groupRefs")
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error.toAppError())
                else if (snapshot != null) launch {
                    runCatching {
                        snapshot.documents.mapNotNull { ref ->
                            firestore.collection("groups").document(ref.id).get().await()
                                .takeIf { it.exists() && it.getBoolean("isActive") == true }
                                ?.let { it.toGroup().withJoinCodeIfOwner() }
                        }
                    }.onSuccess { trySend(it) }.onFailure { close(it.toAppError()) }
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeGroup(groupId: String): Flow<Group> = callbackFlow {
        val registration = firestore.collection("groups").document(groupId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error.toAppError())
            else if (snapshot != null && snapshot.exists()) launch {
                runCatching { snapshot.toGroup().withJoinCodeIfOwner() }
                .onSuccess { trySend(it) }.onFailure { close(it.toAppError()) }
            }
        }
        awaitClose { registration.remove() }
    }

    override fun observeMembers(groupId: String): Flow<List<GroupMember>> = callbackFlow {
        val registration = firestore.collection("groups").document(groupId).collection("members")
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error.toAppError())
                else if (snapshot != null) trySend(snapshot.documents.mapNotNull { member ->
                    val uid = member.getString("userId") ?: member.id
                    val role = runCatching { MemberRole.valueOf(member.getString("role") ?: "MEMBER") }
                        .getOrDefault(MemberRole.MEMBER)
                    GroupMember(uid, member.getString("name").orEmpty(), member.getString("email").orEmpty(), role,
                        member.getTimestamp("joinedAt")?.toDate()?.toInstant() ?: Instant.EPOCH)
                })
            }
        awaitClose { registration.remove() }
    }

    override suspend fun deleteGroup(groupId: String) = try {
        val user = auth.currentUser ?: throw AppError("Sign in before deleting an organisation.")
        val groupRef = firestore.collection("groups").document(groupId)
        firestore.runTransaction { transaction ->
            val group = transaction.get(groupRef)
            if (!group.exists() || group.getString("ownerId") != user.uid) {
                throw AppError("Only this organisation's owner can delete it.")
            }
            if (group.getBoolean("isActive") != true) throw AppError("This organisation is already deleted.")
            transaction.update(groupRef,
                "isActive", false,
                "deletedAt", FieldValue.serverTimestamp(),
                "deletedBy", user.uid
            )
            transaction.delete(firestore.collection("users").document(user.uid)
                .collection("groupRefs").document(groupId))
            null
        }.await()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) { throw error.toAppError() }

    private fun com.google.firebase.firestore.DocumentSnapshot.toGroup() = Group(
        groupId = id,
        organisationName = getString("organisationName").orEmpty(),
        description = getString("description"),
        ownerId = getString("ownerId").orEmpty(),
        joinCode = getString("joinCode").orEmpty(),
        createdAt = getTimestamp("createdAt")?.toDate()?.toInstant() ?: Instant.EPOCH,
        isActive = getBoolean("isActive") ?: false
    )

    private suspend fun Group.withJoinCodeIfOwner(): Group {
        if (ownerId != auth.currentUser?.uid) return this
        val code = firestore.collection("groups").document(groupId).collection("private")
            .document("settings").get().await().getString("joinCode")
        return copy(joinCode = code.orEmpty())
    }

    private fun generateJoinCode(): String = buildString(10) {
        val alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        repeat(10) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
    }

    private class JoinCodeCollision : RuntimeException()

    private companion object {
        val secureRandom = SecureRandom()
    }
}
