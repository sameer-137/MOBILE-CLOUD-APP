package com.example.services

import com.example.api.ApiClient
import com.example.types.CreatePostRequest
import com.example.types.FeedPost
import com.example.types.PostComment
import com.example.types.UpdatePostRequest
import com.example.types.toDomain

/**
 * Repository mediating public REST API calls (GET, POST, PUT, DELETE) via ApiClient.
 */
class PostRepository(
    private val apiClient: ApiClient = ApiClient()
) {
    val apiBaseUrl: String get() = apiClient.activeBaseUrl

    suspend fun fetchPosts(): Result<List<FeedPost>> =
        apiClient.safeCall { apiClient.service.getPosts() }
            .map { dtos ->
                dtos.mapNotNull { it.toDomain() }
            }

    suspend fun fetchPostById(postId: Int): Result<FeedPost> =
        apiClient.safeCall { apiClient.service.getPostById(postId) }
            .mapCatching { dto ->
                dto.toDomain(fallbackId = postId)
                    ?: throw IllegalStateException("Post #$postId returned incomplete data.")
            }

    suspend fun fetchComments(postId: Int): Result<List<PostComment>> =
        apiClient.safeCall { apiClient.service.getPostComments(postId) }
            .map { dtos -> dtos.mapNotNull { it.toDomain() } }

    suspend fun createPost(title: String, body: String): Result<FeedPost> =
        apiClient.safeCall {
            apiClient.service.createPost(
                CreatePostRequest(title = title.trim(), body = body.trim(), userId = 1)
            )
        }.mapCatching { dto ->
            dto.toDomain(fallbackId = (101..999).random())?.copy(isLocalCreated = true)
                ?: FeedPost(
                    id = (101..999).random(),
                    authorId = 1,
                    authorLabel = "Author #1",
                    title = title.trim(),
                    body = body.trim(),
                    isLocalCreated = true
                )
        }

    suspend fun updatePost(postId: Int, title: String, body: String): Result<FeedPost> =
        apiClient.safeCall {
            apiClient.service.updatePost(
                postId = postId,
                request = UpdatePostRequest(
                    id = postId,
                    title = title.trim(),
                    body = body.trim(),
                    userId = 1
                )
            )
        }.map { dto ->
            dto.toDomain(fallbackId = postId) ?: FeedPost(
                id = postId,
                authorId = 1,
                authorLabel = "Author #1",
                title = title.trim(),
                body = body.trim()
            )
        }

    suspend fun deletePost(postId: Int): Result<Unit> =
        apiClient.safeCall { apiClient.service.deletePost(postId) }
}
