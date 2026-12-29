package danbooru

import (
	"reflect"
	"testing"
)

func TestBuildTagPlan(t *testing.T) {
	t.Run("within limit sends all tags to API", func(t *testing.T) {
		plan := BuildTagPlan("hatsune_miku solo", "newest", 2)
		wantAPI := []string{"hatsune_miku", "solo"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) {
			t.Fatalf("APITags = %v, want %v", plan.APITags, wantAPI)
		}
		if len(plan.LocalTags) != 0 {
			t.Fatalf("LocalTags = %v, want empty", plan.LocalTags)
		}
	})

	t.Run("over 2-tag limit splits positive API tags and local filters", func(t *testing.T) {
		plan := BuildTagPlan("hatsune_miku solo long_hair -chibi score:>50", "newest", 2)
		wantAPI := []string{"hatsune_miku", "solo"}
		wantLocal := []string{"long_hair", "-chibi", "score:>50"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) {
			t.Fatalf("APITags = %v, want %v", plan.APITags, wantAPI)
		}
		if !reflect.DeepEqual(plan.LocalTags, wantLocal) {
			t.Fatalf("LocalTags = %v, want %v", plan.LocalTags, wantLocal)
		}
	})

	t.Run("sort reserves API slot when exceeding limit", func(t *testing.T) {
		plan := BuildTagPlan("hatsune_miku solo", "score", 2)
		wantAPI := []string{"hatsune_miku", "order:score"}
		wantLocal := []string{"solo"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) {
			t.Fatalf("APITags = %v, want %v", plan.APITags, wantAPI)
		}
		if !reflect.DeepEqual(plan.LocalTags, wantLocal) {
			t.Fatalf("LocalTags = %v, want %v", plan.LocalTags, wantLocal)
		}
	})

	t.Run("higher maxAPITags sends more tags directly to API", func(t *testing.T) {
		plan := BuildTagPlan("a b c d", "favcount", 6)
		wantAPI := []string{"a", "b", "c", "d", "order:favcount"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) {
			t.Fatalf("APITags = %v, want %v", plan.APITags, wantAPI)
		}
		if len(plan.LocalTags) != 0 {
			t.Fatalf("LocalTags = %v, want empty", plan.LocalTags)
		}
	})

	t.Run("comma and CJK separators split multi-tag query cleanly", func(t *testing.T) {
		plan := BuildTagPlan("hatsune_miku，long_hair, blue_eyes、-comic", "newest", 2)
		wantAPI := []string{"hatsune_miku", "long_hair"}
		wantLocal := []string{"blue_eyes", "-comic"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) || !reflect.DeepEqual(plan.LocalTags, wantLocal) {
			t.Fatalf("got api=%v local=%v, want api=%v local=%v", plan.APITags, plan.LocalTags, wantAPI, wantLocal)
		}
	})

	t.Run("smart selectivity sends rare specific tags to API before broad tags", func(t *testing.T) {
		rank := func(tag string) int {
			switch tag {
			case "1girl":
				return 5_000_000
			case "solo":
				return 4_000_000
			case "hatsune_miku":
				return 120_000
			case "aris_(blue_archive)":
				return 3_000
			default:
				return 500_000
			}
		}
		plan := BuildSmartTagPlanWithSortToken("1girl solo hatsune_miku aris_(blue_archive) -comic", "", 2, rank)
		wantAPI := []string{"aris_(blue_archive)", "hatsune_miku"}
		wantLocal := []string{"solo", "1girl", "-comic"}
		if !reflect.DeepEqual(plan.APITags, wantAPI) || !reflect.DeepEqual(plan.LocalTags, wantLocal) {
			t.Fatalf("got api=%v local=%v, want api=%v local=%v", plan.APITags, plan.LocalTags, wantAPI, wantLocal)
		}
	})
}

func TestMatchAllLocalTags(t *testing.T) {
	post := RawPost{
		ID:        1001,
		Rating:    "s",
		Score:     85,
		FavCount:  120,
		FileExt:   "png",
		TagString: "hatsune_miku solo long_hair blue_eyes twin_tails",
	}

	cases := []struct {
		name  string
		tags  []string
		match bool
	}{
		{"positive tags match", []string{"long_hair", "blue_eyes"}, true},
		{"missing positive tag fails", []string{"long_hair", "red_eyes"}, false},
		{"negated absent tag passes", []string{"-chibi", "solo"}, true},
		{"negated present tag fails", []string{"-solo"}, false},
		{"wildcard match passes", []string{"*_hair", "blue_*"}, true},
		{"wildcard non-match fails", []string{"short_*"}, false},
		{"rating metatag passes", []string{"rating:s"}, true},
		{"rating metatag fails", []string{"rating:g"}, false},
		{"score comparison passes", []string{"score:>=85", "favcount:>100"}, true},
		{"score comparison fails", []string{"score:>100"}, false},
		{"filetype metatag passes", []string{"filetype:png"}, true},
		{"pipe OR expression passes when one branch matches", []string{"red_eyes|blue_eyes", "solo"}, true},
		{"pipe OR expression fails when no branch matches", []string{"red_eyes|green_eyes"}, false},
		{"tilde OR group passes when one option matches", []string{"~kagamine_rin", "~hatsune_miku", "long_hair"}, true},
		{"tilde OR group fails when none match", []string{"~kagamine_rin", "~megurine_luka"}, false},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got := MatchAllLocalTags(post, tc.tags)
			if got != tc.match {
				t.Fatalf("MatchAllLocalTags(%v) = %v, want %v", tc.tags, got, tc.match)
			}
		})
	}
}

func TestClassifyAndMatchMedia(t *testing.T) {
	if ClassifyMediaKind("png") != "static" || ClassifyMediaKind("jpg") != "static" {
		t.Fatal("expected static classification for png/jpg")
	}
	if ClassifyMediaKind("gif") != "gif" {
		t.Fatal("expected gif classification")
	}
	if ClassifyMediaKind("mp4") != "video" || ClassifyMediaKind("webm") != "video" {
		t.Fatal("expected video classification")
	}
	if ClassifyMediaKind("zip") != "ugoira" {
		t.Fatal("expected ugoira classification")
	}

	if !MatchesMediaType("video", "animated") || MatchesMediaType("video", "static") {
		t.Fatal("unexpected media match for video")
	}
	if !MatchesMediaType("static", "static") || MatchesMediaType("static", "animated") {
		t.Fatal("unexpected media match for static")
	}
}

func TestBlockedTagsMatching(t *testing.T) {
	post := RawPost{
		ID:        3001,
		Rating:    "g",
		TagString: "hatsune_miku solo 4koma comic monochrome",
	}

	blocked := NormalizeBlockedTags([]string{"guro, comic", "  *_comic  ", "-chibi"})
	if !MatchesAnyBlockedTag(post, blocked) {
		t.Fatalf("expected post with 'comic' to match blocked tags %v", blocked)
	}
	if !MatchesAnyBlockedTag(post, []string{"*koma"}) {
		t.Fatal("expected wildcard '*koma' to match '4koma'")
	}
	if MatchesAnyBlockedTag(post, []string{"guro", "chibi"}) {
		t.Fatal("did not expect non-matching blocked tags to block post")
	}
}

func TestDerivePushdownRatingTag(t *testing.T) {
	if got := derivePushdownRatingTag(map[string]bool{"e": true}); got != "rating:e" {
		t.Fatalf("single rating pushdown = %q, want rating:e", got)
	}
	if got := derivePushdownRatingTag(map[string]bool{"g": true, "s": true, "q": true}); got != "-rating:e" {
		t.Fatalf("single excluded rating pushdown = %q, want -rating:e", got)
	}
	if got := derivePushdownRatingTag(map[string]bool{"g": true, "s": true}); got != "" {
		t.Fatalf("two ratings should stay local, got %q", got)
	}
	if got := derivePushdownRatingTag(map[string]bool{"g": true, "s": true, "q": true, "e": true}); got != "" {
		t.Fatalf("all ratings should need no pushdown, got %q", got)
	}
}
