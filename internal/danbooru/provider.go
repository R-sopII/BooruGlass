package danbooru

import (
	"context"
	"encoding/json"
	"fmt"
	"html"
	"io"
	"net/http"
	"net/url"
	"path"
	"strconv"
	"strings"
	"time"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/tagdict"
)

const (
	EngineDanbooru = "danbooru"
	EngineMoebooru = "moebooru"
	EngineGelbooru = "gelbooru"
)

// SourceInfo describes a built-in booru image source and its adapter engine.
type SourceInfo struct {
	ID               string   `json:"id"`
	Name             string   `json:"name"`
	ShortName        string   `json:"shortName"`
	Badge            string   `json:"badge"`
	Description      string   `json:"description"`
	Engine           string   `json:"engine"`
	BaseURL          string   `json:"baseUrl"`
	SFWOnly          bool     `json:"sfwOnly"`
	SupportedRatings []string `json:"supportedRatings"` // subset of ["g","s","q","e"]
	MaxAPITags       int      `json:"maxApiTags"`       // 0 => inherit cfg.MaxAPITags
	ForceTag         string   `json:"-"`                // optional mandatory API tag
	Accent           string   `json:"accent"`
	MediaHosts       []string `json:"-"`
}

var builtinSources = []SourceInfo{
	{
		ID:               "danbooru",
		Name:             "Danbooru",
		ShortName:        "Danbooru",
		Badge:            "全分级",
		Description:      "Danbooru 主站，标签最全，支持 G / S / Q / E 完整 4 级分级",
		Engine:           EngineDanbooru,
		BaseURL:          "https://danbooru.donmai.us",
		SFWOnly:          false,
		SupportedRatings: []string{"g", "s", "q", "e"},
		MaxAPITags:       0,
		Accent:           "#e79821",
		MediaHosts:       []string{"donmai.us"},
	},
	{
		ID:               "yandere",
		Name:             "Yande.re",
		ShortName:        "Yande.re",
		Badge:            "全分级画集",
		Description:      "高清官方画集/扫描图/壁纸站，支持 G / Q / E 完整分级",
		Engine:           EngineMoebooru,
		BaseURL:          "https://yande.re",
		SFWOnly:          false,
		SupportedRatings: []string{"g", "q", "e"},
		MaxAPITags:       6,
		Accent:           "#ec4899",
		MediaHosts:       []string{"yande.re"},
	},
	{
		ID:               "safebooru_dan",
		Name:             "Safebooru (官)",
		ShortName:        "Safe官方",
		Badge:            "官方全年龄",
		Description:      "Danbooru 官方全年龄镜像，支持 G / S 分级（无 Q / R18）",
		Engine:           EngineDanbooru,
		BaseURL:          "https://safebooru.donmai.us",
		SFWOnly:          true,
		SupportedRatings: []string{"g", "s"},
		MaxAPITags:       0,
		Accent:           "#28a745",
		MediaHosts:       []string{"donmai.us"},
	},
	{
		ID:               "sakugabooru",
		Name:             "Sakugabooru",
		ShortName:        "Sakuga",
		Badge:            "作画动图",
		Description:      "动画原画作画片段库（GIF / MP4 / WebM），支持 G / Q（无 R18）",
		Engine:           EngineMoebooru,
		BaseURL:          "https://www.sakugabooru.com",
		SFWOnly:          true,
		SupportedRatings: []string{"g", "q"},
		MaxAPITags:       6,
		Accent:           "#a855f7",
		MediaHosts:       []string{"sakugabooru.com"},
	},
}

// BuiltinSources returns a copy of all registered built-in image sources.
func BuiltinSources() []SourceInfo {
	out := make([]SourceInfo, len(builtinSources))
	for i, s := range builtinSources {
		s.SupportedRatings = append([]string(nil), s.SupportedRatings...)
		out[i] = s
	}
	return out
}

// SupportedRatingSet returns a lookup set of ratings supported by this source.
func (s SourceInfo) SupportedRatingSet() map[string]bool {
	out := make(map[string]bool, len(s.SupportedRatings))
	for _, r := range s.SupportedRatings {
		r = strings.ToLower(strings.TrimSpace(r))
		if r == "g" || r == "s" || r == "q" || r == "e" {
			out[r] = true
		}
	}
	if len(out) == 0 {
		out["g"] = true
	}
	return out
}

// ResolveSource returns the effective SourceInfo for the given sourceID and user config.
// When sourceID is "danbooru", cfg.BaseURL is respected so custom Danbooru mirrors keep working.
func ResolveSource(sourceID string, cfg config.AppConfig) SourceInfo {
	id := strings.ToLower(strings.TrimSpace(sourceID))
	if id == "" {
		id = strings.ToLower(strings.TrimSpace(cfg.SourceID))
	}
	if id == "yandere_safe" {
		id = "yandere"
	}
	for _, s := range builtinSources {
		if s.ID == id {
			res := s
			res.SupportedRatings = append([]string(nil), s.SupportedRatings...)
			if res.ID == "danbooru" && strings.TrimSpace(cfg.BaseURL) != "" {
				res.BaseURL = strings.TrimRight(strings.TrimSpace(cfg.BaseURL), "/")
			}
			return res
		}
	}
	res := builtinSources[0]
	res.SupportedRatings = append([]string(nil), res.SupportedRatings...)
	if strings.TrimSpace(cfg.BaseURL) != "" {
		res.BaseURL = strings.TrimRight(strings.TrimSpace(cfg.BaseURL), "/")
	}
	return res
}

// IsAllowedMediaHost prevents SSRF while permitting official media/CDN hosts of all built-in sources
// plus the user-configured BaseURL host.
func IsAllowedMediaHost(u *url.URL, extraBaseURL string) bool {
	if u == nil {
		return false
	}
	scheme := strings.ToLower(u.Scheme)
	if scheme != "https" && scheme != "http" {
		return false
	}
	host := strings.ToLower(u.Hostname())
	if host == "" {
		return false
	}
	for _, src := range builtinSources {
		for _, allowed := range src.MediaHosts {
			if host == allowed || strings.HasSuffix(host, "."+allowed) {
				return true
			}
		}
	}
	if baseParsed, err := url.Parse(strings.TrimSpace(extraBaseURL)); err == nil && baseParsed.Hostname() != "" {
		if strings.EqualFold(host, baseParsed.Hostname()) {
			return true
		}
	}
	return false
}

// RefererForMediaURL returns the matching site origin Referer for a media URL so hotlink checks pass
// cleanly across every built-in source (even when downloading mixed-source carts).
func RefererForMediaURL(rawURL string, fallbackBaseURL string) string {
	if u, err := url.Parse(strings.TrimSpace(rawURL)); err == nil {
		host := strings.ToLower(u.Hostname())
		for _, src := range builtinSources {
			for _, allowed := range src.MediaHosts {
				if host == allowed || strings.HasSuffix(host, "."+allowed) {
					return strings.TrimRight(src.BaseURL, "/") + "/"
				}
			}
		}
	}
	fb := strings.TrimRight(strings.TrimSpace(fallbackBaseURL), "/")
	if fb == "" {
		fb = "https://danbooru.donmai.us"
	}
	return fb + "/"
}

// Provider abstracts engine-specific booru REST APIs behind a unified RawPost contract.
type Provider interface {
	FetchPage(ctx context.Context, httpClient *http.Client, cfg config.AppConfig, src SourceInfo, apiTags []string, page, limit int) ([]RawPost, error)
	Autocomplete(ctx context.Context, httpClient *http.Client, cfg config.AppConfig, src SourceInfo, cleanQuery string, limit int) ([]AutocompleteItem, error)
	TestConnection(ctx context.Context, httpClient *http.Client, cfg config.AppConfig, src SourceInfo) (latencyMS int64, authUser, authLevel string, err error)
	MapSortTag(sortMode string) string
	PostURL(baseURL string, id int64) string
}

func providerForEngine(engine string) Provider {
	switch engine {
	case EngineMoebooru:
		return moebooruProvider{}
	case EngineGelbooru:
		return gelbooruProvider{}
	default:
		return danbooruProvider{}
	}
}

func newProviderRequest(ctx context.Context, cfg config.AppConfig, src SourceInfo, endpoint string) (*http.Request, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, endpoint, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", UserAgent)
	req.Header.Set("Accept", "application/json")
	if src.Engine == EngineDanbooru && cfg.Username != "" && cfg.APIKey != "" {
		req.SetBasicAuth(cfg.Username, cfg.APIKey)
	}
	return req, nil
}

// normalizeRemoteURL turns protocol-relative ("//host/...") or path-relative ("/data/...") URLs into absolute HTTPS URLs.
func normalizeRemoteURL(raw string, baseURL string) string {
	s := strings.TrimSpace(raw)
	if s == "" {
		return ""
	}
	if strings.HasPrefix(s, "//") {
		return "https:" + s
	}
	if strings.HasPrefix(s, "http://") || strings.HasPrefix(s, "https://") {
		return s
	}
	if strings.HasPrefix(s, "/") {
		return strings.TrimRight(baseURL, "/") + s
	}
	return strings.TrimRight(baseURL, "/") + "/" + s
}

func extFromURL(rawURL string) string {
	u, err := url.Parse(rawURL)
	p := rawURL
	if err == nil && u.Path != "" {
		p = u.Path
	}
	ext := strings.TrimPrefix(strings.ToLower(path.Ext(p)), ".")
	if len(ext) > 6 {
		return ""
	}
	return ext
}

// normalizeBooruRating maps Danbooru / Moebooru / Gelbooru ratings onto Danbooru v2's g/s/q/e tokens.
// For Moebooru (which only has s/q/e with no "g"), "s" (Safe) is normalized to "g" (General/全年龄).
func normalizeBooruRating(raw string, isMoebooru bool) string {
	r := strings.ToLower(strings.TrimSpace(raw))
	switch r {
	case "g", "general", "safe":
		return "g"
	case "s":
		if isMoebooru {
			return "g"
		}
		return "s"
	case "sensitive":
		return "s"
	case "q", "questionable":
		return "q"
	case "e", "explicit":
		return "e"
	default:
		return "g"
	}
}

// categorizeFlatTags classifies space-separated tags from Moebooru/Gelbooru using the offline 82k Danbooru
// dictionary so Lightbox displays Artist/Character/Copyright/Meta groups and id_artist naming keeps working.
func categorizeFlatTags(tagStr string) (cleanAll, artists, characters, copyrights, general, meta string) {
	unescaped := html.UnescapeString(strings.TrimSpace(tagStr))
	tokens := strings.Fields(unescaped)
	if len(tokens) == 0 {
		return "", "", "", "", "", ""
	}

	dict := tagdict.Default()
	var aList, cList, cpList, gList, mList []string
	cleanTokens := make([]string, 0, len(tokens))

	for _, tok := range tokens {
		t := strings.TrimSpace(tok)
		if t == "" {
			continue
		}
		cleanTokens = append(cleanTokens, t)
		if cat, ok := dict.LookupCategory(t); ok {
			switch cat {
			case 1:
				aList = append(aList, t)
			case 3:
				cpList = append(cpList, t)
			case 4:
				cList = append(cList, t)
			case 5:
				mList = append(mList, t)
			default:
				gList = append(gList, t)
			}
		} else {
			gList = append(gList, t)
		}
	}

	return strings.Join(cleanTokens, " "),
		strings.Join(aList, " "),
		strings.Join(cList, " "),
		strings.Join(cpList, " "),
		strings.Join(gList, " "),
		strings.Join(mList, " ")
}

func parseFlexibleTimestamp(raw json.RawMessage) string {
	s := strings.TrimSpace(string(raw))
	if s == "" || s == "null" {
		return ""
	}
	var strVal string
	if json.Unmarshal(raw, &strVal) == nil {
		return strVal
	}
	var intVal int64
	if json.Unmarshal(raw, &intVal) == nil && intVal > 0 {
		return time.Unix(intVal, 0).UTC().Format(time.RFC3339)
	}
	return strings.Trim(s, `"`)
}

// =========================================================================
// Engine 1: Danbooru v2 (danbooru.donmai.us / safebooru.donmai.us)
// =========================================================================

type danbooruProvider struct{}

func (danbooruProvider) MapSortTag(sortMode string) string {
	switch strings.ToLower(strings.TrimSpace(sortMode)) {
	case "score":
		return "order:score"
	case "favcount":
		return "order:favcount"
	case "random":
		return "order:random"
	default:
		return ""
	}
}

func (danbooruProvider) PostURL(baseURL string, id int64) string {
	return fmt.Sprintf("%s/posts/%d", strings.TrimRight(baseURL, "/"), id)
}

func (danbooruProvider) FetchPage(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	apiTags []string,
	page, limit int,
) ([]RawPost, error) {
	u, err := url.Parse(src.BaseURL + "/posts.json")
	if err != nil {
		return nil, err
	}
	q := u.Query()
	if len(apiTags) > 0 {
		q.Set("tags", strings.Join(apiTags, " "))
	}
	q.Set("page", strconv.Itoa(page))
	q.Set("limit", strconv.Itoa(limit))
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 16<<20))
	if err != nil {
		return nil, fmt.Errorf("读取响应失败: %w", err)
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	var posts []RawPost
	if err := json.Unmarshal(body, &posts); err != nil {
		return nil, fmt.Errorf("解析 %s 返回数据失败（可能被 Cloudflare 拦截或代理返回了非 JSON 内容）: %w", src.Name, err)
	}
	return posts, nil
}

func (danbooruProvider) Autocomplete(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	cleanQuery string,
	limit int,
) ([]AutocompleteItem, error) {
	u, err := url.Parse(src.BaseURL + "/autocomplete.json")
	if err != nil {
		return nil, err
	}
	q := u.Query()
	q.Set("search[query]", cleanQuery)
	q.Set("search[type]", "tag_query")
	q.Set("limit", strconv.Itoa(limit))
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	var items []AutocompleteItem
	if err := json.Unmarshal(body, &items); err != nil {
		return nil, err
	}
	return items, nil
}

func (danbooruProvider) TestConnection(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
) (int64, string, string, error) {
	start := time.Now()
	hasAuth := src.ID == "danbooru" && cfg.Username != "" && cfg.APIKey != ""
	endpoint := src.BaseURL + "/posts.json?limit=1"
	if hasAuth {
		endpoint = src.BaseURL + "/profile.json"
	}
	req, err := newProviderRequest(ctx, cfg, src, endpoint)
	if err != nil {
		return 0, "", "", err
	}
	resp, err := httpClient.Do(req)
	latency := time.Since(start).Milliseconds()
	if err != nil {
		return latency, "", "", formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()
	body, _ := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if resp.StatusCode != http.StatusOK {
		return latency, "", "", parseSiteError(src.Name, resp.StatusCode, body)
	}
	if hasAuth {
		var profile struct {
			Name        string `json:"name"`
			LevelString string `json:"level_string"`
		}
		if json.Unmarshal(body, &profile) == nil && profile.Name != "" {
			return latency, profile.Name, profile.LevelString, nil
		}
	}
	return latency, "", "", nil
}

// =========================================================================
// Engine 2: Moebooru (yande.re / sakugabooru.com)
// =========================================================================

type moebooruProvider struct{}

type moebooruPost struct {
	ID         int64           `json:"id"`
	Tags       string          `json:"tags"`
	CreatedAt  json.RawMessage `json:"created_at"`
	Source     string          `json:"source"`
	Score      int             `json:"score"`
	MD5        string          `json:"md5"`
	FileSize   int64           `json:"file_size"`
	FileExt    string          `json:"file_ext"`
	FileURL    string          `json:"file_url"`
	PreviewURL string          `json:"preview_url"`
	SampleURL  string          `json:"sample_url"`
	JPEGURL    string          `json:"jpeg_url"`
	Width      int             `json:"width"`
	Height     int             `json:"height"`
	Rating     string          `json:"rating"`
	Status     string          `json:"status"`
}

func (moebooruProvider) MapSortTag(sortMode string) string {
	switch strings.ToLower(strings.TrimSpace(sortMode)) {
	case "score", "favcount":
		return "order:score"
	case "random":
		return "order:random"
	default:
		return ""
	}
}

func (moebooruProvider) PostURL(baseURL string, id int64) string {
	return fmt.Sprintf("%s/post/show/%d", strings.TrimRight(baseURL, "/"), id)
}

func (moebooruProvider) FetchPage(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	apiTags []string,
	page, limit int,
) ([]RawPost, error) {
	u, err := url.Parse(src.BaseURL + "/post.json")
	if err != nil {
		return nil, err
	}
	q := u.Query()
	if len(apiTags) > 0 {
		q.Set("tags", strings.Join(apiTags, " "))
	}
	q.Set("page", strconv.Itoa(page))
	q.Set("limit", strconv.Itoa(limit))
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 16<<20))
	if err != nil {
		return nil, fmt.Errorf("读取响应失败: %w", err)
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	return parseMoebooruPosts(body, src.BaseURL)
}

func parseMoebooruPosts(body []byte, baseURL string) ([]RawPost, error) {
	trimmed := strings.TrimSpace(string(body))
	if trimmed == "" || trimmed == "[]" {
		return []RawPost{}, nil
	}
	var raw []moebooruPost
	if err := json.Unmarshal([]byte(trimmed), &raw); err != nil {
		return nil, fmt.Errorf("解析 Moebooru 数据失败（可能触发站点防护或代理异常）: %w", err)
	}
	out := make([]RawPost, 0, len(raw))
	for _, m := range raw {
		if strings.EqualFold(m.Status, "deleted") {
			continue
		}
		origURL := normalizeRemoteURL(m.FileURL, baseURL)
		if origURL == "" {
			origURL = normalizeRemoteURL(m.JPEGURL, baseURL)
		}
		if origURL == "" {
			continue
		}
		sampleURL := normalizeRemoteURL(m.SampleURL, baseURL)
		if sampleURL == "" {
			sampleURL = normalizeRemoteURL(m.JPEGURL, baseURL)
		}
		if sampleURL == "" {
			sampleURL = origURL
		}
		previewURL := normalizeRemoteURL(m.PreviewURL, baseURL)
		if previewURL == "" {
			previewURL = sampleURL
		}
		ext := strings.ToLower(strings.TrimSpace(m.FileExt))
		if ext == "" {
			ext = extFromURL(origURL)
		}

		allTags, artists, chars, copyrights, general, meta := categorizeFlatTags(m.Tags)
		out = append(out, RawPost{
			ID:                 m.ID,
			CreatedAt:          parseFlexibleTimestamp(m.CreatedAt),
			Score:              m.Score,
			Rating:             normalizeBooruRating(m.Rating, true),
			ImageWidth:         m.Width,
			ImageHeight:        m.Height,
			FileSize:           m.FileSize,
			FileExt:            ext,
			MD5:                m.MD5,
			Source:             m.Source,
			TagString:          allTags,
			TagStringArtist:    artists,
			TagStringCharacter: chars,
			TagStringCopyright: copyrights,
			TagStringGeneral:   general,
			TagStringMeta:      meta,
			FileURL:            origURL,
			LargeFileURL:       sampleURL,
			PreviewFileURL:     previewURL,
		})
	}
	return out, nil
}

func (moebooruProvider) Autocomplete(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	cleanQuery string,
	limit int,
) ([]AutocompleteItem, error) {
	u, err := url.Parse(src.BaseURL + "/tag.json")
	if err != nil {
		return nil, err
	}
	q := u.Query()
	q.Set("name", cleanQuery+"*")
	q.Set("order", "count")
	q.Set("limit", strconv.Itoa(limit))
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	var raw []struct {
		Name  string `json:"name"`
		Count int    `json:"count"`
		Type  int    `json:"type"`
	}
	if err := json.Unmarshal(body, &raw); err != nil {
		return nil, err
	}
	items := make([]AutocompleteItem, 0, len(raw))
	for _, r := range raw {
		if r.Name == "" {
			continue
		}
		items = append(items, AutocompleteItem{
			Type:      "tag-word",
			Label:     r.Name,
			Value:     r.Name,
			Category:  r.Type,
			PostCount: r.Count,
		})
	}
	return items, nil
}

func (moebooruProvider) TestConnection(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
) (int64, string, string, error) {
	start := time.Now()
	endpoint := src.BaseURL + "/post.json?limit=1"
	req, err := newProviderRequest(ctx, cfg, src, endpoint)
	if err != nil {
		return 0, "", "", err
	}
	resp, err := httpClient.Do(req)
	latency := time.Since(start).Milliseconds()
	if err != nil {
		return latency, "", "", formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()
	body, _ := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if resp.StatusCode != http.StatusOK {
		return latency, "", "", parseSiteError(src.Name, resp.StatusCode, body)
	}
	return latency, "", "", nil
}

// =========================================================================
// Engine 3: Gelbooru DAPI
// =========================================================================

type gelbooruProvider struct{}

type gelbooruPost struct {
	ID         int64           `json:"id"`
	Directory  json.RawMessage `json:"directory"`
	Hash       string          `json:"hash"`
	Width      int             `json:"width"`
	Height     int             `json:"height"`
	Image      string          `json:"image"`
	Owner      string          `json:"owner"`
	Rating     string          `json:"rating"`
	Sample     json.RawMessage `json:"sample"`
	Score      json.RawMessage `json:"score"`
	Tags       string          `json:"tags"`
	FileURL    string          `json:"file_url"`
	SampleURL  string          `json:"sample_url"`
	PreviewURL string          `json:"preview_url"`
	Source     string          `json:"source"`
	Change     int64           `json:"change"`
}

func (gelbooruProvider) MapSortTag(sortMode string) string {
	switch strings.ToLower(strings.TrimSpace(sortMode)) {
	case "score", "favcount":
		return "sort:score:desc"
	case "random":
		return "sort:random"
	default:
		return ""
	}
}

func (gelbooruProvider) PostURL(baseURL string, id int64) string {
	return fmt.Sprintf("%s/index.php?page=post&s=view&id=%d", strings.TrimRight(baseURL, "/"), id)
}

func (gelbooruProvider) FetchPage(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	apiTags []string,
	page, limit int,
) ([]RawPost, error) {
	u, err := url.Parse(src.BaseURL + "/index.php")
	if err != nil {
		return nil, err
	}
	pid := page - 1
	if pid < 0 {
		pid = 0
	}
	q := u.Query()
	q.Set("page", "dapi")
	q.Set("s", "post")
	q.Set("q", "index")
	q.Set("json", "1")
	if len(apiTags) > 0 {
		q.Set("tags", strings.Join(apiTags, " "))
	}
	q.Set("pid", strconv.Itoa(pid))
	q.Set("limit", strconv.Itoa(limit))
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 16<<20))
	if err != nil {
		return nil, fmt.Errorf("读取响应失败: %w", err)
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	return parseGelbooruPosts(body, src.BaseURL)
}

func parseFlexString(raw json.RawMessage) string {
	s := strings.TrimSpace(string(raw))
	if s == "" || s == "null" {
		return ""
	}
	var str string
	if json.Unmarshal(raw, &str) == nil {
		return str
	}
	var n int64
	if json.Unmarshal(raw, &n) == nil {
		return strconv.FormatInt(n, 10)
	}
	return strings.Trim(s, `"`)
}

func parseFlexInt(raw json.RawMessage) int {
	s := strings.TrimSpace(string(raw))
	if s == "" || s == "null" {
		return 0
	}
	var n int
	if json.Unmarshal(raw, &n) == nil {
		return n
	}
	var str string
	if json.Unmarshal(raw, &str) == nil {
		v, _ := strconv.Atoi(strings.TrimSpace(str))
		return v
	}
	return 0
}

func parseFlexBool(raw json.RawMessage) bool {
	s := strings.TrimSpace(string(raw))
	if s == "" || s == "null" || s == "false" || s == "0" || s == `"0"` || s == `"false"` {
		return false
	}
	return s == "true" || s == "1" || s == `"1"` || s == `"true"`
}

func parseGelbooruPosts(body []byte, baseURL string) ([]RawPost, error) {
	trimmed := strings.TrimSpace(string(body))
	if trimmed == "" || trimmed == "[]" || trimmed == "{}" {
		return []RawPost{}, nil
	}

	var raw []gelbooruPost
	if strings.HasPrefix(trimmed, "[") {
		if err := json.Unmarshal([]byte(trimmed), &raw); err != nil {
			return nil, fmt.Errorf("解析 Gelbooru 数据失败: %w", err)
		}
	} else {
		var wrapper struct {
			Post []gelbooruPost `json:"post"`
		}
		if err := json.Unmarshal([]byte(trimmed), &wrapper); err != nil {
			return nil, fmt.Errorf("解析 Gelbooru 数据失败: %w", err)
		}
		raw = wrapper.Post
	}

	base := strings.TrimRight(baseURL, "/")
	out := make([]RawPost, 0, len(raw))
	for _, g := range raw {
		dir := strings.Trim(parseFlexString(g.Directory), "/")
		imgName := strings.TrimSpace(g.Image)
		dotIdx := strings.LastIndex(imgName, ".")
		baseName := imgName
		if dotIdx > 0 {
			baseName = imgName[:dotIdx]
		}

		origURL := normalizeRemoteURL(g.FileURL, base)
		if origURL == "" && dir != "" && imgName != "" {
			origURL = fmt.Sprintf("%s/images/%s/%s", base, dir, url.PathEscape(imgName))
		}
		if origURL == "" {
			continue
		}

		sampleURL := normalizeRemoteURL(g.SampleURL, base)
		if sampleURL == "" {
			if parseFlexBool(g.Sample) && dir != "" && baseName != "" {
				sampleURL = fmt.Sprintf("%s/samples/%s/sample_%s.jpg", base, dir, url.PathEscape(baseName))
			} else {
				sampleURL = origURL
			}
		}

		previewURL := normalizeRemoteURL(g.PreviewURL, base)
		if previewURL == "" {
			if dir != "" && baseName != "" {
				previewURL = fmt.Sprintf("%s/thumbnails/%s/thumbnail_%s.jpg", base, dir, url.PathEscape(baseName))
			} else {
				previewURL = sampleURL
			}
		}

		ext := extFromURL(origURL)
		if ext == "" {
			ext = "jpg"
		}
		created := ""
		if g.Change > 0 {
			created = time.Unix(g.Change, 0).UTC().Format(time.RFC3339)
		}

		allTags, artists, chars, copyrights, general, meta := categorizeFlatTags(g.Tags)
		out = append(out, RawPost{
			ID:                 g.ID,
			CreatedAt:          created,
			Score:              parseFlexInt(g.Score),
			Rating:             normalizeBooruRating(g.Rating, false),
			ImageWidth:         g.Width,
			ImageHeight:        g.Height,
			FileExt:            ext,
			MD5:                g.Hash,
			Source:             g.Source,
			TagString:          allTags,
			TagStringArtist:    artists,
			TagStringCharacter: chars,
			TagStringCopyright: copyrights,
			TagStringGeneral:   general,
			TagStringMeta:      meta,
			FileURL:            origURL,
			LargeFileURL:       sampleURL,
			PreviewFileURL:     previewURL,
		})
	}
	return out, nil
}

func (gelbooruProvider) Autocomplete(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
	cleanQuery string,
	limit int,
) ([]AutocompleteItem, error) {
	u, err := url.Parse(src.BaseURL + "/autocomplete.php")
	if err != nil {
		return nil, err
	}
	q := u.Query()
	q.Set("q", cleanQuery)
	u.RawQuery = q.Encode()

	req, err := newProviderRequest(ctx, cfg, src, u.String())
	if err != nil {
		return nil, err
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != http.StatusOK {
		return nil, parseSiteError(src.Name, resp.StatusCode, body)
	}

	var raw []struct {
		Label string `json:"label"`
		Value string `json:"value"`
		Type  string `json:"type"`
	}
	if err := json.Unmarshal(body, &raw); err != nil {
		return nil, err
	}
	items := make([]AutocompleteItem, 0, min(len(raw), limit))
	dict := tagdict.Default()
	for _, r := range raw {
		val := strings.TrimSpace(r.Value)
		if val == "" {
			continue
		}
		cat := 0
		if c, ok := dict.LookupCategory(val); ok {
			cat = c
		}
		items = append(items, AutocompleteItem{
			Type:     "tag-word",
			Label:    val,
			Value:    val,
			Category: cat,
		})
		if len(items) >= limit {
			break
		}
	}
	return items, nil
}

func (gelbooruProvider) TestConnection(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	src SourceInfo,
) (int64, string, string, error) {
	start := time.Now()
	endpoint := src.BaseURL + "/index.php?page=dapi&s=post&q=index&json=1&limit=1"
	req, err := newProviderRequest(ctx, cfg, src, endpoint)
	if err != nil {
		return 0, "", "", err
	}
	resp, err := httpClient.Do(req)
	latency := time.Since(start).Milliseconds()
	if err != nil {
		return latency, "", "", formatNetworkError(src.Name, err)
	}
	defer resp.Body.Close()
	body, _ := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if resp.StatusCode != http.StatusOK {
		return latency, "", "", parseSiteError(src.Name, resp.StatusCode, body)
	}
	return latency, "", "", nil
}
