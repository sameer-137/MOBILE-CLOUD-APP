package com.example.services

import android.content.Context
import com.example.R
import com.example.types.UserProfile
import com.example.utils.OperationType
import com.example.utils.Validators
import com.example.utils.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Repository managing /users/{userId} documents in Cloud Firestore.
 */
class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun ensureCurrentUserProfile(): Result<Unit> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not signed in."))
        return ensureUserProfile(currentUser)
    }

    /**
     * Automatically provisions a /users/{uid} document when a user signs in for the first time.
     */
    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Signed-in user changed; refusing cross-user profile creation." }

            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeDisplayName = user.displayName?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.take(Validators.MAX_DISPLAY_NAME_LEN)
                    ?: user.email?.substringBefore("@")?.take(Validators.MAX_DISPLAY_NAME_LEN)
                    ?: "Cloud Explorer"
                val safeEmail = user.email?.trim()
                    ?.takeIf { it.length >= 3 }
                    ?.take(120)
                    ?: "user-${uid.take(8)}@pulsecloud.app"
                val safePhoto = user.photoUrl?.toString()?.take(500).orEmpty()

                val profile = UserProfile(
                    userId = uid,
                    displayName = safeDisplayName,
                    email = safeEmail,
                    bio = "Exploring REST feeds and syncing cloud notes.",
                    photoUrl = safePhoto,
                    savedCount = 0L
                )
                docRef.set(profile.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Real-time listener for the signed-in user's profile document.
     */
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile listener." }
        val docPath = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    /**
     * Partial profile update preserving immutable fields (userId, email, createdAt).
     */
    suspend fun updateProfile(userId: String, displayName: String, bio: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val nameCheck = Validators.validateDisplayName(displayName)
            require(nameCheck.isValid) { nameCheck.errorMessage ?: "Invalid display name" }
            val bioCheck = Validators.validateBio(bio)
            require(bioCheck.isValid) { bioCheck.errorMessage ?: "Invalid bio" }

            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "displayName" to displayName.trim(),
                        "bio" to bio.trim(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Syncs cached savedCount on the user profile document.
     */
    suspend fun syncSavedCount(userId: String, count: Long): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "savedCount" to count.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
