package com.chatconnect.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.MessageStatus
import com.chatconnect.app.ui.theme.ReceiptMutedTint
import com.chatconnect.app.ui.theme.ReceiptReadTint
import com.chatconnect.app.ui.theme.ReceivedBubbleDark
import com.chatconnect.app.ui.theme.ReceivedBubbleLight
import com.chatconnect.app.ui.theme.SentBubbleDark
import com.chatconnect.app.ui.theme.SentBubbleLight
import com.chatconnect.app.util.TimeFormatter

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: MessageDto,
    isMine: Boolean,
    onLongPressOwn: ((MessageDto) -> Unit)? = null,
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 76.dp, max = 290.dp)
                .clip(shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (isMine && !message.isPendingLocal && onLongPressOwn != null) {
                            onLongPressOwn(message)
                        }
                    }
                ),
            color = bubbleColor,
            shape = shape,
            tonalElevation = if (isMine) 0.dp else 1.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
