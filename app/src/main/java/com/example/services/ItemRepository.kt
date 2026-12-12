package com.example.services

import android.content.Context
import com.example.R
import com.example.types.FeedPost
import com.example.types.ItemPriority
import com.example.types.SavedItem
import com.example.utils.OperationType
import com.example.utils.Validators
import com.example.utils.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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
 * Repository managing Cloud Firestore CRUD and real-time listeners at /users/{userId}/items/{itemId}.
 */
class ItemRepository(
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

    /**
     * Real-time stream of user-owned saved items with ServerTimestampBehavior.ESTIMATE.
     */
    fun observeSavedItems(userId: String): Flow<List<SavedItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user listener." }
        val path = "users/$uid/items"
        emitAll(
            db.collection("users").document(uid).collection("items")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Bookmarks a REST API post into Cloud Firestore (creates or updates while preserving createdAt).
     */
    suspend fun savePost(
        userId: String,
        post: FeedPost,
        note: String = "",
        priority: ItemPriority = ItemPriority.MEDIUM,
        tags: List<String> = emptyList(),
        favorite: Boolean = false
    ): Result<String> {
        val itemId = "post_${post.id}"
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val titleCheck = Validators.validatePostTitle(post.title)
            require(titleCheck.isValid) { titleCheck.errorMessage ?: "Invalid title" }
            val bodyCheck = Validators.validatePostBody(post.body)
            require(bodyCheck.isValid) { bodyCheck.errorMessage ?: "Invalid body" }
            val noteCheck = Validators.validateNote(note)
            require(noteCheck.isValid) { noteCheck.errorMessage ?: "Invalid note" }

            val docRef = db.collection("users").document(uid).collection("items").document(itemId)
            val existing = docRef.get().await()
            val cleanNote = note.trim()
            val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.take(Validators.MAX_TAGS_COUNT)

            if (existing.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "title" to post.title.trim().take(Validators.MAX_TITLE_LEN),
                    "body" to post.body.trim().take(Validators.MAX_BODY_LEN),
                    "priority" to priority.name,
                    "tags" to cleanTags,
                    "favorite" to favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote.isNotEmpty()) {
                    updateMap["note"] = cleanNote
                } else {
                    updateMap["note"] = ""
                }
                docRef.update(updateMap).await()
            } else {
                val item = SavedItem(
                    userId = uid,
                    apiPostId = post.id.toLong(),
                    title = post.title.trim().take(Validators.MAX_TITLE_LEN),
                    body = post.body.trim().take(Validators.MAX_BODY_LEN),
                    authorLabel = post.authorLabel.trim().ifEmpty { "Author #1" }.take(60),
                    note = cleanNote.takeIf { it.isNotEmpty() },
                    priority = priority.name,
                    tags = cleanTags,
                    favorite = favorite
                )
                docRef.set(item.toCreateMap(uid)).await()
            }
            Result.success(itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateNote(userId: String, itemId: String, note: String): Result<Unit> {
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }
            val noteCheck = Validators.validateNote(note)
            require(noteCheck.isValid) { noteCheck.errorMessage ?: "Invalid note" }

            db.collection("users").document(uid).collection("items").document(itemId)
                .update(
                    mapOf(
                        "note" to note.trim(),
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

    suspend fun toggleFavorite(userId: String, itemId: String, favorite: Boolean): Result<Unit> {
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }

            db.collection("users").document(uid).collection("items").document(itemId)
                .update(
                    mapOf(
                        "favorite" to favorite,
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

    suspend fun changePriority(userId: String, itemId: String, priority: ItemPriority): Result<Unit> {
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }

            db.collection("users").document(uid).collection("items").document(itemId)
                .update(
                    mapOf(
                        "priority" to priority.name,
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

    suspend fun updateSavedItemDetails(
        userId: String,
        itemId: String,
        title: String,
        body: String,
        note: String,
        priority: ItemPriority,
        tags: List<String>,
        favorite: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }
            val titleCheck = Validators.validatePostTitle(title)
            require(titleCheck.isValid) { titleCheck.errorMessage ?: "Invalid title" }
            val bodyCheck = Validators.validatePostBody(body)
            require(bodyCheck.isValid) { bodyCheck.errorMessage ?: "Invalid body" }
            val noteCheck = Validators.validateNote(note)
            require(noteCheck.isValid) { noteCheck.errorMessage ?: "Invalid note" }

            db.collection("users").document(uid).collection("items").document(itemId)
                .update(
                    mapOf(
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "note" to note.trim(),
                        "priority" to priority.name,
                        "tags" to tags.map { it.trim() }.filter { it.isNotEmpty() }.take(Validators.MAX_TAGS_COUNT),
                        "favorite" to favorite,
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

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit> {
        val docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }

            db.collection("users").document(uid).collection("items").document(itemId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
