package com.chatconnect.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.chatconnect.app.data.local.SessionState
import com.chatconnect.app.data.local.ThemeMode
import com.chatconnect.app.ui.navigation.ChatConnectNavHost
import com.chatconnect.app.ui.theme.ChatConnectTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ChatConnectApp

        setContent {
            val session by app.sessionManager.sessionFlow.collectAsState(initial = SessionState())
            val useDarkTheme = when (session.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            ChatConnectTheme(darkTheme = useDarkTheme) {
                ChatConnectNavHost(app = app, session = session)
            }
        }
    }
}
