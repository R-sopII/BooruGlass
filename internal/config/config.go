package config

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"sync"
)

const (
	AppDirName = "DanbooruGrabber"
)

// QuickSearchItem represents a user-saved shortcut tag search.
type QuickSearchItem struct {
	Name  string `json:"name,omitempty"`
	Query string `json:"query"`
}

// RatingIllustration stores a user-uploaded transparent image for either a Filter rating slot (g/s/q/e)
// or a multi-slot always-visible illustration on the Filter dropdown / Settings drawer.
// Position is anchored to the target panel's bottom-right corner ("drawer_br") in CSS pixels.
// Settings drawer illustrations scale proportionally using RefWidth/RefHeight when the window resizes;
// Filter dropdown illustrations stay fixed-size relative to the fixed-size Filter popover.
type RatingIllustration struct {
	ID          string  `json:"id,omitempty"`          // unique id for always-visible multi-illustrations (empty for rating-bound g/s/q/e)
	Name        string  `json:"name,omitempty"`        // optional display label for multi-illustrations
	File        string  `json:"file,omitempty"`
	Anchor      string  `json:"anchor,omitempty"`      // "drawer_br" (pixels relative to panel bottom-right corner)
	OffsetX     float64 `json:"offsetX"`               // px relative to panel bottom-right corner (-1200..2400)
	OffsetY     float64 `json:"offsetY"`               // px relative to panel bottom-right corner (-2000..800)
	RefWidth    float64 `json:"refWidth,omitempty"`    // stage reference width when placed (0 = legacy default, else 320..7680)
	RefHeight   float64 `json:"refHeight,omitempty"`   // stage reference height when placed (0 = legacy default, else 240..4320)
	X           float64 `json:"x,omitempty"`           // legacy 0..100% (auto-migrated by frontend when Anchor == "")
	Y           float64 `json:"y,omitempty"`           // legacy 0..100% (auto-migrated by frontend when Anchor == "")
	Scale       float64 `json:"scale"`                 // 0.25..2.5
	Rotation    float64 `json:"rotation"`              // degrees (-180..180)
	FlipX       bool    `json:"flipX,omitempty"`       // horizontal mirror flip
	FlipY       bool    `json:"flipY,omitempty"`       // vertical mirror flip
	PivotX      float64 `json:"pivotX"`                // image anchor point X in % (0..100, default 50)
	PivotY      float64 `json:"pivotY"`                // image anchor point Y in % (0..100, default 50)
	PivotCustom bool    `json:"pivotCustom,omitempty"` // distinguishes explicit (0,0) from legacy unset zero-value
	Opacity     float64 `json:"opacity"`               // 0.1..1.0
}

// AppConfig holds all user-configurable settings persisted locally.
type AppConfig struct {
	SaveDir                     string                        `json:"saveDir"`
	SubfolderByTag              bool                          `json:"subfolderByTag"`
	SkipExisting                bool                          `json:"skipExisting"`
	SkipDownloadDirPrompt       bool                          `json:"skipDownloadDirPrompt"` // false = prompt download dir each time; true = save directly to SaveDir
	NamingMode                  string                        `json:"namingMode"`            // "id_artist", "id", "id_tags"
	ProxyMode                   string                        `json:"proxyMode"`             // "auto", "manual", "direct"
	ProxyURL                    string                        `json:"proxyUrl"`              // e.g. "http://127.0.0.1:7890" or "socks5://127.0.0.1:1080"
	SourceID                    string                        `json:"sourceId"`              // active source adapter id
	BaseURL                     string                        `json:"baseUrl"`               // default "https://danbooru.donmai.us"
	Username                    string                        `json:"username"`              // optional Danbooru username
	APIKey                      string                        `json:"apiKey"`                // optional Danbooru API key
	MaxAPITags                  int                           `json:"maxApiTags"`            // default 2 (anonymous/member), 6+ for Gold/higher
	Concurrency                 int                           `json:"concurrency"`           // 1..6, default 3
	PerPage                     int                           `json:"perPage"`               // 10..100, default 40
	DefaultRatings              []string                      `json:"defaultRatings"`        // subset of ["g","s","q","e"]
	DefaultMediaType            string                        `json:"defaultMediaType"`      // "all", "static", "animated"
	DownloadQuality             string                        `json:"downloadQuality"`       // "original", "sample"
	BlockedTags                 []string                      `json:"blockedTags"`           // tags filtered out locally from search results
	QuickSearches               []QuickSearchItem             `json:"quickSearches"`                   // saved shortcut searches
	RatingIllustrations         map[string]RatingIllustration `json:"ratingIllustrations"`             // Filter panel: per-rating ("g","s","q","e") illustrations (fixed size)
	FilterIllustrations         []RatingIllustration          `json:"filterIllustrations"`             // Filter panel: always-visible multi-illustrations (fixed size)
	SettingsIllustrations       []RatingIllustration          `json:"settingsIllustrations"`           // Settings drawer: always-visible multi-illustrations (window-adaptive scale)
	ShowTagTranslation          bool                          `json:"showTagTranslation"`              // show Chinese translations alongside English tags
	ThemeMode                   string                        `json:"themeMode"`             // "dark" or "light"
	WindowBackdrop              string                        `json:"windowBackdrop"`        // "mica" | "mica_alt" | "acrylic" | "none"
	WindowBackdropOpacity       int                           `json:"windowBackdropOpacity"` // 0..95 background tint opacity (%) for Mica/Acrylic
	WindowBackdropOpacityCustom bool                          `json:"windowBackdropOpacityCustom,omitempty"`
}

// ExeDir returns the directory containing the running executable.
// All portable application folders (config, cache, downloads) live here so nothing is written to C:.
func ExeDir() string {
	if exe, err := os.Executable(); err == nil && exe != "" {
		if resolved, err := filepath.EvalSymlinks(exe); err == nil && resolved != "" {
			exe = resolved
		}
		return filepath.Clean(filepath.Dir(exe))
	}
	if cwd, err := os.Getwd(); err == nil && cwd != "" {
		return filepath.Clean(cwd)
	}
	return "."
}

// ConfigDir returns the portable configuration folder alongside the executable.
func ConfigDir() string {
	return filepath.Join(ExeDir(), "config")
}

// ConfigFilePath returns the portable config.json path alongside the executable.
func ConfigFilePath() string {
	return filepath.Join(ConfigDir(), "config.json")
}

// IllustrationsDir returns the portable folder storing custom rating illustrations next to config.json.
func IllustrationsDir() string {
	return filepath.Join(ConfigDir(), "illustrations")
}

// CacheDir returns the portable cache directory alongside the executable.
func CacheDir() string {
	return filepath.Join(ExeDir(), "cache")
}

// WebViewDataDir returns the portable WebView2 user-data directory alongside the executable.
func WebViewDataDir() string {
	return filepath.Join(CacheDir(), "webview2")
}

// DefaultSaveDir returns the OS Pictures folder (via Windows FOLDERID_Pictures),
// falling back to a portable downloads folder alongside the executable.
func DefaultSaveDir() string {
	if pics := SystemPicturesDir(); pics != "" {
		return pics
	}
	return filepath.Join(ExeDir(), "downloads")
}

// DefaultConfig returns a clean initial configuration.
func DefaultConfig() AppConfig {
	return AppConfig{
		SaveDir:               DefaultSaveDir(),
		SubfolderByTag:        true,
		SkipExisting:          true,
		NamingMode:            "id_artist",
		ProxyMode:             "auto",
		ProxyURL:              "",
		SourceID:              "danbooru",
		BaseURL:               "https://danbooru.donmai.us",
		Username:              "",
		APIKey:                "",
		MaxAPITags:            2,
		Concurrency:           3,
		PerPage:               40,
		DefaultRatings:        []string{"g", "s"},
		DefaultMediaType:      "all",
		DownloadQuality:       "original",
		BlockedTags:           []string{},
		QuickSearches:         []QuickSearchItem{},
		RatingIllustrations:   map[string]RatingIllustration{},
		FilterIllustrations:   []RatingIllustration{},
		SettingsIllustrations: []RatingIllustration{},
		ShowTagTranslation:    true,
		ThemeMode:             "dark",
		WindowBackdrop:        "mica",
		WindowBackdropOpacity: 36,
	}
}

// Sanitize fills defaults and clamps out-of-range values.
func (c *AppConfig) Sanitize() {
	c.SaveDir = strings.TrimSpace(c.SaveDir)
	if c.SaveDir == "" {
		c.SaveDir = DefaultSaveDir()
	}

	switch c.NamingMode {
	case "id", "id_artist", "id_tags":
	default:
		c.NamingMode = "id_artist"
	}

	switch c.ProxyMode {
	case "auto", "manual", "direct":
	default:
		c.ProxyMode = "auto"
	}
	c.ProxyURL = strings.TrimSpace(c.ProxyURL)

	switch strings.ToLower(strings.TrimSpace(c.SourceID)) {
	case "danbooru", "safebooru_dan", "sakugabooru", "yandere":
		c.SourceID = strings.ToLower(strings.TrimSpace(c.SourceID))
	case "yandere_safe":
		c.SourceID = "yandere"
	default:
		c.SourceID = "danbooru"
	}

	c.BaseURL = strings.TrimRight(strings.TrimSpace(c.BaseURL), "/")
	if c.BaseURL == "" || (!strings.HasPrefix(c.BaseURL, "https://") && !strings.HasPrefix(c.BaseURL, "http://")) {
		c.BaseURL = "https://danbooru.donmai.us"
	}

	c.Username = strings.TrimSpace(c.Username)
	c.APIKey = strings.TrimSpace(c.APIKey)

	if c.MaxAPITags < 1 {
		c.MaxAPITags = 2
	}
	if c.MaxAPITags > 20 {
		c.MaxAPITags = 20
	}

	if c.Concurrency < 1 {
		c.Concurrency = 3
	}
	if c.Concurrency > 6 {
		c.Concurrency = 6
	}

	if c.PerPage < 10 {
		c.PerPage = 40
	}
	if c.PerPage > 100 {
		c.PerPage = 100
	}

	validRatings := make([]string, 0, 4)
	seen := map[string]bool{}
	for _, r := range c.DefaultRatings {
		r = strings.ToLower(strings.TrimSpace(r))
		if (r == "g" || r == "s" || r == "q" || r == "e") && !seen[r] {
			seen[r] = true
			validRatings = append(validRatings, r)
		}
	}
	c.DefaultRatings = validRatings

	switch c.DefaultMediaType {
	case "all", "static", "animated":
	default:
		c.DefaultMediaType = "all"
	}

	switch c.DownloadQuality {
	case "original", "sample":
	default:
		c.DownloadQuality = "original"
	}

	cleanedBlocked := make([]string, 0, len(c.BlockedTags))
	seenBlocked := map[string]bool{}
	for _, raw := range c.BlockedTags {
		for _, tok := range strings.FieldsFunc(raw, func(r rune) bool {
			return r == ',' || r == '，' || r == '\n' || r == '\r' || r == '\t' || r == ' '
		}) {
			t := strings.ToLower(strings.TrimSpace(tok))
			t = strings.TrimPrefix(t, "-")
			if t != "" && !seenBlocked[t] {
				seenBlocked[t] = true
				cleanedBlocked = append(cleanedBlocked, t)
			}
		}
	}
	c.BlockedTags = cleanedBlocked

	cleanedQS := make([]QuickSearchItem, 0, len(c.QuickSearches))
	seenQS := map[string]bool{}
	for _, item := range c.QuickSearches {
		q := strings.Join(strings.Fields(strings.TrimSpace(item.Query)), " ")
		if q == "" {
			continue
		}
		key := strings.ToLower(q)
		if seenQS[key] {
			continue
		}
		seenQS[key] = true
		cleanedQS = append(cleanedQS, QuickSearchItem{
			Name:  strings.TrimSpace(item.Name),
			Query: q,
		})
	}
	c.QuickSearches = cleanedQS

	cleanedIllus := map[string]RatingIllustration{}
	for k, v := range c.RatingIllustrations {
		r := strings.ToLower(strings.TrimSpace(k))
		if r != "g" && r != "s" && r != "q" && r != "e" {
			continue
		}
		if item, ok := sanitizeIllustrationItem(v, false); ok {
			cleanedIllus[r] = item
		}
	}
	c.RatingIllustrations = cleanedIllus
	c.FilterIllustrations = sanitizeIllustrationList(c.FilterIllustrations, "filter")
	c.SettingsIllustrations = sanitizeIllustrationList(c.SettingsIllustrations, "settings")

	switch strings.ToLower(strings.TrimSpace(c.ThemeMode)) {
	case "light", "dark":
		c.ThemeMode = strings.ToLower(strings.TrimSpace(c.ThemeMode))
	default:
		c.ThemeMode = "dark"
	}

	switch strings.ToLower(strings.TrimSpace(c.WindowBackdrop)) {
	case "mica", "mica_alt", "acrylic", "none":
		c.WindowBackdrop = strings.ToLower(strings.TrimSpace(c.WindowBackdrop))
	default:
		c.WindowBackdrop = "mica"
	}

	if !c.WindowBackdropOpacityCustom && c.WindowBackdropOpacity == 0 {
		c.WindowBackdropOpacity = 36
	} else {
		c.WindowBackdropOpacityCustom = true
	}
	if c.WindowBackdropOpacity < 0 {
		c.WindowBackdropOpacity = 0
	} else if c.WindowBackdropOpacity > 95 {
		c.WindowBackdropOpacity = 95
	}
}

// Store manages thread-safe access and disk persistence for AppConfig.
type Store struct {
	mu   sync.RWMutex
	path string
	cfg  AppConfig
}

// NewStore loads configuration from disk (or creates defaults if missing).
func NewStore(customPath string) (*Store, error) {
	path := customPath
	if path == "" {
		path = ConfigFilePath()
	}

	cfg := DefaultConfig()
	existed := false
	if data, err := os.ReadFile(path); err == nil {
		existed = true
		if err := json.Unmarshal(data, &cfg); err == nil {
			cfg.Sanitize()
		}
	}
	cfg.Sanitize()

	s := &Store{
		path: path,
		cfg:  cfg,
	}
	if !existed {
		_, _ = s.Update(cfg)
	}
	return s, nil
}

// Get returns a copy of the current configuration.
func (s *Store) Get() AppConfig {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return s.GetUnlocked()
}

// Update replaces and saves the configuration atomically.
func (s *Store) Update(next AppConfig) (AppConfig, error) {
	next.Sanitize()

	s.mu.Lock()
	defer s.mu.Unlock()

	if err := os.MkdirAll(filepath.Dir(s.path), 0o755); err != nil {
		return s.cfg, err
	}
	data, err := json.MarshalIndent(next, "", "  ")
	if err != nil {
		return s.cfg, err
	}

	tmpPath := s.path + ".tmp"
	if err := os.WriteFile(tmpPath, data, 0o600); err != nil {
		return s.cfg, err
	}
	if err := os.Rename(tmpPath, s.path); err != nil {
		// Fallback for Windows overwrite semantics if needed
		_ = os.Remove(s.path)
		if err2 := os.Rename(tmpPath, s.path); err2 != nil {
			_ = os.Remove(tmpPath)
			return s.cfg, err2
		}
	}

	s.cfg = next
	return s.GetUnlocked(), nil
}

func (s *Store) GetUnlocked() AppConfig {
	cp := s.cfg
	if s.cfg.DefaultRatings != nil {
		cp.DefaultRatings = append([]string(nil), s.cfg.DefaultRatings...)
	}
	if s.cfg.BlockedTags != nil {
		cp.BlockedTags = append([]string(nil), s.cfg.BlockedTags...)
	} else {
		cp.BlockedTags = []string{}
	}
	if s.cfg.QuickSearches != nil {
		cp.QuickSearches = append([]QuickSearchItem(nil), s.cfg.QuickSearches...)
	} else {
		cp.QuickSearches = []QuickSearchItem{}
	}
	cp.RatingIllustrations = make(map[string]RatingIllustration, len(s.cfg.RatingIllustrations))
	for k, v := range s.cfg.RatingIllustrations {
		cp.RatingIllustrations[k] = v
	}
	if s.cfg.FilterIllustrations != nil {
		cp.FilterIllustrations = append([]RatingIllustration(nil), s.cfg.FilterIllustrations...)
	} else {
		cp.FilterIllustrations = []RatingIllustration{}
	}
	if s.cfg.SettingsIllustrations != nil {
		cp.SettingsIllustrations = append([]RatingIllustration(nil), s.cfg.SettingsIllustrations...)
	} else {
		cp.SettingsIllustrations = []RatingIllustration{}
	}
	return cp
}

func sanitizeIllustrationItem(v RatingIllustration, keepMeta bool) (RatingIllustration, bool) {
	file := filepath.Base(strings.TrimSpace(v.File))
	if file == "" || file == "." || file == ".." {
		return RatingIllustration{}, false
	}
	anchor := strings.ToLower(strings.TrimSpace(v.Anchor))
	if anchor != "" && anchor != "drawer_br" {
		anchor = "drawer_br"
	}
	ox := v.OffsetX
	if ox < -1200 {
		ox = -1200
	} else if ox > 2400 {
		ox = 2400
	}
	oy := v.OffsetY
	if oy < -2000 {
		oy = -2000
	} else if oy > 800 {
		oy = 800
	}
	refW := v.RefWidth
	if !(refW > 0) {
		refW = 0
	} else if refW < 320 {
		refW = 320
	} else if refW > 7680 {
		refW = 7680
	}
	refH := v.RefHeight
	if !(refH > 0) {
		refH = 0
	} else if refH < 240 {
		refH = 240
	} else if refH > 4320 {
		refH = 4320
	}
	x := v.X
	if x < 0 {
		x = 0
	} else if x > 100 {
		x = 100
	}
	y := v.Y
	if y < 0 {
		y = 0
	} else if y > 100 {
		y = 100
	}
	scale := v.Scale
	if scale <= 0 {
		scale = 1.0
	} else if scale < 0.25 {
		scale = 0.25
	} else if scale > 2.5 {
		scale = 2.5
	}
	rot := v.Rotation
	for rot > 180 {
		rot -= 360
	}
	for rot < -180 {
		rot += 360
	}
	px, py := v.PivotX, v.PivotY
	pivotCustom := v.PivotCustom
	if !pivotCustom && px == 0 && py == 0 {
		px, py = 50, 50
	} else {
		pivotCustom = true
	}
	if px < 0 {
		px = 0
	} else if px > 100 {
		px = 100
	}
	if py < 0 {
		py = 0
	} else if py > 100 {
		py = 100
	}
	opacity := v.Opacity
	if opacity <= 0 {
		opacity = 1.0
	} else if opacity < 0.1 {
		opacity = 0.1
	} else if opacity > 1.0 {
		opacity = 1.0
	}
	out := RatingIllustration{
		File:        file,
		Anchor:      anchor,
		OffsetX:     ox,
		OffsetY:     oy,
		RefWidth:    refW,
		RefHeight:   refH,
		X:           x,
		Y:           y,
		Scale:       scale,
		Rotation:    rot,
		FlipX:       v.FlipX,
		FlipY:       v.FlipY,
		PivotX:      px,
		PivotY:      py,
		PivotCustom: pivotCustom,
		Opacity:     opacity,
	}
	if keepMeta {
		out.ID = strings.TrimSpace(v.ID)
		name := strings.TrimSpace(v.Name)
		if runes := []rune(name); len(runes) > 36 {
			name = string(runes[:36])
		}
		out.Name = name
	}
	return out, true
}

func sanitizeIllustrationList(items []RatingIllustration, prefix string) []RatingIllustration {
	const maxPerSurface = 20
	cleaned := make([]RatingIllustration, 0, len(items))
	seen := make(map[string]bool, len(items))
	for i, raw := range items {
		if len(cleaned) >= maxPerSurface {
			break
		}
		item, ok := sanitizeIllustrationItem(raw, true)
		if !ok {
			continue
		}
		if item.ID == "" {
			item.ID = prefix + "_" + strings.TrimSuffix(item.File, filepath.Ext(item.File))
		}
		if seen[item.ID] {
			continue
		}
		seen[item.ID] = true
		if item.Anchor == "" {
			item.Anchor = "drawer_br"
		}
		_ = i
		cleaned = append(cleaned, item)
	}
	return cleaned
}

// IllustrationsDir returns the illustrations storage directory next to this store's config file.
func (s *Store) IllustrationsDir() string {
	return filepath.Join(filepath.Dir(s.path), "illustrations")
}

// ConfigPath returns the path to the config file on disk.
func (s *Store) ConfigPath() string {
	return s.path
}
