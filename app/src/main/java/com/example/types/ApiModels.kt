package com.example.types

import com.squareup.moshi.JsonClass

/**
 * Raw JSONPlaceholder /posts payload with nullable fields for defensive parsing.
 */
@JsonClass(generateAdapter = true)
data class ApiPostDto(
    val userId: Int? = null,
    val id: Int? = null,
    val title: String? = null,
    val body: String? = null
)

/**
 * Raw JSONPlaceholder /comments payload with nullable fields for defensive parsing.
 */
@JsonClass(generateAdapter = true)
data class ApiCommentDto(
    val postId: Int? = null,
    val id: Int? = null,
    val name: String? = null,
    val email: String? = null,
    val body: String? = null
)

@JsonClass(generateAdapter = true)
data class CreatePostRequest(
    val title: String,
    val body: String,
    val userId: Int = 1
)

@JsonClass(generateAdapter = true)
data class UpdatePostRequest(
    val id: Int,
    val title: String,
    val body: String,
    val userId: Int = 1
)

/**
 * Null-safe domain model representing a REST API post.
 */
data class FeedPost(
    val id: Int,
    val authorId: Int,
    val authorLabel: String,
    val title: String,
    val body: String,
    val isLocalCreated: Boolean = false
)

/**
 * Null-safe domain model representing a REST API comment.
 */
data class PostComment(
    val id: Int,
    val postId: Int,
    val authorName: String,
    val email: String,
    val body: String
)

fun ApiPostDto.toDomain(fallbackId: Int = 0): FeedPost? {
    val safeId = id ?: fallbackId
    val safeTitle = title?.trim().orEmpty()
    val safeBody = body?.trim().orEmpty()
    if (safeId <= 0 || safeTitle.isEmpty()) return null
    val safeAuthorId = (userId ?: 1).coerceAtLeast(1)
    return FeedPost(
        id = safeId,
        authorId = safeAuthorId,
        authorLabel = "Author #$safeAuthorId",
        title = safeTitle.replaceFirstChar { it.uppercase() }.take(140),
        body = safeBody.ifEmpty { "No summary provided by upstream API." }.take(2000)
    )
}

fun ApiCommentDto.toDomain(): PostComment? {
    val safeId = id ?: return null
    val safePostId = postId ?: 0
    return PostComment(
        id = safeId,
        postId = safePostId,
        authorName = name?.trim()?.ifEmpty { "Anonymous Reader" } ?: "Anonymous Reader",
        email = email?.trim()?.ifEmpty { "reader@pulsecloud.dev" } ?: "reader@pulsecloud.dev",
        body = body?.trim()?.ifEmpty { "" } ?: ""
    )
}
