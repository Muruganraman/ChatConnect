package com.chatconnect.app.ui.components

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessageStatus
import com.chatconnect.app.data.model.MessageType
import com.chatconnect.app.ui.theme.ReceiptMutedTint
import com.chatconnect.app.ui.theme.ReceiptReadTint
import com.chatconnect.app.ui.theme.ReceivedBubbleDark
import com.chatconnect.app.ui.theme.ReceivedBubbleLight
import com.chatconnect.app.ui.theme.SentBubbleDark
import com.chatconnect.app.ui.theme.SentBubbleLight
import com.chatconnect.app.util.TimeFormatter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.math.roundToInt

private val reactionGson = Gson()

private fun parseReactions(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val type = object : TypeToken<Map<String, String>>() {}.type
        val map = reactionGson.fromJson<Map<String, String>>(raw, type) ?: emptyMap()
        map.values.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: MessageDto,
    isMine: Boolean,
    sentBubbleColor: Color? = null,
    onLongPressOwn: ((MessageDto) -> Unit)? = null,
    onSwipeReply: ((MessageDto) -> Unit)? = null,
    onOpenImage: ((String) -> Unit)? = null,
    onOpenVideo: ((String) -> Unit)? = null,
    onOpenViewOnce: ((MessageDto) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val bubbleColor = when {
        isMine && sentBubbleColor != null -> sentBubbleColor
        isMine && isDark -> SentBubbleDark
        isMine -> SentBubbleLight
        isDark -> ReceivedBubbleDark
        else -> ReceivedBubbleLight
    }
    val textColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
    val metaColor = if (isMine) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    val shape = if (isMine) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    val isMedia = !message.viewOnce &&
        (message.messageType == MessageType.IMAGE || message.messageType == MessageType.VIDEO) &&
        !message.mediaUrl.isNullOrBlank()
    val reactions = remember(message.reactions) { parseReactions(message.reactions) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    if (!message.isPendingLocal && onSwipeReply != null) {
                        dragOffsetX = (dragOffsetX + delta).coerceIn(0f, 140f)
                    }
                },
                onDragStopped = {
                    if (dragOffsetX >= 95f && !message.isPendingLocal) {
                        onSwipeReply?.invoke(message)
                    }
                    dragOffsetX = 0f
                }
            ),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = if (isMedia) 210.dp else 76.dp, max = 290.dp)
                .clip(shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (!message.isPendingLocal && onLongPressOwn != null) {
                            onLongPressOwn(message)
                        }
                    }
                ),
            color = bubbleColor,
            shape = shape,
            tonalElevation = if (isMine) 0.dp else 1.dp
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (isMedia) 6.dp else 13.dp,
                    vertical = if (isMedia) 6.dp else 8.dp
                )
            ) {
                // Quoted Reply Preview
                if (!message.replyPreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMine) Color.Black.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isMine) Color(0xFFA7F3D0) else MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = message.replyPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isMine) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val mediaUrl = message.mediaUrl
                when {
                    message.viewOnce -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = !message.viewOnceOpened && !isMine && !mediaUrl.isNullOrBlank()) {
                                    onOpenViewOnce?.invoke(message)
                                }
                                .padding(vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LooksOne,
                                contentDescription = "View once",
                                tint = if (message.viewOnceOpened) metaColor else textColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    message.viewOnceOpened -> "Opened"
                                    isMine -> if (message.messageType == MessageType.VIDEO) "View once video" else "View once photo"
                                    else -> "Tap to view once"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                fontStyle = if (message.viewOnceOpened) FontStyle.Italic else FontStyle.Normal,
                                color = if (message.viewOnceOpened) metaColor else textColor
                            )
                        }
                    }
                    message.messageType == MessageType.IMAGE && !mediaUrl.isNullOrBlank() -> {
                        SubcomposeAsyncImage(
                            model = mediaUrl,
                            contentDescription = "Photo message",
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .background(Color.Black.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = textColor,
                                        strokeWidth = 2.dp
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenImage?.invoke(mediaUrl) }
                        )
                        if (message.content.isNotBlank() && message.content != "Photo") {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                    message.messageType == MessageType.VIDEO && !mediaUrl.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0F172A))
                                .clickable { onOpenVideo?.invoke(mediaUrl) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.9f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, "Play video", tint = Color(0xFF0F172A), modifier = Modifier.size(34.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Videocam, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Video • Tap to play", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        if (message.content.isNotBlank() && message.content != "Video") {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                    message.messageType == MessageType.AUDIO && !mediaUrl.isNullOrBlank() -> {
                        VoiceNotePlayer(url = mediaUrl, tint = textColor, metaColor = metaColor)
                    }
                    message.messageType == MessageType.DOCUMENT && !mediaUrl.isNullOrBlank() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mediaUrl)))
                                    }
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Description, null, tint = textColor, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = message.content.ifBlank { "Document" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("Tap to open / download", style = MaterialTheme.typography.labelSmall, color = metaColor)
                            }
                        }
                    }
                    message.messageType == MessageType.LOCATION -> {
                        val mapUrl = Regex("https://[^\\s]+").find(message.content)?.value
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = mapUrl != null) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl!!)))
                                    }
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.LocationOn, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Shared Location", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = textColor)
                                Text("Tap to open in Maps", style = MaterialTheme.typography.labelSmall, color = metaColor)
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp, end = if (isMedia) 4.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.pinned) {
                        Icon(Icons.Rounded.PushPin, "Pinned", tint = metaColor, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    if (message.starred) {
                        Icon(Icons.Rounded.Star, "Starred", tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    if (!message.editedAt.isNullOrBlank()) {
                        Text(
                            text = "edited • ",
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = metaColor
                        )
                    }
                    Text(
                        text = if (message.isPendingLocal) "Sending" else TimeFormatter.formatMessageTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor
                    )
                    if (isMine) {
                        Spacer(modifier = Modifier.width(4.dp))
                        ReceiptIcon(message = message)
                    }
                }
            }
        }

        if (reactions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shadowElevation = 1.dp,
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp)
            ) {
                Text(
                    text = reactions.joinToString(" "),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceNotePlayer(url: String, tint: Color, metaColor: Color) {
    var isPlaying by remember(url) { mutableStateOf(false) }
    var isPreparing by remember(url) { mutableStateOf(false) }
    var speed by remember(url) { mutableFloatStateOf(1f) }
    var player by remember(url) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(url) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(min = 210.dp)
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f))
                .clickable {
                    if (isPreparing) return@clickable
                    val existing = player
                    if (existing != null) {
                        if (isPlaying) {
                            runCatching { existing.pause() }
                            isPlaying = false
                        } else {
                            runCatching { existing.start() }
                            isPlaying = true
                        }
                    } else {
                        isPreparing = true
                        runCatching {
                            MediaPlayer().apply {
                                setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .build()
                                )
                                setDataSource(url)
                                setOnPreparedListener {
                                    isPreparing = false
                                    isPlaying = true
                                    runCatching { it.playbackParams = it.playbackParams.setSpeed(speed) }
                                    it.start()
                                }
                                setOnCompletionListener {
                                    isPlaying = false
                                    runCatching { it.seekTo(0) }
                                }
                                setOnErrorListener { _, _, _ ->
                                    isPreparing = false
                                    isPlaying = false
                                    true
                                }
                                player = this
                                prepareAsync()
                            }
                        }.onFailure { isPreparing = false }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (isPreparing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = tint, strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.Rounded.GraphicEq, null, tint = metaColor, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (isPlaying) "Playing..." else "Voice",
            style = MaterialTheme.typography.bodyMedium,
            color = tint
        )
        Spacer(modifier = Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = tint.copy(alpha = 0.2f),
            modifier = Modifier.clickable {
                speed = when (speed) {
                    1f -> 1.5f
                    1.5f -> 2f
                    else -> 1f
                }
                player?.let { mp ->
                    if (isPlaying) {
                        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
                    }
                }
            }
        ) {
            Text(
                text = if (speed == 1.5f) "1.5x" else "${speed.toInt()}x",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun ReceiptIcon(message: MessageDto) {
    when {
        message.isPendingLocal -> Icon(Icons.Rounded.Schedule, "Sending", tint = ReceiptMutedTint, modifier = Modifier.size(14.dp))
        message.status == MessageStatus.SENT -> Icon(Icons.Rounded.Done, "Sent", tint = ReceiptMutedTint, modifier = Modifier.size(15.dp))
        message.status == MessageStatus.DELIVERED -> Icon(Icons.Rounded.DoneAll, "Delivered", tint = ReceiptMutedTint, modifier = Modifier.size(15.dp))
        message.status == MessageStatus.READ -> Icon(Icons.Rounded.DoneAll, "Read", tint = ReceiptReadTint, modifier = Modifier.size(15.dp))
    }
}
