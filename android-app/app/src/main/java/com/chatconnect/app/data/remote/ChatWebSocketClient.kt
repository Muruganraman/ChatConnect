package com.chatconnect.app.data.remote

import com.chatconnect.app.data.local.SessionManager
import com.chatconnect.app.data.model.BlockUpdateDto
import com.chatconnect.app.data.model.CallSignalDto
import com.chatconnect.app.data.model.MessageDeletedDto
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessageType
import com.chatconnect.app.data.model.PresenceDto
import com.chatconnect.app.data.model.ReceiptUpdateDto
import com.chatconnect.app.data.model.StatusDto
import com.chatconnect.app.data.model.TypingDto
import com.chatconnect.app.data.model.WsInboundFrame
import com.chatconnect.app.data.model.WsOutboundFrame
import com.chatconnect.app.util.ValidationUtils
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING
}

sealed interface WsEvent {
    data object Connected : WsEvent
    data class NewMessage(val message: MessageDto) : WsEvent
    data class MessageAck(val message: MessageDto, val clientMessageId: String?) : WsEvent
    data class MessageUpdated(val message: MessageDto) : WsEvent
    data class MessageDeleted(val payload: MessageDeletedDto) : WsEvent
    data class ReceiptUpdated(val payload: ReceiptUpdateDto) : WsEvent
    data class Typing(val payload: TypingDto) : WsEvent
    data class Presence(val payload: PresenceDto) : WsEvent
    data class BlockUpdated(val payload: BlockUpdateDto) : WsEvent
    data class StatusUpdated(val status: StatusDto) : WsEvent
    data class CallSignal(val eventType: String, val signal: CallSignalDto) : WsEvent
    data class ServerError(val code: String, val message: String, val clientMessageId: String?) : WsEvent
}

class ChatWebSocketClient(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val sessionManager: SessionManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null
    private val shouldStayConnected = AtomicBoolean(false)
    private val reconnectAttempt = AtomicInteger(0)
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null

    fun connect() {
        shouldStayConnected.set(true)
        if (_connectionState.value == WsConnectionState.CONNECTED ||
            _connectionState.value == WsConnectionState.CONNECTING
        ) {
            return
        }
        openSocket(isReconnect = false)
    }

    fun reconnectNow() {
        if (!shouldStayConnected.get()) return
        closeCurrentSocketOnly()
        reconnectAttempt.set(0)
        openSocket(isReconnect = true)
    }

    fun disconnect() {
        shouldStayConnected.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        closeCurrentSocketOnly()
        _connectionState.value = WsConnectionState.DISCONNECTED
    }

    private fun closeCurrentSocketOnly() {
        val current = webSocket
        webSocket = null
        current?.close(1000, "Client closing")
    }

    private fun openSocket(isReconnect: Boolean) {
        val token = sessionManager.getCurrentToken()
        if (token.isNullOrBlank()) {
            _connectionState.value = WsConnectionState.DISCONNECTED
            return
        }
        val wsUrl = ValidationUtils.toWebSocketUrl(sessionManager.getCurrentBaseUrl())
        _connectionState.value = if (isReconnect) WsConnectionState.RECONNECTING else WsConnectionState.CONNECTING

        val request = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt.set(0)
                _connectionState.value = WsConnectionState.CONNECTED
                startHeartbeat()
                _events.tryEmit(WsEvent.Connected)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleFrame(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect(code)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val httpCode = response?.code
                if (httpCode == 401 || httpCode == 403) {
                    // Do not loop forever on revoked/invalid token.
                    shouldStayConnected.set(false)
                    heartbeatJob?.cancel()
                    _connectionState.value = WsConnectionState.DISCONNECTED
                    _events.tryEmit(
                        WsEvent.ServerError("UNAUTHORIZED", "Session expired. Please sign in again.", null)
                    )
                    return
                }
                handleDisconnect(null)
            }
        })
    }

    private fun handleDisconnect(closeCode: Int?) {
        heartbeatJob?.cancel()
        webSocket = null
        if (!shouldStayConnected.get() || closeCode == 1008) {
            _connectionState.value = WsConnectionState.DISCONNECTED
            return
        }
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        _connectionState.value = WsConnectionState.RECONNECTING
        reconnectJob = scope.launch {
            val attempt = reconnectAttempt.getAndIncrement()
            val delayMs = (1000L shl attempt.coerceAtMost(3)).coerceAtMost(8_000L)
            delay(delayMs)
            if (shouldStayConnected.get()) {
                openSocket(isReconnect = true)
            }
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && _connectionState.value == WsConnectionState.CONNECTED) {
                delay(25_000L)
                sendFrame(WsInboundFrame(type = "PING"))
            }
        }
    }

    fun sendChatMessage(
        conversationId: Long,
        content: String,
        clientMessageId: String,
        messageType: MessageType = MessageType.TEXT,
        mediaUrl: String? = null,
        mediaPublicId: String? = null,
        replyToMessageId: Long? = null,
        replyPreview: String? = null,
        viewOnce: Boolean? = null
    ): Boolean {
        return sendFrame(
            WsInboundFrame(
                type = "SEND_MESSAGE",
                conversationId = conversationId,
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

    fun sendMarkDelivered(conversationId: Long, messageId: Long? = null): Boolean {
        return sendFrame(
            WsInboundFrame(
                type = "MARK_DELIVERED",
                conversationId = conversationId,
                messageId = messageId
            )
        )
    }

    fun sendMarkRead(conversationId: Long): Boolean {
        return sendFrame(
            WsInboundFrame(
                type = "MARK_READ",
                conversationId = conversationId
            )
        )
    }

    fun sendTyping(conversationId: Long, isTyping: Boolean): Boolean {
        return sendFrame(
            WsInboundFrame(
                type = "TYPING",
                conversationId = conversationId,
                typing = isTyping
            )
        )
    }

    fun sendCallSignal(
        type: String,
        conversationId: Long,
        callId: String,
        callType: String? = null,
        callerName: String? = null,
        sdp: String? = null,
        candidate: String? = null,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null
    ): Boolean {
        return sendFrame(
            WsInboundFrame(
                type = type,
                conversationId = conversationId,
                callId = callId,
                callType = callType,
                callerName = callerName,
                sdp = sdp,
                candidate = candidate,
                sdpMid = sdpMid,
                sdpMLineIndex = sdpMLineIndex
            )
        )
    }

    private fun sendFrame(frame: WsInboundFrame): Boolean {
        val socket = webSocket ?: return false
        return runCatching {
            socket.send(gson.toJson(frame))
        }.getOrDefault(false)
    }

    private fun handleFrame(raw: String) {
        runCatching {
            val frame = gson.fromJson(raw, WsOutboundFrame::class.java) ?: return
            when (frame.type) {
                "CONNECTED" -> Unit // Already emitted on OkHttp onOpen; avoid duplicate reloads.
                "NEW_MESSAGE" -> frame.payload?.let {
                    val msg = gson.fromJson(it, MessageDto::class.java)
                    _events.tryEmit(WsEvent.NewMessage(msg))
                }
                "MESSAGE_ACK" -> frame.payload?.let {
                    val msg = gson.fromJson(it, MessageDto::class.java)
                    _events.tryEmit(WsEvent.MessageAck(msg, frame.clientMessageId))
                }
                "MESSAGE_UPDATED" -> frame.payload?.let {
                    val msg = gson.fromJson(it, MessageDto::class.java)
                    _events.tryEmit(WsEvent.MessageUpdated(msg))
                }
                "MESSAGE_DELETED" -> frame.payload?.let {
                    val payload = gson.fromJson(it, MessageDeletedDto::class.java)
                    _events.tryEmit(WsEvent.MessageDeleted(payload))
                }
                "RECEIPT_UPDATE" -> frame.payload?.let {
                    val payload = gson.fromJson(it, ReceiptUpdateDto::class.java)
                    _events.tryEmit(WsEvent.ReceiptUpdated(payload))
                }
                "TYPING" -> frame.payload?.let {
                    val payload = gson.fromJson(it, TypingDto::class.java)
                    _events.tryEmit(WsEvent.Typing(payload))
                }
                "PRESENCE" -> frame.payload?.let {
                    val payload = gson.fromJson(it, PresenceDto::class.java)
                    _events.tryEmit(WsEvent.Presence(payload))
                }
                "BLOCK_UPDATE" -> frame.payload?.let {
                    val payload = gson.fromJson(it, BlockUpdateDto::class.java)
                    _events.tryEmit(WsEvent.BlockUpdated(payload))
                }
                "STATUS_UPDATE" -> frame.payload?.let {
                    val status = gson.fromJson(it, StatusDto::class.java)
                    _events.tryEmit(WsEvent.StatusUpdated(status))
                }
                "CALL_OFFER", "CALL_ANSWER", "CALL_ICE", "CALL_RINGING", "CALL_REJECT", "CALL_END" -> frame.payload?.let {
                    val signal = gson.fromJson(it, CallSignalDto::class.java)
                    _events.tryEmit(WsEvent.CallSignal(frame.type, signal))
                }
                "ERROR" -> _events.tryEmit(
                    WsEvent.ServerError(
                        code = frame.errorCode ?: "ERROR",
                        message = frame.errorMessage ?: "Message failed.",
                        clientMessageId = frame.clientMessageId
                    )
                )
            }
        }
    }
}
