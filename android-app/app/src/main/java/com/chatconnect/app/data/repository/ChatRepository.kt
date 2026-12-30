package com.chatconnect.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.CreateConversationRequest
import com.chatconnect.app.data.model.CreateStatusRequest
import com.chatconnect.app.data.model.EditMessageRequest
import com.chatconnect.app.data.model.MediaUploadDto
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessagePageDto
import com.chatconnect.app.data.model.MessageType
import com.chatconnect.app.data.model.ReactMessageRequest
import com.chatconnect.app.data.model.SendMessageRequest
import com.chatconnect.app.data.model.StatusDto
import com.chatconnect.app.data.model.UserDto
import com.chatconnect.app.data.remote.NetworkModule
import com.chatconnect.app.util.ResultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class ChatRepository(private val networkModule: NetworkModule) {

    private val errorParser = RepositoryErrorParser(networkModule.gson)

    suspend fun searchUsers(query: String): ResultState<List<UserDto>> = safeCall {
        networkModule.apiService().searchUsers(query.trim())
    }

    suspend fun getUserById(userId: Long): ResultState<UserDto> = safeCall {
        networkModule.apiService().getUserById(userId)
    }

    suspend fun getConversations(): ResultState<List<ConversationDto>> = safeCall {
        networkModule.apiService().getConversations()
    }

    suspend fun getConversation(conversationId: Long): ResultState<ConversationDto> = safeCall {
        networkModule.apiService().getConversation(conversationId)
    }

    suspend fun createOrGetConversation(participantId: Long): ResultState<ConversationDto> = safeCall {
        networkModule.apiService().createOrGetConversation(CreateConversationRequest(participantId))
    }

    suspend fun getMessages(conversationId: Long, page: Int = 0, size: Int = 40): ResultState<MessagePageDto> =
        safeCall {
            networkModule.apiService().getMessages(conversationId, page, size)
        }

    suspend fun sendMessageRest(
        conversationId: Long,
        content: String,
        clientMessageId: String,
        messageType: MessageType = MessageType.TEXT,
        mediaUrl: String? = null,
        mediaPublicId: String? = null,
        replyToMessageId: Long? = null,
        replyPreview: String? = null,
        viewOnce: Boolean? = null
    ): ResultState<MessageDto> = safeCall {
        networkModule.apiService().sendMessageRest(
            conversationId,
            SendMessageRequest(
                content = content,
                clientMessageId = clientMessageId,
                messageType = messageType,
                mediaUrl = mediaUrl,
                mediaPublicId = mediaPublicId,
                replyToMessageId = replyToMessageId,
                replyPreview = replyPreview,
                viewOnce = viewOnce
            )
        )
    }

    suspend fun setDisappearingTimer(conversationId: Long, seconds: Int): ResultState<ConversationDto> = safeCall {
        networkModule.apiService().setDisappearingTimer(conversationId, seconds)
    }

    suspend fun openViewOnce(messageId: Long): ResultState<MessageDto> = safeCall {
        networkModule.apiService().openViewOnce(messageId)
    }

    suspend fun uploadDocument(context: Context, uri: Uri): ResultState<Pair<MediaUploadDto, String>> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var filename = "document.pdf"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = c.getString(idx)
                            if (!name.isNullOrBlank()) filename = name
                        }
                    }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext ResultState.Error("Could not read document.")
                if (bytes.size > 12L * 1024L * 1024L) {
                    return@withContext ResultState.Error("Document must be under 12 MB.")
                }
                val reqBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("file", filename, reqBody)
                val response = networkModule.apiService().uploadMedia(part)
                val body = response.body()
                if (response.isSuccessful && body?.data != null) {
                    ResultState.Success(body.data to filename)
                } else {
                    val (code, msg) = errorParser.parseError(response)
                    ResultState.Error(msg, code)
                }
            } catch (ex: Exception) {
                ResultState.Error(errorParser.parseThrowable(ex))
            }
        }

    suspend fun uploadAudioFile(file: java.io.File): ResultState<MediaUploadDto> =
        withContext(Dispatchers.IO) {
            try {
                val reqBody = file.readBytes().toRequestBody("audio/mp4".toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("file", file.name, reqBody)
                val response = networkModule.apiService().uploadMedia(part)
                val body = response.body()
                if (response.isSuccessful && body?.data != null) {
                    ResultState.Success(body.data)
                } else {
                    val (code, msg) = errorParser.parseError(response)
                    ResultState.Error(msg, code)
                }
            } catch (ex: Exception) {
                ResultState.Error(errorParser.parseThrowable(ex))
            }
        }

    suspend fun uploadMedia(context: Context, uri: Uri): ResultState<MediaUploadDto> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var filename = if (mimeType.startsWith("video/")) "video.mp4" else "photo.jpg"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = c.getString(idx)
                            if (!name.isNullOrBlank()) filename = name
                        }
                    }
                }
                val isImage = mimeType.startsWith("image/")
                val isVideo = mimeType.startsWith("video/")
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext ResultState.Error("Could not read selected file.")

                // Smart compression shrinks multi-MB photos to ~200-400 KB for instant uploads!
                val (uploadBytes, uploadMime, uploadName) = if (isImage) {
                    val compressed = compressImageBytes(rawBytes)
                    if (compressed != null) {
                        Triple(compressed, "image/jpeg", filename.substringBeforeLast('.') + ".jpg")
                    } else {
                        Triple(rawBytes, mimeType, filename)
                    }
                } else {
                    Triple(rawBytes, mimeType, filename)
                }

                val maxBytes = if (isVideo) 25L * 1024L * 1024L else 10L * 1024L * 1024L
                if (uploadBytes.size > maxBytes) {
                    return@withContext ResultState.Error(
                        if (isVideo) "Video must be under 25 MB."
                        else "Photo must be under 10 MB."
                    )
                }
                val reqBody = uploadBytes.toRequestBody(uploadMime.toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("file", uploadName, reqBody)
                val response = networkModule.apiService().uploadMedia(part)
                val body = response.body()
                if (response.isSuccessful && body?.data != null) {
                    ResultState.Success(body.data)
                } else {
                    val (code, msg) = errorParser.parseError(response)
                    ResultState.Error(msg, code)
                }
            } catch (ex: Exception) {
                ResultState.Error(errorParser.parseThrowable(ex))
            }
        }

    suspend fun getStatuses(): ResultState<List<StatusDto>> = safeCall {
        networkModule.apiService().getStatuses()
    }

    suspend fun createStatus(request: CreateStatusRequest): ResultState<StatusDto> = safeCall {
        networkModule.apiService().createStatus(request)
    }

    suspend fun markStatusViewed(statusId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().markStatusViewed(statusId)
    }

    suspend fun deleteStatus(statusId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().deleteStatus(statusId)
    }

    suspend fun markConversationRead(conversationId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().markConversationRead(conversationId)
    }

    suspend fun deleteMessage(messageId: Long, scope: String = "everyone"): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().deleteMessage(messageId, scope)
    }

    suspend fun editMessage(messageId: Long, newContent: String): ResultState<MessageDto> = safeCall {
        networkModule.apiService().editMessage(messageId, EditMessageRequest(newContent.trim()))
    }

    suspend fun pinMessage(messageId: Long): ResultState<MessageDto> = safeCall {
        networkModule.apiService().pinMessage(messageId)
    }

    suspend fun reactMessage(messageId: Long, emoji: String?): ResultState<MessageDto> = safeCall {
        networkModule.apiService().reactMessage(messageId, ReactMessageRequest(emoji))
    }

    suspend fun starMessage(messageId: Long): ResultState<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val res = networkModule.apiService().starMessage(messageId)
                val starred = res.body()?.data?.get("starred") ?: false
                if (res.isSuccessful) ResultState.Success(starred)
                else {
                    val (code, msg) = errorParser.parseError(res)
                    ResultState.Error(msg, code)
                }
            } catch (ex: Exception) {
                ResultState.Error(errorParser.parseThrowable(ex))
            }
        }

    suspend fun getStarredMessages(): ResultState<List<MessageDto>> = safeCall {
        networkModule.apiService().getStarredMessages()
    }

    suspend fun getBlockedUsers(): ResultState<List<UserDto>> = safeCall {
        networkModule.apiService().getBlockedUsers()
    }

    suspend fun blockUser(userId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().blockUser(userId)
    }

    suspend fun unblockUser(userId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().unblockUser(userId)
    }

    private fun compressImageBytes(input: ByteArray): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        val maxSide = 1600
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(input, 0, input.size, opts) ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        bitmap.recycle()
        out.toByteArray()
    }.getOrNull()

    private suspend fun <T> safeCall(
        block: suspend () -> retrofit2.Response<com.chatconnect.app.data.model.ApiEnvelope<T>>
    ): ResultState<T> {
        return try {
            val response = block()
            val body = response.body()
            if (response.isSuccessful && body?.data != null) {
                ResultState.Success(body.data)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }

    private suspend fun safeVoidCall(
        block: suspend () -> retrofit2.Response<com.chatconnect.app.data.model.ApiEnvelope<Unit>>
    ): ResultState<Unit> {
        return try {
            val response = block()
            if (response.isSuccessful) {
                ResultState.Success(Unit)
            } else {
                val (code, msg) = errorParser.parseError(response)
                ResultState.Error(msg, code)
            }
        } catch (ex: Exception) {
            ResultState.Error(errorParser.parseThrowable(ex))
        }
    }
}
