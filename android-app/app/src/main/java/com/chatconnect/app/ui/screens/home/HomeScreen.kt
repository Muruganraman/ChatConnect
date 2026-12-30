package com.chatconnect.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.remote.WsConnectionState
import com.chatconnect.app.data.remote.WsEvent
import com.chatconnect.app.ui.components.EmptyStateView
import com.chatconnect.app.ui.components.ErrorBanner
import com.chatconnect.app.ui.components.LoadingView
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.ui.screens.call.CallsTabContent
import com.chatconnect.app.ui.screens.status.StatusTabContent
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: ChatConnectApp,
    currentUserId: Long,
    currentUsername: String = "",
    onOpenChat: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMyProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartCall: (conversationId: Long, peerId: Long, peerName: String, callType: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val connectionState by app.webSocketClient.connectionState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var conversations by remember { mutableStateOf<List<ConversationDto>>(emptyList()) }
    var unseenStatusCount by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun refreshUnseenStatusCount() {
        scope.launch {
            val cached = app.localCacheManager.loadStatuses()
            unseenStatusCount = cached.count { it.userId != currentUserId && !it.viewedByMe }
            when (val res = app.chatRepository.getStatuses()) {
                is ResultState.Success -> {
                    app.localCacheManager.saveStatuses(res.data)
                    unseenStatusCount = res.data.count { it.userId != currentUserId && !it.viewedByMe }
                }
                else -> Unit
            }
        }
    }

    fun loadConversations() {
        scope.launch {
            errorMessage = null
            when (val result = app.chatRepository.getConversations()) {
                is ResultState.Success -> {
                    conversations = result.data
                    app.localCacheManager.saveConversations(result.data)
                    isLoading = false
                }
                is ResultState.Error -> {
                    if (conversations.isEmpty()) errorMessage = result.message
                    isLoading = false
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(Unit) {
        val cached = app.localCacheManager.loadConversations()
        if (cached.isNotEmpty()) {
            conversations = cached
            isLoading = false
        }
        app.webSocketClient.connect()
        loadConversations()
        refreshUnseenStatusCount()
    }

    // Live WebSocket updates for inbox list
    LaunchedEffect(Unit) {
        app.webSocketClient.events.collect { event ->
            when (event) {
                is WsEvent.Connected -> loadConversations()
                is WsEvent.NewMessage -> {
                    val msg = event.message
                    val existing = conversations.find { it.id == msg.conversationId }
                    if (existing != null) {
                        val updated = existing.copy(
                            lastMessage = msg,
                            unreadCount = if (msg.senderId != currentUserId) existing.unreadCount + 1 else existing.unreadCount
                        )
                        conversations = listOf(updated) + conversations.filterNot { it.id == msg.conversationId }
                        app.localCacheManager.saveConversations(conversations)
                    } else {
                        loadConversations()
                    }
                }
                is WsEvent.MessageAck -> {
                    val msg = event.message
                    val existing = conversations.find { it.id == msg.conversationId }
                    if (existing != null) {
                        val updated = existing.copy(lastMessage = msg)
                        conversations = listOf(updated) + conversations.filterNot { it.id == msg.conversationId }
                        app.localCacheManager.saveConversations(conversations)
                    } else {
                        loadConversations()
                    }
                }
                is WsEvent.MessageUpdated -> {
                    val msg = event.message
                    conversations = conversations.map { conv ->
                        if (conv.id == msg.conversationId && conv.lastMessage?.id == msg.id) {
                            conv.copy(lastMessage = msg)
                        } else conv
                    }
                    app.localCacheManager.saveConversations(conversations)
                }
                is WsEvent.StatusUpdated -> refreshUnseenStatusCount()
                is WsEvent.MessageDeleted -> loadConversations()
                is WsEvent.ReceiptUpdated -> loadConversations()
                is WsEvent.BlockUpdated -> loadConversations()
                is WsEvent.Presence -> {
                    val p = event.payload
                    conversations = conversations.map { conv ->
                        if (conv.peer.id == p.userId) {
                            conv.copy(peer = conv.peer.copy(online = p.online, lastSeen = p.lastSeen))
                        } else conv
                    }
                }
                else -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Chellam", fontWeight = FontWeight.Bold)
                        val statusText = when (connectionState) {
                            WsConnectionState.CONNECTED -> "Connected • Private 1-to-1"
                            WsConnectionState.CONNECTING -> "Connecting..."
                            WsConnectionState.RECONNECTING -> "Reconnecting..."
                            WsConnectionState.DISCONNECTED -> "Offline"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { loadConversations() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh chats")
                    }
                    IconButton(onClick = onOpenMyProfile) {
                        Icon(Icons.Rounded.Person, contentDescription = "My profile")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = onOpenSearch,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.PersonSearch, contentDescription = null) },
                    text = { Text("New Chat", fontWeight = FontWeight.SemiBold) }
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            if (selectedTab == 0) Icons.Rounded.ChatBubble else Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "Chats"
                        )
                    },
                    label = { Text("Chats") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(badge = { if (unseenStatusCount > 0) Badge { Text(unseenStatusCount.toString()) } }) {
                            Icon(Icons.Rounded.RadioButtonChecked, contentDescription = "Status")
                        }
                    },
                    label = { Text("Status") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Call, contentDescription = "Calls") },
                    label = { Text("Calls") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenSettings,
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    colors = itemColors
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (connectionState == WsConnectionState.RECONNECTING) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Reconnecting to real-time messaging...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            when (selectedTab) {
                1 -> StatusTabContent(
                    app = app,
                    currentUserId = currentUserId,
                    currentUsername = currentUsername
                )
                2 -> CallsTabContent(
                    app = app,
                    myUsername = currentUsername,
                    onStartCall = onStartCall
                )
                else -> {
                    if (errorMessage != null) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            ErrorBanner(message = errorMessage!!)
                        }
                    }

                    when {
                        isLoading -> LoadingView("Loading your private chats...")
                        conversations.isEmpty() -> EmptyStateView(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            title = "No private chats yet",
                            subtitle = "Find a user by username or mobile number to start a private one-to-one conversation.",
                            actionLabel = "Search Users",
                            onAction = onOpenSearch
                        )
                        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(conversations, key = { it.id }) { conversation ->
                                ConversationRow(
                                    conversation = conversation,
                                    currentUserId = currentUserId,
                                    onClick = { onOpenChat(conversation.id) }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 76.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationDto,
    currentUserId: Long,
    onClick: () -> Unit
) {
    val isBlocked = conversation.blockedByMe || conversation.blockedByOther
    val timestamp = TimeFormatter.formatConversationTime(
        conversation.lastMessage?.createdAt ?: conversation.createdAt
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(
            username = conversation.peer.username,
            online = conversation.peer.online,
            showOnlineIndicator = !isBlocked,
            size = 50.dp,
            avatarUrl = conversation.peer.avatarUrl
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = conversation.peer.username,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isBlocked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = "Blocked",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (conversation.unreadCount > 0)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val preview = when {
                    conversation.lastMessage == null -> "Tap to send a private message"
                    conversation.lastMessage.senderId == currentUserId -> "You: ${conversation.lastMessage.content}"
                    else -> conversation.lastMessage.content
                }
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (conversation.unreadCount > 0)
                        MaterialTheme.colorScheme.onSurface
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (conversation.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (conversation.unreadCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
