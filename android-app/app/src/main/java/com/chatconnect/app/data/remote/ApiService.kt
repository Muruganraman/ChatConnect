package com.chatconnect.app.data.remote

import com.chatconnect.app.data.model.ApiEnvelope
import com.chatconnect.app.data.model.AuthResponse
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.CreateConversationRequest
import com.chatconnect.app.data.model.LoginRequest
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessagePageDto
import com.chatconnect.app.data.model.RegisterRequest
import com.chatconnect.app.data.model.SendMessageRequest
import com.chatconnect.app.data.model.UserDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    // Authentication
    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<ApiEnvelope<AuthResponse>>

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<ApiEnvelope<AuthResponse>>

    @POST("api/auth/logout")
    suspend fun logout(): Response<ApiEnvelope<Unit>>

    // Users
    @GET("api/users/me")
    suspend fun getMe(): Response<ApiEnvelope<UserDto>>

    @GET("api/users/search")
    suspend fun searchUsers(@Query("query") query: String): Response<ApiEnvelope<List<UserDto>>>

    @GET("api/users/{id}")
    suspend fun getUserById(@Path("id") userId: Long): Response<ApiEnvelope<UserDto>>

    // Conversations
    @POST("api/conversations")
    suspend fun createOrGetConversation(
        @Body request: CreateConversationRequest
    ): Response<ApiEnvelope<ConversationDto>>

    @GET("api/conversations")
    suspend fun getConversations(): Response<ApiEnvelope<List<ConversationDto>>>

    @GET("api/conversations/{id}")
    suspend fun getConversation(@Path("id") conversationId: Long): Response<ApiEnvelope<ConversationDto>>

    // Messages
    @GET("api/conversations/{id}/messages")
    suspend fun getMessages(
        @Path("id") conversationId: Long,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 40
    ): Response<ApiEnvelope<MessagePageDto>>

    @POST("api/conversations/{id}/messages")
    suspend fun sendMessageRest(
        @Path("id") conversationId: Long,
        @Body request: SendMessageRequest
    ): Response<ApiEnvelope<MessageDto>>

    @POST("api/conversations/{id}/read")
    suspend fun markConversationRead(
        @Path("id") conversationId: Long
    ): Response<ApiEnvelope<Unit>>

    @DELETE("api/messages/{id}")
    suspend fun deleteMessage(@Path("id") messageId: Long): Response<ApiEnvelope<Unit>>

    // Blocking
    @GET("api/users/blocked")
    suspend fun getBlockedUsers(): Response<ApiEnvelope<List<UserDto>>>

    @POST("api/users/{id}/block")
    suspend fun blockUser(@Path("id") userId: Long): Response<ApiEnvelope<Unit>>

    @DELETE("api/users/{id}/block")
    suspend fun unblockUser(@Path("id") userId: Long): Response<ApiEnvelope<Unit>>
}
