package com.eobsyyz.sheascealereo.data

import cealercore.Cealercore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object CoreBridge {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun setDataDir(dir: String) {
        Cealercore.setDataDir(dir)
    }

    suspend fun startProxy(config: CoreStartConfig): StartProxyResponse = withContext(Dispatchers.IO) {
        val raw = runCatching { Cealercore.startProxy(json.encodeToString(config)) }
            .getOrElse { return@withContext StartProxyResponse(ok = false, error = it.message ?: "启动失败") }
        runCatching { json.decodeFromString<StartProxyResponse>(raw) }
            .getOrElse { StartProxyResponse(ok = false, error = "解析启动响应失败: $raw") }
    }

    suspend fun stopProxy(): SimpleResponse = withContext(Dispatchers.IO) {
        val raw = runCatching { Cealercore.stopProxy() }
            .getOrElse { return@withContext SimpleResponse(ok = false, error = it.message ?: "停止失败") }
        runCatching { json.decodeFromString<SimpleResponse>(raw) }
            .getOrElse { SimpleResponse(ok = false, error = it.message ?: "解析失败") }
    }

    suspend fun getStatus(): ProxyStatusResponse = withContext(Dispatchers.IO) {
        val raw = runCatching { Cealercore.getStatus() }.getOrDefault("")
        runCatching { json.decodeFromString<ProxyStatusResponse>(raw) }
            .getOrElse { ProxyStatusResponse(lastError = raw) }
    }

    suspend fun getCACertPEM(): String = withContext(Dispatchers.IO) {
        runCatching { Cealercore.getCACertPEM() }.getOrDefault("")
    }

    suspend fun getCACertDER(): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { Cealercore.getCACertDER() }.getOrNull()
    }

    suspend fun syncRules(urls: List<String> = emptyList()): RuleSyncResponse = withContext(Dispatchers.IO) {
        val payload = if (urls.isEmpty()) "[]" else json.encodeToString(urls)
        val raw = runCatching { Cealercore.syncRules(payload) }
            .getOrElse { return@withContext RuleSyncResponse(ok = false, error = it.message ?: "同步失败") }
        runCatching { json.decodeFromString<RuleSyncResponse>(raw) }
            .getOrElse { RuleSyncResponse(ok = false, error = "解析同步响应失败: $raw") }
    }

    suspend fun reloadRules(customRulesJson: String, excludeDomains: List<String>): RuleReloadResponse =
        withContext(Dispatchers.IO) {
            val cfg = CoreStartConfig(
                customRulesJson = customRulesJson,
                excludeDomains = excludeDomains,
            )
            val raw = runCatching { Cealercore.reloadRules(json.encodeToString(cfg)) }
                .getOrElse { return@withContext RuleReloadResponse(ok = false, error = it.message ?: "重载失败") }
            runCatching { json.decodeFromString<RuleReloadResponse>(raw) }
                .getOrElse { RuleReloadResponse(ok = false, error = "解析重载响应失败: $raw") }
        }

    suspend fun resetUpstreamRules(): RuleReloadResponse = withContext(Dispatchers.IO) {
        val raw = runCatching { Cealercore.resetUpstreamRules() }
            .getOrElse { return@withContext RuleReloadResponse(ok = false, error = it.message ?: "重置失败") }
        runCatching { json.decodeFromString<RuleReloadResponse>(raw) }
            .getOrElse { RuleReloadResponse(ok = false, error = "解析重置响应失败: $raw") }
    }

    suspend fun getRulesCatalog(): RuleCatalogResponse = withContext(Dispatchers.IO) {
        val raw = runCatching { Cealercore.getRulesCatalog() }
            .getOrElse { return@withContext RuleCatalogResponse(ok = false, error = it.message ?: "读取失败") }
        runCatching { json.decodeFromString<RuleCatalogResponse>(raw) }
            .getOrElse { RuleCatalogResponse(ok = false, error = "解析目录失败") }
    }

    suspend fun testHost(host: String): String = withContext(Dispatchers.IO) {
        runCatching { Cealercore.testHost(host.trim(), "{}") }
            .getOrElse { """{"error":"${it.message ?: "检测失败"}"}""" }
    }

    suspend fun probeDNS(): String = withContext(Dispatchers.IO) {
        runCatching { Cealercore.probeDNS("{}") }
            .getOrElse { """{"error":"${it.message ?: "DNS 探测失败"}"}""" }
    }

    suspend fun getLogs(maxLines: Int = 200): String = withContext(Dispatchers.IO) {
        runCatching { Cealercore.getLogs(maxLines.toLong()) }.getOrDefault("")
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        runCatching { Cealercore.clearLogs() }
    }

    fun onSleep() {
        runCatching { Cealercore.onSleep() }
    }

    fun onWake() {
        runCatching { Cealercore.onWake() }
    }

    fun onNetworkChange() {
        runCatching { Cealercore.onNetworkChange() }
    }
}
