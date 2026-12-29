package proxy

import (
	"fmt"
	"net"
	"net/http"
	"net/url"
	"os"
	"strings"
	"time"

	"danbooru-grabber/internal/config"
)

// ResolvedProxy describes the active proxy selection for diagnostics and UI display.
type ResolvedProxy struct {
	Mode   string `json:"mode"`   // "auto", "manual", "direct"
	Source string `json:"source"` // human-readable source
	URL    string `json:"url"`    // empty when direct
}

// NormalizeProxyURL parses and normalizes HTTP/HTTPS/SOCKS5 proxy addresses.
func NormalizeProxyURL(raw string) (*url.URL, error) {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return nil, fmt.Errorf("代理地址为空")
	}
	if !strings.Contains(raw, "://") {
		raw = "http://" + raw
	}

	u, err := url.Parse(raw)
	if err != nil {
		return nil, fmt.Errorf("代理地址格式错误: %w", err)
	}

	scheme := strings.ToLower(u.Scheme)
	switch scheme {
	case "http", "https":
		u.Scheme = scheme
	case "socks", "socks5", "socks5h":
		// Go's net/http natively supports socks5:// with remote hostname resolution.
		u.Scheme = "socks5"
	default:
		return nil, fmt.Errorf("不支持的代理协议 %q（仅支持 http / https / socks5）", u.Scheme)
	}

	if u.Host == "" {
		return nil, fmt.Errorf("代理地址缺少主机和端口")
	}
	return u, nil
}

// Resolve determines which proxy URL should be used for the given config.
func Resolve(cfg config.AppConfig) (ResolvedProxy, *url.URL, error) {
	switch cfg.ProxyMode {
	case "direct":
		return ResolvedProxy{Mode: "direct", Source: "直连", URL: ""}, nil, nil

	case "manual":
		if strings.TrimSpace(cfg.ProxyURL) == "" {
			return ResolvedProxy{Mode: "manual", Source: "手动代理（未填写，已回退直连）", URL: ""}, nil, nil
		}
		u, err := NormalizeProxyURL(cfg.ProxyURL)
		if err != nil {
			return ResolvedProxy{Mode: "manual", Source: "手动代理配置无效"}, nil, err
		}
		return ResolvedProxy{Mode: "manual", Source: "手动代理", URL: u.String()}, u, nil

	default: // "auto"
		// 1. Check standard environment variables first
		for _, envKey := range []string{"HTTPS_PROXY", "https_proxy", "HTTP_PROXY", "http_proxy", "ALL_PROXY", "all_proxy"} {
			if val := strings.TrimSpace(os.Getenv(envKey)); val != "" {
				if u, err := NormalizeProxyURL(val); err == nil {
					return ResolvedProxy{
						Mode:   "auto",
						Source: "环境变量 (" + envKey + ")",
						URL:    u.String(),
					}, u, nil
				}
			}
		}

		// 2. Check Windows system proxy settings
		sys := DetectSystemProxy()
		if sys.Enabled && sys.ResolvedURL != "" {
			if u, err := NormalizeProxyURL(sys.ResolvedURL); err == nil {
				return ResolvedProxy{
					Mode:   "auto",
					Source: "Windows 系统代理",
					URL:    u.String(),
				}, u, nil
			}
		}

		return ResolvedProxy{Mode: "auto", Source: "直连（未检测到系统代理）", URL: ""}, nil, nil
	}
}

// NewHTTPClient creates an HTTP client configured with the user's proxy policy.
// Pass timeout == 0 for long-running file downloads (connection/header timeouts still apply).
func NewHTTPClient(cfg config.AppConfig, timeout time.Duration) (*http.Client, ResolvedProxy, error) {
	info, proxyURL, err := Resolve(cfg)
	if err != nil {
		return nil, info, err
	}

	var proxyFn func(*http.Request) (*url.URL, error)
	if proxyURL != nil {
		proxyFn = http.ProxyURL(proxyURL)
	}

	tr := &http.Transport{
		Proxy: proxyFn,
		DialContext: (&net.Dialer{
			Timeout:   15 * time.Second,
			KeepAlive: 45 * time.Second,
		}).DialContext,
		ForceAttemptHTTP2:     true,
		MaxIdleConns:          128,
		MaxIdleConnsPerHost:   32,
		IdleConnTimeout:       90 * time.Second,
		TLSHandshakeTimeout:   15 * time.Second,
		ResponseHeaderTimeout: 30 * time.Second,
		ExpectContinueTimeout: 2 * time.Second,
	}

	return &http.Client{
		Transport: tr,
		Timeout:   timeout,
	}, info, nil
}
