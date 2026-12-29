//go:build windows

package proxy

import (
	"strings"

	"golang.org/x/sys/windows/registry"
)

// SystemProxyInfo represents proxy configuration read from Windows Internet Settings.
type SystemProxyInfo struct {
	Enabled     bool   `json:"enabled"`
	RawServer   string `json:"rawServer"`
	ResolvedURL string `json:"resolvedUrl"`
}

// DetectSystemProxy reads HKCU\Software\Microsoft\Windows\CurrentVersion\Internet Settings.
func DetectSystemProxy() SystemProxyInfo {
	k, err := registry.OpenKey(
		registry.CURRENT_USER,
		`Software\Microsoft\Windows\CurrentVersion\Internet Settings`,
		registry.QUERY_VALUE,
	)
	if err != nil {
		return SystemProxyInfo{}
	}
	defer k.Close()

	enabled, _, err := k.GetIntegerValue("ProxyEnable")
	if err != nil || enabled == 0 {
		return SystemProxyInfo{}
	}

	raw, _, err := k.GetStringValue("ProxyServer")
	if err != nil {
		return SystemProxyInfo{}
	}
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return SystemProxyInfo{}
	}

	resolved := parseWindowsProxyServer(raw)
	return SystemProxyInfo{
		Enabled:     resolved != "",
		RawServer:   raw,
		ResolvedURL: resolved,
	}
}

// parseWindowsProxyServer parses formats such as:
// - "127.0.0.1:7890"
// - "http://127.0.0.1:7890"
// - "http=127.0.0.1:7890;https=127.0.0.1:7890;socks=127.0.0.1:7891"
// - "socks=127.0.0.1:1080"
func parseWindowsProxyServer(raw string) string {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return ""
	}
	if !strings.Contains(raw, "=") {
		u, err := NormalizeProxyURL(raw)
		if err != nil {
			return ""
		}
		return u.String()
	}

	schemes := map[string]string{}
	for _, part := range strings.Split(raw, ";") {
		part = strings.TrimSpace(part)
		if part == "" {
			continue
		}
		kv := strings.SplitN(part, "=", 2)
		if len(kv) != 2 {
			continue
		}
		k := strings.ToLower(strings.TrimSpace(kv[0]))
		v := strings.TrimSpace(kv[1])
		if v != "" {
			schemes[k] = v
		}
	}

	// Prefer https -> http -> socks for HTTPS requests to Danbooru
	for _, key := range []string{"https", "http"} {
		if val, ok := schemes[key]; ok {
			u, err := NormalizeProxyURL(val)
			if err == nil {
				return u.String()
			}
		}
	}
	if val, ok := schemes["socks"]; ok {
		if !strings.Contains(val, "://") {
			val = "socks5://" + val
		}
		u, err := NormalizeProxyURL(val)
		if err == nil {
			return u.String()
		}
	}
	return ""
}
