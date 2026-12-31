package com.chatconnect.app.data.remote

import com.chatconnect.app.data.model.ApiEnvelope
import com.chatconnect.app.data.model.AuthResponse
import com.chatconnect.app.data.model.ChangePasswordRequest
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.CreateConversationRequest
import com.chatconnect.app.data.model.CreateStatusRequest
import com.chatconnect.app.data.model.EditMessageRequest
import com.chatconnect.app.data.model.FcmTokenRequest
import com.chatconnect.app.data.model.ForgotPasswordRequest
import com.chatconnect.app.data.model.LoginRequest
import com.chatconnect.app.data.model.MediaUploadDto
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessagePageDto
import com.chatconnect.app.data.model.MobileOtpRequest
import com.chatconnect.app.data.model.MobileVerifyRequest
import com.chatconnect.app.data.model.ReactMessageRequest
import com.chatconnect.app.data.model.RegisterRequest
import com.chatconnect.app.data.model.ResetPasswordRequest
import com.chatconnect.app.data.model.SendMessageRequest
import com.chatconnect.app.data.model.StatusDto
import com.chatconnect.app.data.model.UpdateProfileRequest
import com.chatconnect.app.data.model.UserDto
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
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

    @POST("api/auth/forgot-password/request")
    suspend fun requestPasswordReset(@Body request: ForgotPasswordRequest): Response<ApiEnvelope<Unit>>

    @POST("api/auth/forgot-password/reset")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<ApiEnvelope<Unit>>

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<ApiEnvelope<Unit>>

    // Users
    @GET("api/users/me")
    suspend fun getMe(): Response<ApiEnvelope<UserDto>>

    @POST("api/users/me/mobile/request-otp")
    suspend fun requestMobileOtp(@Body request: MobileOtpRequest): Response<ApiEnvelope<Unit>>

    @POST("api/users/me/mobile/verify")
    suspend fun verifyMobileOtp(@Body request: MobileVerifyRequest): Response<ApiEnvelope<UserDto>>

    @PUT("api/users/me/profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<ApiEnvelope<UserDto>>

    @DELETE("api/users/me")
    suspend fun deleteAccount(): Response<ApiEnvelope<Unit>>

    @POST("api/users/me/fcm-token")
    suspend fun registerFcmToken(@Body request: FcmTokenRequest): Response<ApiEnvelope<Unit>>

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

    @retrofit2.http.PUT("api/conversations/{id}/disappearing")
    suspend fun setDisappearingTimer(
        @Path("id") conversationId: Long,
        @Query("seconds") seconds: Int
    ): Response<ApiEnvelope<ConversationDto>>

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
    suspend fun deleteMessage(
        @Path("id") messageId: Long,
        @Query("scope") scope: String = "everyone"
    ): Response<ApiEnvelope<Unit>>

    @PUT("api/messages/{id}")
    suspend fun editMessage(
        @Path("id") messageId: Long,
        @Body request: EditMessageRequest
    ): Response<ApiEnvelope<MessageDto>>

    @POST("api/messages/{id}/pin")
    suspend fun pinMessage(@Path("id") messageId: Long): Response<ApiEnvelope<MessageDto>>

    @POST("api/messages/{id}/react")
    suspend fun reactMessage(
        @Path("id") messageId: Long,
        @Body request: ReactMessageRequest
    ): Response<ApiEnvelope<MessageDto>>

    @POST("api/messages/{id}/star")
    suspend fun starMessage(@Path("id") messageId: Long): Response<ApiEnvelope<Map<String, Boolean>>>

    @POST("api/messages/{id}/open-once")
    suspend fun openViewOnce(@Path("id") messageId: Long): Response<ApiEnvelope<MessageDto>>

    @GET("api/messages/starred")
    suspend fun getStarredMessages(): Response<ApiEnvelope<List<MessageDto>>>

    // Blocking
    @GET("api/users/blocked")
    suspend fun getBlockedUsers(): Response<ApiEnvelope<List<UserDto>>>

    @POST("api/users/{id}/block")
    suspend fun blockUser(@Path("id") userId: Long): Response<ApiEnvelope<Unit>>

    @DELETE("api/users/{id}/block")
    suspend fun unblockUser(@Path("id") userId: Long): Response<ApiEnvelope<Unit>>

    // Media upload (Photos & Videos -> Cloudinary)
    @Multipart
    @POST("api/media/upload")
    suspend fun uploadMedia(@Part file: MultipartBody.Part): Response<ApiEnvelope<MediaUploadDto>>

    // Private 24-Hour Statuses
    @POST("api/statuses")
    suspend fun createStatus(@Body request: CreateStatusRequest): Response<ApiEnvelope<StatusDto>>

    @GET("api/statuses")
    suspend fun getStatuses(): Response<ApiEnvelope<List<StatusDto>>>

    @POST("api/statuses/{id}/view")
    suspend fun markStatusViewed(@Path("id") statusId: Long): Response<ApiEnvelope<Unit>>

    @DELETE("api/statuses/{id}")
    suspend fun deleteStatus(@Path("id") statusId: Long): Response<ApiEnvelope<Unit>>
}
