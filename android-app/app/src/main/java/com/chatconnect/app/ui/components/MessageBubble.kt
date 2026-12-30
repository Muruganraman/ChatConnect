package com.chatconnect.app.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onLongPressOwn: ((MessageDto) -> Unit)? = null,
    onOpenImage: ((String) -> Unit)? = null,
    onOpenVideo: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val bubbleColor = when {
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

    val isMedia = (message.messageType == MessageType.IMAGE || message.messageType == MessageType.VIDEO) &&
        !message.mediaUrl.isNullOrBlank()
    val reactions = remember(message.reactions) { parseReactions(message.reactions) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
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
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play video",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(34.dp)
                                )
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
            .widthIn(min = 175.dp)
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
                        }.onFailure {
                            isPreparing = false
                        }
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
        Spacer(modifier = Modifier.width(10.dp))
        Icon(Icons.Rounded.GraphicEq, null, tint = metaColor, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (isPlaying) "Playing..." else "Voice message",
            style = MaterialTheme.typography.bodyMedium,
            color = tint
        )
    }
}

@Composable
private fun ReceiptIcon(message: MessageDto) {
    when {
        message.isPendingLocal -> Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = "Sending",
            tint = ReceiptMutedTint,
            modifier = Modifier.size(14.dp)
        )
        message.status == MessageStatus.SENT -> Icon(
            imageVector = Icons.Rounded.Done,
            contentDescription = "Sent",
            tint = ReceiptMutedTint,
            modifier = Modifier.size(15.dp)
        )
        message.status == MessageStatus.DELIVERED -> Icon(
            imageVector = Icons.Rounded.DoneAll,
            contentDescription = "Delivered",
            tint = ReceiptMutedTint,
            modifier = Modifier.size(15.dp)
        )
        message.status == MessageStatus.READ -> Icon(
            imageVector = Icons.Rounded.DoneAll,
            contentDescription = "Read",
            tint = ReceiptReadTint,
            modifier = Modifier.size(15.dp)
        )
    }
}
