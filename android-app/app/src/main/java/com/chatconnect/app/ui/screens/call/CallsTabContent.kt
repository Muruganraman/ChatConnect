package com.chatconnect.app.ui.screens.call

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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.CallLogEntry
import com.chatconnect.app.ui.components.EmptyStateView
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.util.TimeFormatter

@Composable
fun CallsTabContent(
    app: ChatConnectApp,
    myUsername: String,
    onStartCall: (conversationId: Long, peerId: Long, peerName: String, callType: String) -> Unit
) {
    val activeCall by app.callManager.callState.collectAsState()
    var logs by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }

    LaunchedEffect(activeCall.phase) {
        logs = app.localCacheManager.loadCallLogs()
    }

    if (logs.isEmpty()) {
        EmptyStateView(
            icon = Icons.Rounded.Call,
            title = "No calls yet",
            subtitle = "Open any private chat and tap the Voice or Video Call icon to call instantly."
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(logs, key = { it.id }) { entry ->
                val isMissed = entry.direction == "MISSED"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatar(
                        username = entry.peerName,
                        online = false,
                        showOnlineIndicator = false,
                        size = 48.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.peerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isMissed) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when (entry.direction) {
                                    "OUTGOING" -> Icons.Rounded.CallMade
                                    "MISSED" -> Icons.Rounded.CallMissed
                                    else -> Icons.Rounded.CallReceived
                                },
                                contentDescription = null,
                                tint = if (isMissed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            val dur = if (entry.durationSeconds > 0) " • ${entry.durationSeconds}s" else ""
                            Text(
                                text = "${entry.direction.lowercase().replaceFirstChar { it.uppercase() }} • ${
                                    TimeFormatter.formatConversationTime(entry.timestampIso)
                                }$dur",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { onStartCall(entry.conversationId, entry.peerId, entry.peerName, entry.callType) }
                    ) {
                        Icon(
                            imageVector = if (entry.callType == "VIDEO") Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = "Call back",
                            tint = MaterialTheme.colorScheme.primary
                        )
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
