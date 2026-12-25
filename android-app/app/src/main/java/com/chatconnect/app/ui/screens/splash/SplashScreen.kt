package com.chatconnect.app.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.ui.components.BrandEmblem
import com.chatconnect.app.util.ResultState
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    app: ChatConnectApp,
    onAuthenticated: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    val scale = remember { Animatable(0.8f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, tween(350))

        val session = app.sessionManager.loadInitialSession()
        if (!session.isAuthenticated) {
            delay(400)
            onUnauthenticated()
            return@LaunchedEffect
        }

        // Validate token against server. If network is temporarily down, still allow offline entry
        // to cached session while WebSocket retries automatically; only kick out on 401.
        when (val result = app.authRepository.refreshMe()) {
            is ResultState.Success -> {
                app.webSocketClient.connect()
                onAuthenticated()
            }
            is ResultState.Error -> {
                if (!app.sessionManager.getCurrentToken().isNullOrBlank()) {
                    app.webSocketClient.connect()
                    onAuthenticated()
                } else {
                    onUnauthenticated()
                }
            }
            else -> onUnauthenticated()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BrandEmblem(
            size = 92.dp,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "ChatConnect",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.alpha(alpha.value)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Private one-to-one messaging",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alpha(alpha.value)
        )
        Spacer(modifier = Modifier.height(32.dp))
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.5.dp
        )
    }
}
