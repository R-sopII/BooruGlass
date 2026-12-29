package danbooru

// MediaVariant represents one entry in Danbooru's media_asset.variants list.
type MediaVariant struct {
	Type    string `json:"type"`
	URL     string `json:"url"`
	Width   int    `json:"width"`
	Height  int    `json:"height"`
	FileExt string `json:"file_ext"`
}

// MediaAsset holds Danbooru's modern variant metadata.
type MediaAsset struct {
	ID          int64          `json:"id"`
	ImageWidth  int            `json:"image_width"`
	ImageHeight int            `json:"image_height"`
	FileExt     string         `json:"file_ext"`
	FileSize    int64          `json:"file_size"`
	Variants    []MediaVariant `json:"variants"`
}

// RawPost maps directly to an entry returned by GET /posts.json.
type RawPost struct {
	ID                 int64       `json:"id"`
	CreatedAt          string      `json:"created_at"`
	Score              int         `json:"score"`
	FavCount           int         `json:"fav_count"`
	Rating             string      `json:"rating"`
	ImageWidth         int         `json:"image_width"`
	ImageHeight        int         `json:"image_height"`
	FileSize           int64       `json:"file_size"`
	FileExt            string      `json:"file_ext"`
	MD5                string      `json:"md5"`
	Source             string      `json:"source"`
	TagString          string      `json:"tag_string"`
	TagStringGeneral   string      `json:"tag_string_general"`
	TagStringArtist    string      `json:"tag_string_artist"`
	TagStringCharacter string      `json:"tag_string_character"`
	TagStringCopyright string      `json:"tag_string_copyright"`
	TagStringMeta      string      `json:"tag_string_meta"`
	FileURL            string      `json:"file_url"`
	LargeFileURL       string      `json:"large_file_url"`
	PreviewFileURL     string      `json:"preview_file_url"`
	IsDeleted          bool        `json:"is_deleted"`
	IsBanned           bool        `json:"is_banned"`
	MediaAsset         *MediaAsset `json:"media_asset"`
}

// PostItem is the normalized post object exposed to the frontend and downloader.
type PostItem struct {
	ID          int64    `json:"id"`
	SourceID    string   `json:"sourceId,omitempty"`
	SourceName  string   `json:"sourceName,omitempty"`
	Rating      string   `json:"rating"`
	Score       int      `json:"score"`
	FavCount    int      `json:"favCount"`
	Width       int      `json:"width"`
	Height      int      `json:"height"`
	FileSize    int64    `json:"fileSize"`
	FileExt     string   `json:"fileExt"`
	MediaKind   string   `json:"mediaKind"` // "static", "gif", "video", "ugoira"
	ThumbURL    string   `json:"thumbUrl"`
	SampleURL   string   `json:"sampleUrl"`
	OriginalURL string   `json:"originalUrl"`
	PostURL     string   `json:"postUrl"`
	Source      string   `json:"source"`
	Artists     []string `json:"artists"`
	Characters  []string `json:"characters"`
	Copyrights  []string `json:"copyrights"`
	GeneralTags []string `json:"generalTags"`
	MetaTags    []string `json:"metaTags"`
	CreatedAt   string   `json:"createdAt"`
}

// SearchRequest represents a frontend paginated search call.
type SearchRequest struct {
	SourceID    string   `json:"sourceId,omitempty"` // optional override; empty uses config default
	Tags        string   `json:"tags"`
	Sort        string   `json:"sort"`        // "", "newest", "score", "favcount", "random"
	Ratings     []string `json:"ratings"`     // subset of ["g","s","q","e"]
	MediaType   string   `json:"mediaType"`   // "all", "static", "animated"
	BlockedTags []string `json:"blockedTags"` // nil uses config default; empty disables blocking
	APIPage     int      `json:"apiPage"`
	Offset      int      `json:"offset"` // matching items to skip on the starting APIPage
	TargetCount int      `json:"targetCount"`
}

// SearchResponse returns normalized posts along with pagination & local filtering diagnostics.
type SearchResponse struct {
	SourceID             string            `json:"sourceId"`
	SourceName           string            `json:"sourceName"`
	Posts                []PostItem        `json:"posts"`
	APITags              []string          `json:"apiTags"`
	LocalTags            []string          `json:"localTags"`
	BlockedTags          []string          `json:"blockedTags"`
	NextAPIPage          int               `json:"nextApiPage"`
	NextOffset           int               `json:"nextOffset"`
	HasMore              bool              `json:"hasMore"`
	ScannedCount         int               `json:"scannedCount"`
	FilteredRatingCount  int               `json:"filteredRatingCount"`
	FilteredMediaCount   int               `json:"filteredMediaCount"`
	FilteredTagCount     int               `json:"filteredTagCount"`
	FilteredBlockedCount int               `json:"filteredBlockedCount"`
	UnavailableCount     int               `json:"unavailableCount"`
	TagTranslations      map[string]string `json:"tagTranslations,omitempty"`
	Note                 string            `json:"note,omitempty"`
}

// AutocompleteItem maps to entries from GET /autocomplete.json or offline ZH dictionary.
type AutocompleteItem struct {
	Type       string `json:"type"`
	Label      string `json:"label"`
	Value      string `json:"value"`
	ZH         string `json:"zh,omitempty"`
	MatchedAs  string `json:"matchedAs,omitempty"`
	Category   int    `json:"category"`
	PostCount  int    `json:"post_count"`
	Antecedent string `json:"antecedent,omitempty"`
	Source     string `json:"source,omitempty"` // "danbooru" or "local"
}

// ConnectionTestResult summarizes a connectivity check against Danbooru.
type ConnectionTestResult struct {
	OK          bool   `json:"ok"`
	LatencyMS   int64  `json:"latencyMs"`
	ProxySource string `json:"proxySource"`
	ProxyURL    string `json:"proxyUrl"`
	AuthUser    string `json:"authUser,omitempty"`
	AuthLevel   string `json:"authLevel,omitempty"`
	Message     string `json:"message"`
}
