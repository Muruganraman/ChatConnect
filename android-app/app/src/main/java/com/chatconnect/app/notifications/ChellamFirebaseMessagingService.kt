package com.chatconnect.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.MainActivity
import com.chatconnect.app.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChellamFirebaseMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = application as? ChatConnectApp ?: return
        if (app.sessionManager.getCurrentToken().isNullOrBlank()) return
        scope.launch {
            runCatching { app.authRepository.registerFcmToken(token) }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        ensureNotificationChannels(this)

        val data = remoteMessage.data
        val type = data["type"].orEmpty()
        val conversationId = data["conversationId"]?.toLongOrNull() ?: -1L

        if (type == "INCOMING_CALL") {
            val callerName = data["callerName"] ?: remoteMessage.notification?.title ?: "Chellam"
            val callType = data["callType"] ?: "AUDIO"
            val body = if (callType.equals("VIDEO", ignoreCase = true)) "Incoming Video Call" else "Incoming Voice Call"
            showNotification(
                channelId = CHANNEL_CALLS,
                notificationId = (conversationId.toInt() + 9000),
                title = callerName,
                body = body,
                conversationId = conversationId,
                isCall = true
            )
            return
        }

        val title = data["senderName"] ?: remoteMessage.notification?.title ?: "Chellam"
        val body = data["body"] ?: remoteMessage.notification?.body ?: "New private message"
        showNotification(
            channelId = CHANNEL_MESSAGES,
            notificationId = if (conversationId > 0) conversationId.toInt() else System.currentTimeMillis().toInt(),
            title = title,
            body = body,
            conversationId = conversationId,
            isCall = false
        )
    }

    private fun showNotification(
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        conversationId: Long,
        isCall: Boolean
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (conversationId > 0) {
                putExtra(EXTRA_CONVERSATION_ID, conversationId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(
            if (isCall) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setPriority(if (isCall) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isCall) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)

        if (isCall) {
            builder.setFullScreenIntent(pendingIntent, true)
            builder.setVibrate(longArrayOf(0, 600, 400, 600))
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, builder.build())
    }

    companion object {
        const val CHANNEL_MESSAGES = "chellam_messages"
        const val CHANNEL_CALLS = "chellam_calls"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"

        fun ensureNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant alerts for new private messages"
                enableVibration(true)
            }

            val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for incoming voice and video calls"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 400, 600)
                setSound(
                    ringUri,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }

            manager.createNotificationChannel(msgChannel)
            manager.createNotificationChannel(callChannel)
        }
    }
}
