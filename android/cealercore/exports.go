package cealercore

// SetDataDir sets the writable directory used for CA files, rule cache, and logs.
func SetDataDir(dir string) {
	defaultEngine.setDataDir(dir)
}

// StartProxy starts the local loopback SNI-bypass proxy and returns JSON startProxyResponse.
func StartProxy(configJSON string) string {
	return defaultEngine.startProxy(configJSON)
}

// StopProxy stops the local proxy server and releases resources.
func StopProxy() string {
	return defaultEngine.stopProxy()
}

// OnSleep notifies the proxy core that the app moved to the background.
func OnSleep() {
	defaultEngine.onSleep()
}

// OnWake notifies the proxy core that the app returned to the foreground.
func OnWake() {
	defaultEngine.onWake()
}

// OnNetworkChange clears cached IPs and resets pooled connections on connectivity change.
func OnNetworkChange() {
	defaultEngine.onNetworkChange()
}

// GetCACertPEM returns the local Root CA certificate in PEM format.
func GetCACertPEM() string {
	return defaultEngine.getCACertPEM()
}

// GetCACertDER returns the local Root CA certificate in DER bytes for Android KeyChain install.
func GetCACertDER() []byte {
	return defaultEngine.getCACertDER()
}

// GetStatus returns the proxy status as JSON.
func GetStatus() string {
	return defaultEngine.getStatus()
}

// GetLogs returns up to maxLines recent log lines joined by newline.
func GetLogs(maxLines int) string {
	return defaultEngine.getLogs(maxLines)
}

// ClearLogs clears in-memory and mirrored log buffers.
func ClearLogs() {
	defaultEngine.clearLogs()
}

// FlushLogs flushes buffered logs to disk.
func FlushLogs() {
	defaultEngine.flushLogs()
}

// ReloadRules applies updated custom JSON rules and exclude domains without restarting the proxy.
func ReloadRules(configJSON string) string {
	return defaultEngine.reloadRules(configJSON)
}

// SyncRules fetches upstream Cealing-Host.json from GitHub/GitLab/jsDelivr and hot-reloads it.
func SyncRules(urlsJSON string) string {
	return defaultEngine.syncRules(urlsJSON)
}

// ResetUpstreamRules deletes the cached upstream rules file and reloads built-in + custom rules.
func ResetUpstreamRules() string {
	return defaultEngine.resetUpstreamRules()
}

// GetRulesCatalog returns the categorized directory of all active host rules as JSON.
func GetRulesCatalog() string {
	return defaultEngine.getRulesCatalog()
}

// ProbeDNS checks configured DNS upstreams and returns diagnostic JSON.
func ProbeDNS(configJSON string) string {
	return defaultEngine.probeDNS(configJSON)
}

// TestHost runs a live direct/proxy connectivity diagnostic for host and returns JSON.
func TestHost(host, configJSON string) string {
	return defaultEngine.testHost(host, configJSON)
}
