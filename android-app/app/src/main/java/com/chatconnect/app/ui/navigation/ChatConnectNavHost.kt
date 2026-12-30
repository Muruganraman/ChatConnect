package com.chatconnect.app.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    session: SessionState
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCall by remember { mutableStateOf<PendingCallRequest?>(null) }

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
        }

        CallOverlay(callManager = app.callManager)
    }
}
