package com.eobsyyz.sheascealereo.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.eobsyyz.sheascealereo.AppViewModel

@Composable
fun MainScreen(
    viewModel: AppViewModel,
    canUseBiometric: Boolean,
    lockErrorText: String?,
    onRequestUnlock: () -> Unit,
    onInstallCaCert: () -> Unit,
    onExportCaCert: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val history by viewModel.history.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val proxyRunning by viewModel.proxyRunning.collectAsState()
    val proxyAddr by viewModel.proxyAddr.collectAsState()
    val proxyError by viewModel.proxyError.collectAsState()
    val caInstalled by viewModel.caInstalled.collectAsState()
    val catalog by viewModel.catalog.collectAsState()
    val syncing by viewModel.syncing.collectAsState()
    val banner by viewModel.statusBanner.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val hostTests by viewModel.hostTests.collectAsState()
    val isLocked by viewModel.isLocked.collectAsState()

    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()
    var addressText by remember(activeTab.id, activeTab.url, activeTab.isDirectory) {
        mutableStateOf(if (activeTab.isDirectory) "" else activeTab.url)
    }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var settingsInitialTab by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val msg = banner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val isBookmarked = remember(settings.bookmarks, activeTab.url) {
        activeTab.url.isNotBlank() && settings.bookmarks.any { it.url == activeTab.url }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (proxyRunning) Color(0xFF22C55E) else Color(0xFFEF4444)),
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (addressText.isEmpty()) {
                                        Text(
                                            text = "输入网址或搜索词",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = addressText,
                                        onValueChange = { addressText = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go,
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                focusManager.clearFocus()
                                                viewModel.openUrl(addressText)
                                            },
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (addressText.isNotEmpty()) {
                                    IconButton(
                                        onClick = { addressText = "" },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        if (!activeTab.isDirectory && activeTab.url.isNotBlank()) {
                            IconButton(
                                onClick = { viewModel.toggleBookmark(activeTab.title, activeTab.url) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "收藏",
                                    tint = if (isBookmarked) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (settings.desktopUserAgent) "切换为手机版网页" else "切换为电脑版网页") },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.updateSettings { it.copy(desktopUserAgent = !it.desktopUserAgent) }
                                        if (!activeTab.isDirectory) viewModel.reloadOrStop()
                                    },
                                )
                                if (!activeTab.isDirectory && activeTab.url.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("在系统浏览器打开") },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.openInSystemBrowser(activeTab.url)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("证书安装与信任") },
                                    onClick = {
                                        showOverflowMenu = false
                                        settingsInitialTab = 3
                                        showSettingsSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("网络诊断与日志") },
                                    onClick = {
                                        showOverflowMenu = false
                                        settingsInitialTab = 5
                                        showSettingsSheet = true
                                    },
                                )
                            }
                        }
                    }
                    if (!activeTab.isDirectory && activeTab.isLoading) {
                        LinearProgressIndicator(
                            progress = { (activeTab.progress.coerceIn(0, 100)) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                        )
                    } else {
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    HorizontalDivider(thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { viewModel.goBack() },
                            enabled = !activeTab.isDirectory,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "后退")
                        }
                        IconButton(
                            onClick = { viewModel.goForward() },
                            enabled = activeTab.canGoForward,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "前进")
                        }
                        IconButton(onClick = { viewModel.reloadOrStop() }) {
                            Icon(
                                imageVector = if (!activeTab.isDirectory && activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = "刷新",
                            )
                        }
                        IconButton(onClick = { viewModel.showDirectory() }) {
                            Icon(Icons.Rounded.Home, contentDescription = "导航库")
                        }
                        IconButton(onClick = { showTabsSheet = true }) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${tabs.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        IconButton(onClick = { showHistorySheet = true }) {
                            Icon(Icons.Rounded.History, contentDescription = "历史")
                        }
                        if (settings.lockEnabled) {
                            IconButton(onClick = { viewModel.lockNow() }) {
                                Icon(Icons.Rounded.Lock, contentDescription = "锁屏")
                            }
                        } else {
                            IconButton(onClick = { viewModel.syncUpstreamRules() }, enabled = !syncing) {
                                Icon(Icons.Rounded.Sync, contentDescription = "同步")
                            }
                        }
                        IconButton(onClick = {
                            settingsInitialTab = 0
                            showSettingsSheet = true
                        }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "设置")
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (activeTab.isDirectory) {
                    DirectoryScreen(
                        proxyRunning = proxyRunning,
                        proxyAddr = proxyAddr,
                        proxyError = proxyError,
                        caInstalled = caInstalled,
                        caPromptDismissed = settings.caPromptDismissed,
                        syncing = syncing,
                        lastSyncAtMillis = settings.lastSyncAtMillis,
                        bookmarks = settings.bookmarks,
                        catalog = catalog,
                        onOpenUrl = { viewModel.openUrl(it) },
                        onSyncRules = { viewModel.syncUpstreamRules() },
                        onOpenCertSettings = {
                            settingsInitialTab = 3
                            showSettingsSheet = true
                        },
                        onDismissCaPrompt = { viewModel.updateSettings { it.copy(caPromptDismissed = true) } },
                        onRestartProxy = { viewModel.restartProxy() },
                    )
                } else {
                    key(activeTab.id) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = {
                                viewModel.getWebViewForTab(activeTab.id).apply {
                                    (parent as? ViewGroup)?.removeView(this)
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                            },
                            update = { wv ->
                                (wv.parent as? ViewGroup)?.let {
                                    if (it.childCount > 1) it.bringChildToFront(wv)
                                }
                            },
                        )
                    }
                }
            }
        }

        if (showTabsSheet) {
            TabSwitcherSheet(
                tabs = tabs,
                activeTabId = activeTabId,
                onSelectTab = { viewModel.selectTab(it) },
                onCloseTab = { viewModel.closeTab(it) },
                onNewTab = { viewModel.createNewDirectoryTab() },
                onDismiss = { showTabsSheet = false },
            )
        }

        if (showHistorySheet) {
            HistorySheet(
                history = history,
                recordEnabled = settings.recordHistory,
                onToggleRecord = { enabled -> viewModel.updateSettings { it.copy(recordHistory = enabled) } },
                onOpenUrl = { viewModel.openUrl(it) },
                onDeleteItem = { viewModel.deleteHistoryItem(it) },
                onClearAll = { viewModel.clearAllHistory() },
                onDismiss = { showHistorySheet = false },
            )
        }

        if (showSettingsSheet) {
            SettingsSheet(
                initialTab = settingsInitialTab,
                settings = settings,
                catalog = catalog,
                syncing = syncing,
                caInstalled = caInstalled,
                canUseBiometric = canUseBiometric,
                logs = logs,
                hostTests = hostTests,
                onUpdateSettings = { viewModel.updateSettings(it) },
                onSyncRules = { viewModel.syncUpstreamRules() },
                onResetUpstreamRules = { viewModel.resetUpstreamRules() },
                onSaveCustomRules = { j, e -> viewModel.saveAndReloadCustomRules(j, e) },
                onInstallCaCert = onInstallCaCert,
                onExportCaCert = onExportCaCert,
                onRefreshCaStatus = { viewModel.refreshCaStatus() },
                onClearCookiesAndCache = { viewModel.clearCookiesAndCache() },
                onLockNow = {
                    showSettingsSheet = false
                    viewModel.lockNow()
                },
                onTestHost = { viewModel.runHostTest(it) },
                onProbeDns = { viewModel.runDnsProbe() },
                onRefreshLogs = { viewModel.refreshLogs() },
                onClearLogs = { viewModel.clearLogs() },
                onRestartProxy = { viewModel.restartProxy() },
                onDismiss = { showSettingsSheet = false },
            )
        }

        if (isLocked && settings.lockEnabled) {
            LockOverlay(
                errorText = lockErrorText,
                onUnlockClick = onRequestUnlock,
            )
        }
    }
}
