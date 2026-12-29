package com.chatconnect.app.ui.screens.status

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.CreateStatusRequest
import com.chatconnect.app.data.model.MessageType
import com.chatconnect.app.data.model.StatusDto
import com.chatconnect.app.data.remote.WsEvent
import com.chatconnect.app.ui.components.EmptyStateView
import com.chatconnect.app.ui.components.ErrorBanner
import com.chatconnect.app.ui.components.LoadingView
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.ui.theme.OnlineGreen
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.launch

private val statusBgOptions = listOf(
    "#059669", // Royal Emerald
    "#0B0F19", // Obsidian
    "#E11D48", // Love Red
    "#1D4ED8", // Royal Indigo
    "#7C3AED"  // Violet
)

@Composable
fun StatusTabContent(
    app: ChatConnectApp,
    currentUserId: Long,
    currentUsername: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statuses by remember { mutableStateOf<List<StatusDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isUploading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showTextDialog by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusDto?>(null) }

    fun loadStatuses() {
        scope.launch {
            errorMessage = null
            when (val res = app.chatRepository.getStatuses()) {
                is ResultState.Success -> {
                    statuses = res.data
                    app.localCacheManager.saveStatuses(res.data)
                }
                is ResultState.Error -> if (statuses.isEmpty()) errorMessage = res.message
                else -> Unit
            }
            isLoading = false
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isUploading = true
            errorMessage = null
            when (val upload = app.chatRepository.uploadMedia(context, uri)) {
                is ResultState.Success -> {
                    val info = upload.data
                    when (val created = app.chatRepository.createStatus(
                        CreateStatusRequest(
                            statusType = info.mediaType,
                            caption = null,
                            mediaUrl = info.url,
                            mediaPublicId = info.publicId
                        )
                    )) {
                        is ResultState.Success -> {
                            statuses = listOf(created.data) + statuses
                            app.localCacheManager.saveStatuses(statuses)
                        }
                        is ResultState.Error -> errorMessage = created.message
                        else -> Unit
                    }
                }
                is ResultState.Error -> errorMessage = upload.message
                else -> Unit
            }
            isUploading = false
        }
    }

    LaunchedEffect(Unit) {
        val cached = app.localCacheManager.loadStatuses()
        if (cached.isNotEmpty()) {
            statuses = cached
            isLoading = false
        }
        loadStatuses()
    }

    LaunchedEffect(Unit) {
        app.webSocketClient.events.collect { event ->
            if (event is WsEvent.StatusUpdated) {
                loadStatuses()
            }
        }
    }

    val myStatuses = statuses.filter { it.userId == currentUserId }
    val peerStatuses = statuses.filter { it.userId != currentUserId }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (errorMessage != null) {
            Box(modifier = Modifier.padding(16.dp)) {
                ErrorBanner(message = errorMessage!!)
            }
        }

        // My Status Header Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (myStatuses.isNotEmpty()) {
                        viewingStatus = myStatuses.first()
                    } else {
                        showTextDialog = true
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.5.dp,
                        color = if (myStatuses.isNotEmpty()) OnlineGreen else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .padding(3.dp)
            ) {
                UserAvatar(
                    username = currentUsername.ifEmpty { "Me" },
                    online = false,
                    showOnlineIndicator = false,
                    size = 50.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("My Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (myStatuses.isEmpty()) "Tap to share a private 24h update"
                    else "${myStatuses.size} active • ${myStatuses.first().viewCount} view(s)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showTextDialog = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = "Post text status", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(
                onClick = {
                    mediaPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                enabled = !isUploading
            ) {
                Icon(
                    Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Post photo or video status",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        Text(
            text = "Private Updates (24h)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        when {
            isLoading -> LoadingView("Loading statuses...")
            peerStatuses.isEmpty() -> EmptyStateView(
                icon = Icons.Rounded.Add,
                title = "No partner status yet",
                subtitle = "Statuses shared by you and your private chat partner disappear after 24 hours."
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(peerStatuses, key = { it.id }) { status ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewingStatus = status
                                if (!status.viewedByMe) {
                                    scope.launch {
                                        app.chatRepository.markStatusViewed(status.id)
                                        statuses = statuses.map {
                                            if (it.id == status.id) it.copy(viewedByMe = true) else it
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 2.5.dp,
                                    color = if (!status.viewedByMe) Color(0xFFE11D48) else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                        ) {
                            UserAvatar(
                                username = status.username,
                                online = false,
                                showOnlineIndicator = false,
                                size = 48.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(status.username, style = MaterialTheme.typography.titleMedium)
                            val label = when (status.statusType) {
                                MessageType.IMAGE -> "Photo status"
                                MessageType.VIDEO -> "Video status"
                                MessageType.TEXT -> status.caption.orEmpty()
                            }
                            Text(
                                text = "$label • ${TimeFormatter.formatMessageTime(status.createdAt)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 82.dp, end = 16.dp))
                }
            }
        }
    }

    if (showTextDialog) {
        var caption by remember { mutableStateOf("") }
        var selectedColor by remember { mutableStateOf(statusBgOptions.first()) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("New Text Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { if (it.length <= 500) caption = it },
                        placeholder = { Text("Write a private status...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        statusBgOptions.forEach { hex ->
                            val parsed = Color(android.graphics.Color.parseColor(hex))
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parsed)
                                    .border(
                                        width = if (selectedColor == hex) 3.dp else 0.dp,
                                        color = if (selectedColor == hex) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = caption.isNotBlank(),
                    onClick = {
                        showTextDialog = false
                        scope.launch {
                            when (val res = app.chatRepository.createStatus(
                                CreateStatusRequest(
                                    statusType = MessageType.TEXT,
                                    caption = caption.trim(),
                                    backgroundColor = selectedColor
                                )
                            )) {
                                is ResultState.Success -> {
                                    statuses = listOf(res.data) + statuses
                                    app.localCacheManager.saveStatuses(statuses)
                                }
                                is ResultState.Error -> errorMessage = res.message
                                else -> Unit
                            }
                        }
                    }
                ) { Text("Post") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    viewingStatus?.let { status ->
        val isMine = status.userId == currentUserId
        StatusViewerDialog(
            status = status,
            isMine = isMine,
            onDelete = {
                scope.launch {
                    when (val res = app.chatRepository.deleteStatus(status.id)) {
                        is ResultState.Success -> {
                            statuses = statuses.filterNot { it.id == status.id }
                            app.localCacheManager.saveStatuses(statuses)
                            viewingStatus = null
                        }
                        is ResultState.Error -> errorMessage = res.message
                        else -> Unit
                    }
                }
            },
            onDismiss = { viewingStatus = null }
        )
    }
}

@Composable
private fun StatusViewerDialog(
    status: StatusDto,
    isMine: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val bgColor = runCatching {
        Color(android.graphics.Color.parseColor(status.backgroundColor ?: "#1D4ED8"))
    }.getOrDefault(Color(0xFF1D4ED8))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (status.statusType == MessageType.TEXT) bgColor else Color.Black)
        ) {
            when (status.statusType) {
                MessageType.TEXT -> {
                    Text(
                        text = status.caption.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp)
                    )
                }
                MessageType.IMAGE -> {
                    SubcomposeAsyncImage(
                        model = status.mediaUrl,
                        contentDescription = "Status photo",
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                MessageType.VIDEO -> {
                    val videoUrl = status.mediaUrl
                    if (!videoUrl.isNullOrBlank()) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(Uri.parse(videoUrl))
                                    setOnPreparedListener { it.start() }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    username = status.username,
                    online = false,
                    showOnlineIndicator = false,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(status.username, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        TimeFormatter.formatMessageTime(status.createdAt),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (isMine) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete status", tint = Color.White)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close status", tint = Color.White)
                }
            }

            if (isMine) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "${status.viewCount} view(s)",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}
