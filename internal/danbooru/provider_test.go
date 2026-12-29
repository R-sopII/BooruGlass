package danbooru

import (
	"net/url"
	"testing"

	"danbooru-grabber/internal/config"
)

func TestParseMoebooruPosts(t *testing.T) {
	raw := `[
		{
			"id": 389120,
			"tags": "hatsune_miku wlop blue_hair highres",
			"created_at": 1700000000,
			"score": 88,
			"file_size": 2048000,
			"file_url": "//konachan.net/image/abc/Konachan.com%20-%20389120.png",
			"sample_url": "/sample/abc/sample.jpg",
			"preview_url": "https://konachan.net/data/preview/ab/cd/abc.jpg",
			"width": 1920,
			"height": 1080,
			"rating": "s",
			"status": "active"
		},
		{
			"id": 999999,
			"tags": "deleted_post",
			"file_url": "https://konachan.net/image/del.png",
			"rating": "s",
			"status": "deleted"
		}
	]`
	posts, err := parseMoebooruPosts([]byte(raw), "https://konachan.net")
	if err != nil {
		t.Fatalf("parseMoebooruPosts failed: %v", err)
	}
	if len(posts) != 1 {
		t.Fatalf("expected 1 active post, got %d", len(posts))
	}
	p := posts[0]
	if p.Rating != "g" {
		t.Fatalf("expected Moebooru rating 's' normalized to 'g', got %q", p.Rating)
	}
	if p.FileURL != "https://konachan.net/image/abc/Konachan.com%20-%20389120.png" {
		t.Fatalf("unexpected protocol-relative normalization: %q", p.FileURL)
	}
	if p.LargeFileURL != "https://konachan.net/sample/abc/sample.jpg" {
		t.Fatalf("unexpected relative sample URL: %q", p.LargeFileURL)
	}
	if p.FileExt != "png" {
		t.Fatalf("expected derived file ext 'png', got %q", p.FileExt)
	}
	if p.TagStringCharacter == "" {
		t.Fatalf("expected hatsune_miku classified into characters via tagdict")
	}
}

func TestParseGelbooruPosts(t *testing.T) {
	// Empty body => 0 results without error
	empty, err := parseGelbooruPosts([]byte("   "), "https://safebooru.org")
	if err != nil || len(empty) != 0 {
		t.Fatalf("expected empty slice on empty body, got len=%d err=%v", len(empty), err)
	}

	raw := `[
		{
			"id": 5123456,
			"directory": 4123,
			"image": "sample_art.png",
			"width": 1200,
			"height": 1600,
			"rating": "safe",
			"sample": true,
			"score": "42",
			"tags": "hatsune_miku &lt;3 solo",
			"change": 1700000100
		}
	]`
	posts, err := parseGelbooruPosts([]byte(raw), "https://safebooru.org")
	if err != nil {
		t.Fatalf("parseGelbooruPosts failed: %v", err)
	}
	if len(posts) != 1 {
		t.Fatalf("expected 1 post, got %d", len(posts))
	}
	p := posts[0]
	if p.Rating != "g" {
		t.Fatalf("expected Gelbooru rating 'safe' normalized to 'g', got %q", p.Rating)
	}
	if p.Score != 42 {
		t.Fatalf("expected string score '42' parsed as 42, got %d", p.Score)
	}
	if p.FileURL != "https://safebooru.org/images/4123/sample_art.png" {
		t.Fatalf("unexpected synthesized file URL: %q", p.FileURL)
	}
	if p.LargeFileURL != "https://safebooru.org/samples/4123/sample_sample_art.jpg" {
		t.Fatalf("unexpected synthesized sample URL: %q", p.LargeFileURL)
	}
	if p.PreviewFileURL != "https://safebooru.org/thumbnails/4123/thumbnail_sample_art.jpg" {
		t.Fatalf("unexpected synthesized preview URL: %q", p.PreviewFileURL)
	}
}

func TestAllowedMediaHostAndReferer(t *testing.T) {
	cases := []struct {
		raw     string
		allowed bool
		referer string
	}{
		{"https://cdn.donmai.us/original/a/b/test.png", true, "https://danbooru.donmai.us/"},
		{"https://www.sakugabooru.com/data/abc.mp4", true, "https://www.sakugabooru.com/"},
		{"https://files.yande.re/image/abc/scan.png", true, "https://yande.re/"},
		{"https://konachan.com/sample/abc/wall.jpg", false, ""},
		{"https://safebooru.org/images/1234/img.png", false, ""},
		{"http://127.0.0.1:8080/secret", false, ""},
		{"https://evil.example.com/x.png", false, ""},
	}
	for _, tc := range cases {
		u, _ := url.Parse(tc.raw)
		if got := IsAllowedMediaHost(u, "https://danbooru.donmai.us"); got != tc.allowed {
			t.Fatalf("IsAllowedMediaHost(%q) = %v, want %v", tc.raw, got, tc.allowed)
		}
		if tc.allowed {
			if ref := RefererForMediaURL(tc.raw, "https://danbooru.donmai.us"); ref != tc.referer {
				t.Fatalf("RefererForMediaURL(%q) = %q, want %q", tc.raw, ref, tc.referer)
			}
		}
	}

	cfg := config.DefaultConfig()
	if src := ResolveSource("konachan", cfg); src.ID != "danbooru" {
		t.Fatalf("expected removed konachan to fall back to danbooru, got %+v", src)
	}
	if src := ResolveSource("safebooru_org", cfg); src.ID != "danbooru" {
		t.Fatalf("expected removed safebooru_org to fall back to danbooru, got %+v", src)
	}
	if src := ResolveSource("yandere_safe", cfg); src.ID != "yandere" || src.SFWOnly || src.BaseURL != "https://yande.re" {
		t.Fatalf("expected legacy yandere_safe alias to resolve to unlocked yandere: %+v", src)
	}
}

func TestRatingPushdownAcrossEngines(t *testing.T) {
	cfg := config.DefaultConfig()
	yandere := ResolveSource("yandere", cfg)
	sakuga := ResolveSource("sakugabooru", cfg)
	safeDan := ResolveSource("safebooru_dan", cfg)
	dan := ResolveSource("danbooru", cfg)

	tests := []struct {
		name    string
		src     SourceInfo
		allowed map[string]bool
		wantTag string
		wantEx  bool
	}{
		{"yandere R18 only", yandere, map[string]bool{"e": true}, "rating:e", true},
		{"yandere G only -> Moebooru rating:s", yandere, map[string]bool{"g": true}, "rating:s", true},
		{"yandere G+Q -> -rating:e", yandere, map[string]bool{"g": true, "q": true}, "-rating:e", true},
		{"yandere Q+E -> -rating:s", yandere, map[string]bool{"q": true, "e": true}, "-rating:s", true},
		{"yandere all 3 -> no tag", yandere, map[string]bool{"g": true, "q": true, "e": true}, "", true},
		{"sakugabooru G+Q -> -rating:e", sakuga, map[string]bool{"g": true, "q": true}, "-rating:e", true},
		{"safebooru_dan G only -> rating:g", safeDan, map[string]bool{"g": true}, "rating:g", true},
		{"safebooru_dan G+S -> no tag", safeDan, map[string]bool{"g": true, "s": true}, "", true},
		{"danbooru G+S -> local filter", dan, map[string]bool{"g": true, "s": true}, "", false},
		{"danbooru E only -> rating:e", dan, map[string]bool{"e": true}, "rating:e", true},
	}
	for _, tc := range tests {
		gotTag, gotEx := derivePushdownRatingTagForSource(tc.src, tc.allowed)
		if gotTag != tc.wantTag || gotEx != tc.wantEx {
			t.Fatalf("%s: got (%q, %v), want (%q, %v)", tc.name, gotTag, gotEx, tc.wantTag, tc.wantEx)
		}
	}
}
