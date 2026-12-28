package com.eobsyyz.sheascealereo.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("sheas_cealer_eo_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): AppSettingsSnapshot {
        val rawBookmarks = prefs.getString(KEY_BOOKMARKS, null)
        val bookmarks = if (rawBookmarks.isNullOrBlank()) {
            defaultBookmarks()
        } else {
            runCatching { json.decodeFromString<List<BookmarkItem>>(rawBookmarks) }
                .getOrElse { defaultBookmarks() }
        }
        return AppSettingsSnapshot(
            autoSyncRules = prefs.getBoolean(KEY_AUTO_SYNC, true),
            recordHistory = prefs.getBoolean(KEY_RECORD_HISTORY, true),
            desktopUserAgent = prefs.getBoolean(KEY_DESKTOP_UA, false),
            thirdPartyCookies = prefs.getBoolean(KEY_THIRD_PARTY_COOKIES, true),
            lockEnabled = prefs.getBoolean(KEY_LOCK_ENABLED, false),
            lockTimeoutSeconds = prefs.getInt(KEY_LOCK_TIMEOUT, 0),
            privacyShield = prefs.getBoolean(KEY_PRIVACY_SHIELD, true),
            customRulesJson = prefs.getString(KEY_CUSTOM_RULES, "") ?: "",
            excludeDomainsText = prefs.getString(KEY_EXCLUDE_DOMAINS, "") ?: "",
            lastSyncSource = prefs.getString(KEY_LAST_SYNC_SOURCE, "") ?: "",
            lastSyncAtMillis = prefs.getLong(KEY_LAST_SYNC_AT, 0L),
            caPromptDismissed = prefs.getBoolean(KEY_CA_PROMPT_DISMISSED, false),
            bookmarks = bookmarks,
        )
    }

    fun save(snapshot: AppSettingsSnapshot) {
        prefs.edit()
            .putBoolean(KEY_AUTO_SYNC, snapshot.autoSyncRules)
            .putBoolean(KEY_RECORD_HISTORY, snapshot.recordHistory)
            .putBoolean(KEY_DESKTOP_UA, snapshot.desktopUserAgent)
            .putBoolean(KEY_THIRD_PARTY_COOKIES, snapshot.thirdPartyCookies)
            .putBoolean(KEY_LOCK_ENABLED, snapshot.lockEnabled)
            .putInt(KEY_LOCK_TIMEOUT, snapshot.lockTimeoutSeconds)
            .putBoolean(KEY_PRIVACY_SHIELD, snapshot.privacyShield)
            .putString(KEY_CUSTOM_RULES, snapshot.customRulesJson)
            .putString(KEY_EXCLUDE_DOMAINS, snapshot.excludeDomainsText)
            .putString(KEY_LAST_SYNC_SOURCE, snapshot.lastSyncSource)
            .putLong(KEY_LAST_SYNC_AT, snapshot.lastSyncAtMillis)
            .putBoolean(KEY_CA_PROMPT_DISMISSED, snapshot.caPromptDismissed)
            .putString(KEY_BOOKMARKS, json.encodeToString(snapshot.bookmarks))
            .apply()
    }

    companion object {
        private const val KEY_AUTO_SYNC = "auto_sync_rules"
        private const val KEY_RECORD_HISTORY = "record_history"
        private const val KEY_DESKTOP_UA = "desktop_ua"
        private const val KEY_THIRD_PARTY_COOKIES = "third_party_cookies"
        private const val KEY_LOCK_ENABLED = "lock_enabled"
        private const val KEY_LOCK_TIMEOUT = "lock_timeout_seconds"
        private const val KEY_PRIVACY_SHIELD = "privacy_shield"
        private const val KEY_CUSTOM_RULES = "custom_rules_json"
        private const val KEY_EXCLUDE_DOMAINS = "exclude_domains_text"
        private const val KEY_LAST_SYNC_SOURCE = "last_sync_source"
        private const val KEY_LAST_SYNC_AT = "last_sync_at_millis"
        private const val KEY_CA_PROMPT_DISMISSED = "ca_prompt_dismissed"
        private const val KEY_BOOKMARKS = "bookmarks_json"
    }
}
