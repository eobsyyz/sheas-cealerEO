package com.eobsyyz.sheascealereo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eobsyyz.sheascealereo.data.BookmarkItem
import com.eobsyyz.sheascealereo.data.RuleCatalogEntry
import com.eobsyyz.sheascealereo.data.RuleCatalogResponse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DirectoryScreen(
    proxyRunning: Boolean,
    proxyAddr: String,
    proxyError: String?,
    caInstalled: Boolean,
    caPromptDismissed: Boolean,
    syncing: Boolean,
    lastSyncAtMillis: Long,
    bookmarks: List<BookmarkItem>,
    catalog: RuleCatalogResponse,
    onOpenUrl: (String) -> Unit,
    onSyncRules: () -> Unit,
    onOpenCertSettings: () -> Unit,
    onDismissCaPrompt: () -> Unit,
    onRestartProxy: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("全部") }

    val categories = remember(catalog.entries) {
        val list = catalog.entries.map { it.category }.distinct().sorted()
        listOf("全部") + list
    }

    val filteredEntries = remember(catalog.entries, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        catalog.entries.filter { entry ->
            val catOk = selectedCategory == "全部" || entry.category == selectedCategory
            val qOk = q.isEmpty() ||
                entry.domain.lowercase().contains(q) ||
                entry.pattern.lowercase().contains(q) ||
                entry.category.lowercase().contains(q)
            catOk && qOk
        }.distinctBy { it.domain to it.url }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Status & quick sync card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (proxyRunning) Color(0xFF22C55E) else Color(0xFFEF4444)),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (proxyRunning) "本地直连核心运行中" else "代理核心未运行",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val subtitle = when {
                            proxyError != null -> proxyError
                            proxyRunning -> "$proxyAddr · ${catalog.hostsCount} 条 Hosts · ${catalog.alterCount} 条 SNI"
                            else -> "点击右侧尝试重启核心"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (lastSyncAtMillis > 0L) {
                            val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                            Text(
                                text = "最近同步：${fmt.format(Date(lastSyncAtMillis))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!proxyRunning) {
                        TextButton(onClick = onRestartProxy) { Text("重启") }
                    } else {
                        IconButton(onClick = onSyncRules, enabled = !syncing) {
                            if (syncing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "同步规则")
                            }
                        }
                    }
                }
            }
        }

        // CA trust recommendation card for full login/registration compatibility
        if (!caInstalled && !caPromptDismissed) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "建议安装本地 CA 证书（登录/注册必看）",
                                color = Color(0xFF92400E),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissCaPrompt, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭提示", tint = Color(0xFF92400E))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Android WebView 对部分网站的登录验证码、JS/API 子请求和 OAuth 弹窗需要系统信任用户 CA 证书才能稳定通过。",
                            color = Color(0xFF78350F),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onOpenCertSettings) {
                            Text("前往一键安装 / 导出证书")
                        }
                    }
                }
            }
        } else if (caInstalled) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFDCFCE7),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("本地 CA 证书已被系统信任，支持完整子资源与登录/注册", color = Color(0xFF166534), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Honest Pixiv upstream note
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "说明：上游 Cealing-Host 已在 1.1.4.55 移除 *.pixiv.net / *.fanbox.cc 主站规则（源站拒绝空/伪造 SNI），目前规则库保留 *pximg.net 图床直连；可在「自定义」中自行补充规则。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        // Bookmarks row
        if (bookmarks.isNotEmpty()) {
            item {
                Text(
                    text = "常用书签",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bookmarks, key = { it.url }) { bm ->
                        AssistChip(
                            onClick = { onOpenUrl(bm.url) },
                            label = { Text(bm.title, maxLines = 1) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }
        }

        // Search input + category chips
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索规则库域名（如 github、x.com、reddit）") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                    )
                }
            }
        }

        item {
            Text(
                text = "规则目录（${filteredEntries.size} 个站点）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }

        items(filteredEntries, key = { "${it.category}|${it.domain}|${it.url}" }) { entry ->
            CatalogRow(entry = entry, onClick = { onOpenUrl(entry.url) })
        }

        if (filteredEntries.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (catalog.entries.isEmpty()) "规则目录正在加载..." else "没有匹配的域名",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "sheas-cealerEO · 代码移植贡献于Eobsyyz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun CatalogRow(entry: RuleCatalogEntry, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.domain,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(entry.category)
                    if (entry.host.isNotBlank()) append(" · ${entry.host}")
                    if (entry.hasAlter) append(" · SNI:${if (entry.alterSni.isEmpty()) "空" else entry.alterSni}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = when (entry.layer) {
                    "upstream" -> Color(0xFFDBEAFE)
                    "custom" -> Color(0xFFFCE7F3)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Text(
                    text = when (entry.layer) {
                        "upstream" -> "云端"
                        "custom" -> "自定义"
                        else -> "内置"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when (entry.layer) {
                        "upstream" -> Color(0xFF1D4ED8)
                        "custom" -> Color(0xFFBE185D)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
