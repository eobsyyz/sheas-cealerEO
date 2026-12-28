package cealercore

import (
	"context"
	"encoding/json"
	"encoding/pem"
	"errors"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"runtime"
	"runtime/debug"
	"sort"
	"strings"
	"sync"
	"time"

	"github.com/xihale/snirect/internal/cert"
	"github.com/xihale/snirect/internal/config"
	coredns "github.com/xihale/snirect/internal/dns"
	"github.com/xihale/snirect/internal/keepalive"
	"github.com/xihale/snirect/internal/logger"
	"github.com/xihale/snirect/internal/mobilebridge"
	"github.com/xihale/snirect/internal/proxy"
	"github.com/xihale/snirect/internal/rules"
	"github.com/xihale/snirect/internal/update"
)

const (
	androidMemoryLimitBytes = 128 << 20 // 128 MiB soft cap
	androidGCPercent        = 80
	androidDNSCacheSize     = 1024
	androidMaxConns         = 128
	androidBufferSize       = 32768
	androidCertCacheSize    = 256
	androidSessionCacheSize = 256
	androidIdleTimeout      = 90 * time.Second
	androidDialTimeoutSec   = 15
	androidDNSTimeoutSec    = 5
)

var memoryTuneOnce sync.Once

func applyMemoryTuning() {
	memoryTuneOnce.Do(func() {
		debug.SetMemoryLimit(androidMemoryLimitBytes)
		debug.SetGCPercent(androidGCPercent)
	})
}

type androidConfig struct {
	Nameservers     []string `json:"nameservers"`
	BootstrapDNS    []string `json:"bootstrap_dns"`
	CheckHostname   string   `json:"check_hostname"`
	IPv6            bool     `json:"ipv6"`
	LogLevel        string   `json:"log_level"`
	Port            int      `json:"port"`
	MaxConns        int      `json:"max_connections"`
	DNSCacheSize    int      `json:"dns_cache_size"`
	BufferSize      int      `json:"buffer_size"`
	CustomRulesPath string   `json:"custom_rules_path,omitempty"`
	CustomRulesJSON string   `json:"custom_rules_json,omitempty"`
	ExcludeDomains  []string `json:"exclude_domains,omitempty"`
	RuleUpdateURLs  []string `json:"rule_update_urls,omitempty"`
}

type ruleReloadResponse struct {
	OK           bool     `json:"ok"`
	MatchDomains []string `json:"match_domains,omitempty"`
	Error        string   `json:"error,omitempty"`
}

type ruleSyncResponse struct {
	OK           bool     `json:"ok"`
	SourceURL    string   `json:"source_url,omitempty"`
	HostsCount   int      `json:"hosts_count,omitempty"`
	AlterCount   int      `json:"alter_count,omitempty"`
	Changed      bool     `json:"changed,omitempty"`
	MatchDomains []string `json:"match_domains,omitempty"`
	Error        string   `json:"error,omitempty"`
}

type startProxyResponse struct {
	OK           bool     `json:"ok"`
	Port         int      `json:"port,omitempty"`
	Addr         string   `json:"addr,omitempty"`
	MatchDomains []string `json:"match_domains,omitempty"`
	Error        string   `json:"error,omitempty"`
}

type simpleResponse struct {
	OK    bool   `json:"ok"`
	Error string `json:"error,omitempty"`
}

type statusResponse struct {
	Running       bool   `json:"running"`
	Port          int    `json:"port"`
	Addr          string `json:"addr"`
	UptimeSec     int64  `json:"uptime_sec"`
	StartedAtUnix int64  `json:"started_at_unix"`
	LastError     string `json:"last_error"`
}

type coreEngine struct {
	mu           sync.Mutex
	dataDir      string
	running      bool
	port         int
	addr         string
	matchDomains []string
	startedAt    time.Time
	lastError    string

	proxyServer *proxy.ProxyServer
	resolver    *coredns.Resolver
	ca          *cert.CertificateManager
	rules       *rules.Rules
	serveDone   chan struct{}

	customRulesPath string
	customRulesJSON string
	excludeDomains  []string
	ruleUpdateURLs  []string

	newRuleSyncClient func(*rules.Rules) *update.RuleSyncClient
	loadRules         func() (*rules.Rules, error)
	hookDomains       func() []string
	freeOSMemory      func()
}

var defaultEngine = &coreEngine{}

func (e *coreEngine) setDataDir(dir string) {
	dir = strings.TrimSpace(dir)
	e.mu.Lock()
	e.dataDir = dir
	e.mu.Unlock()
	globalLogSink.setDataDir(dir)
}

func (e *coreEngine) resolvedDataDirLocked() string {
	if e.dataDir != "" {
		return e.dataDir
	}
	return filepath.Join(os.TempDir(), "sheas-cealerEO")
}

func (e *coreEngine) buildCoreConfig(rawJSON string) (*config.Config, error) {
	var ac androidConfig
	if trimmed := strings.TrimSpace(rawJSON); trimmed != "" {
		if err := json.Unmarshal([]byte(trimmed), &ac); err != nil {
			return nil, fmt.Errorf("invalid config JSON: %w", err)
		}
	}

	if ac.LogLevel != "" {
		logger.SetLevel(ac.LogLevel)
	}

	nameservers := ac.Nameservers
	if len(nameservers) == 0 {
		nameservers = append([]string(nil), config.PreparsedDefaultConfig.DNS.Nameserver...)
	}
	bootstrap := ac.BootstrapDNS
	if len(bootstrap) == 0 {
		bootstrap = append([]string(nil), config.PreparsedDefaultConfig.DNS.BootstrapDNS...)
	}

	checkHostname := strings.ToLower(strings.TrimSpace(ac.CheckHostname))
	switch checkHostname {
	case "", "loose":
		checkHostname = "loose"
	case "off", "strict":
	default:
		return nil, fmt.Errorf("invalid check_hostname %q: must be off, loose, or strict", ac.CheckHostname)
	}

	maxConns := ac.MaxConns
	if maxConns <= 0 {
		maxConns = androidMaxConns
	}
	dnsCacheSize := ac.DNSCacheSize
	if dnsCacheSize <= 0 {
		dnsCacheSize = androidDNSCacheSize
	}
	bufSize := ac.BufferSize
	if bufSize <= 0 {
		bufSize = androidBufferSize
	}

	port := ac.Port
	if port < 0 || port > 65535 {
		return nil, fmt.Errorf("invalid port %d", port)
	}

	return &config.Config{
		CheckHostname: checkHostname,
		IPv6:          ac.IPv6,
		DNS: config.DNSConfig{
			Nameserver:   nameservers,
			BootstrapDNS: bootstrap,
		},
		Timeout: config.TimeoutConfig{
			Dial: androidDialTimeoutSec,
			DNS:  androidDNSTimeoutSec,
		},
		Limit: config.LimitConfig{
			MaxConns:     maxConns,
			DNSCacheSize: dnsCacheSize,
		},
		Preference: config.PreferenceConfig{
			Mode: config.IPPreferenceStandard,
		},
		Server: config.ServerConfig{
			Address:    "127.0.0.1",
			Port:       port,
			PACHost:    "127.0.0.1",
			BufferSize: bufSize,
		},
	}, nil
}

func buildMatchDomains(loadedRules *rules.Rules, hookDomains []string) []string {
	normalizeDomain := func(raw string) string {
		d := strings.ToLower(strings.TrimSpace(strings.TrimSuffix(raw, ".")))
		switch {
		case strings.HasPrefix(d, "*."):
			d = d[2:]
		case strings.HasPrefix(d, "*"):
			d = d[1:]
		}
		if d == "" || net.ParseIP(d) != nil {
			return ""
		}
		return d
	}

	var suffixes, exacts []string
	if loadedRules != nil {
		suffixes, exacts = loadedRules.ExportDomains()
	}

	domainSet := make(map[string]struct{}, len(suffixes)+len(exacts)+len(hookDomains))
	suffixSet := make(map[string]struct{}, len(suffixes))

	for _, raw := range suffixes {
		if d := normalizeDomain(raw); d != "" {
			suffixSet[d] = struct{}{}
			domainSet[d] = struct{}{}
		}
	}
	for _, raw := range exacts {
		if d := normalizeDomain(raw); d != "" {
			domainSet[d] = struct{}{}
		}
	}
	for _, raw := range hookDomains {
		d := normalizeDomain(raw)
		if d == "" {
			continue
		}
		if !rules.IsCoveredBySuffix(d, suffixSet) {
			domainSet[d] = struct{}{}
		}
	}

	out := make([]string, 0, len(domainSet))
	for d := range domainSet {
		out = append(out, d)
	}
	sort.Strings(out)
	return out
}

func (e *coreEngine) startProxy(configJSON string) string {
	installLogSink()
	applyMemoryTuning()

	e.mu.Lock()
	if e.running {
		port := e.port
		addr := e.addr
		matchDomains := append([]string(nil), e.matchDomains...)
		e.mu.Unlock()
		return mobilebridge.MarshalJSON(startProxyResponse{
			OK:           true,
			Port:         port,
			Addr:         addr,
			MatchDomains: matchDomains,
		})
	}
	dataDir := e.resolvedDataDirLocked()
	e.mu.Unlock()

	fail := func(err error) string {
		msg := err.Error()
		e.mu.Lock()
		e.lastError = msg
		e.mu.Unlock()
		logger.Control().Error("Android proxy start failed", "error", msg)
		return mobilebridge.MarshalJSON(startProxyResponse{OK: false, Error: msg})
	}

	coreCfg, err := e.buildCoreConfig(configJSON)
	if err != nil {
		return fail(err)
	}

	var parsedAC androidConfig
	if trimmed := strings.TrimSpace(configJSON); trimmed != "" {
		_ = json.Unmarshal([]byte(trimmed), &parsedAC)
	}

	if err := os.MkdirAll(dataDir, 0o700); err != nil {
		return fail(fmt.Errorf("create data dir: %w", err))
	}

	var loadedRules *rules.Rules
	if e.loadRules != nil {
		loadedRules, err = e.loadRules()
		if err != nil {
			return fail(fmt.Errorf("load rules: %w", err))
		}
	} else {
		ruleOpts := mobilebridge.BuildRuleLoadOptions(dataDir, parsedAC.CustomRulesPath, parsedAC.CustomRulesJSON, parsedAC.ExcludeDomains)
		loadedRules, err = rules.LoadLayered(ruleOpts)
		if err != nil {
			logger.Control().Warn("Layered rules load failed; falling back to built-in rules", "error", err)
			loadedRules, err = rules.LoadRules()
			if err != nil {
				return fail(fmt.Errorf("load built-in rules: %w", err))
			}
		}
	}

	hookDomainsFn := e.hookDomains
	if hookDomainsFn == nil {
		hookDomainsFn = proxy.HookDomains
	}
	matchDomains := buildMatchDomains(loadedRules, hookDomainsFn())
	if len(matchDomains) == 0 {
		return fail(errors.New("exported match domain list is empty"))
	}

	resolver := coredns.NewResolver(coreCfg, loadedRules)
	if resolver.Backend() == nil {
		_ = resolver.Close()
		return fail(fmt.Errorf("no usable DNS upstreams configured"))
	}

	caCertPath := filepath.Join(dataDir, "ca.crt")
	caKeyPath := filepath.Join(dataDir, "ca.key")
	ca, err := cert.NewCertificateManager(caCertPath, caKeyPath)
	if err != nil {
		_ = resolver.Close()
		return fail(fmt.Errorf("initialize CA: %w", err))
	}
	ca.SetMaxCacheSize(androidCertCacheSize)

	ps := proxy.NewProxyServer(coreCfg, loadedRules, ca, resolver)
	ps.SetOutboundDialer(keepalive.NewNoKeepAliveDialer(androidDialTimeoutSec * time.Second))
	ps.SetSessionCacheSize(androidSessionCacheSize)
	ps.SetIdleTimeout(androidIdleTimeout)
	if err := ps.Listen(); err != nil {
		_ = ca.Close()
		_ = resolver.Close()
		return fail(fmt.Errorf("proxy listen: %w", err))
	}

	port := coreCfg.Server.Port
	addr := fmt.Sprintf("127.0.0.1:%d", port)
	done := make(chan struct{})

	e.mu.Lock()
	if e.running {
		existingPort := e.port
		existingAddr := e.addr
		existingDomains := append([]string(nil), e.matchDomains...)
		e.mu.Unlock()
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		_ = ps.Shutdown(ctx)
		cancel()
		_ = ca.Close()
		_ = resolver.Close()
		return mobilebridge.MarshalJSON(startProxyResponse{
			OK:           true,
			Port:         existingPort,
			Addr:         existingAddr,
			MatchDomains: existingDomains,
		})
	}
	e.proxyServer = ps
	e.resolver = resolver
	e.ca = ca
	e.rules = loadedRules
	e.customRulesPath = parsedAC.CustomRulesPath
	e.customRulesJSON = parsedAC.CustomRulesJSON
	e.excludeDomains = append([]string(nil), parsedAC.ExcludeDomains...)
	e.ruleUpdateURLs = append([]string(nil), parsedAC.RuleUpdateURLs...)
	e.serveDone = done
	e.running = true
	e.port = port
	e.addr = addr
	e.matchDomains = append([]string(nil), matchDomains...)
	e.startedAt = time.Now()
	e.lastError = ""
	e.mu.Unlock()

	logger.Control().Info("Android proxy started", "addr", addr, "match_domains", len(matchDomains))

	go func() {
		defer close(done)
		err := ps.Serve()
		if err != nil {
			logger.Control().Error("Android proxy serve exited with error", "error", err)
			e.mu.Lock()
			if e.proxyServer == ps {
				e.lastError = err.Error()
				e.running = false
			}
			e.mu.Unlock()
		}
	}()

	return mobilebridge.MarshalJSON(startProxyResponse{
		OK:           true,
		Port:         port,
		Addr:         addr,
		MatchDomains: matchDomains,
	})
}

func (e *coreEngine) stopProxy() string {
	e.mu.Lock()
	ps := e.proxyServer
	resolver := e.resolver
	ca := e.ca
	done := e.serveDone
	if !e.running && ps == nil {
		e.mu.Unlock()
		return mobilebridge.MarshalJSON(simpleResponse{OK: true})
	}
	e.proxyServer = nil
	e.resolver = nil
	e.ca = nil
	e.rules = nil
	e.serveDone = nil
	e.running = false
	e.port = 0
	e.addr = ""
	e.matchDomains = nil
	e.startedAt = time.Time{}
	e.mu.Unlock()

	var errs []string
	if ps != nil {
		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		if err := ps.Shutdown(ctx); err != nil {
			errs = append(errs, err.Error())
		}
		cancel()
	}
	if done != nil {
		select {
		case <-done:
		case <-time.After(3 * time.Second):
		}
	}
	if resolver != nil {
		if err := resolver.Close(); err != nil {
			errs = append(errs, err.Error())
		}
	}
	if ca != nil {
		if err := ca.Close(); err != nil {
			errs = append(errs, err.Error())
		}
	}

	if len(errs) > 0 {
		msg := strings.Join(errs, "; ")
		e.mu.Lock()
		e.lastError = msg
		e.mu.Unlock()
		logger.Control().Error("Android proxy stop error", "error", msg)
		globalLogSink.close()
		return mobilebridge.MarshalJSON(simpleResponse{OK: false, Error: msg})
	}

	logger.Control().Info("Android proxy stopped")
	globalLogSink.close()
	return mobilebridge.MarshalJSON(simpleResponse{OK: true})
}

func (e *coreEngine) onSleep() {
	e.mu.Lock()
	ps := e.proxyServer
	freeOSMemory := e.freeOSMemory
	e.mu.Unlock()
	if ps == nil {
		return
	}
	logger.Control().Debug("Android proxy sleep quiesce")
	ps.OnSleep()
	if freeOSMemory == nil {
		freeOSMemory = debug.FreeOSMemory
	}
	freeOSMemory()
}

func (e *coreEngine) onWake() {
	e.mu.Lock()
	ps := e.proxyServer
	e.mu.Unlock()
	if ps == nil {
		return
	}
	logger.Control().Debug("Android proxy wake reset")
	ps.OnWake()
}

func (e *coreEngine) onNetworkChange() {
	e.mu.Lock()
	ps := e.proxyServer
	e.mu.Unlock()
	if ps == nil {
		return
	}
	logger.Control().Debug("Android proxy network change reset")
	ps.OnNetworkChange()
}

func (e *coreEngine) loadCACertPEM() ([]byte, error) {
	e.mu.Lock()
	if e.ca != nil {
		pemBytes := e.ca.GetRootCACertPEM()
		e.mu.Unlock()
		return pemBytes, nil
	}
	dataDir := e.resolvedDataDirLocked()
	e.mu.Unlock()

	if err := os.MkdirAll(dataDir, 0o700); err != nil {
		return nil, fmt.Errorf("create data dir: %w", err)
	}
	ca, err := cert.NewCertificateManager(
		filepath.Join(dataDir, "ca.crt"),
		filepath.Join(dataDir, "ca.key"),
	)
	if err != nil {
		return nil, err
	}
	defer func() { _ = ca.Close() }()
	return ca.GetRootCACertPEM(), nil
}

func (e *coreEngine) getCACertPEM() string {
	pemBytes, err := e.loadCACertPEM()
	if err != nil {
		e.mu.Lock()
		e.lastError = err.Error()
		e.mu.Unlock()
		logger.System().Error("get CA cert PEM failed", "error", err)
		return ""
	}
	return string(pemBytes)
}

func (e *coreEngine) getCACertDER() []byte {
	pemBytes, err := e.loadCACertPEM()
	if err != nil || len(pemBytes) == 0 {
		return nil
	}
	block, _ := pem.Decode(pemBytes)
	if block == nil {
		return nil
	}
	return block.Bytes
}

func (e *coreEngine) getStatus() string {
	e.mu.Lock()
	resp := statusResponse{
		Running:   e.running,
		Port:      e.port,
		Addr:      e.addr,
		LastError: e.lastError,
	}
	if e.running && !e.startedAt.IsZero() {
		resp.UptimeSec = int64(time.Since(e.startedAt).Seconds())
		resp.StartedAtUnix = e.startedAt.Unix()
	}
	e.mu.Unlock()
	return mobilebridge.MarshalJSON(resp)
}

func (e *coreEngine) getLogs(maxLines int) string {
	return globalLogSink.getLogs(maxLines)
}

func (e *coreEngine) clearLogs() {
	globalLogSink.clear()
}

func (e *coreEngine) flushLogs() {
	globalLogSink.flush()
}

func (e *coreEngine) reloadRules(configJSON string) string {
	e.mu.Lock()
	dataDir := e.resolvedDataDirLocked()
	current := mobilebridge.RuleState{
		CustomRulesPath: e.customRulesPath,
		CustomRulesJSON: e.customRulesJSON,
		ExcludeDomains:  append([]string(nil), e.excludeDomains...),
		RuleUpdateURLs:  append([]string(nil), e.ruleUpdateURLs...),
	}
	activeRules := e.rules
	hookDomainsFn := e.hookDomains
	e.mu.Unlock()

	if hookDomainsFn == nil {
		hookDomainsFn = proxy.HookDomains
	}

	var matchDomains []string
	res, err := mobilebridge.ReloadRules(mobilebridge.ReloadRulesInput{
		DataDir:     dataDir,
		ConfigJSON:  configJSON,
		Current:     current,
		ActiveRules: activeRules,
		Validate: func(next *rules.Rules) error {
			matchDomains = buildMatchDomains(next, hookDomainsFn())
			if len(matchDomains) == 0 {
				return errors.New("exported match domain list is empty")
			}
			return nil
		},
	})
	if err != nil {
		return mobilebridge.MarshalJSON(ruleReloadResponse{OK: false, Error: err.Error()})
	}

	e.mu.Lock()
	e.customRulesPath = res.State.CustomRulesPath
	e.customRulesJSON = res.State.CustomRulesJSON
	e.excludeDomains = res.State.ExcludeDomains
	e.ruleUpdateURLs = res.State.RuleUpdateURLs
	e.matchDomains = matchDomains
	e.mu.Unlock()

	runtime.GC()
	logger.Control().Info("Android rules reloaded", "match_domains", len(matchDomains))
	return mobilebridge.MarshalJSON(ruleReloadResponse{OK: true, MatchDomains: matchDomains})
}

func (e *coreEngine) syncRules(urlsJSON string) string {
	urls, err := mobilebridge.ParseRuleURLs(urlsJSON)
	if err != nil {
		return mobilebridge.MarshalJSON(ruleSyncResponse{OK: false, Error: err.Error()})
	}

	e.mu.Lock()
	dataDir := e.resolvedDataDirLocked()
	activeRules := e.rules
	fallbackURLs := append([]string(nil), e.ruleUpdateURLs...)
	clientFactory := e.newRuleSyncClient
	e.mu.Unlock()

	var newClient func(*rules.Rules, *net.Dialer) *update.RuleSyncClient
	if clientFactory != nil {
		newClient = func(r *rules.Rules, _ *net.Dialer) *update.RuleSyncClient {
			return clientFactory(r)
		}
	}

	res, err := mobilebridge.SyncUpstreamRules(context.Background(), mobilebridge.SyncUpstreamRulesInput{
		DataDir:      dataDir,
		URLs:         urls,
		FallbackURLs: fallbackURLs,
		Timeout:      45 * time.Second,
		ActiveRules:  activeRules,
		NewClient:    newClient,
		EnsureDir:    true,
	})
	if err != nil {
		return mobilebridge.MarshalJSON(ruleSyncResponse{OK: false, Error: err.Error()})
	}

	var rr ruleReloadResponse
	if err := json.Unmarshal([]byte(e.reloadRules("")), &rr); err != nil {
		return mobilebridge.MarshalJSON(ruleSyncResponse{OK: false, Error: fmt.Sprintf("parse reload response: %v", err)})
	}
	if !rr.OK {
		return mobilebridge.MarshalJSON(ruleSyncResponse{OK: false, Error: rr.Error})
	}

	logger.Control().Info("Android upstream rules synced", "source", res.SourceURL, "hosts", res.HostsCount)
	return mobilebridge.MarshalJSON(ruleSyncResponse{
		OK:           true,
		SourceURL:    res.SourceURL,
		HostsCount:   res.HostsCount,
		AlterCount:   res.AlterCount,
		Changed:      res.Changed,
		MatchDomains: rr.MatchDomains,
	})
}

func (e *coreEngine) resetUpstreamRules() string {
	e.mu.Lock()
	dataDir := e.resolvedDataDirLocked()
	e.mu.Unlock()

	if err := mobilebridge.ResetUpstreamRulesCache(dataDir); err != nil {
		return mobilebridge.MarshalJSON(simpleResponse{OK: false, Error: fmt.Errorf("remove upstream cache: %w", err).Error()})
	}
	return e.reloadRules("")
}
