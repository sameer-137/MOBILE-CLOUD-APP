package com.example.types

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ItemPriority {
    LOW,
    MEDIUM,
    HIGH;

    companion object {
        fun fromRaw(raw: String?): ItemPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * Firestore document stored at /users/{userId}.
 * Annotated with @Keep and @IgnoreExtraProperties for R8 and schema-drift safety.
 */
@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val savedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName)
        put("email", email)
        if (bio.isNotEmpty()) put("bio", bio)
        if (photoUrl.isNotEmpty()) put("photoUrl", photoUrl)
        put("savedCount", savedCount)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

/**
 * Firestore document stored at /users/{userId}/items/{itemId}.
 * Note: Avoids `is`-prefixed Boolean fields (`favorite` instead of `isFavorite`)
 * to keep CustomClassMapper serialization 1:1 with firestore.rules.
 */
@Keep
@IgnoreExtraProperties
data class SavedItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val apiPostId: Long = 0L,
    val title: String = "",
    val body: String = "",
    val authorLabel: String = "",
    val note: String? = null,
    val priority: String = ItemPriority.MEDIUM.name,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: ItemPriority
        get() = ItemPriority.fromRaw(priority)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "apiPostId" to apiPostId,
            "title" to title,
            "body" to body,
            "authorLabel" to authorLabel,
            "note" to note?.takeIf { it.isNotBlank() },
            "priority" to ItemPriority.fromRaw(priority).name,
            "tags" to tags.take(5),
            "favorite" to favorite,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }
}
