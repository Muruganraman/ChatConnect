package com.chatconnect.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.chatconnect.app.data.local.SessionState
import com.chatconnect.app.data.local.ThemeMode
import com.chatconnect.app.notifications.ChellamFirebaseMessagingService
import com.chatconnect.app.ui.navigation.ChatConnectNavHost
import com.chatconnect.app.ui.theme.ChatConnectTheme

class MainActivity : ComponentActivity() {

    private val pendingConversationId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ChellamFirebaseMessagingService.ensureNotificationChannels(this)
        extractNotificationConversationId(intent)

        val app = application as ChatConnectApp

        setContent {
            val session by app.sessionManager.sessionFlow.collectAsState(initial = SessionState())
            val useDarkTheme = when (session.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            ChatConnectTheme(darkTheme = useDarkTheme) {
                ChatConnectNavHost(
                    app = app,
                    session = session,
                    pendingNotificationConversationId = pendingConversationId.value,
                    onConsumeNotificationConversation = { pendingConversationId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationConversationId(intent)
    }

    private fun extractNotificationConversationId(intent: Intent?) {
        val id = intent?.getLongExtra(ChellamFirebaseMessagingService.EXTRA_CONVERSATION_ID, -1L)
            ?: intent?.getStringExtra("conversationId")?.toLongOrNull()
            ?: -1L
        if (id > 0L) {
            pendingConversationId.value = id
        }
    }
}
