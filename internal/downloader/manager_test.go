package downloader

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"

	"danbooru-grabber/internal/config"
)

func TestSanitizeAndNaming(t *testing.T) {
	if got := SanitizePathSegment(`hatsune_miku: solo? <test>*`, 80); got != "hatsune_miku_ solo_ _test__" {
		t.Fatalf("SanitizePathSegment = %q", got)
	}
	if got := SanitizePathSegment("CON", 80); got != "_CON" {
		t.Fatalf("reserved Windows name should be prefixed, got %q", got)
	}

	item := DownloadItem{
		PostID:     98765,
		FileExt:    "png",
		Artists:    []string{"wlop"},
		Characters: []string{"hatsune_miku"},
	}
	if got := BuildFileName(item, "id_artist", ""); got != "98765_wlop.png" {
		t.Fatalf("id_artist = %q", got)
	}
	if got := BuildFileName(item, "id", ""); got != "98765.png" {
		t.Fatalf("id = %q", got)
	}
	if got := BuildFileName(item, "id_tags", ""); got != "98765_wlop_hatsune_miku.png" {
		t.Fatalf("id_tags = %q", got)
	}
}

func TestBatchDownloadDeduplicationAndSubfolder(t *testing.T) {
	ts := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/img1.png":
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write([]byte("fake-png-bytes-1"))
		case "/img2.mp4":
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write([]byte("fake-mp4-bytes-2"))
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer ts.Close()

	tmp := t.TempDir()
	cfgStore, err := config.NewStore(filepath.Join(tmp, "config.json"))
	if err != nil {
		t.Fatal(err)
	}
	cfg := cfgStore.Get()
	cfg.ProxyMode = "direct"
	cfg.SaveDir = filepath.Join(tmp, "downloads")
	cfg.BaseURL = ts.URL
	_, err = cfgStore.Update(cfg)
	if err != nil {
		t.Fatal(err)
	}

	mgr := NewManager(cfgStore)
	sub := true
	skip := true

	// Pre-create one file to verify auto-deduplication skips it
	expectedDir := ResolveTargetDir(cfg.SaveDir, true, "hatsune_miku solo")
	if err := os.MkdirAll(expectedDir, 0o755); err != nil {
		t.Fatal(err)
	}
	preExisting := filepath.Join(expectedDir, "101_artist_a.png")
	if err := os.WriteFile(preExisting, []byte("existing-content"), 0o644); err != nil {
		t.Fatal(err)
	}

	_, err = mgr.Start(StartRequest{
		SaveDir:        cfg.SaveDir,
		SubfolderByTag: &sub,
		SearchQuery:    "hatsune_miku solo",
		SkipExisting:   &skip,
		NamingMode:     "id_artist",
		Items: []DownloadItem{
			{PostID: 101, URL: ts.URL + "/img1.png", FileExt: "png", Artists: []string{"artist_a"}},
			{PostID: 102, URL: ts.URL + "/img2.mp4", FileExt: "mp4", Artists: []string{"artist_b"}},
		},
	})
	if err != nil {
		t.Fatalf("Start failed: %v", err)
	}

	deadline := time.Now().Add(5 * time.Second)
	var snap BatchSnapshot
	for time.Now().Before(deadline) {
		snap = mgr.Snapshot()
		if !snap.Active {
			break
		}
		time.Sleep(25 * time.Millisecond)
	}

	if snap.Active {
		t.Fatal("download batch did not finish in time")
	}
	if snap.Skipped != 1 || snap.Done != 1 || snap.Failed != 0 {
		t.Fatalf("unexpected counts: done=%d skipped=%d failed=%d", snap.Done, snap.Skipped, snap.Failed)
	}

	// Verify existing file was untouched and new video file was saved atomically
	gotExisting, _ := os.ReadFile(preExisting)
	if string(gotExisting) != "existing-content" {
		t.Fatalf("pre-existing file was overwritten: %q", string(gotExisting))
	}
	gotNew, err := os.ReadFile(filepath.Join(expectedDir, "102_artist_b.mp4"))
	if err != nil || string(gotNew) != "fake-mp4-bytes-2" {
		t.Fatalf("new file mismatch: err=%v content=%q", err, string(gotNew))
	}
}
