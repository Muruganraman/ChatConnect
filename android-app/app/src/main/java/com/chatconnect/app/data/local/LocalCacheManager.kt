package com.chatconnect.app.data.local

import android.content.Context
import com.chatconnect.app.data.model.CallLogEntry
import com.chatconnect.app.data.model.ConversationDto
import com.chatconnect.app.data.model.MessageDto
import com.chatconnect.app.data.model.StatusDto
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight local JSON cache so Chats, Messages, Statuses, and Call History
 * appear instantaneously (< 50ms) when opening screens before network sync finishes.
 */
class LocalCacheManager(context: Context, private val gson: Gson) {

    private val cacheDir = File(context.filesDir, "chellam_cache").apply { mkdirs() }

    private fun readFile(name: String): String? =
        runCatching {
            val f = File(cacheDir, name)
            if (f.exists()) f.readText() else null
        }.getOrNull()

    private fun writeFile(name: String, content: String) {
        runCatching { File(cacheDir, name).writeText(content) }
    }

    suspend fun saveConversations(list: List<ConversationDto>) = withContext(Dispatchers.IO) {
        writeFile("conversations.json", gson.toJson(list))
    }

    suspend fun loadConversations(): List<ConversationDto> = withContext(Dispatchers.IO) {
        val raw = readFile("conversations.json") ?: return@withContext emptyList()
        runCatching {
            val type = object : TypeToken<List<ConversationDto>>() {}.type
            gson.fromJson<List<ConversationDto>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun saveMessages(conversationId: Long, list: List<MessageDto>) = withContext(Dispatchers.IO) {
        val trimmed = list.filterNot { it.isPendingLocal }.take(60)
        writeFile("messages_$conversationId.json", gson.toJson(trimmed))
    }

    suspend fun loadMessages(conversationId: Long): List<MessageDto> = withContext(Dispatchers.IO) {
        val raw = readFile("messages_$conversationId.json") ?: return@withContext emptyList()
        runCatching {
            val type = object : TypeToken<List<MessageDto>>() {}.type
            gson.fromJson<List<MessageDto>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun saveStatuses(list: List<StatusDto>) = withContext(Dispatchers.IO) {
        writeFile("statuses.json", gson.toJson(list))
    }

    suspend fun loadStatuses(): List<StatusDto> = withContext(Dispatchers.IO) {
        val raw = readFile("statuses.json") ?: return@withContext emptyList()
        runCatching {
            val type = object : TypeToken<List<StatusDto>>() {}.type
            gson.fromJson<List<StatusDto>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun appendCallLog(entry: CallLogEntry) = withContext(Dispatchers.IO) {
        val current = loadCallLogs().toMutableList()
        current.add(0, entry)
        writeFile("call_logs.json", gson.toJson(current.take(50)))
    }

    suspend fun loadCallLogs(): List<CallLogEntry> = withContext(Dispatchers.IO) {
        val raw = readFile("call_logs.json") ?: return@withContext emptyList()
        runCatching {
            val type = object : TypeToken<List<CallLogEntry>>() {}.type
            gson.fromJson<List<CallLogEntry>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching { cacheDir.listFiles()?.forEach { it.delete() } }
    }
}
