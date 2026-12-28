package cealercore

import (
	"crypto/sha256"
	"encoding/hex"
	"net"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"github.com/xihale/snirect/internal/mobilebridge"
	"github.com/xihale/snirect/internal/rules"
)

type ruleCatalogEntry struct {
	Pattern  string `json:"pattern"`
	Domain   string `json:"domain"`
	URL      string `json:"url"`
	Host     string `json:"host,omitempty"`
	AlterSNI string `json:"alter_sni,omitempty"`
	HasAlter bool   `json:"has_alter"`
	Layer    string `json:"layer"`
	Category string `json:"category"`
}

type ruleCatalogResponse struct {
	OK               bool               `json:"ok"`
	ActiveLayers     []string           `json:"active_layers"`
	HostsCount       int                `json:"hosts_count"`
	AlterCount       int                `json:"alter_count"`
	ExcludedCount    int                `json:"excluded_count"`
	CacheExists      bool               `json:"cache_exists"`
	CacheUpdatedUnix int64              `json:"cache_updated_unix,omitempty"`
	CacheSizeBytes   int64              `json:"cache_size_bytes,omitempty"`
	CacheSHA256Short string             `json:"cache_sha256_short,omitempty"`
	ExcludedPatterns []string           `json:"excluded_patterns,omitempty"`
	Entries          []ruleCatalogEntry `json:"entries"`
	Error            string             `json:"error,omitempty"`
}

func (e *coreEngine) getRulesCatalog() string {
	e.mu.Lock()
	activeRules := e.rules
	dataDir := e.resolvedDataDirLocked()
	e.mu.Unlock()

	if activeRules == nil {
		loaded, err := rules.LoadLayered(rules.LoadOptions{
			UpstreamCachePath: filepath.Join(dataDir, mobilebridge.UpstreamCacheFilename),
		})
		if err != nil {
			loaded, err = rules.LoadRules()
			if err != nil {
				return mobilebridge.MarshalJSON(ruleCatalogResponse{OK: false, Error: err.Error()})
			}
		}
		activeRules = loaded
	}

	snap := activeRules.Snapshot()
	layers := make([]string, 0, len(snap.ActiveLayers))
	for _, l := range snap.ActiveLayers {
		layers = append(layers, string(l))
	}

	patternSet := make(map[string]struct{}, len(snap.Hosts)+len(snap.AlterHostname))
	for k := range snap.Hosts {
		patternSet[k] = struct{}{}
	}
	for k := range snap.AlterHostname {
		patternSet[k] = struct{}{}
	}

	entries := make([]ruleCatalogEntry, 0, len(patternSet))
	for pattern := range patternSet {
		domain := normalizeCatalogDomain(pattern)
		if domain == "" {
			continue
		}
		hostVal := snap.Hosts[pattern]
		alterVal, hasAlter := snap.AlterHostname[pattern]

		layer := string(snap.HostsLayers[pattern])
		if layer == "" {
			layer = string(snap.AlterLayers[pattern])
		}
		if layer == "" {
			layer = string(rules.LayerBuiltin)
		}

		entries = append(entries, ruleCatalogEntry{
			Pattern:  pattern,
			Domain:   domain,
			URL:      buildCatalogURL(domain),
			Host:     hostVal,
			AlterSNI: alterVal,
			HasAlter: hasAlter,
			Layer:    layer,
			Category: categorizeDomain(domain),
		})
	}

	sort.Slice(entries, func(i, j int) bool {
		if entries[i].Category != entries[j].Category {
			return entries[i].Category < entries[j].Category
		}
		return entries[i].Domain < entries[j].Domain
	})

	resp := ruleCatalogResponse{
		OK:               true,
		ActiveLayers:     layers,
		HostsCount:       len(snap.Hosts),
		AlterCount:       len(snap.AlterHostname),
		ExcludedCount:    len(snap.Exclude),
		ExcludedPatterns: snap.Exclude,
		Entries:          entries,
	}

	cachePath := filepath.Join(dataDir, mobilebridge.UpstreamCacheFilename)
	if info, err := os.Stat(cachePath); err == nil && !info.IsDir() {
		resp.CacheExists = true
		resp.CacheUpdatedUnix = info.ModTime().Unix()
		resp.CacheSizeBytes = info.Size()
		if raw, err := os.ReadFile(cachePath); err == nil {
			sum := sha256.Sum256(raw)
			resp.CacheSHA256Short = hex.EncodeToString(sum[:])[:12]
		}
	}

	return mobilebridge.MarshalJSON(resp)
}

func normalizeCatalogDomain(raw string) string {
	d := strings.ToLower(strings.TrimSpace(strings.TrimSuffix(raw, ".")))
	d = strings.TrimPrefix(d, "$")
	switch {
	case strings.HasPrefix(d, "*."):
		d = d[2:]
	case strings.HasPrefix(d, "*"):
		d = d[1:]
	}
	d = strings.TrimPrefix(d, ".")
	if d == "" || strings.Contains(d, "*") || strings.Contains(d, "^") || strings.HasPrefix(d, "#") {
		return ""
	}
	if net.ParseIP(d) != nil {
		return ""
	}
	return d
}

func buildCatalogURL(domain string) string {
	switch domain {
	case "pximg.net":
		return "https://www.pixiv.net"
	case "twimg.com":
		return "https://x.com"
	case "fbcdn.net":
		return "https://www.facebook.com"
	case "pinimg.com":
		return "https://www.pinterest.com"
	case "ggpht.com", "ytimg.com":
		return "https://www.youtube.com"
	case "githubusercontent.com", "githubassets.com":
		return "https://github.com"
	case "t.co":
		return "https://x.com"
	case "redditstatic.com", "redditmedia.com":
		return "https://www.reddit.com"
	case "patreonusercontent.com":
		return "https://www.patreon.com"
	case "gstatic.com":
		return "https://www.google.com"
	case "wikimedia.org":
		return "https://www.wikipedia.org"
	default:
		return "https://" + domain
	}
}

func categorizeDomain(d string) string {
	switch {
	case containsAny(d, "pixiv", "pximg", "fanbox", "pinterest", "pinimg", "flickr", "imgur", "behance", "patreon", "e-hentai", "exhentai", "hentaiverse", "ehwiki", "ehtracker", "gelbooru", "nyaa", "pornhub", "xvideos", "xnxx", "xhamster"):
		return "插画与媒体"
	case containsAny(d, "github", "docker", "huggingface", "vercel", "jsdelivr", "f-droid", "apkmirror", "scratch.mit.edu", "gravatar", "prismic", "archive.org"):
		return "开发与工具"
	case containsAny(d, "wikipedia", "wikimedia", "wikinews", "wiktionary", "wikibooks", "wikiversity", "wikidata", "wikiquote", "wikivoyage", "wikifunctions", "wikisource", "mediawiki", "w.wiki", "z-library", "z-lib", "archiveofourown", "urbandictionary", "bbc.", "nytimes", "nyt.com", "rfi.fr"):
		return "知识与资讯"
	case containsAny(d, "twitter", "x.com", "twimg", "facebook", "fbcdn", "instagram", "instagr", "ig.me", "bsky", "tumblr", "reddit", "redd.it", "quora", "v2ex", "telegram", "tg.dev", "t.me", "telesco.pe", "discord", "whatsapp", "ok.ru", "eyny"):
		return "社交与社区"
	case containsAny(d, "google", "youtube", "youtu.be", "googlevideo", "ggpht", "ytimg", "blogger", "android.com", "duckduckgo", "yahoo", "yimg", "ecosia", "startpage", "claude.ai", "copilot", "character.ai", "lumalabs", "arena.ai", "polymarket"):
		return "搜索与AI"
	case containsAny(d, "twitch", "vimeo", "dailymotion", "rumble", "rutube", "netflix", "disney", "bamgrid", "nicovideo", "bilibili", "spotify", "audiomack", "gamer.com.tw", "steam", "vrchat"):
		return "影音与游戏"
	case containsAny(d, "proton.me", "onedrive", "mega.", "dropbox", "pixeldrain", "amazon.", "etsy.", "okx.com"):
		return "云盘与服务"
	default:
		return "其他网站"
	}
}

func containsAny(s string, subs ...string) bool {
	for _, sub := range subs {
		if strings.Contains(s, sub) {
			return true
		}
	}
	return false
}
