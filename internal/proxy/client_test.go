package proxy

import "testing"

func TestNormalizeProxyURL(t *testing.T) {
	cases := []struct {
		in      string
		want    string
		wantErr bool
	}{
		{"127.0.0.1:7890", "http://127.0.0.1:7890", false},
		{"http://127.0.0.1:7890", "http://127.0.0.1:7890", false},
		{"socks5://127.0.0.1:1080", "socks5://127.0.0.1:1080", false},
		{"socks5h://127.0.0.1:1080", "socks5://127.0.0.1:1080", false},
		{"socks://127.0.0.1:1080", "socks5://127.0.0.1:1080", false},
		{"ftp://127.0.0.1:21", "", true},
		{"", "", true},
	}

	for _, tc := range cases {
		u, err := NormalizeProxyURL(tc.in)
		if tc.wantErr {
			if err == nil {
				t.Fatalf("NormalizeProxyURL(%q) expected error, got %v", tc.in, u)
			}
			continue
		}
		if err != nil {
			t.Fatalf("NormalizeProxyURL(%q) unexpected error: %v", tc.in, err)
		}
		if u.String() != tc.want {
			t.Fatalf("NormalizeProxyURL(%q) = %q, want %q", tc.in, u.String(), tc.want)
		}
	}
}

func TestParseWindowsProxyServer(t *testing.T) {
	if got := parseWindowsProxyServer("127.0.0.1:7890"); got != "http://127.0.0.1:7890" {
		t.Fatalf("simple host:port = %q", got)
	}
	if got := parseWindowsProxyServer("http=127.0.0.1:7890;https=127.0.0.1:7891;socks=127.0.0.1:7892"); got != "http://127.0.0.1:7891" {
		t.Fatalf("per-scheme = %q, want http://127.0.0.1:7891", got)
	}
	if got := parseWindowsProxyServer("socks=127.0.0.1:1080"); got != "socks5://127.0.0.1:1080" {
		t.Fatalf("socks-only = %q, want socks5://127.0.0.1:1080", got)
	}
}
