package danbooru

import (
	"sort"
	"strconv"
	"strings"
)

// TagPlan splits user tags into API query tags (within maxAPITags) and local post-filter tags.
type TagPlan struct {
	APITags   []string
	LocalTags []string
}

// SplitQueryTokens splits a user search query on whitespace and common CJK/ASCII separators (, ， 、 ; ；).
func SplitQueryTokens(rawQuery string) []string {
	parts := strings.FieldsFunc(strings.TrimSpace(rawQuery), func(r rune) bool {
		return r == ' ' || r == '\t' || r == '\n' || r == '\r' ||
			r == ',' || r == '，' || r == '、' || r == ';' || r == '；'
	})
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		if s := strings.TrimSpace(p); s != "" {
			out = append(out, s)
		}
	}
	return out
}

// BuildTagPlan splits raw user query tokens plus optional UI sort into API vs local tags.
func BuildTagPlan(rawQuery string, sortMode string, maxAPITags int) TagPlan {
	var sortToken string
	switch strings.ToLower(strings.TrimSpace(sortMode)) {
	case "score":
		sortToken = "order:score"
	case "favcount":
		sortToken = "order:favcount"
	case "random":
		sortToken = "order:random"
	}
	return BuildTagPlanWithSortToken(rawQuery, sortToken, maxAPITags)
}

// BuildTagPlanWithSortToken splits raw query tokens plus an engine-specific sort token (e.g. order:score / sort:score:desc)
// into API query tags (within maxAPITags) and local post-filter tags, preserving user token order.
func BuildTagPlanWithSortToken(rawQuery string, sortToken string, maxAPITags int) TagPlan {
	return BuildSmartTagPlanWithSortToken(rawQuery, sortToken, maxAPITags, nil)
}

// BuildSmartTagPlanWithSortToken splits raw query tokens into API vs local tags.
// When selectivityFn is provided and positive tags exceed maxAPITags, tags with a smaller selectivity score
// (e.g. rarer characters/artists/specific tags) are prioritized for the limited API slots while broad tags
// (e.g. 1girl / solo / long_hair) are evaluated locally for dramatically higher multi-tag recall and speed.
func BuildSmartTagPlanWithSortToken(rawQuery string, sortToken string, maxAPITags int, selectivityFn func(tag string) int) TagPlan {
	if maxAPITags < 1 {
		maxAPITags = 2
	}

	rawTokens := SplitQueryTokens(rawQuery)
	seen := make(map[string]bool, len(rawTokens))
	tokens := make([]string, 0, len(rawTokens))
	hasOrderTag := false
	hasLocalOnlySyntax := false

	for _, t := range rawTokens {
		lower := strings.ToLower(strings.TrimSpace(t))
		if lower == "" || seen[lower] {
			continue
		}
		seen[lower] = true
		if strings.HasPrefix(lower, "order:") || strings.HasPrefix(lower, "sort:") {
			hasOrderTag = true
		}
		if strings.Contains(lower, "|") {
			hasLocalOnlySyntax = true
		}
		tokens = append(tokens, lower)
	}

	if hasOrderTag {
		sortToken = ""
	}
	sortToken = strings.ToLower(strings.TrimSpace(sortToken))

	// If everything fits within maxAPITags and contains no local-only OR pipe syntax, send straight to the API.
	totalNeeded := len(tokens)
	if sortToken != "" {
		totalNeeded++
	}
	if totalNeeded <= maxAPITags && !hasLocalOnlySyntax {
		apiTags := make([]string, 0, totalNeeded)
		apiTags = append(apiTags, tokens...)
		if sortToken != "" {
			apiTags = append(apiTags, sortToken)
		}
		return TagPlan{APITags: apiTags}
	}

	// Otherwise, prioritize which tokens get precious API slots:
	// 1) Order/Sort tag (cannot be reliably replicated locally across the whole database)
	// 2) Most selective positive search tags (narrow the candidate pool most effectively)
	// 3) Remaining tags (exclusions, extra positive tags, OR groups, locally evaluable metatags) go to LocalTags.
	apiTags := make([]string, 0, maxAPITags)
	localTags := make([]string, 0, len(tokens))

	remainingSlots := maxAPITags
	if sortToken != "" && remainingSlots > 0 {
		remainingSlots--
	}

	var priorityAPI []string
	var deferredLocal []string
	var localOnly []string

	for _, tok := range tokens {
		if strings.HasPrefix(tok, "order:") || strings.HasPrefix(tok, "sort:") {
			if len(apiTags) < remainingSlots {
				apiTags = append(apiTags, tok)
			} else {
				deferredLocal = append(deferredLocal, tok)
			}
			continue
		}
		if strings.Contains(tok, "|") || strings.HasPrefix(tok, "~") {
			localOnly = append(localOnly, tok)
			continue
		}
		if isEasilyLocalMetatag(tok) || strings.HasPrefix(tok, "-") {
			deferredLocal = append(deferredLocal, tok)
		} else {
			priorityAPI = append(priorityAPI, tok)
		}
	}

	if selectivityFn != nil && len(priorityAPI) > remainingSlots {
		sort.SliceStable(priorityAPI, func(i, j int) bool {
			return selectivityFn(priorityAPI[i]) < selectivityFn(priorityAPI[j])
		})
	}

	for _, tok := range priorityAPI {
		if len(apiTags) < remainingSlots {
			apiTags = append(apiTags, tok)
		} else {
			localTags = append(localTags, tok)
		}
	}

	// If we still have spare API slots (e.g., user typed 1 positive tag + 3 exclusions), fill them.
	for _, tok := range deferredLocal {
		if len(apiTags) < remainingSlots && !strings.HasPrefix(tok, "order:") && !strings.HasPrefix(tok, "sort:") {
			apiTags = append(apiTags, tok)
		} else {
			localTags = append(localTags, tok)
		}
	}
	localTags = append(localTags, localOnly...)

	if sortToken != "" {
		apiTags = append(apiTags, sortToken)
	}

	return TagPlan{
		APITags:   apiTags,
		LocalTags: localTags,
	}
}

func isEasilyLocalMetatag(tok string) bool {
	check := strings.TrimPrefix(tok, "-")
	for _, prefix := range []string{"rating:", "filetype:", "score:", "favcount:"} {
		if strings.HasPrefix(check, prefix) {
			return true
		}
	}
	return false
}

// NormalizeBlockedTags trims, lowercases, and deduplicates blocked tag entries.
func NormalizeBlockedTags(raw []string) []string {
	if len(raw) == 0 {
		return []string{}
	}
	seen := make(map[string]bool, len(raw))
	out := make([]string, 0, len(raw))
	for _, entry := range raw {
		for _, tok := range strings.FieldsFunc(entry, func(r rune) bool {
			return r == ',' || r == '，' || r == '\n' || r == '\r' || r == '\t' || r == ' '
		}) {
			t := strings.ToLower(strings.TrimSpace(tok))
			t = strings.TrimPrefix(t, "-")
			if t != "" && !seen[t] {
				seen[t] = true
				out = append(out, t)
			}
		}
	}
	return out
}

// MatchesAnyBlockedTag returns true if the post matches any tag or wildcard in blockedTags.
func MatchesAnyBlockedTag(post RawPost, blockedTags []string) bool {
	if len(blockedTags) == 0 {
		return false
	}
	postTags := strings.Fields(strings.ToLower(post.TagString))
	tagSet := make(map[string]struct{}, len(postTags))
	for _, t := range postTags {
		tagSet[t] = struct{}{}
	}
	for _, b := range blockedTags {
		if b == "" {
			continue
		}
		if matchSingleLocalTag(post, postTags, tagSet, b) {
			return true
		}
	}
	return false
}

// MatchAllLocalTags returns true if a RawPost satisfies every local filter tag.
// Supports AND positive tags, -exclusions, * wildcards, rating:/filetype:/score:/favcount: metatags,
// inline OR expressions (`tag1|tag2`), and Booru `~` OR groups (`~tag1 ~tag2`).
func MatchAllLocalTags(post RawPost, localTags []string) bool {
	if len(localTags) == 0 {
		return true
	}
	postTags := strings.Fields(strings.ToLower(post.TagString))
	tagSet := make(map[string]struct{}, len(postTags))
	for _, t := range postTags {
		tagSet[t] = struct{}{}
	}

	var orGroup []string
	for _, filter := range localTags {
		clean := strings.ToLower(strings.TrimSpace(filter))
		if clean == "" {
			continue
		}
		if strings.HasPrefix(clean, "~") {
			trimmed := strings.TrimPrefix(clean, "~")
			if trimmed != "" {
				orGroup = append(orGroup, trimmed)
			}
			continue
		}
		if strings.Contains(clean, "|") {
			branches := strings.Split(clean, "|")
			anyBranch := false
			for _, b := range branches {
				b = strings.TrimSpace(b)
				if b != "" && matchSingleLocalTag(post, postTags, tagSet, b) {
					anyBranch = true
					break
				}
			}
			if !anyBranch {
				return false
			}
			continue
		}
		if !matchSingleLocalTag(post, postTags, tagSet, clean) {
			return false
		}
	}

	if len(orGroup) > 0 {
		matchedAny := false
		for _, opt := range orGroup {
			if matchSingleLocalTag(post, postTags, tagSet, opt) {
				matchedAny = true
				break
			}
		}
		if !matchedAny {
			return false
		}
	}
	return true
}

func matchSingleLocalTag(post RawPost, postTags []string, tagSet map[string]struct{}, filter string) bool {
	filter = strings.ToLower(strings.TrimSpace(filter))
	if filter == "" {
		return true
	}
	// Ignore unsupported order: if it spilled over
	if strings.HasPrefix(filter, "order:") {
		return true
	}

	negated := false
	if strings.HasPrefix(filter, "-") {
		negated = true
		filter = strings.TrimPrefix(filter, "-")
		if filter == "" {
			return true
		}
	}

	matched := false
	switch {
	case strings.HasPrefix(filter, "rating:"):
		val := normalizeRatingToken(strings.TrimPrefix(filter, "rating:"))
		matched = val != "" && strings.ToLower(post.Rating) == val

	case strings.HasPrefix(filter, "filetype:"):
		val := strings.TrimPrefix(filter, "filetype:")
		ext := strings.ToLower(post.FileExt)
		if val == "jpeg" {
			val = "jpg"
		}
		if ext == "jpeg" {
			ext = "jpg"
		}
		matched = ext == val

	case strings.HasPrefix(filter, "score:"):
		matched = matchNumericExpr(post.Score, strings.TrimPrefix(filter, "score:"))

	case strings.HasPrefix(filter, "favcount:"):
		matched = matchNumericExpr(post.FavCount, strings.TrimPrefix(filter, "favcount:"))

	case strings.Contains(filter, "*"):
		for _, pt := range postTags {
			if wildcardMatch(filter, pt) {
				matched = true
				break
			}
		}

	default:
		_, matched = tagSet[filter]
	}

	if negated {
		return !matched
	}
	return matched
}

func normalizeRatingToken(v string) string {
	switch strings.ToLower(strings.TrimSpace(v)) {
	case "g", "general", "safe":
		return "g"
	case "s", "sensitive":
		return "s"
	case "q", "questionable":
		return "q"
	case "e", "explicit":
		return "e"
	default:
		return ""
	}
}

func matchNumericExpr(actual int, expr string) bool {
	expr = strings.TrimSpace(expr)
	switch {
	case strings.HasPrefix(expr, ">="):
		n, err := strconv.Atoi(strings.TrimPrefix(expr, ">="))
		return err == nil && actual >= n
	case strings.HasPrefix(expr, "<="):
		n, err := strconv.Atoi(strings.TrimPrefix(expr, "<="))
		return err == nil && actual <= n
	case strings.HasPrefix(expr, ">"):
		n, err := strconv.Atoi(strings.TrimPrefix(expr, ">"))
		return err == nil && actual > n
	case strings.HasPrefix(expr, "<"):
		n, err := strconv.Atoi(strings.TrimPrefix(expr, "<"))
		return err == nil && actual < n
	case strings.Contains(expr, ".."):
		parts := strings.SplitN(expr, "..", 2)
		loOK, hiOK := true, true
		if parts[0] != "" {
			lo, err := strconv.Atoi(parts[0])
			loOK = err == nil && actual >= lo
		}
		if parts[1] != "" {
			hi, err := strconv.Atoi(parts[1])
			hiOK = err == nil && actual <= hi
		}
		return loOK && hiOK
	default:
		n, err := strconv.Atoi(expr)
		return err == nil && actual == n
	}
}

// wildcardMatch matches '*' as any sequence of zero or more runes.
func wildcardMatch(pattern, s string) bool {
	p := []rune(pattern)
	t := []rune(s)
	pi, ti := 0, 0
	starIdx, matchIdx := -1, 0

	for ti < len(t) {
		if pi < len(p) && p[pi] == t[ti] {
			pi++
			ti++
		} else if pi < len(p) && p[pi] == '*' {
			starIdx = pi
			matchIdx = ti
			pi++
		} else if starIdx != -1 {
			pi = starIdx + 1
			matchIdx++
			ti = matchIdx
		} else {
			return false
		}
	}
	for pi < len(p) && p[pi] == '*' {
		pi++
	}
	return pi == len(p)
}

// ClassifyMediaKind categorizes Danbooru file extensions into static / gif / video / ugoira.
func ClassifyMediaKind(ext string) string {
	switch strings.ToLower(strings.TrimSpace(ext)) {
	case "gif":
		return "gif"
	case "mp4", "webm", "mov", "m4v":
		return "video"
	case "zip":
		return "ugoira"
	default:
		return "static"
	}
}

// MatchesMediaType checks if a media kind satisfies the UI filter ("all", "static", "animated").
func MatchesMediaType(mediaKind string, filter string) bool {
	switch strings.ToLower(strings.TrimSpace(filter)) {
	case "static":
		return mediaKind == "static"
	case "animated":
		return mediaKind == "gif" || mediaKind == "video" || mediaKind == "ugoira"
	default:
		return true
	}
}
