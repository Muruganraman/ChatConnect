package com.chatconnect.app.data.model

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class ApiEnvelope<T>(
    val success: Boolean = false,
    val code: String? = null,
    val message: String? = null,
    val data: T? = null,
    val timestamp: String? = null
)

data class RegisterRequest(
    val username: String,
    val email: String,
    val mobileNumber: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class AuthResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresAt: String,
    val user: UserDto
)

data class UserDto(
    val id: Long,
    val username: String,
    val email: String? = null,
    val mobileNumber: String,
    val online: Boolean = false,
    val lastSeen: String? = null,
    val createdAt: String? = null,
    val blockedByMe: Boolean? = null,
    val blockedByOther: Boolean? = null,
    val avatarUrl: String? = null,
    val bio: String? = null
)

data class CreateConversationRequest(
    val participantId: Long
)

data class ConversationDto(
    val id: Long,
    val peer: UserDto,
    val lastMessage: MessageDto? = null,
    val unreadCount: Long = 0,
    val blockedByMe: Boolean = false,
    val blockedByOther: Boolean = false,
    val createdAt: String? = null,
    val disappearingSeconds: Int = 0
)

enum class MessageType {
    @SerializedName("TEXT")
    TEXT,
    @SerializedName("IMAGE")
    IMAGE,
    @SerializedName("VIDEO")
    VIDEO,
    @SerializedName("AUDIO")
    AUDIO,
    @SerializedName("DOCUMENT")
    DOCUMENT,
    @SerializedName("LOCATION")
    LOCATION
}

enum class MessageStatus {
    @SerializedName("SENT")
    SENT,
    @SerializedName("DELIVERED")
    DELIVERED,
    @SerializedName("READ")
    READ
}

data class MessageDto(
    val id: Long,
    val conversationId: Long,
    val senderId: Long,
    val senderUsername: String? = null,
    val content: String,
    val messageType: MessageType = MessageType.TEXT,
    val mediaUrl: String? = null,
    val status: MessageStatus = MessageStatus.SENT,
    val createdAt: String? = null,
    val isPendingLocal: Boolean = false,
    val clientMessageId: String? = null,
    val replyToMessageId: Long? = null,
    val replyPreview: String? = null,
    val editedAt: String? = null,
    val pinned: Boolean = false,
    val reactions: String? = null,
    val starred: Boolean = false,
    val viewOnce: Boolean = false,
    val viewOnceOpened: Boolean = false,
    val expiresAt: String? = null
)

data class MessagePageDto(
    val messages: List<MessageDto> = emptyList(),
    val page: Int = 0,
    val size: Int = 40,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val hasNext: Boolean = false
)

data class SendMessageRequest(
    val content: String? = null,
    val clientMessageId: String? = null,
    val messageType: MessageType = MessageType.TEXT,
    val mediaUrl: String? = null,
    val mediaPublicId: String? = null,
    val replyToMessageId: Long? = null,
    val replyPreview: String? = null,
    val viewOnce: Boolean? = null
)

data class MediaUploadDto(
    val url: String,
    val publicId: String,
    val mediaType: MessageType,
    val bytes: Long = 0L
)

data class CreateStatusRequest(
    val statusType: MessageType = MessageType.TEXT,
    val caption: String? = null,
    val mediaUrl: String? = null,
    val mediaPublicId: String? = null,
    val backgroundColor: String = "#1D4ED8"
)

data class StatusDto(
    val id: Long,
    val userId: Long,
    val username: String,
    val statusType: MessageType = MessageType.TEXT,
    val caption: String? = null,
    val mediaUrl: String? = null,
    val backgroundColor: String? = "#1D4ED8",
    val viewedByMe: Boolean = false,
    val viewCount: Long = 0L,
    val createdAt: String? = null,
    val expiresAt: String? = null
)

data class WsInboundFrame(
    val type: String,
    val conversationId: Long? = null,
    val messageId: Long? = null,
    val content: String? = null,
    val clientMessageId: String? = null,
    val typing: Boolean? = null,
    val messageType: MessageType? = null,
    val mediaUrl: String? = null,
    val mediaPublicId: String? = null,
    val callId: String? = null,
    val callType: String? = null,
    val sdp: String? = null,
    val candidate: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val callerName: String? = null,
    val replyToMessageId: Long? = null,
    val replyPreview: String? = null,
    val viewOnce: Boolean? = null
)

data class CallSignalDto(
    val conversationId: Long,
    val fromUserId: Long,
    val callerName: String? = null,
    val callId: String? = null,
    val callType: String? = "AUDIO", // "AUDIO" or "VIDEO"
    val sdp: String? = null,
    val candidate: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null
)

data class CallLogEntry(
    val id: String,
    val conversationId: Long,
    val peerId: Long,
    val peerName: String,
    val callType: String, // "AUDIO" or "VIDEO"
    val direction: String, // "OUTGOING", "INCOMING", "MISSED"
    val durationSeconds: Long = 0L,
    val timestampIso: String
)

data class WsOutboundFrame(
    val type: String,
    val payload: JsonElement? = null,
    val clientMessageId: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val timestamp: String? = null
)

data class ReceiptUpdateDto(
    val conversationId: Long,
    val messageIds: List<Long>,
    val status: MessageStatus
)

data class MessageDeletedDto(
    val conversationId: Long,
    val messageId: Long
)

data class PresenceDto(
    val userId: Long,
    val online: Boolean,
    val lastSeen: String? = null
)

data class TypingDto(
    val conversationId: Long,
    val userId: Long,
    val typing: Boolean
)

data class BlockUpdateDto(
    val conversationId: Long? = null,
    val blockerId: Long,
    val blockedUserId: Long,
    val blocked: Boolean
)

data class ForgotPasswordRequest(
    val identifier: String
)

data class ResetPasswordRequest(
    val identifier: String,
    val otp: String,
    val newPassword: String
)

data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
)

data class MobileOtpRequest(
    val newMobileNumber: String
)

data class MobileVerifyRequest(
    val newMobileNumber: String,
    val otp: String
)

data class EditMessageRequest(
    val content: String
)

data class ReactMessageRequest(
    val emoji: String?
)

data class UpdateProfileRequest(
    val avatarUrl: String? = null,
    val bio: String? = null
)

data class FcmTokenRequest(
    val fcmToken: String
)
