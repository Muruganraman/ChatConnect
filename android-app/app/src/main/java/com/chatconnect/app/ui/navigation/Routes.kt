package com.chatconnect.app.ui.navigation

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val HOME = "home"
    const val SEARCH_USERS = "search_users"
    const val CHAT = "chat/{conversationId}"
    const val PROFILE = "profile/{userId}"
    const val MY_PROFILE = "my_profile"
    const val SETTINGS = "settings"
    const val BLOCKED_USERS = "blocked_users"
    const val STARRED_MESSAGES = "starred_messages"

    fun chat(conversationId: Long) = "chat/$conversationId"
    fun profile(userId: Long) = "profile/$userId"
}
