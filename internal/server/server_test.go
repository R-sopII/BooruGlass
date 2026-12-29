package server

import (
	"bytes"
	"encoding/json"
	"mime/multipart"
	"net/http"
	"net/http/httptest"
	"net/url"
	"path/filepath"
	"testing"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/danbooru"
	"danbooru-grabber/internal/downloader"
)

func TestServerSearchAndMediaProxyAllowlist(t *testing.T) {
	// Mock Danbooru API + CDN
	mockDanbooru := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/posts.json":
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`[
				{
					"id": 2001,
					"rating": "g",
					"score": 42,
					"fav_count": 99,
					"image_width": 1920,
					"image_height": 1080,
					"file_size": 123456,
					"file_ext": "png",
					"tag_string": "hatsune_miku solo blue_eyes",
					"tag_string_artist": "sample_artist",
					"file_url": "` + "http://" + r.Host + `/cdn/2001.png",
					"large_file_url": "` + "http://" + r.Host + `/cdn/2001.png",
					"preview_file_url": "` + "http://" + r.Host + `/cdn/2001.png"
				},
				{
					"id": 2002,
					"rating": "e",
					"score": 10,
					"fav_count": 5,
					"image_width": 800,
					"image_height": 800,
					"file_size": 50000,
					"file_ext": "gif",
					"tag_string": "hatsune_miku solo",
					"file_url": "` + "http://" + r.Host + `/cdn/2002.gif",
					"preview_file_url": "` + "http://" + r.Host + `/cdn/2002.gif"
				},
				{
					"id": 2003,
					"rating": "g",
					"score": 30,
					"fav_count": 20,
					"image_width": 1000,
					"image_height": 1000,
					"file_size": 90000,
					"file_ext": "jpg",
					"tag_string": "hatsune_miku solo blue_eyes comic",
					"file_url": "` + "http://" + r.Host + `/cdn/2003.jpg",
					"preview_file_url": "` + "http://" + r.Host + `/cdn/2003.jpg"
				},
				{
					"id": 2004,
					"rating": "g",
					"score": 55,
					"fav_count": 70,
					"image_width": 1200,
					"image_height": 1600,
					"file_size": 110000,
					"file_ext": "png",
					"tag_string": "hatsune_miku solo blue_eyes",
					"file_url": "` + "http://" + r.Host + `/cdn/2004.png",
					"preview_file_url": "` + "http://" + r.Host + `/cdn/2004.png"
				}
			]`))
		case "/cdn/2001.png":
			w.Header().Set("Content-Type", "image/png")
			_, _ = w.Write([]byte("PNGDATA"))
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer mockDanbooru.Close()

	tmp := t.TempDir()
	cfgStore, err := config.NewStore(filepath.Join(tmp, "config.json"))
	if err != nil {
		t.Fatal(err)
	}
	cfg := cfgStore.Get()
	cfg.ProxyMode = "direct"
	cfg.BaseURL = mockDanbooru.URL
	cfg.MaxAPITags = 2
	_, err = cfgStore.Update(cfg)
	if err != nil {
		t.Fatal(err)
	}

	srv := New(cfgStore, danbooru.NewClient(cfgStore), downloader.NewManager(cfgStore), nil)
	appTS := httptest.NewServer(srv.Handler())
	defer appTS.Close()

	// 1. Paginated search with 3 tags, G-only rating filter, blocked tag "comic", and targetCount=1
	body := `{"tags":"hatsune_miku solo blue_eyes","ratings":["g"],"mediaType":"all","blockedTags":["comic"],"apiPage":1,"offset":0,"targetCount":1}`
	resp, err := http.Post(appTS.URL+"/api/search", "application/json", bytes.NewBufferString(body))
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("search status = %d", resp.StatusCode)
	}
	var sr danbooru.SearchResponse
	if err := json.NewDecoder(resp.Body).Decode(&sr); err != nil {
		t.Fatal(err)
	}
	if len(sr.Posts) != 1 || sr.Posts[0].ID != 2001 {
		t.Fatalf("unexpected page 1 posts: %+v", sr.Posts)
	}
	if sr.FilteredRatingCount != 1 {
		t.Fatalf("expected 1 rating-filtered post, got %d", sr.FilteredRatingCount)
	}
	if sr.FilteredBlockedCount != 1 {
		t.Fatalf("expected 1 blocked-tag post, got %d", sr.FilteredBlockedCount)
	}
	if !sr.HasMore || sr.NextAPIPage != 1 || sr.NextOffset != 1 {
		t.Fatalf("expected exact cursor nextApiPage=1 nextOffset=1 hasMore=true, got page=%d offset=%d hasMore=%v", sr.NextAPIPage, sr.NextOffset, sr.HasMore)
	}
	// Smart selectivity picks rarer hatsune_miku + blue_eyes for Danbooru's 2 API slots and filters broad "solo" locally.
	if len(sr.LocalTags) != 1 || sr.LocalTags[0] != "solo" {
		t.Fatalf("expected localTags [solo], got %v", sr.LocalTags)
	}

	// 1b. Fetch Page 2 using returned cursor -> should receive post 2004 cleanly without duplicates
	body2 := `{"tags":"hatsune_miku solo blue_eyes","ratings":["g"],"mediaType":"all","blockedTags":["comic"],"apiPage":1,"offset":1,"targetCount":1}`
	resp2, err := http.Post(appTS.URL+"/api/search", "application/json", bytes.NewBufferString(body2))
	if err != nil {
		t.Fatal(err)
	}
	defer resp2.Body.Close()
	var sr2 danbooru.SearchResponse
	if err := json.NewDecoder(resp2.Body).Decode(&sr2); err != nil {
		t.Fatal(err)
	}
	if len(sr2.Posts) != 1 || sr2.Posts[0].ID != 2004 {
		t.Fatalf("unexpected page 2 posts: %+v", sr2.Posts)
	}

	// 2. Media proxy allows configured BaseURL host
	allowedMedia := appTS.URL + "/api/media?url=" + url.QueryEscape(mockDanbooru.URL+"/cdn/2001.png")
	mResp, err := http.Get(allowedMedia)
	if err != nil {
		t.Fatal(err)
	}
	mResp.Body.Close()
	if mResp.StatusCode != http.StatusOK {
		t.Fatalf("expected allowed media proxy 200, got %d", mResp.StatusCode)
	}

	// 3. Media proxy blocks arbitrary external host (SSRF protection)
	blockedMedia := appTS.URL + "/api/media?url=" + url.QueryEscape("https://example.com/secret")
	bResp, err := http.Get(blockedMedia)
	if err != nil {
		t.Fatal(err)
	}
	bResp.Body.Close()
	if bResp.StatusCode != http.StatusForbidden {
		t.Fatalf("expected blocked host 403, got %d", bResp.StatusCode)
	}

	// 4. Cross-origin POST rejected
	req, _ := http.NewRequest(http.MethodPost, appTS.URL+"/api/download/cancel", nil)
	req.Header.Set("Origin", "https://evil.example")
	cResp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	cResp.Body.Close()
	if cResp.StatusCode != http.StatusForbidden {
		t.Fatalf("expected cross-origin POST 403, got %d", cResp.StatusCode)
	}

	// 5. Embedded UI assets & bootstrap API serve cleanly
	for _, path := range []string{"/", "/style.css", "/app.js", "/api/bootstrap"} {
		resp, err := http.Get(appTS.URL + path)
		if err != nil {
			t.Fatalf("GET %s failed: %v", path, err)
		}
		resp.Body.Close()
		if resp.StatusCode != http.StatusOK {
			t.Fatalf("GET %s status = %d, want 200", path, resp.StatusCode)
		}
	}

	// 6. Chinese offline autocomplete & batch translation endpoints
	acResp, err := http.Get(appTS.URL + "/api/autocomplete?q=" + url.QueryEscape("初音未来"))
	if err != nil {
		t.Fatal(err)
	}
	defer acResp.Body.Close()
	if acResp.StatusCode != http.StatusOK {
		t.Fatalf("CN autocomplete status = %d", acResp.StatusCode)
	}
	var acItems []danbooru.AutocompleteItem
	if err := json.NewDecoder(acResp.Body).Decode(&acItems); err != nil {
		t.Fatal(err)
	}
	if len(acItems) == 0 || acItems[0].Value != "hatsune_miku" || acItems[0].ZH != "初音未来" {
		t.Fatalf("unexpected CN autocomplete results: %+v", acItems)
	}

	trResp, err := http.Post(appTS.URL+"/api/translate-tags", "application/json", bytes.NewBufferString(`{"tags":["long_hair","comic"]}`))
	if err != nil {
		t.Fatal(err)
	}
	defer trResp.Body.Close()
	var trBody struct {
		Translations map[string]string `json:"translations"`
	}
	if err := json.NewDecoder(trResp.Body).Decode(&trBody); err != nil {
		t.Fatal(err)
	}
	if trBody.Translations["long_hair"] == "" || trBody.Translations["comic"] == "" {
		t.Fatalf("expected translations for long_hair & comic, got %+v", trBody.Translations)
	}
}

func TestIllustrationUploadRefDimensions(t *testing.T) {
	tmp := t.TempDir()
	cfgStore, err := config.NewStore(filepath.Join(tmp, "config.json"))
	if err != nil {
		t.Fatal(err)
	}
	srv := New(cfgStore, danbooru.NewClient(cfgStore), downloader.NewManager(cfgStore), nil)
	appTS := httptest.NewServer(srv.Handler())
	defer appTS.Close()

	// Minimal valid 1x1 PNG header/bytes (passes http.DetectContentType image/png)
	pngBytes := []byte{0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0}

	upload := func(rating, refW, refH string) config.RatingIllustration {
		t.Helper()
		var buf bytes.Buffer
		mw := multipart.NewWriter(&buf)
		_ = mw.WriteField("rating", rating)
		if refW != "" {
			_ = mw.WriteField("refWidth", refW)
		}
		if refH != "" {
			_ = mw.WriteField("refHeight", refH)
		}
		fw, err := mw.CreateFormFile("file", "char.png")
		if err != nil {
			t.Fatal(err)
		}
		_, _ = fw.Write(pngBytes)
		_ = mw.Close()

		req, _ := http.NewRequest(http.MethodPost, appTS.URL+"/api/illustrations/upload", &buf)
		req.Header.Set("Content-Type", mw.FormDataContentType())
		resp, err := http.DefaultClient.Do(req)
		if err != nil {
			t.Fatal(err)
		}
		defer resp.Body.Close()
		if resp.StatusCode != http.StatusOK {
			t.Fatalf("upload status = %d", resp.StatusCode)
		}
		var out struct {
			Item config.RatingIllustration `json:"item"`
		}
		if err := json.NewDecoder(resp.Body).Decode(&out); err != nil {
			t.Fatal(err)
		}
		return out.Item
	}

	// First upload records current stage refWidth / refHeight
	first := upload("e", "1300", "822")
	if first.RefWidth != 1300 || first.RefHeight != 822 || first.Anchor != "drawer_br" || first.FlipX || first.FlipY {
		t.Fatalf("expected refWidth=1300 refHeight=822 anchor=drawer_br unflipped, got %+v", first)
	}

	// Set flip flags, then replace image -> placement, ref space, and flip flags should all be preserved
	cfg := cfgStore.Get()
	it := cfg.RatingIllustrations["e"]
	it.FlipX = true
	it.FlipY = true
	cfg.RatingIllustrations["e"] = it
	if _, err := cfgStore.Update(cfg); err != nil {
		t.Fatal(err)
	}

	// Replacing the image in the same slot at a different window size preserves existing placement, ref space, and flip state
	replaced := upload("e", "1860", "1002")
	if replaced.RefWidth != 1300 || replaced.RefHeight != 822 || !replaced.FlipX || !replaced.FlipY {
		t.Fatalf("expected replacement to preserve ref (1300,822) and flip flags, got %+v", replaced)
	}

	// Multi-slot uploads for filter & settings scopes
	uploadScoped := func(scope, id, fileName, refW, refH string) config.RatingIllustration {
		t.Helper()
		var buf bytes.Buffer
		mw := multipart.NewWriter(&buf)
		_ = mw.WriteField("scope", scope)
		if id != "" {
			_ = mw.WriteField("id", id)
		}
		if refW != "" {
			_ = mw.WriteField("refWidth", refW)
		}
		if refH != "" {
			_ = mw.WriteField("refHeight", refH)
		}
		fw, err := mw.CreateFormFile("file", fileName)
		if err != nil {
			t.Fatal(err)
		}
		_, _ = fw.Write(pngBytes)
		_ = mw.Close()

		req, _ := http.NewRequest(http.MethodPost, appTS.URL+"/api/illustrations/upload", &buf)
		req.Header.Set("Content-Type", mw.FormDataContentType())
		resp, err := http.DefaultClient.Do(req)
		if err != nil {
			t.Fatal(err)
		}
		defer resp.Body.Close()
		if resp.StatusCode != http.StatusOK {
			t.Fatalf("scoped upload (%s) status = %d", scope, resp.StatusCode)
		}
		var out struct {
			Item config.RatingIllustration `json:"item"`
		}
		if err := json.NewDecoder(resp.Body).Decode(&out); err != nil {
			t.Fatal(err)
		}
		return out.Item
	}

	f1 := uploadScoped("filter", "", "miku_a.png", "1400", "900")
	f2 := uploadScoped("filter", "", "miku_b.png", "1400", "900")
	s1 := uploadScoped("settings", "", "rem.png", "1500", "920")
	if f1.ID == "" || f2.ID == "" || f1.ID == f2.ID || s1.ID == "" {
		t.Fatalf("expected distinct non-empty IDs, got f1=%q f2=%q s1=%q", f1.ID, f2.ID, s1.ID)
	}
	if s1.RefWidth != 1500 || s1.RefHeight != 920 || s1.Name != "rem" {
		t.Fatalf("unexpected settings illustration: %+v", s1)
	}

	// Replace f1 while preserving ID and verify delete removes only f2
	f1Rep := uploadScoped("filter", f1.ID, "miku_a2.png", "1920", "1080")
	if f1Rep.ID != f1.ID {
		t.Fatalf("expected replacement to keep ID %q, got %q", f1.ID, f1Rep.ID)
	}

	delResp, err := http.Post(appTS.URL+"/api/illustrations/delete", "application/json",
		bytes.NewBufferString(`{"scope":"filter","id":"`+f2.ID+`"}`))
	if err != nil {
		t.Fatal(err)
	}
	delResp.Body.Close()
	if delResp.StatusCode != http.StatusOK {
		t.Fatalf("scoped delete status = %d", delResp.StatusCode)
	}
	after := cfgStore.Get()
	if len(after.FilterIllustrations) != 1 || after.FilterIllustrations[0].ID != f1.ID || len(after.SettingsIllustrations) != 1 {
		t.Fatalf("unexpected post-delete lists: filter=%+v settings=%+v", after.FilterIllustrations, after.SettingsIllustrations)
	}
}
