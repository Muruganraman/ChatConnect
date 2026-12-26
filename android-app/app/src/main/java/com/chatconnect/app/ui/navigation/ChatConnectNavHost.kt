package com.chatconnect.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.local.SessionState
import com.chatconnect.app.ui.screens.auth.LoginScreen
import com.chatconnect.app.ui.screens.auth.RegisterScreen
import com.chatconnect.app.ui.screens.blocked.BlockedUsersScreen
import com.chatconnect.app.ui.screens.chat.PrivateChatScreen
import com.chatconnect.app.ui.screens.home.HomeScreen
import com.chatconnect.app.ui.screens.profile.UserProfileScreen
import com.chatconnect.app.ui.screens.search.SearchUsersScreen
import com.chatconnect.app.ui.screens.settings.SettingsScreen
import com.chatconnect.app.ui.screens.splash.SplashScreen

@Composable
fun ChatConnectNavHost(
    app: ChatConnectApp,
    session: SessionState
) {
    val navController = rememberNavController()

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
                onNavigateToServerSettings = { navController.navigate(Routes.SETTINGS) }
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
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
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
}
