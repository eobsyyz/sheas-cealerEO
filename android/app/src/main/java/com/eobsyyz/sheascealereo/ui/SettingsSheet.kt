package com.eobsyyz.sheascealereo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eobsyyz.sheascealereo.data.AppSettingsSnapshot
import com.eobsyyz.sheascealereo.data.HostTestResult
import com.eobsyyz.sheascealereo.data.LockTimeoutOption
import com.eobsyyz.sheascealereo.data.RuleCatalogResponse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    initialTab: Int = 0,
    settings: AppSettingsSnapshot,
    catalog: RuleCatalogResponse,
    syncing: Boolean,
    caInstalled: Boolean,
    canUseBiometric: Boolean,
    logs: String,
    hostTests: List<HostTestResult>,
    onUpdateSettings: ((AppSettingsSnapshot) -> AppSettingsSnapshot) -> Unit,
    onSyncRules: () -> Unit,
    onResetUpstreamRules: () -> Unit,
    onSaveCustomRules: (String, String) -> Unit,
    onInstallCaCert: () -> Unit,
    onExportCaCert: () -> Unit,
    onRefreshCaStatus: () -> Unit,
    onClearCookiesAndCache: () -> Unit,
    onLockNow: () -> Unit,
    onTestHost: (String) -> Unit,
    onProbeDns: () -> Unit,
    onRefreshLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onRestartProxy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tabTitles = listOf("规则", "自定义", "隐私锁", "证书", "浏览", "诊断")
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, tabTitles.lastIndex)) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 640.dp),
        ) {
            Text(
                text = "设置 · sheas-cealerEO",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                tabTitles.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            if (idx == 5) onRefreshLogs()
                            if (idx == 3) onRefreshCaStatus()
                        },
                        text = { Text(title) },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (selectedTab) {
                    0 -> RulesTab(settings, catalog, syncing, onUpdateSettings, onSyncRules, onResetUpstreamRules)
                    1 -> CustomRulesTab(settings, onSaveCustomRules)
                    2 -> PrivacyLockTab(settings, canUseBiometric, onUpdateSettings, onLockNow)
                    3 -> CertTab(caInstalled, onInstallCaCert, onExportCaCert, onRefreshCaStatus)
                    4 -> BrowseTab(settings, onUpdateSettings, onClearCookiesAndCache)
                    5 -> DiagnosticsTab(
                        logs = logs,
                        hostTests = hostTests,
                        onTestHost = onTestHost,
                        onProbeDns = onProbeDns,
                        onRefreshLogs = onRefreshLogs,
                        onClearLogs = onClearLogs,
                        onRestartProxy = onRestartProxy,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RulesTab(
    settings: AppSettingsSnapshot,
    catalog: RuleCatalogResponse,
    syncing: Boolean,
    onUpdateSettings: ((AppSettingsSnapshot) -> AppSettingsSnapshot) -> Unit,
    onSyncRules: () -> Unit,
    onResetUpstreamRules: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    SettingSwitchRow(
        title = "启动时自动同步最新规则",
        subtitle = "依次尝试 GitHub Raw → GitLab → jsDelivr 镜像",
        checked = settings.autoSyncRules,
        onCheckedChange = { checked -> onUpdateSettings { it.copy(autoSyncRules = checked) } },
    )

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("当前生效规则", fontWeight = FontWeight.SemiBold)
            Text("Hosts 规则：${catalog.hostsCount} 条", style = MaterialTheme.typography.bodySmall)
            Text("SNI 伪造/置空规则：${catalog.alterCount} 条", style = MaterialTheme.typography.bodySmall)
            Text("排除域名：${catalog.excludedCount} 条", style = MaterialTheme.typography.bodySmall)
            if (catalog.cacheExists) {
                Text(
                    "云端缓存：${fmt.format(Date(catalog.cacheUpdatedUnix * 1000L))} (${catalog.cacheSha256Short})",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text("云端缓存：尚未同步，当前使用内置规则", style = MaterialTheme.typography.bodySmall)
            }
            if (settings.lastSyncSource.isNotBlank()) {
                Text("上次来源：${settings.lastSyncSource}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = onSyncRules, enabled = !syncing, modifier = Modifier.weight(1f)) {
            if (syncing) {
                CircularProgressIndicator(modifier = Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text("立即同步")
        }
        OutlinedButton(onClick = onResetUpstreamRules, modifier = Modifier.weight(1f)) {
            Text("恢复内置")
        }
    }
}

@Composable
private fun CustomRulesTab(
    settings: AppSettingsSnapshot,
    onSaveCustomRules: (String, String) -> Unit,
) {
    var jsonText by remember(settings.customRulesJson) { mutableStateOf(settings.customRulesJson) }
    var excludeText by remember(settings.excludeDomainsText) { mutableStateOf(settings.excludeDomainsText) }

    Text(
        text = "自定义规则 JSON（Cealing-Host 格式数组，会覆盖内置和云端规则）：",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = jsonText,
        onValueChange = { jsonText = it },
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        placeholder = { Text("""[ [["*example.com"], "", "1.2.3.4"] ]""") },
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
    )

    Text(
        text = "排除域名（每行或逗号分隔，跳过本地代理规则）：",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = excludeText,
        onValueChange = { excludeText = it },
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
        placeholder = { Text("example.com\n*.internal.local") },
    )

    Button(
        onClick = { onSaveCustomRules(jsonText, excludeText) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("保存并热更新规则")
    }
}

@Composable
private fun PrivacyLockTab(
    settings: AppSettingsSnapshot,
    canUseBiometric: Boolean,
    onUpdateSettings: ((AppSettingsSnapshot) -> AppSettingsSnapshot) -> Unit,
    onLockNow: () -> Unit,
) {
    if (!canUseBiometric) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))) {
            Text(
                text = "当前设备尚未设置锁屏密码、指纹或面容。请先在系统设置中开启锁屏保护后再启用隐私锁。",
                color = Color(0xFF92400E),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    SettingSwitchRow(
        title = "后台自动锁屏（指纹/面容/密码）",
        subtitle = "切到后台超过设定时间后，返回时需验证解锁",
        checked = settings.lockEnabled,
        onCheckedChange = { checked ->
            if (!checked || canUseBiometric) {
                onUpdateSettings { it.copy(lockEnabled = checked) }
            }
        },
    )

    SettingSwitchRow(
        title = "多任务防截屏 / 模糊遮罩",
        subtitle = "开启隐私锁时启用 FLAG_SECURE，隐藏最近任务预览",
        checked = settings.privacyShield,
        onCheckedChange = { checked -> onUpdateSettings { it.copy(privacyShield = checked) } },
    )

    Text("自动锁定超时", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    LockTimeoutOption.entries.forEach { option ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onUpdateSettings { it.copy(lockTimeoutSeconds = option.seconds) } }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = settings.lockTimeoutSeconds == option.seconds,
                onClick = { onUpdateSettings { it.copy(lockTimeoutSeconds = option.seconds) } },
            )
            Text(option.label, style = MaterialTheme.typography.bodyMedium)
        }
    }

    if (settings.lockEnabled) {
        OutlinedButton(onClick = onLockNow, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Lock, contentDescription = null)
            Text("  立即测试锁定")
        }
    }
}

@Composable
private fun CertTab(
    caInstalled: Boolean,
    onInstallCaCert: () -> Unit,
    onExportCaCert: () -> Unit,
    onRefreshCaStatus: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (caInstalled) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (caInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                contentDescription = null,
                tint = if (caInstalled) Color(0xFF15803D) else Color(0xFFB45309),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (caInstalled) "已检测到系统信任本地 CA" else "尚未在系统安装本地 CA 证书",
                    color = if (caInstalled) Color(0xFF166534) else Color(0xFF92400E),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (caInstalled) {
                        "WebView 主框架及 JS/API/OAuth/验证码子请求均可正常校验。"
                    } else {
                        "虽然内置了锚点证书校验，但安装用户 CA 可让所有子资源、WebSocket 与登录弹窗达到最佳兼容性。"
                    },
                    color = if (caInstalled) Color(0xFF166534) else Color(0xFF78350F),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onRefreshCaStatus) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新状态")
            }
        }
    }

    Button(onClick = onInstallCaCert, modifier = Modifier.fillMaxWidth()) {
        Text("一键安装 CA 证书到系统")
    }
    OutlinedButton(onClick = onExportCaCert, modifier = Modifier.fillMaxWidth()) {
        Text("导出 sheas-cealerEO-CA.crt 到下载目录")
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("手动安装步骤（若系统拦截一键安装）", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text("1. 点击上方「导出 sheas-cealerEO-CA.crt 到下载目录」。", style = MaterialTheme.typography.bodySmall)
            Text("2. 打开手机「设置 → 安全与隐私 → 更多安全设置 → 加密与凭据 → 安装证书 → CA 证书」。", style = MaterialTheme.typography.bodySmall)
            Text("3. 选择下载目录中的 sheas-cealerEO-CA.crt 并确认仍要安装。", style = MaterialTheme.typography.bodySmall)
            Text("4. 返回本应用后点击刷新，即可看到绿色已信任状态。", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BrowseTab(
    settings: AppSettingsSnapshot,
    onUpdateSettings: ((AppSettingsSnapshot) -> AppSettingsSnapshot) -> Unit,
    onClearCookiesAndCache: () -> Unit,
) {
    SettingSwitchRow(
        title = "允许第三方 Cookie",
        subtitle = "建议保持开启，否则 Google / GitHub / X / Discord 登录与注册可能失败",
        checked = settings.thirdPartyCookies,
        onCheckedChange = { checked -> onUpdateSettings { it.copy(thirdPartyCookies = checked) } },
    )
    SettingSwitchRow(
        title = "默认桌面版 UA（电脑版网页）",
        subtitle = "默认关闭以适配手机屏幕；部分注册/管理页可临时切换",
        checked = settings.desktopUserAgent,
        onCheckedChange = { checked -> onUpdateSettings { it.copy(desktopUserAgent = checked) } },
    )
    SettingSwitchRow(
        title = "记录浏览历史",
        subtitle = "仅保存在本机应用私有目录，不会上传",
        checked = settings.recordHistory,
        onCheckedChange = { checked -> onUpdateSettings { it.copy(recordHistory = checked) } },
    )
    HorizontalDivider()
    OutlinedButton(onClick = onClearCookiesAndCache, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Delete, contentDescription = null)
        Text("  清除所有 Cookie 与网页缓存（会退出网站登录）")
    }
    Text(
        text = "sheas-cealerEO · 代码移植贡献于Eobsyyz\n基于 SpaceTimee/Sheas-Cealer、Cealing-Host 与 xihale/snirect 构建。",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DiagnosticsTab(
    logs: String,
    hostTests: List<HostTestResult>,
    onTestHost: (String) -> Unit,
    onProbeDns: () -> Unit,
    onRefreshLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onRestartProxy: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var customHost by remember { mutableStateOf("github.com") }
    val quickHosts = listOf("github.com", "github.githubassets.com", "x.com", "pbs.twimg.com", "t.co", "i.pximg.net")

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = customHost,
            onValueChange = { customHost = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text("测试域名") },
        )
        Button(
            onClick = { onTestHost(customHost) },
            modifier = Modifier.align(Alignment.CenterVertically),
        ) { Text("测试") }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        quickHosts.forEach { host ->
            FilterChip(selected = false, onClick = { customHost = host; onTestHost(host) }, label = { Text(host) })
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onProbeDns, modifier = Modifier.weight(1f)) { Text("DNS 探测") }
        OutlinedButton(onClick = onRestartProxy, modifier = Modifier.weight(1f)) { Text("重启代理核心") }
    }

    if (hostTests.isNotEmpty()) {
        Text("诊断结果", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        hostTests.take(5).forEach { result ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(result.host, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    Text(
                        result.rawJson,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("核心日志", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        IconButton(onClick = onRefreshLogs) { Icon(Icons.Rounded.Refresh, contentDescription = "刷新日志") }
        IconButton(onClick = { clipboard.setText(AnnotatedString(logs)) }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "复制日志") }
        IconButton(onClick = onClearLogs) { Icon(Icons.Rounded.Delete, contentDescription = "清空日志") }
    }

    Text(
        text = logs.ifBlank { "暂无日志" },
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
            .padding(10.dp),
        color = Color(0xFFE2E8F0),
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
