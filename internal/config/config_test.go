package config

import (
	"path/filepath"
	"strings"
	"testing"
)

func TestPortablePathsLiveUnderExeDir(t *testing.T) {
	base := ExeDir()
	for name, p := range map[string]string{
		"ConfigDir":      ConfigDir(),
		"ConfigFilePath": ConfigFilePath(),
		"CacheDir":       CacheDir(),
		"WebViewDataDir": WebViewDataDir(),
	} {
		rel, err := filepath.Rel(base, p)
		if err != nil || strings.HasPrefix(rel, "..") {
			t.Fatalf("%s (%s) must be inside ExeDir (%s)", name, p, base)
		}
	}

	if got := DefaultSaveDir(); got == "" {
		t.Fatal("DefaultSaveDir should not be empty")
	} else {
		t.Logf("DefaultSaveDir resolved to: %s", got)
	}
}

func TestQuickSearchesSanitizeAndPersist(t *testing.T) {
	cfgPath := filepath.Join(t.TempDir(), "config.json")
	store, err := NewStore(cfgPath)
	if err != nil {
		t.Fatalf("NewStore failed: %v", err)
	}

	next := store.Get()
	next.QuickSearches = []QuickSearchItem{
		{Name: "  初音精选  ", Query: "  hatsune_miku   solo  "},
		{Name: "dup", Query: "HATSUNE_MIKU solo"},
		{Name: "empty", Query: "   "},
		{Name: "", Query: "blue_archive"},
	}
	saved, err := store.Update(next)
	if err != nil {
		t.Fatalf("Update failed: %v", err)
	}
	if len(saved.QuickSearches) != 2 {
		t.Fatalf("expected 2 quick searches after sanitize/dedup, got %d: %+v", len(saved.QuickSearches), saved.QuickSearches)
	}
	if saved.QuickSearches[0].Name != "初音精选" || saved.QuickSearches[0].Query != "hatsune_miku solo" {
		t.Fatalf("unexpected first quick search: %+v", saved.QuickSearches[0])
	}

	reloaded, err := NewStore(cfgPath)
	if err != nil {
		t.Fatalf("reload NewStore failed: %v", err)
	}
	if len(reloaded.Get().QuickSearches) != 2 {
		t.Fatalf("expected 2 persisted quick searches, got %+v", reloaded.Get().QuickSearches)
	}
}

func TestRatingIllustrationsSanitizeAndPersist(t *testing.T) {
	cfgPath := filepath.Join(t.TempDir(), "config.json")
	store, err := NewStore(cfgPath)
	if err != nil {
		t.Fatalf("NewStore failed: %v", err)
	}

	next := store.Get()
	next.SkipDownloadDirPrompt = true
	next.WindowBackdrop = "ACRYLIC"
	next.RatingIllustrations = map[string]RatingIllustration{
		"G":       {File: "../evil/rating_g.png", Anchor: "drawer_br", OffsetX: -2500, OffsetY: 1500, RefWidth: 120, RefHeight: 9999, X: 140, Y: -10, Scale: 5.0, Rotation: 405, FlipX: true, FlipY: false, PivotX: 0, PivotY: 0, PivotCustom: true, Opacity: 0},
		"S":       {File: "rating_s.png", Anchor: "drawer_br", OffsetX: -60, OffsetY: -220, RefWidth: 1300, RefHeight: 822, Scale: 1.25, FlipX: true, FlipY: true},
		"E":       {File: "rating_e.png", Anchor: "drawer_br", OffsetX: -120, OffsetY: -240, RefWidth: -50, RefHeight: 0, Scale: 1.0, Rotation: -45},
		"invalid": {File: "bad.png", Anchor: "drawer_br", OffsetX: -120, OffsetY: -240, Scale: 1.0, Opacity: 1.0},
	}
	saved, err := store.Update(next)
	if err != nil {
		t.Fatalf("Update failed: %v", err)
	}
	if !saved.SkipDownloadDirPrompt {
		t.Fatalf("expected SkipDownloadDirPrompt=true")
	}
	if saved.WindowBackdrop != "acrylic" {
		t.Fatalf("expected WindowBackdrop=acrylic, got %q", saved.WindowBackdrop)
	}
	if len(saved.RatingIllustrations) != 3 {
		t.Fatalf("expected 3 valid rating illustrations, got %+v", saved.RatingIllustrations)
	}
	got := saved.RatingIllustrations["g"]
	if got.File != "rating_g.png" || got.Anchor != "drawer_br" || got.OffsetX != -1200 || got.OffsetY != 800 || got.RefWidth != 320 || got.RefHeight != 4320 || got.Scale != 2.5 || got.Rotation != 45 || !got.FlipX || got.FlipY || got.PivotX != 0 || got.PivotY != 0 || !got.PivotCustom || got.Opacity != 1.0 {
		t.Fatalf("unexpected sanitized illustration g: %+v", got)
	}
	gotS := saved.RatingIllustrations["s"]
	if gotS.RefWidth != 1300 || gotS.RefHeight != 822 || !gotS.FlipX || !gotS.FlipY {
		t.Fatalf("expected preserved ref dimensions (1300,822) and FlipX/FlipY for s, got %+v", gotS)
	}
	gotE := saved.RatingIllustrations["e"]
	if gotE.PivotX != 50 || gotE.PivotY != 50 || gotE.Rotation != -45 || gotE.RefWidth != 0 || gotE.RefHeight != 0 || gotE.FlipX || gotE.FlipY {
		t.Fatalf("expected default center pivot (50,50), legacy ref (0,0), and unflipped for e, got %+v", gotE)
	}

	reloaded, err := NewStore(cfgPath)
	if err != nil {
		t.Fatalf("reload NewStore failed: %v", err)
	}
	reloadedS := reloaded.Get().RatingIllustrations["s"]
	if !reloadedS.FlipX || !reloadedS.FlipY {
		t.Fatalf("expected FlipX/FlipY to persist after reload, got %+v", reloadedS)
	}

	// Verify multi-slot FilterIllustrations & SettingsIllustrations sanitize, dedup, and persist independently
	next2 := reloaded.Get()
	next2.FilterIllustrations = []RatingIllustration{
		{ID: "f1", Name: "立绘1", File: "../bad/f1.png", Anchor: "drawer_br", OffsetX: -120, OffsetY: -100, Scale: 1.5, FlipX: true},
		{ID: "f1", Name: "dup", File: "dup.png", Scale: 1.0},
		{ID: "f2", Name: "立绘2", File: "f2.webp", Scale: 0.8, FlipY: true},
	}
	next2.SettingsIllustrations = []RatingIllustration{
		{ID: "s1", Name: "设置立绘", File: "s1.png", RefWidth: 1600, RefHeight: 900, Scale: 1.2, Rotation: 30},
	}
	saved2, err := reloaded.Update(next2)
	if err != nil {
		t.Fatalf("Update multi-surface failed: %v", err)
	}
	if len(saved2.FilterIllustrations) != 2 || saved2.FilterIllustrations[0].File != "f1.png" || !saved2.FilterIllustrations[0].FlipX {
		t.Fatalf("unexpected FilterIllustrations: %+v", saved2.FilterIllustrations)
	}
	if len(saved2.SettingsIllustrations) != 1 || saved2.SettingsIllustrations[0].RefWidth != 1600 || saved2.SettingsIllustrations[0].RefHeight != 900 {
		t.Fatalf("unexpected SettingsIllustrations: %+v", saved2.SettingsIllustrations)
	}
	reloaded2, err := NewStore(cfgPath)
	if err != nil {
		t.Fatalf("reload2 failed: %v", err)
	}
	if len(reloaded2.Get().FilterIllustrations) != 2 || len(reloaded2.Get().SettingsIllustrations) != 1 {
		t.Fatalf("expected multi-surface lists to persist cleanly, got filter=%d settings=%d",
			len(reloaded2.Get().FilterIllustrations), len(reloaded2.Get().SettingsIllustrations))
	}
}
