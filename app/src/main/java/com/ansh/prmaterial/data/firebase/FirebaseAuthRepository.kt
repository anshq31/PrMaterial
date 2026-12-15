package com.ansh.prmaterial.data.firebase

import com.ansh.prmaterial.domain.model.UserProfile
import com.ansh.prmaterial.domain.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant
import javax.inject.Inject

class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : AuthRepository {
    override val currentUser: Flow<UserProfile?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            if (user == null) trySend(null) else launch {
                val profile = runCatching { loadProfile(user.uid) }.getOrElse {
                    UserProfile(user.uid, user.displayName ?: "User", user.email.orEmpty(), Instant.now())
                }
                trySend(profile)
            }
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override suspend fun signIn(email: String, password: String): UserProfile = try {
        val user = auth.signInWithEmailAndPassword(email, password).await().user
            ?: throw AppError("Sign in failed. Please try again.")
        loadProfile(user.uid, createIfMissing = true)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        throw error.toAppError()
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): UserProfile = try {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.signInWithCredential(credential).await().user
            ?: throw AppError("Google sign-in failed. Please try again.")
        loadProfile(user.uid, createIfMissing = true)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        throw error.toAppError()
    }

    override suspend fun signUp(name: String, email: String, password: String): UserProfile = try {
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw AppError("Account creation failed. Please try again.")
        val profile = UserProfile(user.uid, name, email, Instant.now())
        firestore.collection("users").document(user.uid).set(
            mapOf("uid" to user.uid, "name" to name, "email" to email, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
        ).await()
        profile
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        throw error.toAppError()
    }

    override suspend fun signOut() {
        auth.signOut()
    }

    private suspend fun loadProfile(uid: String, createIfMissing: Boolean = false): UserProfile {
        val firebaseUser = auth.currentUser?.takeIf { it.uid == uid }
            ?: throw AppError("Your session has ended. Sign in again.")
        val profileRef = firestore.collection("users").document(uid)
        val snapshot = profileRef.get().await()
        val email = snapshot.getString("email") ?: firebaseUser.email.orEmpty()
        val name = (snapshot.getString("name") ?: firebaseUser.displayName ?: email.substringBefore('@').ifBlank { "User" }).take(120)
        if (!snapshot.exists() && createIfMissing) {
            profileRef.set(mapOf(
                "uid" to uid, "name" to name, "email" to email,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).await()
        }
        val created = snapshot.getTimestamp("createdAt")?.toDate()?.toInstant() ?: Instant.now()
        return UserProfile(uid, name, email, created)
    }
}
