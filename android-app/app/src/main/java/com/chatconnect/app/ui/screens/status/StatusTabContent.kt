package com.chatconnect.app.ui.screens.status

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Send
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.chatconnect.app.ui.theme.EmeraldPrimaryDark
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.delay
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
    var pendingMediaUri by remember { mutableStateOf<Uri?>(null) }
    var activeStoryUserId by remember { mutableStateOf<Long?>(null) }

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
        if (uri != null) pendingMediaUri = uri
    }

    fun uploadStatusWithCaption(uri: Uri, captionText: String?) {
        scope.launch {
            isUploading = true
            errorMessage = null
            when (val upload = app.chatRepository.uploadMedia(context, uri)) {
                is ResultState.Success -> {
                    val info = upload.data
                    when (val created = app.chatRepository.createStatus(
                        CreateStatusRequest(
                            statusType = info.mediaType,
                            caption = captionText?.trim()?.takeIf { it.isNotEmpty() },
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

    // Oldest-first ordering inside each user's story reel (matches WhatsApp)
    val myStatuses = statuses.filter { it.userId == currentUserId }.sortedBy { it.createdAt }
    val peerGroups = statuses
        .filter { it.userId != currentUserId }
        .groupBy { it.userId }
        .values
        .map { it.sortedBy { s -> s.createdAt } }
        .sortedByDescending { it.last().createdAt }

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
                        activeStoryUserId = currentUserId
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
                        color = if (myStatuses.isNotEmpty()) EmeraldPrimaryDark else MaterialTheme.colorScheme.outline,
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
                    else "${myStatuses.size} update(s) • Tap to view",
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
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        Text(
            text = "Recent Updates (24h)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        when {
            isLoading -> LoadingView("Loading statuses...")
            peerGroups.isEmpty() -> EmptyStateView(
                icon = Icons.Rounded.Add,
                title = "No partner status yet",
                subtitle = "Statuses shared by you and your private chat partner disappear after 24 hours."
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(peerGroups, key = { it.first().userId }) { userStatuses ->
                    val latest = userStatuses.last()
                    val hasUnviewed = userStatuses.any { !it.viewedByMe }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeStoryUserId = latest.userId }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 2.5.dp,
                                    color = if (hasUnviewed) EmeraldPrimaryDark else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                        ) {
                            UserAvatar(
                                username = latest.username,
                                online = false,
                                showOnlineIndicator = false,
                                size = 50.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latest.username,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (hasUnviewed) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = "${userStatuses.size} update(s) • ${TimeFormatter.formatMessageTime(latest.createdAt)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 84.dp, end = 16.dp))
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

    pendingMediaUri?.let { uri ->
        var mediaCaption by remember(uri) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingMediaUri = null },
            title = { Text("Add Status Caption") },
            text = {
                OutlinedTextField(
                    value = mediaCaption,
                    onValueChange = { if (it.length <= 200) mediaCaption = it },
                    placeholder = { Text("Write a caption (optional)...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val chosen = uri
                    pendingMediaUri = null
                    uploadStatusWithCaption(chosen, mediaCaption)
                }) { Text("Post") }
            },
            dismissButton = {
                TextButton(onClick = { pendingMediaUri = null }) { Text("Cancel") }
            }
        )
    }

    activeStoryUserId?.let { storyUserId ->
        val storyList = if (storyUserId == currentUserId) {
            myStatuses
        } else {
            peerGroups.firstOrNull { it.firstOrNull()?.userId == storyUserId }.orEmpty()
        }
        if (storyList.isEmpty()) {
            activeStoryUserId = null
        } else {
            StoryReelViewerDialog(
                stories = storyList,
                isMine = storyUserId == currentUserId,
                onMarkViewed = { target ->
                    if (!target.viewedByMe && target.userId != currentUserId) {
                        scope.launch {
                            app.chatRepository.markStatusViewed(target.id)
                            statuses = statuses.map {
                                if (it.id == target.id) it.copy(viewedByMe = true) else it
                            }
                            app.localCacheManager.saveStatuses(statuses)
                        }
                    }
                },
                onDelete = { target ->
                    scope.launch {
                        when (val res = app.chatRepository.deleteStatus(target.id)) {
                            is ResultState.Success -> {
                                val updated = statuses.filterNot { it.id == target.id }
                                statuses = updated
                                app.localCacheManager.saveStatuses(updated)
                                if (updated.none { it.userId == storyUserId }) {
                                    activeStoryUserId = null
                                }
                            }
                            is ResultState.Error -> errorMessage = res.message
                            else -> Unit
                        }
                    }
                },
                onReplyToStatus = { target, replyText ->
                    scope.launch {
                        when (val conv = app.chatRepository.createOrGetConversation(target.userId)) {
                            is ResultState.Success -> {
                                val cid = conv.data.id
                                val msgId = java.util.UUID.randomUUID().toString()
                                val preview = target.caption?.take(80) ?: if (target.statusType == MessageType.IMAGE) "Photo status" else "Video status"
                                app.chatRepository.sendMessageRest(
                                    conversationId = cid,
                                    content = replyText,
                                    clientMessageId = msgId,
                                    replyPreview = "Status: $preview"
                                )
                            }
                            is ResultState.Error -> errorMessage = conv.message
                            else -> Unit
                        }
                    }
                },
                onDismiss = { activeStoryUserId = null }
            )
        }
    }
}

/**
 * WhatsApp-style story reel viewer:
 * - Segmented progress bars at the top (1 bar per status)
 * - Auto-advances every 5s for text/photo; video advances on completion
 * - Tap right half for Next status, tap left half for Previous status
 */
@Composable
private fun StoryReelViewerDialog(
    stories: List<StatusDto>,
    isMine: Boolean,
    onMarkViewed: (StatusDto) -> Unit,
    onDelete: (StatusDto) -> Unit,
    onReplyToStatus: (StatusDto, String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialIndex = remember(stories.firstOrNull()?.userId) {
        if (isMine) 0 else stories.indexOfFirst { !it.viewedByMe }.takeIf { it >= 0 } ?: 0
    }
    var currentIndex by remember(stories.firstOrNull()?.userId) { mutableIntStateOf(initialIndex) }
    if (currentIndex >= stories.size) {
        currentIndex = (stories.size - 1).coerceAtLeast(0)
    }
    val status = stories[currentIndex]
    var progress by remember(status.id) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember(status.id) { mutableStateOf("") }

    fun goNext() {
        if (currentIndex < stories.lastIndex) {
            currentIndex += 1
        } else {
            onDismiss()
        }
    }

    fun goPrevious() {
        if (currentIndex > 0) {
            currentIndex -= 1
        } else {
            progress = 0f
        }
    }

    LaunchedEffect(status.id) {
        onMarkViewed(status)
        if (status.statusType != MessageType.VIDEO) {
            val totalSteps = 50
            val stepMs = 100L // 5 seconds total
            var step = 0
            while (step < totalSteps) {
                delay(stepMs)
                if (!isPaused && replyText.isBlank()) {
                    step += 1
                    progress = step.toFloat() / totalSteps.toFloat()
                }
            }
            goNext()
        }
    }

    val bgColor = runCatching {
        Color(android.graphics.Color.parseColor(status.backgroundColor ?: "#059669"))
    }.getOrDefault(Color(0xFF059669))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (status.statusType == MessageType.TEXT) bgColor else Color.Black)
        ) {
            // Content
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
                    key(status.id) {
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
                }
                MessageType.VIDEO -> {
                    val videoUrl = status.mediaUrl
                    if (!videoUrl.isNullOrBlank()) {
                        key(status.id) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoURI(Uri.parse(videoUrl))
                                        setOnPreparedListener { it.start() }
                                        setOnCompletionListener { goNext() }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                else -> Unit
            }

            // Left / Right tap zones + Hold-to-Pause
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight()
                        .pointerInput(currentIndex) {
                            detectTapGestures(
                                onPress = {
                                    isPaused = true
                                    tryAwaitRelease()
                                    isPaused = false
                                },
                                onTap = { goPrevious() }
                            )
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight()
                        .pointerInput(currentIndex) {
                            detectTapGestures(
                                onPress = {
                                    isPaused = true
                                    tryAwaitRelease()
                                    isPaused = false
                                },
                                onTap = { goNext() }
                            )
                        }
                )
            }

            // Photo/Video Caption overlay
            if (status.statusType != MessageType.TEXT && !status.caption.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 84.dp, start = 20.dp, end = 20.dp)
                ) {
                    Text(
                        text = status.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Segmented Progress Bars + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { idx, _ ->
                        val barValue = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> if (status.statusType == MessageType.VIDEO) 0.5f else progress
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.35f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barValue.coerceIn(0f, 1f))
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            "${TimeFormatter.formatMessageTime(status.createdAt)} • ${currentIndex + 1}/${stories.size}",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (isMine) {
                        IconButton(onClick = { onDelete(status) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close status", tint = Color.White)
                    }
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
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("❤️", "😂", "👍", "🔥", "👏").forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier.clickable {
                                    onReplyToStatus(status, emoji)
                                    onDismiss()
                                }
                            ) {
                                Text(emoji, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { if (it.length <= 500) replyText = it },
                            placeholder = { Text("Reply to status...", color = Color.White.copy(alpha = 0.75f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            enabled = replyText.isNotBlank(),
                            onClick = {
                                onReplyToStatus(status, replyText.trim())
                                replyText = ""
                                onDismiss()
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF059669))
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Send status reply", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
