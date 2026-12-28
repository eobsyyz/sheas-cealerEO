package proxy

import (
	"net"
	"strings"
	"sync"
)

type ipFallbackPool struct {
	match func(host string) bool
	ips   []string
}

var fallbackPools = []ipFallbackPool{
	{
		match: func(h string) bool {
			return h == "github.com" || h == "www.github.com"
		},
		ips: []string{
			"20.27.177.113",
			"20.205.243.166",
			"140.82.121.4",
			"140.82.113.4",
			"140.82.114.4",
			"140.82.112.4",
			"140.82.121.3",
		},
	},
	{
		match: func(h string) bool { return h == "api.github.com" },
		ips: []string{
			"20.205.243.168",
			"140.82.121.6",
			"140.82.113.6",
			"140.82.114.6",
		},
	},
	{
		match: func(h string) bool { return h == "codeload.github.com" },
		ips: []string{
			"20.205.243.165",
			"140.82.121.10",
			"140.82.113.10",
			"140.82.114.10",
		},
	},
	{
		match: func(h string) bool {
			return h == "githubassets.com" || strings.HasSuffix(h, ".githubassets.com")
		},
		ips: []string{
			"185.199.108.154",
			"185.199.109.154",
			"185.199.110.154",
			"185.199.111.154",
		},
	},
	{
		match: func(h string) bool {
			return h == "githubusercontent.com" || strings.HasSuffix(h, ".githubusercontent.com") ||
				h == "github.io" || strings.HasSuffix(h, ".github.io")
		},
		ips: []string{
			"185.199.108.133",
			"185.199.109.133",
			"185.199.110.133",
			"185.199.111.133",
		},
	},
	{
		match: func(h string) bool {
			return h == "x.com" || strings.HasSuffix(h, ".x.com") ||
				h == "twitter.com" || strings.HasSuffix(h, ".twitter.com") ||
				h == "t.co" || strings.HasSuffix(h, ".t.co")
		},
		ips: []string{
			"151.101.2.146",
			"151.101.66.146",
			"151.101.130.146",
			"151.101.194.146",
			"146.75.33.140",
		},
	},
	{
		match: func(h string) bool {
			return h == "twimg.com" || strings.HasSuffix(h, ".twimg.com")
		},
		ips: []string{
			"151.101.0.159",
			"151.101.64.159",
			"151.101.128.159",
			"151.101.192.159",
			"146.75.72.157",
		},
	},
	{
		match: func(h string) bool {
			return h == "pinterest.com" || strings.HasSuffix(h, ".pinterest.com") ||
				h == "pinimg.com" || strings.HasSuffix(h, ".pinimg.com")
		},
		ips: []string{
			"151.101.0.84",
			"151.101.64.84",
			"151.101.128.84",
			"151.101.192.84",
		},
	},
	{
		match: func(h string) bool {
			return h == "reddit.com" || strings.HasSuffix(h, ".reddit.com") ||
				h == "redditstatic.com" || strings.HasSuffix(h, ".redditstatic.com") ||
				h == "redd.it" || strings.HasSuffix(h, ".redd.it") ||
				h == "redditmedia.com" || strings.HasSuffix(h, ".redditmedia.com")
		},
		ips: []string{
			"146.75.33.140",
			"151.101.1.140",
			"151.101.65.140",
			"151.101.129.140",
			"151.101.193.140",
		},
	},
	{
		match: func(h string) bool {
			return h == "pximg.net" || strings.HasSuffix(h, ".pximg.net")
		},
		ips: []string{
			"210.140.139.133",
			"210.140.139.134",
			"210.140.139.135",
		},
	},
}

var (
	preferredIPMu  sync.RWMutex
	preferredIPMap = make(map[string]string)
)

func normalizeFallbackHost(host string) string {
	host = strings.TrimSpace(host)
	if h, _, err := net.SplitHostPort(host); err == nil {
		host = h
	}
	return strings.ToLower(strings.TrimSuffix(host, "."))
}

// FallbackIPsForHost returns ordered candidate IPs for host, promoting any
// recently working IP first, followed by primaryIP, then the verified pool.
// If the host has no fallback pool, it returns nil.
func FallbackIPsForHost(host, primaryIP string) []string {
	h := normalizeFallbackHost(host)
	if h == "" {
		return nil
	}
	var pool []string
	for _, p := range fallbackPools {
		if p.match(h) {
			pool = p.ips
			break
		}
	}
	if len(pool) == 0 {
		return nil
	}

	seen := make(map[string]struct{}, len(pool)+2)
	out := make([]string, 0, len(pool)+2)
	add := func(ip string) {
		ip = strings.TrimSpace(ip)
		if ip == "" || net.ParseIP(ip) == nil {
			return
		}
		if _, exists := seen[ip]; exists {
			return
		}
		seen[ip] = struct{}{}
		out = append(out, ip)
	}

	preferredIPMu.RLock()
	pref := preferredIPMap[h]
	preferredIPMu.RUnlock()

	add(pref)
	add(primaryIP)
	for _, ip := range pool {
		add(ip)
	}
	return out
}

// RecordWorkingIP caches the last reachable IP for host so subsequent dials
// try it first on the user's current network.
func RecordWorkingIP(host, ip string) {
	h := normalizeFallbackHost(host)
	ip = strings.TrimSpace(ip)
	if h == "" || ip == "" || net.ParseIP(ip) == nil {
		return
	}
	preferredIPMu.Lock()
	preferredIPMap[h] = ip
	preferredIPMu.Unlock()
}

// ClearPreferredIPs drops all cached winning IPs (e.g. on network change).
func ClearPreferredIPs() {
	preferredIPMu.Lock()
	clear(preferredIPMap)
	preferredIPMu.Unlock()
}
