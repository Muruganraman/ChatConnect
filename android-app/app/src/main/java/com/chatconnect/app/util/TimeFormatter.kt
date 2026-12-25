package com.chatconnect.app.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormatter {

    private val timeFormat = DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault())
    private val dateFormat = DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault())
    private val fullDateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())

    fun formatMessageTime(isoTimestamp: String?): String {
        val instant = parseInstant(isoTimestamp) ?: return ""
        return instant.atZone(ZoneId.systemDefault()).format(timeFormat)
    }

    fun formatConversationTime(isoTimestamp: String?): String {
        val instant = parseInstant(isoTimestamp) ?: return ""
        val zoned = instant.atZone(ZoneId.systemDefault())
        val today = LocalDate.now()
        return when (zoned.toLocalDate()) {
            today -> zoned.format(timeFormat)
            today.minusDays(1) -> "Yesterday"
            else -> if (zoned.year == today.year) {
                zoned.format(dateFormat)
            } else {
                zoned.format(fullDateFormat)
            }
        }
    }

    fun formatLastSeen(online: Boolean, lastSeenIso: String?): String {
        if (online) return "Online"
        val instant = parseInstant(lastSeenIso) ?: return "Offline"
        val now = Instant.now()
        val minutes = Duration.between(instant, now).toMinutes()
        return when {
            minutes < 1 -> "Last seen just now"
            minutes < 60 -> "Last seen ${minutes}m ago"
            else -> {
                val zoned = instant.atZone(ZoneId.systemDefault())
                val today = LocalDate.now()
                when (zoned.toLocalDate()) {
                    today -> "Last seen today at ${zoned.format(timeFormat)}"
                    today.minusDays(1) -> "Last seen yesterday at ${zoned.format(timeFormat)}"
                    else -> "Last seen ${zoned.format(dateFormat)}"
                }
            }
        }
    }

    fun parseInstant(isoTimestamp: String?): Instant? {
        if (isoTimestamp.isNullOrBlank()) return null
        return runCatching { Instant.parse(isoTimestamp) }.getOrNull()
    }
}
