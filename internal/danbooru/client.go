package danbooru

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"sort"
	"strings"
	"sync"
	"time"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/proxy"
	"danbooru-grabber/internal/tagdict"
)

const (
	UserAgent = "DanbooruGrabber/1.0 (+https://danbooru.donmai.us)"

	searchCacheTTL     = 60 * time.Second
	searchCacheMaxSize = 36
)

type cachedSearchEntry struct {
	resp      SearchResponse
	expiresAt time.Time
}

// Client interacts with the Danbooru REST API using a pooled HTTP/2 client and short-TTL page cache.
type Client struct {
	cfgStore *config.Store

	httpMu     sync.Mutex
	httpClient *http.Client
	httpKey    string

	cacheMu     sync.Mutex
	searchCache map[string]cachedSearchEntry
	cacheOrder  []string
}

// NewClient constructs a Danbooru API client backed by the live config store.
func NewClient(cfgStore *config.Store) *Client {
	return &Client{
		cfgStore:    cfgStore,
		searchCache: make(map[string]cachedSearchEntry, searchCacheMaxSize),
	}
}

// ResetPool drops cached HTTP connections and search cache (called when proxy/auth/baseURL settings change).
func (c *Client) ResetPool() {
	c.httpMu.Lock()
	if c.httpClient != nil {
		if tr, ok := c.httpClient.Transport.(*http.Transport); ok {
			tr.CloseIdleConnections()
		}
	}
	c.httpClient = nil
	c.httpKey = ""
	c.httpMu.Unlock()

	c.cacheMu.Lock()
	c.searchCache = make(map[string]cachedSearchEntry, searchCacheMaxSize)
	c.cacheOrder = nil
	c.cacheMu.Unlock()
}

func (c *Client) pooledClient(cfg config.AppConfig) (*http.Client, proxy.ResolvedProxy, error) {
	info, _, err := proxy.Resolve(cfg)
	if err != nil {
		return nil, info, err
	}
	key := info.Mode + "|" + info.URL

	c.httpMu.Lock()
	defer c.httpMu.Unlock()
	if c.httpClient != nil && c.httpKey == key {
		return c.httpClient, info, nil
	}

	cl, info, err := proxy.NewHTTPClient(cfg, 30*time.Second)
	if err != nil {
		return nil, info, err
	}
	if c.httpClient != nil {
		if tr, ok := c.httpClient.Transport.(*http.Transport); ok {
			tr.CloseIdleConnections()
		}
	}
	c.httpClient = cl
	c.httpKey = key
	return cl, info, nil
}

// SearchPosts queries the active booru source and applies local filtering (ratings, media type, extra tags, blocked tags).
// Optimizations:
//  1. Reuses a pooled HTTP/2 connection to eliminate repeated TCP/TLS handshakes.
//  2. Pushes single-rating (e.g. rating:e) or single-excluded-rating (e.g. -rating:e) to Danbooru API
//     whenever an API tag slot is free, dramatically reducing wasted page scans.
//  3. Fetches overflow API pages concurrently (2-way) when local filters need additional matches.
//  4. Caches recent non-random search pages in memory for instant back/next page navigation.
func (c *Client) SearchPosts(ctx context.Context, req SearchRequest) (SearchResponse, error) {
	cfg := c.cfgStore.Get()
	src := ResolveSource(req.SourceID, cfg)
	prov := providerForEngine(src.Engine)

	httpClient, _, err := c.pooledClient(cfg)
	if err != nil {
		return SearchResponse{}, err
	}

	if req.APIPage < 1 {
		req.APIPage = 1
	}
	skipMatches := req.Offset
	if skipMatches < 0 {
		skipMatches = 0
	}
	targetCount := req.TargetCount
	if targetCount <= 0 {
		targetCount = cfg.PerPage
	}
	if targetCount > 100 {
		targetCount = 100
	}

	maxAPITags := cfg.MaxAPITags
	if src.MaxAPITags > 0 {
		maxAPITags = src.MaxAPITags
	}

	resolvedQuery, translatedNotes := resolveChineseTokensInQuery(req.Tags)
	sortToken := prov.MapSortTag(req.Sort)
	plan := BuildSmartTagPlanWithSortToken(resolvedQuery, sortToken, maxAPITags, tagSelectivityScore)

	var blockedTags []string
	if req.BlockedTags == nil {
		blockedTags = NormalizeBlockedTags(cfg.BlockedTags)
	} else {
		blockedTags = NormalizeBlockedTags(req.BlockedTags)
	}

	supportedRatings := src.SupportedRatingSet()
	ratingAllowed := make(map[string]bool, len(supportedRatings))
	ratingFallbackUsed := false
	if req.Ratings == nil {
		for r := range supportedRatings {
			ratingAllowed[r] = true
		}
	} else {
		for _, r := range req.Ratings {
			r = strings.ToLower(strings.TrimSpace(r))
			if supportedRatings[r] {
				ratingAllowed[r] = true
			}
		}
		if len(ratingAllowed) == 0 {
			// User's selected ratings aren't supported on this source (e.g. switched from R18-only Danbooru to Safebooru):
			// gracefully fall back to all supported ratings of this source so results load cleanly.
			for r := range supportedRatings {
				ratingAllowed[r] = true
			}
			ratingFallbackUsed = len(req.Ratings) > 0
		}
	}

	mediaType := req.MediaType
	if mediaType == "" {
		mediaType = "all"
	}

	// Check short-TTL memory cache for non-random queries
	isRandom := strings.EqualFold(strings.TrimSpace(req.Sort), "random") || containsOrderRandom(plan.APITags)
	cacheKey := buildSearchCacheKey(src, cfg, resolvedQuery, req.Sort, ratingAllowed, mediaType, blockedTags, req.APIPage, skipMatches, targetCount)
	if !isRandom {
		if cached, ok := c.getCachedSearch(cacheKey); ok {
			return cached, nil
		}
	}

	// Engine rating pushdown:
	// - Danbooru v2 pushes single included (`rating:e`) or single excluded (`-rating:e`) tag when a slot is free.
	// - Moebooru (Yande.re / Sakugabooru) maps g->s, q->q, e->e and pushes ANY non-full subset in 1 tag!
	apiTags := append([]string(nil), plan.APITags...)
	ratingPushedToAPI := false
	explicitRating := hasExplicitRatingTag(plan.APITags) || hasExplicitRatingTag(plan.LocalTags)
	if !explicitRating {
		if src.ForceTag != "" {
			apiTags = append(apiTags, src.ForceTag)
			ratingPushedToAPI = true
		} else if len(apiTags) < maxAPITags {
			if pushed, exact := derivePushdownRatingTagForSource(src, ratingAllowed); exact {
				if pushed != "" {
					apiTags = append(apiTags, pushed)
				}
				ratingPushedToAPI = true
			}
		}
	}

	serverRatingCount := len(supportedRatings)
	if src.Engine == EngineMoebooru {
		serverRatingCount = 3
	}
	needLocalRatingFilter := !ratingPushedToAPI && len(ratingAllowed) < serverRatingCount
	localFilterHeavy := len(plan.LocalTags) > 0 || len(blockedTags) > 0 || mediaType != "all" || needLocalRatingFilter
	apiLimit := targetCount
	baseMaxPages := 1
	emptyExtendMaxPages := 1
	if localFilterHeavy {
		if src.Engine == EngineDanbooru {
			// Danbooru v2 natively supports limit=200 per request, doubling auto-backfill throughput
			apiLimit = 200
		} else {
			apiLimit = 100
		}
		baseMaxPages = 12
		emptyExtendMaxPages = 20
	} else if apiLimit > 100 {
		apiLimit = 100
	}

	res := SearchResponse{
		SourceID:    src.ID,
		SourceName:  src.Name,
		Posts:       make([]PostItem, 0, targetCount),
		APITags:     apiTags,
		LocalTags:   plan.LocalTags,
		BlockedTags: blockedTags,
		NextAPIPage: req.APIPage + 1,
		NextOffset:  0,
		HasMore:     false,
	}

	seenIDs := make(map[int64]bool, targetCount*2)
	currentPage := req.APIPage
	pagesScanned := 0

	consumeRawPage := func(pageNum int, rawPosts []RawPost, currentSkip int) (done bool) {
		res.ScannedCount += len(rawPosts)
		if len(rawPosts) == 0 {
			res.HasMore = false
			res.NextAPIPage = pageNum
			res.NextOffset = 0
			return true
		}

		matchedOnThisPage := 0
		hasMoreOnThisPage := false

		for _, rp := range rawPosts {
			if seenIDs[rp.ID] {
				continue
			}
			seenIDs[rp.ID] = true

			item, ok := normalizePost(rp, src, prov)
			if !ok {
				res.UnavailableCount++
				continue
			}

			if !ratingAllowed[strings.ToLower(item.Rating)] {
				res.FilteredRatingCount++
				continue
			}

			if !MatchesMediaType(item.MediaKind, mediaType) {
				res.FilteredMediaCount++
				continue
			}

			if !MatchAllLocalTags(rp, plan.LocalTags) {
				res.FilteredTagCount++
				continue
			}

			if MatchesAnyBlockedTag(rp, blockedTags) {
				res.FilteredBlockedCount++
				continue
			}

			matchedOnThisPage++
			if matchedOnThisPage <= currentSkip {
				continue
			}

			if len(res.Posts) < targetCount {
				res.Posts = append(res.Posts, item)
			} else {
				hasMoreOnThisPage = true
				break
			}
		}

		if hasMoreOnThisPage {
			res.NextAPIPage = pageNum
			res.NextOffset = matchedOnThisPage - 1
			res.HasMore = true
			return true
		}

		nextPage := pageNum + 1
		res.NextAPIPage = nextPage
		res.NextOffset = 0
		morePagesPossible := len(rawPosts) >= apiLimit
		res.HasMore = morePagesPossible

		return len(res.Posts) >= targetCount || !morePagesPossible
	}

	// Step 1: Always fetch the starting API page first.
	firstRaw, err := prov.FetchPage(ctx, httpClient, cfg, src, apiTags, currentPage, apiLimit)
	if err != nil {
		return SearchResponse{}, err
	}
	pagesScanned++
	finished := consumeRawPage(currentPage, firstRaw, skipMatches)
	currentPage++
	skipMatches = 0

	// Step 2: If local filtering still needs more posts to backfill up to targetCount, fetch additional
	// API pages in parallel waves (3 concurrent requests per wave). When 0 matches have been found so far,
	// extend up to emptyExtendMaxPages so sparse filter combos don't drop premature empty pages.
	for !finished {
		scanLimit := baseMaxPages
		if len(res.Posts) == 0 {
			scanLimit = emptyExtendMaxPages
		}
		if pagesScanned >= scanLimit {
			break
		}

		remaining := scanLimit - pagesScanned
		waveSize := 3
		if remaining < waveSize {
			waveSize = remaining
		}

		type pageResult struct {
			page  int
			posts []RawPost
			err   error
		}
		results := make([]pageResult, waveSize)
		var wg sync.WaitGroup
		for i := 0; i < waveSize; i++ {
			pg := currentPage + i
			wg.Add(1)
			go func(idx, p int) {
				defer wg.Done()
				// Slight 35ms stagger between wave peers to stay polite to rate limits
				if idx > 0 {
					select {
					case <-ctx.Done():
						results[idx] = pageResult{page: p, err: ctx.Err()}
						return
					case <-time.After(time.Duration(idx*35) * time.Millisecond):
					}
				}
				posts, fetchErr := prov.FetchPage(ctx, httpClient, cfg, src, apiTags, p, apiLimit)
				results[idx] = pageResult{page: p, posts: posts, err: fetchErr}
			}(i, pg)
		}
		wg.Wait()

		for _, r := range results {
			pagesScanned++
			if r.err != nil {
				if len(res.Posts) > 0 {
					res.Note = fmt.Sprintf("后续分页加载受限：%v", r.err)
					res.HasMore = false
					finished = true
					break
				}
				return SearchResponse{}, r.err
			}
			if consumeRawPage(r.page, r.posts, 0) {
				finished = true
				break
			}
		}
		currentPage += waveSize
	}

	if !finished && res.HasMore && localFilterHeavy {
		if len(res.Posts) == 0 {
			res.Note = fmt.Sprintf("已连续扫描 %d 条记录仍无符合当前筛选条件的图片，可继续翻页或放宽条件", res.ScannedCount)
		} else if len(res.Posts) < targetCount {
			res.Note = fmt.Sprintf("已自动补扫 %d 条记录仅匹配 %d 张（受站点 Tag 上限需本地筛选），可点「下页」继续向后扫描", res.ScannedCount, len(res.Posts))
		}
	}

	if len(translatedNotes) > 0 && res.Note == "" {
		res.Note = "已自动转换中文标签: " + strings.Join(translatedNotes, ", ")
	}
	if ratingFallbackUsed && res.Note == "" {
		res.Note = fmt.Sprintf("%s 不支持之前勾选的分级，已自动显示该站可用分级", src.Name)
	}
	res.TagTranslations = collectResponseTranslations(&res)

	if !isRandom {
		c.putCachedSearch(cacheKey, res)
	}

	return res, nil
}

func hasExplicitRatingTag(tags []string) bool {
	for _, t := range tags {
		clean := strings.TrimPrefix(strings.ToLower(t), "-")
		if strings.HasPrefix(clean, "rating:") {
			return true
		}
	}
	return false
}

func containsOrderRandom(tags []string) bool {
	for _, t := range tags {
		if strings.EqualFold(t, "order:random") || strings.EqualFold(t, "sort:random") {
			return true
		}
	}
	return false
}

func derivePushdownRatingTag(allowed map[string]bool) string {
	all := []string{"g", "s", "q", "e"}
	var present, missing []string
	for _, r := range all {
		if allowed[r] {
			present = append(present, r)
		} else {
			missing = append(missing, r)
		}
	}
	if len(present) == 1 {
		return "rating:" + present[0]
	}
	if len(missing) == 1 {
		return "-rating:" + missing[0]
	}
	return ""
}

// derivePushdownRatingTagForSource returns an optional single API rating tag and whether
// the server-side query fully enforces `allowed` (requiring no heavy local multi-page rating scan).
func derivePushdownRatingTagForSource(src SourceInfo, allowed map[string]bool) (tag string, exact bool) {
	switch src.Engine {
	case EngineDanbooru:
		universe := src.SupportedRatings
		if len(universe) == 0 {
			universe = []string{"g", "s", "q", "e"}
		}
		var present, missing []string
		for _, r := range universe {
			if allowed[r] {
				present = append(present, r)
			} else {
				missing = append(missing, r)
			}
		}
		if len(missing) == 0 {
			return "", true
		}
		if len(present) == 1 {
			return "rating:" + present[0], true
		}
		if len(missing) == 1 {
			return "-rating:" + missing[0], true
		}
		return "", false

	case EngineMoebooru:
		// Moebooru servers use 3 ratings: s (Safe => our "g"), q (Questionable), e (Explicit).
		universe := []string{"g", "q", "e"}
		toMoe := func(r string) string {
			if r == "g" {
				return "s"
			}
			return r
		}
		var present, missing []string
		for _, r := range universe {
			if allowed[r] {
				present = append(present, r)
			} else {
				missing = append(missing, r)
			}
		}
		if len(missing) == 0 {
			return "", true
		}
		if len(present) == 1 {
			return "rating:" + toMoe(present[0]), true
		}
		if len(missing) == 1 {
			return "-rating:" + toMoe(missing[0]), true
		}
		return "", false

	case EngineGelbooru:
		// Safebooru.org is strictly Safe/General.
		return "", true

	default:
		return "", false
	}
}

func buildSearchCacheKey(
	src SourceInfo,
	cfg config.AppConfig,
	query string,
	sortMode string,
	ratingAllowed map[string]bool,
	mediaType string,
	blockedTags []string,
	apiPage int,
	offset int,
	targetCount int,
) string {
	ratings := make([]string, 0, len(ratingAllowed))
	for r := range ratingAllowed {
		ratings = append(ratings, r)
	}
	sort.Strings(ratings)

	blocked := append([]string(nil), blockedTags...)
	sort.Strings(blocked)

	return fmt.Sprintf("%s|%s|%s|%d|%s|%s|%s|%s|%s|%d|%d|%d",
		src.ID, src.BaseURL, cfg.Username, cfg.MaxAPITags,
		query, sortMode,
		strings.Join(ratings, ","),
		mediaType,
		strings.Join(blocked, ","),
		apiPage, offset, targetCount,
	)
}

func (c *Client) getCachedSearch(key string) (SearchResponse, bool) {
	c.cacheMu.Lock()
	defer c.cacheMu.Unlock()
	entry, ok := c.searchCache[key]
	if !ok {
		return SearchResponse{}, false
	}
	if time.Now().After(entry.expiresAt) {
		delete(c.searchCache, key)
		return SearchResponse{}, false
	}
	return entry.resp, true
}

func (c *Client) putCachedSearch(key string, resp SearchResponse) {
	c.cacheMu.Lock()
	defer c.cacheMu.Unlock()
	if _, exists := c.searchCache[key]; !exists {
		if len(c.cacheOrder) >= searchCacheMaxSize {
			evict := c.cacheOrder[0]
			c.cacheOrder = c.cacheOrder[1:]
			delete(c.searchCache, evict)
		}
		c.cacheOrder = append(c.cacheOrder, key)
	}
	c.searchCache[key] = cachedSearchEntry{
		resp:      resp,
		expiresAt: time.Now().Add(searchCacheTTL),
	}
}

// tagSelectivityScore estimates how narrow a tag is (lower = more specific = better for limited API slots).
// Characters, artists, copyrights, and low-post-count tags are sent to the server first while ultra-broad tags
// (1girl, solo, long_hair, highres) are filtered locally for fast, high-recall multi-tag search.
func tagSelectivityScore(tag string) int {
	if strings.Contains(tag, "*") {
		return 1_500_000
	}
	cat, count, ok := tagdict.Default().LookupStats(tag)
	if !ok {
		// Unlisted tags are typically newer/niche characters or artists -> very selective!
		return 2500
	}
	if count <= 0 {
		count = 5000
	}
	switch cat {
	case 1, 4, 3: // artist, character, copyright
		return (count * 7) / 10
	default:
		return count
	}
}

func resolveChineseTokensInQuery(rawQuery string) (string, []string) {
	tokens := SplitQueryTokens(rawQuery)
	if len(tokens) == 0 {
		return rawQuery, nil
	}
	dict := tagdict.Default()
	changed := false
	var notes []string
	out := make([]string, 0, len(tokens))

	resolvePart := func(part string) string {
		if !tagdict.ContainsCJK(part) {
			return part
		}
		hits := dict.Search(part, 1)
		if len(hits) > 0 {
			notes = append(notes, fmt.Sprintf("%s→%s", part, hits[0].Tag))
			changed = true
			return hits[0].Tag
		}
		return part
	}

	for _, tok := range tokens {
		if strings.Contains(tok, "|") {
			branches := strings.Split(tok, "|")
			resolvedBranches := make([]string, 0, len(branches))
			for _, b := range branches {
				b = strings.TrimSpace(b)
				if b == "" {
					continue
				}
				resolvedBranches = append(resolvedBranches, resolvePart(b))
			}
			out = append(out, strings.Join(resolvedBranches, "|"))
		} else {
			out = append(out, resolvePart(tok))
		}
	}
	if !changed {
		return strings.Join(out, " "), nil
	}
	return strings.Join(out, " "), notes
}

func collectResponseTranslations(res *SearchResponse) map[string]string {
	tags := make([]string, 0, 256)
	tags = append(tags, res.APITags...)
	tags = append(tags, res.LocalTags...)
	tags = append(tags, res.BlockedTags...)
	for _, p := range res.Posts {
		tags = append(tags, p.Artists...)
		tags = append(tags, p.Characters...)
		tags = append(tags, p.Copyrights...)
		tags = append(tags, p.GeneralTags...)
		tags = append(tags, p.MetaTags...)
	}
	return tagdict.Default().TranslateMany(tags)
}

// AutocompleteTags fetches tag suggestions for the active source in config.
func (c *Client) AutocompleteTags(ctx context.Context, query string, limit int) ([]AutocompleteItem, error) {
	return c.AutocompleteTagsForSource(ctx, query, limit, "")
}

// AutocompleteTagsForSource fetches tag suggestions for a specific booru source adapter.
// - Queries containing Chinese/CJK characters search the built-in offline ZH dictionary immediately.
// - English queries call the active provider's autocomplete endpoint over the pooled client and enrich with ZH translations.
func (c *Client) AutocompleteTagsForSource(ctx context.Context, query string, limit int, sourceID string) ([]AutocompleteItem, error) {
	query = strings.TrimSpace(query)
	if query == "" {
		return []AutocompleteItem{}, nil
	}
	if limit <= 0 || limit > 20 {
		limit = 12
	}

	dict := tagdict.Default()

	if tagdict.ContainsCJK(query) {
		hits := dict.Search(query, limit)
		items := make([]AutocompleteItem, 0, len(hits))
		for _, h := range hits {
			items = append(items, AutocompleteItem{
				Type:      "tag-word",
				Label:     h.Tag,
				Value:     h.Tag,
				ZH:        h.ZH,
				MatchedAs: h.MatchedAs,
				Category:  h.Category,
				PostCount: h.PostCount,
				Source:    "local",
			})
		}
		return items, nil
	}

	prefix := ""
	cleanQ := query
	if strings.HasPrefix(cleanQ, "-") {
		prefix = "-"
		cleanQ = strings.TrimPrefix(cleanQ, "-")
		if cleanQ == "" {
			return []AutocompleteItem{}, nil
		}
	}

	localFallback := func() []AutocompleteItem {
		hits := dict.Search(query, limit)
		items := make([]AutocompleteItem, 0, len(hits))
		for _, h := range hits {
			items = append(items, AutocompleteItem{
				Type:      "tag-word",
				Label:     h.Tag,
				Value:     h.Tag,
				ZH:        h.ZH,
				Category:  h.Category,
				PostCount: h.PostCount,
				Source:    "local",
			})
		}
		return items
	}

	cfg := c.cfgStore.Get()
	src := ResolveSource(sourceID, cfg)
	prov := providerForEngine(src.Engine)
	httpClient, _, err := c.pooledClient(cfg)
	if err != nil {
		return localFallback(), nil
	}

	reqCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
	defer cancel()
	items, err := prov.Autocomplete(reqCtx, httpClient, cfg, src, cleanQ, limit)
	if err != nil || len(items) == 0 {
		if fb := localFallback(); len(fb) > 0 {
			return fb, nil
		}
		if err != nil {
			return nil, err
		}
		return []AutocompleteItem{}, nil
	}

	for i := range items {
		items[i].ZH = dict.Lookup(items[i].Value)
		items[i].Source = src.ID
		if prefix != "" {
			items[i].Value = prefix + items[i].Value
		}
	}
	return items, nil
}

// TestConnection checks proxy resolution, active source reachability, and optional API Key validity.
func (c *Client) TestConnection(ctx context.Context, overrideCfg *config.AppConfig) ConnectionTestResult {
	cfg := c.cfgStore.Get()
	if overrideCfg != nil {
		cfg = *overrideCfg
		cfg.Sanitize()
	}
	src := ResolveSource(cfg.SourceID, cfg)
	prov := providerForEngine(src.Engine)

	httpClient, proxyInfo, err := proxy.NewHTTPClient(cfg, 15*time.Second)
	if err != nil {
		return ConnectionTestResult{
			OK:          false,
			ProxySource: proxyInfo.Source,
			ProxyURL:    proxyInfo.URL,
			Message:     err.Error(),
		}
	}

	latency, authUser, authLevel, err := prov.TestConnection(ctx, httpClient, cfg, src)
	if err != nil {
		return ConnectionTestResult{
			OK:          false,
			LatencyMS:   latency,
			ProxySource: proxyInfo.Source,
			ProxyURL:    proxyInfo.URL,
			Message:     err.Error(),
		}
	}

	res := ConnectionTestResult{
		OK:          true,
		LatencyMS:   latency,
		ProxySource: proxyInfo.Source,
		ProxyURL:    proxyInfo.URL,
		AuthUser:    authUser,
		AuthLevel:   authLevel,
		Message:     fmt.Sprintf("%s 连接成功（耗时 %d ms）", src.Name, latency),
	}
	if authUser != "" {
		res.Message = fmt.Sprintf("%s 连接成功！已认证账号 %s (%s)，耗时 %d ms", src.Name, authUser, authLevel, latency)
	}
	return res
}

func normalizePost(rp RawPost, src SourceInfo, prov Provider) (PostItem, bool) {
	if rp.IsDeleted || rp.IsBanned {
		return PostItem{}, false
	}

	variantMap := map[string]MediaVariant{}
	if rp.MediaAsset != nil {
		for _, v := range rp.MediaAsset.Variants {
			variantMap[v.Type] = v
		}
	}

	origURL := rp.FileURL
	if origURL == "" {
		if v, ok := variantMap["original"]; ok {
			origURL = v.URL
		}
	}
	if origURL == "" {
		return PostItem{}, false
	}

	ext := strings.ToLower(strings.TrimSpace(rp.FileExt))
	if ext == "" && rp.MediaAsset != nil {
		ext = strings.ToLower(strings.TrimSpace(rp.MediaAsset.FileExt))
	}
	if ext == "" {
		ext = extFromURL(origURL)
	}
	kind := ClassifyMediaKind(ext)

	// Pick crisp lightweight thumbnail for fast grid display
	thumbURL := ""
	for _, key := range []string{"360x360", "180x180", "720x720"} {
		if v, ok := variantMap[key]; ok && v.URL != "" {
			thumbURL = v.URL
			break
		}
	}
	if thumbURL == "" {
		thumbURL = rp.PreviewFileURL
	}
	if thumbURL == "" {
		thumbURL = rp.LargeFileURL
	}
	if thumbURL == "" {
		thumbURL = origURL
	}

	sampleURL := ""
	switch kind {
	case "video", "gif":
		sampleURL = origURL
		if kind == "video" {
			if v, ok := variantMap["sample"]; ok && v.URL != "" && (v.FileExt == "mp4" || v.FileExt == "webm") {
				sampleURL = v.URL
			}
		}
	case "ugoira":
		if v, ok := variantMap["sample"]; ok && v.URL != "" {
			sampleURL = v.URL
		} else if rp.LargeFileURL != "" {
			sampleURL = rp.LargeFileURL
		} else {
			sampleURL = thumbURL
		}
	default:
		if v, ok := variantMap["sample"]; ok && v.URL != "" {
			sampleURL = v.URL
		} else if rp.LargeFileURL != "" {
			sampleURL = rp.LargeFileURL
		} else {
			sampleURL = origURL
		}
	}

	width := rp.ImageWidth
	height := rp.ImageHeight
	fileSize := rp.FileSize
	if rp.MediaAsset != nil {
		if width == 0 {
			width = rp.MediaAsset.ImageWidth
		}
		if height == 0 {
			height = rp.MediaAsset.ImageHeight
		}
		if fileSize == 0 {
			fileSize = rp.MediaAsset.FileSize
		}
	}

	return PostItem{
		ID:          rp.ID,
		SourceID:    src.ID,
		SourceName:  src.Name,
		Rating:      strings.ToLower(rp.Rating),
		Score:       rp.Score,
		FavCount:    rp.FavCount,
		Width:       width,
		Height:      height,
		FileSize:    fileSize,
		FileExt:     ext,
		MediaKind:   kind,
		ThumbURL:    thumbURL,
		SampleURL:   sampleURL,
		OriginalURL: origURL,
		PostURL:     prov.PostURL(src.BaseURL, rp.ID),
		Source:      rp.Source,
		Artists:     splitNonEmpty(rp.TagStringArtist),
		Characters:  splitNonEmpty(rp.TagStringCharacter),
		Copyrights:  splitNonEmpty(rp.TagStringCopyright),
		GeneralTags: splitNonEmpty(rp.TagStringGeneral),
		MetaTags:    splitNonEmpty(rp.TagStringMeta),
		CreatedAt:   rp.CreatedAt,
	}, true
}

func splitNonEmpty(s string) []string {
	parts := strings.Fields(s)
	if parts == nil {
		return []string{}
	}
	return parts
}

func formatNetworkError(siteName string, err error) error {
	if siteName == "" {
		siteName = "图站"
	}
	msg := err.Error()
	if strings.Contains(msg, "timeout") || strings.Contains(msg, "deadline exceeded") {
		return fmt.Errorf("连接 %s 超时，请检查网络或代理设置: %w", siteName, err)
	}
	if strings.Contains(msg, "refused") || strings.Contains(msg, "no such host") || strings.Contains(msg, "EOF") {
		return fmt.Errorf("无法连接到 %s（请检查系统代理或手动填写 HTTP/SOCKS5 代理）: %w", siteName, err)
	}
	return err
}

func parseSiteError(siteName string, status int, body []byte) error {
	if siteName == "" {
		siteName = "图站"
	}
	var apiErr struct {
		Success bool   `json:"success"`
		Error   string `json:"error"`
		Message string `json:"message"`
	}
	if json.Unmarshal(body, &apiErr) == nil && (apiErr.Message != "" || apiErr.Error != "") {
		detail := apiErr.Message
		if detail == "" {
			detail = apiErr.Error
		}
		switch status {
		case http.StatusUnprocessableEntity:
			return fmt.Errorf("%s 限制 (422): %s（提示：匿名/普通账号 API 单次上限通常为 2 个 Tag，可在设置中将「API 最大 Tag 数」设为 2 以启用自动本地筛选）", siteName, detail)
		case http.StatusUnauthorized:
			return fmt.Errorf("%s 认证失败 (401): 请检查设置的用户名与 API Key (%s)", siteName, detail)
		case http.StatusTooManyRequests:
			return fmt.Errorf("%s 请求过于频繁 (429): 请稍等几秒后重试 (%s)", siteName, detail)
		default:
			return fmt.Errorf("%s 返回错误 (%d): %s", siteName, status, detail)
		}
	}

	switch status {
	case http.StatusForbidden:
		return fmt.Errorf("%s 访问被拒绝 (403)：可能触发了 Cloudflare 防护或代理 IP 受限，请尝试更换代理节点", siteName)
	case http.StatusTooManyRequests:
		return fmt.Errorf("%s 请求过于频繁 (429)：请稍后再试", siteName)
	case http.StatusUnauthorized:
		return fmt.Errorf("%s 认证失败 (401)：请检查用户名和 API Key", siteName)
	default:
		return fmt.Errorf("%s HTTP 请求失败 (状态码 %d)", siteName, status)
	}
}
