package com.eobsyyz.sheascealereo

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eobsyyz.sheascealereo.browser.WebViewManager
import com.eobsyyz.sheascealereo.data.AppSettingsSnapshot
import com.eobsyyz.sheascealereo.data.BookmarkItem
import com.eobsyyz.sheascealereo.data.BrowserTabState
import com.eobsyyz.sheascealereo.data.CoreBridge
import com.eobsyyz.sheascealereo.data.CoreStartConfig
import com.eobsyyz.sheascealereo.data.HistoryItem
import com.eobsyyz.sheascealereo.data.HistoryStore
import com.eobsyyz.sheascealereo.data.HostTestResult
import com.eobsyyz.sheascealereo.data.RuleCatalogResponse
import com.eobsyyz.sheascealereo.data.SettingsStore
import com.eobsyyz.sheascealereo.security.LocalCertHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val historyStore = HistoryStore(application)

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettingsSnapshot> = _settings.asStateFlow()

    private val _history = MutableStateFlow(historyStore.loadAll())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    private val _tabs = MutableStateFlow(
        listOf(
            BrowserTabState(
                id = "tab-home",
                url = "",
                title = "导航库",
                isDirectory = true,
            ),
        ),
    )
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("tab-home")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _proxyRunning = MutableStateFlow(false)
    val proxyRunning: StateFlow<Boolean> = _proxyRunning.asStateFlow()

    private val _proxyAddr = MutableStateFlow("")
    val proxyAddr: StateFlow<String> = _proxyAddr.asStateFlow()

    private val _proxyError = MutableStateFlow<String?>(null)
    val proxyError: StateFlow<String?> = _proxyError.asStateFlow()

    private val _caInstalled = MutableStateFlow(false)
    val caInstalled: StateFlow<Boolean> = _caInstalled.asStateFlow()

    private val _caDerBytes = MutableStateFlow<ByteArray?>(null)
    val caDerBytes: StateFlow<ByteArray?> = _caDerBytes.asStateFlow()

    private val _caPemText = MutableStateFlow("")
    val caPemText: StateFlow<String> = _caPemText.asStateFlow()

    private val _catalog = MutableStateFlow(RuleCatalogResponse())
    val catalog: StateFlow<RuleCatalogResponse> = _catalog.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _logs = MutableStateFlow("")
    val logs: StateFlow<String> = _logs.asStateFlow()

    private val _hostTests = MutableStateFlow<List<HostTestResult>>(emptyList())
    val hostTests: StateFlow<List<HostTestResult>> = _hostTests.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _splashDone = MutableStateFlow(false)
    val splashDone: StateFlow<Boolean> = _splashDone.asStateFlow()

    private var lastBackgroundAtMillis: Long = 0L
    private var fileChooserHandler: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null
    private var activityContextRef: Context = application
    private var startedCoreOnce = false

    val webViewManager: WebViewManager = WebViewManager(
        context = application,
        onTabUpdated = { tabId, url, title, loading, progress, canGoBack, canGoForward ->
            _tabs.update { list ->
                list.map { tab ->
                    if (tab.id != tabId) tab
                    else tab.copy(
                        url = url ?: tab.url,
                        title = title ?: tab.title,
                        isLoading = loading ?: tab.isLoading,
                        progress = progress ?: tab.progress,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward,
                    )
                }
            }
        },
        onPageFinishedRecord = { title, url ->
            if (_settings.value.recordHistory) {
                viewModelScope.launch(Dispatchers.IO) {
                    val updated = historyStore.record(title, url)
                    _history.value = updated
                }
            }
        },
        onOpenPopupTab = { _ ->
            val popupId = "tab-popup-${UUID.randomUUID().toString().take(8)}"
            val newTab = BrowserTabState(
                id = popupId,
                url = "",
                title = "登录 / 授权窗口",
                isDirectory = false,
                isPopup = true,
            )
            _tabs.update { it + newTab }
            _activeTabId.value = popupId
            val wv = webViewManager.getOrCreate(popupId, activityContextRef)
            popupId to wv
        },
        onClosePopupTab = { tabId ->
            closeTab(tabId)
        },
        onRequestFileChooser = { cb, params ->
            fileChooserHandler?.invoke(cb, params) ?: false
        },
        onOpenExternalHint = { url ->
            openInSystemBrowser(url)
        },
    )

    fun attachActivity(
        context: Context,
        onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean,
    ) {
        activityContextRef = context
        fileChooserHandler = onFileChooser
    }

    fun markSplashDone() {
        _splashDone.value = true
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun initializeCoreAndStart() {
        if (startedCoreOnce) return
        startedCoreOnce = true

        val initialSettings = _settings.value
        webViewManager.setThirdPartyCookies(initialSettings.thirdPartyCookies)
        webViewManager.setDesktopMode(initialSettings.desktopUserAgent)

        viewModelScope.launch {
            val dataDir = getApplication<Application>().filesDir.absolutePath + "/cealer-core"
            CoreBridge.setDataDir(dataDir)

            val cfg = CoreStartConfig(
                port = 0,
                customRulesJson = initialSettings.customRulesJson,
                excludeDomains = parseExcludeDomains(initialSettings.excludeDomainsText),
            )
            val startRes = CoreBridge.startProxy(cfg)
            if (!startRes.ok) {
                _proxyRunning.value = false
                _proxyError.value = startRes.error.ifBlank { "代理核心启动失败" }
                return@launch
            }

            // Load CA certificate for strict anchor pinning & system install prompt
            val pem = CoreBridge.getCACertPEM()
            val der = CoreBridge.getCACertDER()
            _caPemText.value = pem
            _caDerBytes.value = der
            LocalCertHelper.setLocalCaPem(pem)
            if (der != null) LocalCertHelper.setLocalCaDer(der)
            _caInstalled.value = LocalCertHelper.isLocalCaInstalledInSystem()

            webViewManager.applyProxy(startRes.addr) { ok, err ->
                if (!ok && err != null) {
                    _proxyError.value = err
                }
            }

            _proxyRunning.value = true
            _proxyAddr.value = startRes.addr
            _proxyError.value = null

            refreshCatalog()
            refreshLogs()

            if (initialSettings.autoSyncRules) {
                syncRulesInternal(showSuccessBanner = false)
            }
        }
    }

    fun restartProxy() {
        viewModelScope.launch {
            _statusBanner.value = "正在重启本地代理核心..."
            CoreBridge.stopProxy()
            _proxyRunning.value = false
            startedCoreOnce = false
            initializeCoreAndStart()
        }
    }

    fun refreshCaStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            if (_caPemText.value.isBlank()) {
                val pem = CoreBridge.getCACertPEM()
                _caPemText.value = pem
                LocalCertHelper.setLocalCaPem(pem)
            }
            if (_caDerBytes.value == null) {
                val der = CoreBridge.getCACertDER()
                _caDerBytes.value = der
                LocalCertHelper.setLocalCaDer(der)
            }
            _caInstalled.value = LocalCertHelper.isLocalCaInstalledInSystem()
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            val res = CoreBridge.getRulesCatalog()
            if (res.ok) {
                _catalog.value = res
            }
        }
    }

    fun syncUpstreamRules() {
        viewModelScope.launch {
            syncRulesInternal(showSuccessBanner = true)
        }
    }

    private suspend fun syncRulesInternal(showSuccessBanner: Boolean) {
        if (_syncing.value) return
        _syncing.value = true
        val res = CoreBridge.syncRules()
        _syncing.value = false
        if (res.ok) {
            updateSettings {
                it.copy(
                    lastSyncSource = res.sourceUrl,
                    lastSyncAtMillis = System.currentTimeMillis(),
                )
            }
            refreshCatalog()
            refreshLogs()
            if (showSuccessBanner) {
                _statusBanner.value = "已同步 ${res.hostsCount} 条 Hosts / ${res.alterCount} 条 SNI 规则"
            }
        } else if (showSuccessBanner) {
            _statusBanner.value = "同步失败：${res.error}"
        }
    }

    fun resetUpstreamRules() {
        viewModelScope.launch {
            val res = CoreBridge.resetUpstreamRules()
            if (res.ok) {
                refreshCatalog()
                _statusBanner.value = "已恢复内置规则（并保留自定义覆盖）"
            } else {
                _statusBanner.value = "恢复失败：${res.error}"
            }
        }
    }

    fun saveAndReloadCustomRules(customJson: String, excludeText: String) {
        viewModelScope.launch {
            val excludes = parseExcludeDomains(excludeText)
            val res = CoreBridge.reloadRules(customJson, excludes)
            if (res.ok) {
                updateSettings {
                    it.copy(
                        customRulesJson = customJson,
                        excludeDomainsText = excludeText,
                    )
                }
                refreshCatalog()
                _statusBanner.value = "自定义规则已热更新（${res.matchDomains.size} 个域名）"
            } else {
                _statusBanner.value = "规则格式错误：${res.error}"
            }
        }
    }

    fun refreshLogs() {
        viewModelScope.launch {
            _logs.value = CoreBridge.getLogs(200)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            CoreBridge.clearLogs()
            _logs.value = ""
            _statusBanner.value = "日志已清空"
        }
    }

    fun runHostTest(host: String) {
        val target = host.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        if (target.isEmpty()) return
        viewModelScope.launch {
            val raw = CoreBridge.testHost(target)
            _hostTests.update { listOf(HostTestResult(target, raw)) + it.take(14) }
            refreshLogs()
        }
    }

    fun runDnsProbe() {
        viewModelScope.launch {
            val raw = CoreBridge.probeDNS()
            _hostTests.update { listOf(HostTestResult("DNS 探测", raw)) + it.take(14) }
            refreshLogs()
        }
    }

    fun updateSettings(transform: (AppSettingsSnapshot) -> AppSettingsSnapshot) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsStore.save(next)
        webViewManager.setThirdPartyCookies(next.thirdPartyCookies)
        webViewManager.setDesktopMode(next.desktopUserAgent)
    }

    fun toggleBookmark(title: String, url: String) {
        val clean = url.trim()
        if (clean.isEmpty() || clean.startsWith("about:")) return
        updateSettings { s ->
            val exists = s.bookmarks.any { it.url == clean }
            val next = if (exists) {
                s.bookmarks.filterNot { it.url == clean }
            } else {
                listOf(BookmarkItem(title.ifBlank { clean }, clean)) + s.bookmarks
            }
            s.copy(bookmarks = next)
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _history.value = historyStore.delete(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            _history.value = historyStore.clearAll()
            _statusBanner.value = "浏览记录已清空"
        }
    }

    fun clearCookiesAndCache() {
        webViewManager.clearAllCookiesAndCache {
            _statusBanner.value = "已清除 Cookie 与网页缓存"
        }
    }

    fun openUrl(rawInput: String, newTab: Boolean = false) {
        val url = normalizeUserInputToUrl(rawInput) ?: return
        val tabId = if (newTab) {
            val id = "tab-${UUID.randomUUID().toString().take(8)}"
            _tabs.update { it + BrowserTabState(id = id, url = url, title = "加载中...", isDirectory = false) }
            _activeTabId.value = id
            id
        } else {
            val currentId = _activeTabId.value
            _tabs.update { list ->
                list.map {
                    if (it.id == currentId) it.copy(url = url, isDirectory = false, isLoading = true)
                    else it
                }
            }
            currentId
        }
        val wv = webViewManager.getOrCreate(tabId, activityContextRef)
        wv.loadUrl(url)
    }

    fun showDirectory() {
        val id = _activeTabId.value
        _tabs.update { list ->
            list.map {
                if (it.id == id) it.copy(isDirectory = true, title = "导航库")
                else it
            }
        }
    }

    fun createNewDirectoryTab() {
        val id = "tab-${UUID.randomUUID().toString().take(8)}"
        _tabs.update {
            it + BrowserTabState(id = id, url = "", title = "导航库", isDirectory = true)
        }
        _activeTabId.value = id
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        webViewManager.destroyTab(tabId)
        val remaining = _tabs.value.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = BrowserTabState(id = "tab-${UUID.randomUUID().toString().take(8)}", url = "", title = "导航库", isDirectory = true)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    fun goBack() {
        val active = activeTab() ?: return
        if (active.isDirectory) return
        val wv = webViewManager.get(active.id)
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            showDirectory()
        }
    }

    fun goForward() {
        val active = activeTab() ?: return
        val wv = webViewManager.get(active.id)
        if (wv != null && wv.canGoForward()) {
            if (active.isDirectory) {
                _tabs.update { list ->
                    list.map { if (it.id == active.id) it.copy(isDirectory = false) else it }
                }
            }
            wv.goForward()
        }
    }

    fun reloadOrStop() {
        val active = activeTab() ?: return
        if (active.isDirectory) {
            refreshCatalog()
            return
        }
        val wv = webViewManager.get(active.id) ?: return
        if (active.isLoading) wv.stopLoading() else wv.reload()
    }

    fun openInSystemBrowser(url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            getApplication<Application>().startActivity(intent)
        }
    }

    fun lockNow() {
        if (_settings.value.lockEnabled) {
            _isLocked.value = true
        }
    }

    fun unlock() {
        _isLocked.value = false
    }

    fun onAppBackgrounded() {
        webViewManager.flushCookies()
        viewModelScope.launch(Dispatchers.IO) { CoreBridge.onSleep() }
        lastBackgroundAtMillis = System.currentTimeMillis()
        if (_settings.value.lockEnabled && _settings.value.lockTimeoutSeconds == 0) {
            _isLocked.value = true
        }
    }

    fun onAppForegrounded() {
        viewModelScope.launch(Dispatchers.IO) { CoreBridge.onWake() }
        refreshCaStatus()
        if (_settings.value.lockEnabled && lastBackgroundAtMillis > 0L) {
            val elapsedSec = (System.currentTimeMillis() - lastBackgroundAtMillis) / 1000L
            if (elapsedSec >= _settings.value.lockTimeoutSeconds) {
                _isLocked.value = true
            }
        }
    }

    fun onNetworkChanged() {
        viewModelScope.launch(Dispatchers.IO) { CoreBridge.onNetworkChange() }
    }

    fun activeTab(): BrowserTabState? = _tabs.value.find { it.id == _activeTabId.value } ?: _tabs.value.firstOrNull()

    fun getWebViewForTab(tabId: String): WebView = webViewManager.getOrCreate(tabId, activityContextRef)

    override fun onCleared() {
        super.onCleared()
        webViewManager.destroyAll()
        viewModelScope.launch(Dispatchers.IO) { CoreBridge.stopProxy() }
    }

    companion object {
        fun normalizeUserInputToUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            val looksLikeHost = !trimmed.contains(' ') &&
                (trimmed.contains('.') || trimmed.equals("localhost", ignoreCase = true))
            return if (looksLikeHost) {
                "https://$trimmed"
            } else {
                "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
            }
        }

        fun parseExcludeDomains(raw: String): List<String> =
            raw.lines()
                .flatMap { it.split(",") }
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
    }
}
