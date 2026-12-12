package com.example.api

import com.example.types.ApiCommentDto
import com.example.types.ApiPostDto
import com.example.types.CreatePostRequest
import com.example.types.UpdatePostRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/**
 * Retrofit contract for JSONPlaceholder public REST API covering GET, POST, PUT, and DELETE.
 */
interface JsonPlaceholderService {
    @GET("posts")
    suspend fun getPosts(): Response<List<ApiPostDto>>

    @GET("posts/{id}")
    suspend fun getPostById(@Path("id") postId: Int): Response<ApiPostDto>

    @GET("posts/{id}/comments")
    suspend fun getPostComments(@Path("id") postId: Int): Response<List<ApiCommentDto>>

    @POST("posts")
    suspend fun createPost(@Body request: CreatePostRequest): Response<ApiPostDto>

    @PUT("posts/{id}")
    suspend fun updatePost(
        @Path("id") postId: Int,
        @Body request: UpdatePostRequest
    ): Response<ApiPostDto>

    @DELETE("posts/{id}")
    suspend fun deletePost(@Path("id") postId: Int): Response<Unit>
}
