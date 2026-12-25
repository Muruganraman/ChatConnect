package com.chatconnect.app.ui.screens.blocked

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersScreen(
    app: ChatConnectApp,
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var blockedUsers by remember { mutableStateOf<List<UserDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var unblockingId by remember { mutableStateOf<Long?>(null) }

    fun loadBlocked() {
        scope.launch {
            isLoading = true
            errorMessage = null
            when (val result = app.chatRepository.getBlockedUsers()) {
                is ResultState.Success -> blockedUsers = result.data
                is ResultState.Error -> errorMessage = result.message
                else -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadBlocked()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Blocked Users") },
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
            if (errorMessage != null) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ErrorBanner(message = errorMessage!!)
                }
            }
            when {
                isLoading -> LoadingView("Loading blocked users...")
                blockedUsers.isEmpty() -> EmptyStateView(
                    icon = Icons.Rounded.Block,
                    title = "No blocked users",
                    subtitle = "Users you block will appear here. You can unblock them anytime."
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(blockedUsers, key = { it.id }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                username = user.username,
                                online = false,
                                showOnlineIndicator = false,
                                size = 46.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.username, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    user.mobileNumber,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (unblockingId == user.id) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        unblockingId = user.id
                                        scope.launch {
                                            when (val res = app.chatRepository.unblockUser(user.id)) {
                                                is ResultState.Success -> {
                                                    blockedUsers = blockedUsers.filterNot { it.id == user.id }
                                                    snackbarHostState.showSnackbar("${user.username} unblocked.")
                                                }
                                                is ResultState.Error -> snackbarHostState.showSnackbar(res.message)
                                                else -> Unit
                                            }
                                            unblockingId = null
                                        }
                                    }
                                ) {
                                    Text("Unblock")
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}
