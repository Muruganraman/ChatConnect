package com.chatconnect.app.data.repository

import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.CreateConversationRequest
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessagePageDto
import com.chatconnect.app.data.model.SendMessageRequest
import com.chatconnect.app.data.model.UserDto
import com.chatconnect.app.data.remote.NetworkModule
import com.chatconnect.app.util.ResultState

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
        clientMessageId: String
    ): ResultState<MessageDto> = safeCall {
        networkModule.apiService().sendMessageRest(
            conversationId,
            SendMessageRequest(content = content, clientMessageId = clientMessageId)
        )
    }

    suspend fun markConversationRead(conversationId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().markConversationRead(conversationId)
    }

    suspend fun deleteMessage(messageId: Long): ResultState<Unit> = safeVoidCall {
        networkModule.apiService().deleteMessage(messageId)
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
