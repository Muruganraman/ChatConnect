package com.chatconnect.app.ui.screens.search

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.UserDto
import com.chatconnect.app.ui.components.EmptyStateView
import com.chatconnect.app.ui.components.ErrorBanner
import com.chatconnect.app.ui.components.LoadingView
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchUsersScreen(
    app: ChatConnectApp,
    onNavigateBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onOpenProfile: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<UserDto>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var startingChatUserId by remember { mutableStateOf<Long?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasSearched by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        errorMessage = null
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            users = emptyList()
            hasSearched = false
            isSearching = false
            return@LaunchedEffect
        }
        delay(350) // Debounce search requests
        isSearching = true
        when (val result = app.chatRepository.searchUsers(trimmed)) {
            is ResultState.Success -> {
                users = result.data
                hasSearched = true
            }
            is ResultState.Error -> {
                errorMessage = result.message
            }
            else -> Unit
        }
        isSearching = false
    }

    fun startConversation(user: UserDto) {
        startingChatUserId = user.id
        errorMessage = null
        scope.launch {
            when (val result = app.chatRepository.createOrGetConversation(user.id)) {
                is ResultState.Success -> {
                    startingChatUserId = null
                    onOpenChat(result.data.id)
                }
                is ResultState.Error -> {
                    startingChatUserId = null
                    errorMessage = result.message
                }
                else -> startingChatUserId = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Find People") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Username or mobile number...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            if (errorMessage != null) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    ErrorBanner(message = errorMessage!!)
                }
            }

            when {
                isSearching -> LoadingView("Searching users...")
                !hasSearched -> EmptyStateView(
                    icon = Icons.Rounded.PersonSearch,
                    title = "Start a private chat",
                    subtitle = "Type at least 2 characters of a registered username or mobile number."
                )
                users.isEmpty() -> EmptyStateView(
                    icon = Icons.Rounded.PersonSearch,
                    title = "No matching users",
                    subtitle = "No registered user matched \"$query\". Double-check the username or mobile number."
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(users, key = { it.id }) { user ->
                        val isBlocked = user.blockedByMe == true || user.blockedByOther == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(user.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                username = user.username,
                                online = user.online,
                                showOnlineIndicator = !isBlocked,
                                size = 48.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.username,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isBlocked) "Blocked" else "${user.mobileNumber} • ${
                                        TimeFormatter.formatLastSeen(user.online, user.lastSeen)
                                    }",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isBlocked) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (startingChatUserId == user.id) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                FilledTonalIconButton(
                                    onClick = { startConversation(user) },
                                    enabled = !isBlocked
                                ) {
                                    Icon(Icons.Rounded.Chat, contentDescription = "Message ${user.username}")
                                }
                            }
                        }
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
