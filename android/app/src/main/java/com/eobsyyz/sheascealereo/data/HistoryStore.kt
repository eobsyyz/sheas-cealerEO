package com.eobsyyz.sheascealereo.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class HistoryStore(context: Context) {
    private val file = File(context.filesDir, "browsing_history.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    fun loadAll(): List<HistoryItem> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<HistoryItem>>(file.readText())
                .sortedByDescending { it.visitedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun record(title: String, url: String): List<HistoryItem> = synchronized(lock) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() ||
            cleanUrl.startsWith("about:") ||
            cleanUrl.startsWith("data:") ||
            cleanUrl.startsWith("javascript:")
        ) {
            return loadAllUnlocked()
        }
        val current = loadAllUnlocked().toMutableList()
        current.removeAll { it.url == cleanUrl }
        val displayTitle = title.trim().ifEmpty { cleanUrl }
        current.add(
            0,
            HistoryItem(
                id = UUID.randomUUID().toString(),
                title = displayTitle,
                url = cleanUrl,
                visitedAtMillis = System.currentTimeMillis(),
            ),
        )
        val trimmed = if (current.size > MAX_ITEMS) current.take(MAX_ITEMS) else current
        saveUnlocked(trimmed)
        return trimmed
    }

    fun delete(id: String): List<HistoryItem> = synchronized(lock) {
        val next = loadAllUnlocked().filterNot { it.id == id }
        saveUnlocked(next)
        return next
    }

    fun clearAll(): List<HistoryItem> = synchronized(lock) {
        runCatching { file.delete() }
        return emptyList()
    }

    private fun loadAllUnlocked(): List<HistoryItem> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<HistoryItem>>(file.readText())
                .sortedByDescending { it.visitedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveUnlocked(items: List<HistoryItem>) {
        runCatching {
            file.writeText(json.encodeToString(items))
        }
    }

    companion object {
        private const val MAX_ITEMS = 1000
    }
}
