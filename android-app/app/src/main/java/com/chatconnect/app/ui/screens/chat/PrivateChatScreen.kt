package com.chatconnect.app.ui.screens.chat

import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessageStatus
import com.chatconnect.app.data.model.MessageType
import com.chatconnect.app.data.remote.WsConnectionState
import com.chatconnect.app.data.remote.WsEvent
import com.chatconnect.app.ui.components.EmptyStateView
import com.chatconnect.app.ui.components.FullscreenImageDialog
import com.chatconnect.app.ui.components.FullscreenVideoDialog
import com.chatconnect.app.ui.components.LoadingView
import com.chatconnect.app.ui.components.MessageBubble
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatScreen(
    app: ChatConnectApp,
    conversationId: Long,
    currentUserId: Long,
    currentUsername: String = "",
    onNavigateBack: () -> Unit,
    onOpenPeerProfile: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val connectionState by app.webSocketClient.connectionState.collectAsState()
    val listState = rememberLazyListState()

    var conversation by remember { mutableStateOf<ConversationDto?>(null) }
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) } // newest first for reverseLayout
    var isLoading by remember { mutableStateOf(true) }
    var hasMore by remember { mutableStateOf(false) }
    var nextPage by remember { mutableStateOf(1) }
    var isLoadingOlder by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var sentTypingActive by remember { mutableStateOf(false) }
    var lastLoadTimeMs by remember { mutableStateOf(0L) }
    var peerIsTyping by remember { mutableStateOf(false) }
    var isUploadingMedia by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var viewerVideoUrl by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var messageToDelete by remember { mutableStateOf<MessageDto?>(null) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var pendingCallType by remember { mutableStateOf<String?>(null) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val callType = pendingCallType
        pendingCallType = null
        val peerInfo = conversation?.peer ?: return@rememberLauncherForActivityResult
        if (callType == null) return@rememberLauncherForActivityResult
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = callType != "VIDEO" || grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micGranted && camGranted) {
            app.callManager.startCall(
                conversationId = conversationId,
                peerId = peerInfo.id,
                peerName = peerInfo.username,
                myName = currentUsername.ifBlank { "Me" },
                callType = callType
            )
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone${if (callType == "VIDEO") " and Camera" else ""} permission is required to call.")
            }
        }
    }

    fun requestStartCall(callType: String) {
        val peerInfo = conversation?.peer ?: return
        if (conversation?.blockedByMe == true || conversation?.blockedByOther == true) {
            scope.launch { snackbarHostState.showSnackbar("Calling is disabled while a block is active.") }
            return
        }
        val required = if (callType == "VIDEO") {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            app.callManager.startCall(
                conversationId = conversationId,
                peerId = peerInfo.id,
                peerName = peerInfo.username,
                myName = currentUsername.ifBlank { "Me" },
                callType = callType
            )
        } else {
            pendingCallType = callType
            callPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (conversation?.blockedByMe == true || conversation?.blockedByOther == true) {
            scope.launch { snackbarHostState.showSnackbar("Messaging is disabled while a block is active.") }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isUploadingMedia = true
            when (val upload = app.chatRepository.uploadMedia(context, uri)) {
                is ResultState.Success -> {
                    val info = upload.data
                    val caption = inputText.trim().ifEmpty {
                        if (info.mediaType == MessageType.IMAGE) "Photo" else "Video"
                    }
                    inputText = ""
                    val clientId = UUID.randomUUID().toString()
                    val optimistic = MessageDto(
                        id = -System.nanoTime(),
                        conversationId = conversationId,
                        senderId = currentUserId,
                        content = caption,
                        messageType = info.mediaType,
                        mediaUrl = info.url,
                        status = MessageStatus.SENT,
                        createdAt = Instant.now().toString(),
                        isPendingLocal = true,
                        clientMessageId = clientId
                    )
                    messages = listOf(optimistic) + messages
                    val sentWs = app.webSocketClient.sendChatMessage(
                        conversationId = conversationId,
                        content = caption,
                        clientMessageId = clientId,
                        messageType = info.mediaType,
                        mediaUrl = info.url,
                        mediaPublicId = info.publicId
                    )
                    scope.launch {
                        if (sentWs) {
                            delay(3500)
                            val stillPending = messages.any { it.isPendingLocal && it.clientMessageId == clientId }
                            if (!stillPending) return@launch
                            app.webSocketClient.reconnectNow()
                        }
                        when (val res = app.chatRepository.sendMessageRest(
                            conversationId, caption, clientId, info.mediaType, info.url, info.publicId
                        )) {
                            is ResultState.Success -> {
                                val serverMsg = res.data
                                messages = messages.map {
                                    if (it.clientMessageId == clientId) serverMsg else it
                                }.distinctBy { if (it.isPendingLocal) it.clientMessageId else it.id }
                                app.localCacheManager.saveMessages(conversationId, messages)
                            }
                            is ResultState.Error -> {
                                val stillPending = messages.any { it.isPendingLocal && it.clientMessageId == clientId }
                                if (stillPending) {
                                    messages = messages.filterNot { it.clientMessageId == clientId }
                                    snackbarHostState.showSnackbar(res.message)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                is ResultState.Error -> snackbarHostState.showSnackbar(upload.message)
                else -> Unit
            }
            isUploadingMedia = false
        }
    }

    fun markRead() {
        val sentViaWs = app.webSocketClient.sendMarkRead(conversationId)
        if (!sentViaWs) {
            scope.launch { app.chatRepository.markConversationRead(conversationId) }
        }
    }

    fun loadInitial(showSpinner: Boolean = messages.isEmpty()) {
        lastLoadTimeMs = System.currentTimeMillis()
        scope.launch {
            if (showSpinner) isLoading = true
            when (val convResult = app.chatRepository.getConversation(conversationId)) {
                is ResultState.Success -> conversation = convResult.data
                is ResultState.Error -> snackbarHostState.showSnackbar(convResult.message)
                else -> Unit
            }
            when (val msgResult = app.chatRepository.getMessages(conversationId, page = 0, size = 40)) {
                is ResultState.Success -> {
                    messages = msgResult.data.messages
                    hasMore = msgResult.data.hasNext
                    nextPage = 1
                    app.localCacheManager.saveMessages(conversationId, messages)
                    markRead()
                }
                is ResultState.Error -> if (messages.isEmpty()) snackbarHostState.showSnackbar(msgResult.message)
                else -> Unit
            }
            isLoading = false
        }
    }

    fun loadOlder() {
        if (isLoadingOlder || !hasMore) return
        scope.launch {
            isLoadingOlder = true
            when (val result = app.chatRepository.getMessages(conversationId, page = nextPage, size = 40)) {
                is ResultState.Success -> {
                    val existingIds = messages.map { it.id }.toSet()
                    val uniqueOlder = result.data.messages.filterNot { it.id in existingIds }
                    messages = messages + uniqueOlder
                    hasMore = result.data.hasNext
                    nextPage += 1
                }
                is ResultState.Error -> snackbarHostState.showSnackbar(result.message)
                else -> Unit
            }
            isLoadingOlder = false
        }
    }

    fun sendMessage() {
        val content = inputText.trim()
        if (content.isEmpty()) return
        if (conversation?.blockedByMe == true || conversation?.blockedByOther == true) {
            scope.launch { snackbarHostState.showSnackbar("Messaging is disabled while a block is active.") }
            return
        }

        val clientId = UUID.randomUUID().toString()
        val optimistic = MessageDto(
            id = -System.nanoTime(),
            conversationId = conversationId,
            senderId = currentUserId,
            content = content,
            status = MessageStatus.SENT,
            createdAt = Instant.now().toString(),
            isPendingLocal = true,
            clientMessageId = clientId
        )
        messages = listOf(optimistic) + messages
        inputText = ""
        if (sentTypingActive) {
            sentTypingActive = false
            app.webSocketClient.sendTyping(conversationId, false)
        }

        val sentOverWs = app.webSocketClient.sendChatMessage(conversationId, content, clientId)
        scope.launch {
            if (sentOverWs) {
                // Guard against half-open/stale WebSocket: fallback to REST if ACK doesn't arrive within 3.5s.
                delay(3500)
                val stillPending = messages.any { it.isPendingLocal && it.clientMessageId == clientId }
                if (!stillPending) return@launch
                app.webSocketClient.reconnectNow()
            }
            when (val result = app.chatRepository.sendMessageRest(conversationId, content, clientId)) {
                is ResultState.Success -> {
                    val serverMsg = result.data
                    messages = messages.map {
                        if (it.clientMessageId == clientId) serverMsg else it
                    }.distinctBy { if (it.isPendingLocal) it.clientMessageId else it.id }
                    app.localCacheManager.saveMessages(conversationId, messages)
                }
                is ResultState.Error -> {
                    val stillPending = messages.any { it.isPendingLocal && it.clientMessageId == clientId }
                    if (stillPending) {
                        messages = messages.filterNot { it.clientMessageId == clientId }
                        snackbarHostState.showSnackbar(result.message)
                    }
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(conversationId) {
        val cached = app.localCacheManager.loadMessages(conversationId)
        if (cached.isNotEmpty() && messages.isEmpty()) {
            messages = cached
            isLoading = false
        }
        app.webSocketClient.connect()
        loadInitial(showSpinner = messages.isEmpty())
    }

    // Typing indicator: send true ONCE when typing begins, false after 2.5s idle (never spam per keystroke).
    LaunchedEffect(inputText) {
        if (inputText.isNotBlank()) {
            if (!sentTypingActive) {
                sentTypingActive = true
                app.webSocketClient.sendTyping(conversationId, true)
            }
            delay(2500)
            if (sentTypingActive) {
                sentTypingActive = false
                app.webSocketClient.sendTyping(conversationId, false)
            }
        } else if (sentTypingActive) {
            sentTypingActive = false
            app.webSocketClient.sendTyping(conversationId, false)
        }
    }

    // Listen to real-time WebSocket events scoped strictly to this conversation
    LaunchedEffect(conversationId) {
        app.webSocketClient.events.collect { event ->
            when (event) {
                is WsEvent.Connected -> {
                    val now = System.currentTimeMillis()
                    if (now - lastLoadTimeMs > 3000L) {
                        lastLoadTimeMs = now
                        loadInitial(showSpinner = false)
                    }
                }
                is WsEvent.NewMessage -> {
                    val incoming = event.message
                    if (incoming.conversationId == conversationId) {
                        if (messages.none { it.id == incoming.id }) {
                            messages = listOf(incoming) + messages
                            app.localCacheManager.saveMessages(conversationId, messages)
                        }
                        if (incoming.senderId != currentUserId) {
                            peerIsTyping = false
                            app.webSocketClient.sendMarkDelivered(conversationId, incoming.id)
                            markRead()
                        }
                    }
                }
                is WsEvent.MessageAck -> {
                    val serverMsg = event.message
                    if (serverMsg.conversationId == conversationId) {
                        val replaced = messages.any {
                            event.clientMessageId != null && it.clientMessageId == event.clientMessageId
                        }
                        messages = if (replaced) {
                            messages.map {
                                if (it.clientMessageId == event.clientMessageId) serverMsg else it
                            }
                        } else if (messages.none { it.id == serverMsg.id }) {
                            listOf(serverMsg) + messages
                        } else {
                            messages
                        }
                        app.localCacheManager.saveMessages(conversationId, messages)
                    }
                }
                is WsEvent.MessageDeleted -> {
                    if (event.payload.conversationId == conversationId) {
                        messages = messages.filterNot { it.id == event.payload.messageId }
                        app.localCacheManager.saveMessages(conversationId, messages)
                    }
                }
                is WsEvent.ReceiptUpdated -> {
                    if (event.payload.conversationId == conversationId) {
                        val idSet = event.payload.messageIds.toSet()
                        messages = messages.map { msg ->
                            if (msg.id in idSet) msg.copy(status = event.payload.status) else msg
                        }
                        app.localCacheManager.saveMessages(conversationId, messages)
                    }
                }
                is WsEvent.Typing -> {
                    if (event.payload.conversationId == conversationId && event.payload.userId != currentUserId) {
                        peerIsTyping = event.payload.typing
                    }
                }
                is WsEvent.Presence -> {
                    val peer = conversation?.peer
                    if (peer != null && peer.id == event.payload.userId) {
                        conversation = conversation?.copy(
                            peer = peer.copy(
                                online = event.payload.online,
                                lastSeen = event.payload.lastSeen
                            )
                        )
                    }
                }
                is WsEvent.BlockUpdated -> {
                    if (event.payload.conversationId == conversationId) {
                        when (val res = app.chatRepository.getConversation(conversationId)) {
                            is ResultState.Success -> conversation = res.data
                            else -> Unit
                        }
                    }
                }
                is WsEvent.ServerError -> {
                    if (event.clientMessageId != null) {
                        messages = messages.filterNot { it.clientMessageId == event.clientMessageId }
                    }
                    snackbarHostState.showSnackbar(event.message)
                }
                is WsEvent.StatusUpdated -> Unit
                is WsEvent.CallSignal -> Unit
            }
        }
    }

    val peer = conversation?.peer
    val blockedByMe = conversation?.blockedByMe == true
    val blockedByOther = conversation?.blockedByOther == true
    val isBlocked = blockedByMe || blockedByOther

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    if (peer != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onOpenPeerProfile(peer.id) }
                        ) {
                            UserAvatar(
                                username = peer.username,
                                online = peer.online,
                                showOnlineIndicator = !isBlocked,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = peer.username,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = when {
                                    isBlocked -> "Blocked"
                                    peerIsTyping -> "typing..."
                                    else -> TimeFormatter.formatLastSeen(peer.online, peer.lastSeen)
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (peerIsTyping || peer.online)
                                        MaterialTheme.colorScheme.secondary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Text("Private Chat")
                    }
                },
                actions = {
                    if (peer != null) {
                        if (!isBlocked) {
                            IconButton(onClick = { requestStartCall("AUDIO") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Voice call",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { requestStartCall("VIDEO") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = "Video call",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Chat options")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("View Profile") },
                                    leadingIcon = { Icon(Icons.Rounded.Person, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenPeerProfile(peer.id)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (blockedByMe) "Unblock User" else "Block User") },
                                    leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = {
                                        menuExpanded = false
                                        showBlockDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            if (connectionState == WsConnectionState.RECONNECTING) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Reconnecting — messages will sync automatically.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    isLoading -> LoadingView("Loading conversation...")
                    messages.isEmpty() -> EmptyStateView(
                        icon = Icons.Rounded.Lock,
                        title = "Private conversation",
                        subtitle = "Only you and ${peer?.username ?: "this user"} can view messages in this chat."
                    )
                    else -> LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = messages,
                            key = { if (it.isPendingLocal) "tmp_${it.clientMessageId}" else "msg_${it.id}" }
                        ) { msg ->
                            MessageBubble(
                                message = msg,
                                isMine = msg.senderId == currentUserId,
                                onLongPressOwn = { messageToDelete = it },
                                onOpenImage = { viewerImageUrl = it },
                                onOpenVideo = { viewerVideoUrl = it }
                            )
                        }
                        if (hasMore) {
                            item(key = "load_older") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TextButton(
                                        onClick = { loadOlder() },
                                        enabled = !isLoadingOlder
                                    ) {
                                        Text(if (isLoadingOlder) "Loading..." else "Load earlier messages")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Message Composer or Blocked Banner
            if (isBlocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (blockedByMe) "You blocked this user. Unblock to send messages."
                            else "You cannot send messages to this user.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isUploadingMedia) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            IconButton(
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                enabled = !isUploadingMedia
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Share photo or video",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { if (it.length <= 4000) inputText = it },
                                placeholder = { Text("Message...") },
                                shape = RoundedCornerShape(24.dp),
                                maxLines = 4,
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable(enabled = inputText.isNotBlank()) { sendMessage() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send message",
                                    tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Message Dialog (Delete for Me / Delete for Everyone)
    messageToDelete?.let { target ->
        val isOwnMessage = target.senderId == currentUserId
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            title = { Text("Delete message?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isOwnMessage) "Choose whether to remove this message just for you or for both participants."
                        else "This message will be removed only from your chat."
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    if (isOwnMessage) {
                        TextButton(
                            onClick = {
                                messageToDelete = null
                                scope.launch {
                                    when (val result = app.chatRepository.deleteMessage(target.id, scope = "everyone")) {
                                        is ResultState.Success -> {
                                            messages = messages.filterNot { it.id == target.id }
                                            app.localCacheManager.saveMessages(conversationId, messages)
                                        }
                                        is ResultState.Error -> snackbarHostState.showSnackbar(result.message)
                                        else -> Unit
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Delete for everyone",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            messageToDelete = null
                            scope.launch {
                                when (val result = app.chatRepository.deleteMessage(target.id, scope = "me")) {
                                    is ResultState.Success -> {
                                        messages = messages.filterNot { it.id == target.id }
                                        app.localCacheManager.saveMessages(conversationId, messages)
                                    }
                                    is ResultState.Error -> snackbarHostState.showSnackbar(result.message)
                                    else -> Unit
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete for me", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) { Text("Cancel") }
            }
        )
    }

    // Block / Unblock Confirmation Dialog
    if (showBlockDialog && peer != null) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text(if (blockedByMe) "Unblock ${peer.username}?" else "Block ${peer.username}?") },
            text = {
                Text(
                    if (blockedByMe) "You will be able to exchange private messages again."
                    else "Blocked users cannot send you messages or see your online status."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockDialog = false
                        scope.launch {
                            val result = if (blockedByMe) {
                                app.chatRepository.unblockUser(peer.id)
                            } else {
                                app.chatRepository.blockUser(peer.id)
                            }
                            when (result) {
                                is ResultState.Success -> {
                                    val refreshed = app.chatRepository.getConversation(conversationId)
                                    if (refreshed is ResultState.Success) conversation = refreshed.data
                                }
                                is ResultState.Error -> snackbarHostState.showSnackbar(result.message)
                                else -> Unit
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (blockedByMe) "Unblock" else "Block",
                        color = if (blockedByMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) { Text("Cancel") }
            }
        )
    }

    viewerImageUrl?.let { url ->
        FullscreenImageDialog(imageUrl = url, onDismiss = { viewerImageUrl = null })
    }
    viewerVideoUrl?.let { url ->
        FullscreenVideoDialog(videoUrl = url, onDismiss = { viewerVideoUrl = null })
    }
}
