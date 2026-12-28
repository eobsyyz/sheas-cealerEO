package cealercore

import (
	"crypto/x509"
	"encoding/json"
	"path/filepath"
	"testing"
)

func TestStartStopAndCACert(t *testing.T) {
	dir := t.TempDir()
	e := &coreEngine{}
	e.setDataDir(dir)
	t.Cleanup(func() { _ = e.stopProxy() })

	var startResp startProxyResponse
	if err := json.Unmarshal([]byte(e.startProxy(`{"port":0}`)), &startResp); err != nil {
		t.Fatalf("unmarshal start response: %v", err)
	}
	if !startResp.OK {
		t.Fatalf("expected startProxy OK, got error: %s", startResp.Error)
	}
	if startResp.Port <= 0 || startResp.Addr == "" {
		t.Fatalf("unexpected start response addr=%q port=%d", startResp.Addr, startResp.Port)
	}

	der := e.getCACertDER()
	if len(der) == 0 {
		t.Fatalf("expected non-empty CA DER bytes")
	}
	if _, err := x509.ParseCertificate(der); err != nil {
		t.Fatalf("invalid CA DER certificate: %v", err)
	}

	pemStr := e.getCACertPEM()
	if pemStr == "" {
		t.Fatalf("expected non-empty CA PEM")
	}

	var catalog ruleCatalogResponse
	if err := json.Unmarshal([]byte(e.getRulesCatalog()), &catalog); err != nil {
		t.Fatalf("unmarshal catalog: %v", err)
	}
	if !catalog.OK || len(catalog.Entries) == 0 {
		t.Fatalf("expected non-empty catalog, ok=%v entries=%d err=%s", catalog.OK, len(catalog.Entries), catalog.Error)
	}

	foundGithubAssets := false
	foundTco := false
	for _, entry := range catalog.Entries {
		if entry.Domain == "githubassets.com" && entry.URL == "https://github.com" {
			foundGithubAssets = true
		}
		if entry.Domain == "t.co" && entry.URL == "https://x.com" {
			foundTco = true
		}
	}
	if !foundGithubAssets || !foundTco {
		t.Fatalf("expected githubassets.com and t.co in catalog (githubassets=%v t.co=%v)", foundGithubAssets, foundTco)
	}

	var status statusResponse
	if err := json.Unmarshal([]byte(e.getStatus()), &status); err != nil {
		t.Fatalf("unmarshal status: %v", err)
	}
	if !status.Running || status.Port != startResp.Port {
		t.Fatalf("unexpected status: %+v", status)
	}

	var stopResp simpleResponse
	if err := json.Unmarshal([]byte(e.stopProxy()), &stopResp); err != nil {
		t.Fatalf("unmarshal stop: %v", err)
	}
	if !stopResp.OK {
		t.Fatalf("expected stopProxy OK, got %s", stopResp.Error)
	}
	if filepath.Base(dir) == "" {
		t.Fatalf("unexpected temp dir")
	}
}

func TestBuildCatalogURLMapping(t *testing.T) {
	cases := map[string]string{
		"githubassets.com":     "https://github.com",
		"githubusercontent.com": "https://github.com",
		"t.co":                 "https://x.com",
		"twimg.com":            "https://x.com",
		"pximg.net":            "https://www.pixiv.net",
		"example.org":          "https://example.org",
	}
	for domain, want := range cases {
		if got := buildCatalogURL(domain); got != want {
			t.Errorf("buildCatalogURL(%q) = %q, want %q", domain, got, want)
		}
	}
}
