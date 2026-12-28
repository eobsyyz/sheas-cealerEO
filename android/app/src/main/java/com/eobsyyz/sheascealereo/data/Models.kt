package com.eobsyyz.sheascealereo.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StartProxyResponse(
    val ok: Boolean = false,
    val port: Int = 0,
    val addr: String = "",
    @SerialName("match_domains") val matchDomains: List<String> = emptyList(),
    val error: String = "",
)

@Serializable
data class SimpleResponse(
    val ok: Boolean = false,
    val error: String = "",
)

@Serializable
data class ProxyStatusResponse(
    val running: Boolean = false,
    val port: Int = 0,
    val addr: String = "",
    @SerialName("uptime_sec") val uptimeSec: Long = 0,
    @SerialName("started_at_unix") val startedAtUnix: Long = 0,
    @SerialName("last_error") val lastError: String = "",
)

@Serializable
data class RuleReloadResponse(
    val ok: Boolean = false,
    @SerialName("match_domains") val matchDomains: List<String> = emptyList(),
    val error: String = "",
)

@Serializable
data class RuleSyncResponse(
    val ok: Boolean = false,
    @SerialName("source_url") val sourceUrl: String = "",
    @SerialName("hosts_count") val hostsCount: Int = 0,
    @SerialName("alter_count") val alterCount: Int = 0,
    val changed: Boolean = false,
    @SerialName("match_domains") val matchDomains: List<String> = emptyList(),
    val error: String = "",
)

@Serializable
data class RuleCatalogEntry(
    val pattern: String = "",
    val domain: String = "",
    val url: String = "",
    val host: String = "",
    @SerialName("alter_sni") val alterSni: String = "",
    @SerialName("has_alter") val hasAlter: Boolean = false,
    val layer: String = "builtin",
    val category: String = "其他网站",
)

@Serializable
data class RuleCatalogResponse(
    val ok: Boolean = false,
    @SerialName("active_layers") val activeLayers: List<String> = emptyList(),
    @SerialName("hosts_count") val hostsCount: Int = 0,
    @SerialName("alter_count") val alterCount: Int = 0,
    @SerialName("excluded_count") val excludedCount: Int = 0,
    @SerialName("cache_exists") val cacheExists: Boolean = false,
    @SerialName("cache_updated_unix") val cacheUpdatedUnix: Long = 0,
    @SerialName("cache_size_bytes") val cacheSizeBytes: Long = 0,
    @SerialName("cache_sha256_short") val cacheSha256Short: String = "",
    @SerialName("excluded_patterns") val excludedPatterns: List<String> = emptyList(),
    val entries: List<RuleCatalogEntry> = emptyList(),
    val error: String = "",
)

@Serializable
data class BookmarkItem(
    val title: String,
    val url: String,
)

@Serializable
data class HistoryItem(
    val id: String,
    val title: String,
    val url: String,
    val visitedAtMillis: Long,
)

data class BrowserTabState(
    val id: String,
    val url: String,
    val title: String = "新标签页",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDirectory: Boolean = false,
    val isPopup: Boolean = false,
)

enum class LockTimeoutOption(val seconds: Int, val label: String) {
    IMMEDIATE(0, "切到后台立即锁定"),
    SEC_15(15, "离开 15 秒后锁定"),
    SEC_30(30, "离开 30 秒后锁定"),
    MIN_1(60, "离开 1 分钟后锁定"),
    MIN_5(300, "离开 5 分钟后锁定"),
    MIN_15(900, "离开 15 分钟后锁定"),
}

@Serializable
data class CoreStartConfig(
    val port: Int = 0,
    @SerialName("custom_rules_json") val customRulesJson: String = "",
    @SerialName("exclude_domains") val excludeDomains: List<String> = emptyList(),
    @SerialName("rule_update_urls") val ruleUpdateUrls: List<String> = emptyList(),
    @SerialName("check_hostname") val checkHostname: String = "loose",
    val ipv6: Boolean = false,
)

data class HostTestResult(
    val host: String,
    val rawJson: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class AppSettingsSnapshot(
    val autoSyncRules: Boolean = true,
    val recordHistory: Boolean = true,
    val desktopUserAgent: Boolean = false,
    val thirdPartyCookies: Boolean = true,
    val lockEnabled: Boolean = false,
    val lockTimeoutSeconds: Int = 0,
    val privacyShield: Boolean = true,
    val customRulesJson: String = "",
    val excludeDomainsText: String = "",
    val lastSyncSource: String = "",
    val lastSyncAtMillis: Long = 0L,
    val caPromptDismissed: Boolean = false,
    val bookmarks: List<BookmarkItem> = defaultBookmarks(),
)

fun defaultBookmarks(): List<BookmarkItem> = listOf(
    BookmarkItem("GitHub", "https://github.com"),
    BookmarkItem("X (Twitter)", "https://x.com"),
    BookmarkItem("Pixiv", "https://www.pixiv.net"),
    BookmarkItem("Pinterest", "https://www.pinterest.com"),
    BookmarkItem("Wikipedia", "https://zh.wikipedia.org"),
    BookmarkItem("Reddit", "https://www.reddit.com"),
    BookmarkItem("Hugging Face", "https://huggingface.co"),
    BookmarkItem("Discord", "https://discord.com/login"),
)
