package tagdict

import (
	"bufio"
	"bytes"
	"compress/gzip"
	_ "embed"
	"strconv"
	"strings"
	"sync"
	"unicode"
)

//go:embed dict.tsv.gz
var embeddedDictGZ []byte

// Entry represents a single translated Danbooru tag.
type Entry struct {
	Tag       string
	Category  int
	PostCount int
	ZH        string
	Syns      []string
	zhLower   string
	synsLower []string
}

// SearchHit is returned by Chinese/English offline dictionary autocomplete.
type SearchHit struct {
	Tag       string `json:"value"`
	ZH        string `json:"zh"`
	MatchedAs string `json:"matchedAs,omitempty"`
	Category  int    `json:"category"`
	PostCount int    `json:"post_count"`
}

// Dict holds the in-memory Danbooru English<->Chinese tag index.
type Dict struct {
	once    sync.Once
	entries []Entry
	byTag   map[string]*Entry
}

var (
	defaultDict = &Dict{}
)

// Default returns the global singleton dictionary.
func Default() *Dict {
	return defaultDict
}

// Warmup starts loading the embedded gzipped dictionary asynchronously so app startup stays instant.
func Warmup() {
	go defaultDict.ensureLoaded()
}

func (d *Dict) ensureLoaded() {
	d.once.Do(func() {
		d.loadFromGzip(embeddedDictGZ)
	})
}

func (d *Dict) loadFromGzip(gzBytes []byte) {
	zr, err := gzip.NewReader(bytes.NewReader(gzBytes))
	if err != nil {
		d.byTag = map[string]*Entry{}
		return
	}
	defer zr.Close()

	entries := make([]Entry, 0, 85000)
	scanner := bufio.NewScanner(zr)
	scanner.Buffer(make([]byte, 64*1024), 512*1024)

	for scanner.Scan() {
		line := scanner.Text()
		if line == "" {
			continue
		}
		parts := strings.Split(line, "\t")
		if len(parts) < 4 {
			continue
		}
		tag := parts[0]
		cat, _ := strconv.Atoi(parts[1])
		cnt, _ := strconv.Atoi(parts[2])
		zh := parts[3]

		var syns []string
		var synsLower []string
		if len(parts) >= 5 && parts[4] != "" {
			rawSyns := strings.Split(parts[4], "|")
			syns = make([]string, 0, len(rawSyns))
			synsLower = make([]string, 0, len(rawSyns))
			for _, s := range rawSyns {
				if s != "" {
					syns = append(syns, s)
					synsLower = append(synsLower, strings.ToLower(s))
				}
			}
		}

		entries = append(entries, Entry{
			Tag:       tag,
			Category:  cat,
			PostCount: cnt,
			ZH:        zh,
			Syns:      syns,
			zhLower:   strings.ToLower(zh),
			synsLower: synsLower,
		})
	}

	byTag := make(map[string]*Entry, len(entries))
	for i := range entries {
		byTag[entries[i].Tag] = &entries[i]
	}

	d.entries = entries
	d.byTag = byTag
}

// Size returns the number of loaded dictionary entries.
func (d *Dict) Size() int {
	d.ensureLoaded()
	return len(d.entries)
}

// LookupCategory returns the Danbooru tag category (0=general, 1=artist, 3=copyright, 4=character, 5=meta)
// for a tag from the offline dictionary, allowing flat-tag boorus (Moebooru/Gelbooru) to classify tags cleanly.
func (d *Dict) LookupCategory(tag string) (int, bool) {
	cat, _, ok := d.LookupStats(tag)
	return cat, ok
}

// LookupStats returns the Danbooru tag category and post count from the offline dictionary,
// enabling smart multi-tag selectivity planning (sending rarest/most-specific tags to the API first).
func (d *Dict) LookupStats(tag string) (category int, postCount int, ok bool) {
	d.ensureLoaded()
	key := strings.ToLower(strings.TrimSpace(tag))
	key = strings.TrimPrefix(strings.TrimPrefix(key, "-"), "~")
	if key == "" {
		return 0, 0, false
	}
	if e, exists := d.byTag[key]; exists {
		return e.Category, e.PostCount, true
	}
	return 0, 0, false
}

// Lookup returns the Chinese translation for an English Danbooru tag, or "" if not found.
func (d *Dict) Lookup(tag string) string {
	d.ensureLoaded()
	key := strings.ToLower(strings.TrimSpace(tag))
	if key == "" {
		return ""
	}
	prefix := ""
	if strings.HasPrefix(key, "-") {
		prefix = "排除:"
		key = strings.TrimPrefix(key, "-")
	} else if strings.HasPrefix(key, "~") {
		prefix = "或:"
		key = strings.TrimPrefix(key, "~")
	}
	if e, ok := d.byTag[key]; ok {
		return prefix + e.ZH
	}
	// Fallback: convert spaces to underscores
	if strings.Contains(key, " ") {
		if e, ok := d.byTag[strings.ReplaceAll(key, " ", "_")]; ok {
			return prefix + e.ZH
		}
	}
	return ""
}

// TranslateMany returns a map of tag -> Chinese translation for all known tags in the slice.
func (d *Dict) TranslateMany(tags []string) map[string]string {
	d.ensureLoaded()
	out := make(map[string]string, len(tags))
	for _, t := range tags {
		if _, exists := out[t]; exists {
			continue
		}
		if zh := d.Lookup(t); zh != "" {
			out[t] = zh
		}
	}
	return out
}

// ContainsCJK reports whether s contains any CJK/Han/Kana/Hangul characters.
func ContainsCJK(s string) bool {
	for _, r := range s {
		if unicode.Is(unicode.Han, r) || unicode.Is(unicode.Hiragana, r) || unicode.Is(unicode.Katakana, r) || unicode.Is(unicode.Hangul, r) {
			return true
		}
	}
	return false
}

// Search looks up matching Danbooru tags by Chinese name/synonym (or English tag fallback).
// Results are ranked by match precision tier first, then by Danbooru popularity (PostCount).
func (d *Dict) Search(query string, limit int) []SearchHit {
	d.ensureLoaded()
	raw := strings.TrimSpace(query)
	if raw == "" {
		return []SearchHit{}
	}
	if limit <= 0 || limit > 30 {
		limit = 12
	}

	prefix := ""
	if strings.HasPrefix(raw, "-") {
		prefix = "-"
		raw = strings.TrimSpace(strings.TrimPrefix(raw, "-"))
		if raw == "" {
			return []SearchHit{}
		}
	} else if strings.HasPrefix(raw, "~") {
		prefix = "~"
		raw = strings.TrimSpace(strings.TrimPrefix(raw, "~"))
		if raw == "" {
			return []SearchHit{}
		}
	}

	q := strings.ToLower(raw)
	isCJK := ContainsCJK(q)
	qUnderscore := strings.ReplaceAll(q, " ", "_")

	// 4 priority tiers; entries are already sorted by PostCount descending!
	var tier0, tier1, tier2, tier3 []SearchHit
	maxPerTier := limit

	for i := range d.entries {
		e := &d.entries[i]

		if isCJK {
			if e.zhLower == q {
				if len(tier0) < maxPerTier {
					tier0 = append(tier0, makeHit(e, prefix, ""))
				}
				continue
			}

			exactSyn := ""
			prefixSyn := ""
			containsSyn := ""
			for j, sl := range e.synsLower {
				if sl == q {
					exactSyn = e.Syns[j]
					break
				}
				if prefixSyn == "" && strings.HasPrefix(sl, q) {
					prefixSyn = e.Syns[j]
				} else if containsSyn == "" && strings.Contains(sl, q) {
					containsSyn = e.Syns[j]
				}
			}

			if exactSyn != "" {
				if len(tier1) < maxPerTier {
					tier1 = append(tier1, makeHit(e, prefix, exactSyn))
				}
				continue
			}

			if strings.HasPrefix(e.zhLower, q) {
				if len(tier2) < maxPerTier {
					tier2 = append(tier2, makeHit(e, prefix, ""))
				}
				continue
			}
			if prefixSyn != "" {
				if len(tier2) < maxPerTier {
					tier2 = append(tier2, makeHit(e, prefix, prefixSyn))
				}
				continue
			}

			if len(tier3) < maxPerTier {
				if strings.Contains(e.zhLower, q) {
					tier3 = append(tier3, makeHit(e, prefix, ""))
				} else if containsSyn != "" {
					tier3 = append(tier3, makeHit(e, prefix, containsSyn))
				}
			}
		} else {
			// English offline search
			if e.Tag == qUnderscore {
				if len(tier0) < maxPerTier {
					tier0 = append(tier0, makeHit(e, prefix, ""))
				}
			} else if strings.HasPrefix(e.Tag, qUnderscore) {
				if len(tier1) < maxPerTier {
					tier1 = append(tier1, makeHit(e, prefix, ""))
				}
			} else if len(tier2) < maxPerTier && strings.Contains(e.Tag, qUnderscore) {
				tier2 = append(tier2, makeHit(e, prefix, ""))
			}
		}
	}

	out := make([]SearchHit, 0, limit)
	for _, tier := range [][]SearchHit{tier0, tier1, tier2, tier3} {
		for _, h := range tier {
			out = append(out, h)
			if len(out) >= limit {
				return out
			}
		}
	}
	return out
}

func makeHit(e *Entry, prefix string, matchedSyn string) SearchHit {
	return SearchHit{
		Tag:       prefix + e.Tag,
		ZH:        e.ZH,
		MatchedAs: matchedSyn,
		Category:  e.Category,
		PostCount: e.PostCount,
	}
}
