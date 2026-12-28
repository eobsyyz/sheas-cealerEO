package proxy

import "testing"

func TestFallbackIPsForHost(t *testing.T) {
	ClearPreferredIPs()
	t.Cleanup(ClearPreferredIPs)

	cands := FallbackIPsForHost("github.com", "20.27.177.113")
	if len(cands) < 3 {
		t.Fatalf("expected >= 3 fallback candidates for github.com, got %v", cands)
	}
	if cands[0] != "20.27.177.113" {
		t.Fatalf("expected primary IP first, got %v", cands)
	}

	// Ensure no duplicates.
	seen := map[string]bool{}
	for _, ip := range cands {
		if seen[ip] {
			t.Fatalf("duplicate IP %s in %v", ip, cands)
		}
		seen[ip] = true
	}

	// Recording a winning IP promotes it to index 0.
	RecordWorkingIP("github.com", "140.82.113.4")
	promoted := FallbackIPsForHost("github.com", "20.27.177.113")
	if promoted[0] != "140.82.113.4" {
		t.Fatalf("expected winning IP promoted first, got %v", promoted)
	}

	// X, t.co, twimg, and githubassets all have pools.
	for _, h := range []string{"x.com", "api.x.com", "t.co", "pbs.twimg.com", "github.githubassets.com", "i.pximg.net"} {
		if got := FallbackIPsForHost(h, ""); len(got) == 0 {
			t.Fatalf("expected fallback pool for %s", h)
		}
	}

	if got := FallbackIPsForHost("example.invalid", ""); got != nil {
		t.Fatalf("expected nil pool for unknown host, got %v", got)
	}

	ClearPreferredIPs()
	afterClear := FallbackIPsForHost("github.com", "20.27.177.113")
	if afterClear[0] != "20.27.177.113" {
		t.Fatalf("expected primary IP restored after clear, got %v", afterClear)
	}
}
