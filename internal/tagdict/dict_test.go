package tagdict

import (
	"testing"
	"time"
)

func TestDictionaryLoadAndLookup(t *testing.T) {
	d := Default()
	start := time.Now()
	size := d.Size()
	elapsed := time.Since(start)
	t.Logf("Loaded %d dictionary entries in %v", size, elapsed)

	if size < 50000 {
		t.Fatalf("expected >= 50000 dictionary entries, got %d", size)
	}

	checkTags := []string{"1girl", "long_hair", "blue_eyes", "hatsune_miku", "thighhighs", "comic"}
	for _, tag := range checkTags {
		zh := d.Lookup(tag)
		t.Logf("Lookup(%q) = %q", tag, zh)
		if zh == "" {
			t.Errorf("expected non-empty Chinese translation for %q", tag)
		}
	}
}

func TestChineseReverseSearch(t *testing.T) {
	d := Default()

	queries := []struct {
		q       string
		wantTag string
	}{
		{"初音未来", "hatsune_miku"},
		{"猫耳", "cat_ears"},
		{"白丝", "white_thighhighs"},
		{"长发", "long_hair"},
		{"漫画", "comic"},
		{"-漫画", "-comic"},
	}

	for _, tc := range queries {
		start := time.Now()
		hits := d.Search(tc.q, 10)
		dur := time.Since(start)
		t.Logf("Search(%q) took %v, top 3: %+v", tc.q, dur, hits[:min(3, len(hits))])
		if len(hits) == 0 {
			t.Fatalf("Search(%q) returned 0 results", tc.q)
		}
		found := false
		for _, h := range hits {
			if h.Tag == tc.wantTag {
				found = true
				break
			}
		}
		if !found {
			t.Errorf("Search(%q) did not include expected tag %q in top 10", tc.q, tc.wantTag)
		}
	}
}

func min(a, b int) int {
	if a < b {
		return a
	}
	return b
}
