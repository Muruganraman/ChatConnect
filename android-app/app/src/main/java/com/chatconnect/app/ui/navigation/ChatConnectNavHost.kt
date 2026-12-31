package com.chatconnect.app.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.local.SessionState
import com.chatconnect.app.ui.screens.auth.ForgotPasswordScreen
import com.chatconnect.app.ui.screens.auth.LoginScreen
import com.chatconnect.app.ui.screens.auth.RegisterScreen
import com.chatconnect.app.ui.screens.blocked.BlockedUsersScreen
import com.chatconnect.app.ui.screens.call.CallOverlay
import com.chatconnect.app.ui.screens.chat.PrivateChatScreen
import com.chatconnect.app.ui.screens.home.HomeScreen
import com.chatconnect.app.ui.screens.profile.UserProfileScreen
import com.chatconnect.app.ui.screens.search.SearchUsersScreen
import com.chatconnect.app.ui.screens.settings.SettingsScreen
import com.chatconnect.app.ui.screens.splash.SplashScreen
import com.chatconnect.app.ui.screens.starred.StarredMessagesScreen
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

private data class PendingCallRequest(
    val conversationId: Long,
    val peerId: Long,
    val peerName: String,
    val callType: String
)

@Composable
fun ChatConnectNavHost(
    app: ChatConnectApp,
    session: SessionState,
    pendingNotificationConversationId: Long? = null,
    onConsumeNotificationConversation: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCall by remember { mutableStateOf<PendingCallRequest?>(null) }
    var isPinUnlocked by remember(session.appLockPin) { mutableStateOf(session.appLockPin == null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    // Request Android 13+ notification permission & sync FCM token once signed in
    LaunchedEffect(session.isAuthenticated, session.userId) {
        if (session.isAuthenticated) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            runCatching {
                FirebaseMessaging.getInstance().token.addOnSuccessListener { fcmToken ->
                    if (!fcmToken.isNullOrBlank()) {
                        scope.launch { app.authRepository.registerFcmToken(fcmToken) }
                    }
                }
            }
        }
    }

    // Open exact private chat when user taps a push notification
    LaunchedEffect(pendingNotificationConversationId, session.isAuthenticated) {
        if (session.isAuthenticated && pendingNotificationConversationId != null && pendingNotificationConversationId > 0L) {
            navController.navigate(Routes.chat(pendingNotificationConversationId)) {
                launchSingleTop = true
            }
            onConsumeNotificationConversation()
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val req = pendingCall
        pendingCall = null
        if (req == null) return@rememberLauncherForActivityResult
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = req.callType != "VIDEO" || grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micGranted && camGranted) {
            app.callManager.startCall(
                conversationId = req.conversationId,
                peerId = req.peerId,
                peerName = req.peerName,
                myName = session.username.ifBlank { "Me" },
                callType = req.callType
            )
        } else {
            Toast.makeText(
                context,
                "Microphone${if (req.callType == "VIDEO") " and Camera" else ""} permission required.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun startCallWithPermissions(conversationId: Long, peerId: Long, peerName: String, callType: String) {
        val required = if (callType == "VIDEO") {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            app.callManager.startCall(
                conversationId = conversationId,
                peerId = peerId,
                peerName = peerName,
                myName = session.username.ifBlank { "Me" },
                callType = callType
            )
        } else {
            pendingCall = PendingCallRequest(conversationId, peerId, peerName, callType)
            callPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH
        ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                app = app,
                onAuthenticated = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                },
                onUnauthenticated = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.LOGIN) {
            LoginScreen(
                app = app,
                onLoginSuccess = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                onNavigateToRegister = { navController.navigate(Routes.REGISTER) },
                onNavigateToForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) },
                onNavigateToServerSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }

        composable(Routes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                app = app,
                onNavigateBack = { navController.popBackStack() },
                onResetSuccess = { navController.popBackStack() }
            )
        }

        composable(Routes.REGISTER) {
            RegisterScreen(
                app = app,
                onRegisterSuccess = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                app = app,
                currentUserId = session.userId ?: -1L,
                currentUsername = session.username,
                onOpenChat = { conversationId -> navController.navigate(Routes.chat(conversationId)) },
                onOpenSearch = { navController.navigate(Routes.SEARCH_USERS) },
                onOpenMyProfile = { navController.navigate(Routes.MY_PROFILE) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onStartCall = { convId, peerId, peerName, callType ->
                    startCallWithPermissions(convId, peerId, peerName, callType)
                }
            )
        }

        composable(Routes.SEARCH_USERS) {
            SearchUsersScreen(
                app = app,
                onNavigateBack = { navController.popBackStack() },
                onOpenChat = { conversationId ->
                    navController.navigate(Routes.chat(conversationId)) {
                        popUpTo(Routes.SEARCH_USERS) { inclusive = true }
                    }
                },
                onOpenProfile = { userId -> navController.navigate(Routes.profile(userId)) }
            )
        }

        composable(
            route = Routes.CHAT,
            arguments = listOf(navArgument("conversationId") { type = NavType.LongType })
        ) { backStackEntry ->
            val conversationId = backStackEntry.arguments?.getLong("conversationId") ?: return@composable
            PrivateChatScreen(
                app = app,
                conversationId = conversationId,
                currentUserId = session.userId ?: -1L,
                currentUsername = session.username,
                onNavigateBack = { navController.popBackStack() },
                onOpenPeerProfile = { userId -> navController.navigate(Routes.profile(userId)) }
            )
        }

        composable(Routes.MY_PROFILE) {
            UserProfileScreen(
                app = app,
                targetUserId = null,
                onNavigateBack = { navController.popBackStack() },
                onOpenChat = {}
            )
        }

        composable(
            route = Routes.PROFILE,
            arguments = listOf(navArgument("userId") { type = NavType.LongType })
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getLong("userId") ?: return@composable
            UserProfileScreen(
                app = app,
                targetUserId = userId,
                onNavigateBack = { navController.popBackStack() },
                onOpenChat = { conversationId ->
                    navController.navigate(Routes.chat(conversationId)) {
                        popUpTo(Routes.HOME)
                    }
                }
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                app = app,
                session = session,
                onNavigateBack = { navController.popBackStack() },
                onOpenBlockedUsers = { navController.navigate(Routes.BLOCKED_USERS) },
                onOpenStarredMessages = { navController.navigate(Routes.STARRED_MESSAGES) },
                onLoggedOut = {
                    scope.launch { app.localCacheManager.clearAll() }
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.BLOCKED_USERS) {
            BlockedUsersScreen(
                app = app,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.STARRED_MESSAGES) {
            StarredMessagesScreen(
                app = app,
                onNavigateBack = { navController.popBackStack() },
                onOpenChat = { conversationId ->
                    navController.navigate(Routes.chat(conversationId))
                }
            )
        }
        }

        CallOverlay(callManager = app.callManager)

        if (!isPinUnlocked && session.appLockPin != null) {
            var pinEntry by remember { mutableStateOf("") }
            var pinError by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    Text("Chellam Locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = pinEntry,
                        onValueChange = { if (it.length <= 4) { pinEntry = it.filter(Char::isDigit); pinError = false } },
                        label = { Text("Enter 4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = pinError,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError) {
                        Text("Incorrect PIN. Try again.", color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            if (pinEntry == session.appLockPin) isPinUnlocked = true
                            else { pinError = true; pinEntry = "" }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text("Unlock", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}
