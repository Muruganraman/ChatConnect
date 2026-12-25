package com.chatconnect.app.util

import android.util.Patterns

object ValidationUtils {
    private val usernameRegex = Regex("^[a-zA-Z0-9._-]{3,30}$")
    private val mobileRegex = Regex("^\\+?[0-9]{7,15}$")

    fun isValidUsername(value: String): Boolean = usernameRegex.matches(value.trim())

    fun isValidEmail(value: String): Boolean =
        value.trim().isNotEmpty() && Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches()

    fun isValidMobile(value: String): Boolean = mobileRegex.matches(value.trim())

    fun isValidPassword(value: String): Boolean = value.length in 8..72

    fun normalizeServerUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return trimmed
    }

    fun isValidServerUrl(raw: String, allowHttp: Boolean): Boolean {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.startsWith("https://") && trimmed.length > 8) return true
        if (allowHttp && trimmed.startsWith("http://") && trimmed.length > 7) return true
        return false
    }

    fun toWebSocketUrl(baseHttpUrl: String): String {
        val clean = baseHttpUrl.trim().trimEnd('/')
        val wsBase = when {
            clean.startsWith("https://") -> "wss://" + clean.removePrefix("https://")
            clean.startsWith("http://") -> "ws://" + clean.removePrefix("http://")
            else -> "wss://$clean"
        }
        return "$wsBase/ws/chat"
    }
}
