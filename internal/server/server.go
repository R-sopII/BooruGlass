package server

import (
	"container/list"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/danbooru"
	"danbooru-grabber/internal/downloader"
	"danbooru-grabber/internal/proxy"
	"danbooru-grabber/internal/sysdialog"
	"danbooru-grabber/internal/tagdict"
	"danbooru-grabber/web"
)

const (
	AppVersion          = "0.0.2"
	thumbCacheMaxBytes  = 32 << 20 // 32 MB RAM LRU cache for fast thumbnail revisits
	thumbCacheMaxObject = 512 << 10
)

type cachedMedia struct {
	key         string
	contentType string
	data        []byte
}

type mediaLRU struct {
	mu      sync.Mutex
	maxSize int64
	curSize int64
	ll      *list.List
	items   map[string]*list.Element
}

func newMediaLRU(maxBytes int64) *mediaLRU {
	return &mediaLRU{
		maxSize: maxBytes,
		ll:      list.New(),
		items:   make(map[string]*list.Element, 256),
	}
}

func (c *mediaLRU) Get(key string) (cachedMedia, bool) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if elem, ok := c.items[key]; ok {
		c.ll.MoveToFront(elem)
		return elem.Value.(cachedMedia), true
	}
	return cachedMedia{}, false
}

func (c *mediaLRU) Put(entry cachedMedia) {
	sz := int64(len(entry.data))
	if sz == 0 || sz > thumbCacheMaxObject {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if elem, ok := c.items[entry.key]; ok {
		old := elem.Value.(cachedMedia)
		c.curSize -= int64(len(old.data))
		elem.Value = entry
		c.curSize += sz
		c.ll.MoveToFront(elem)
	} else {
		elem := c.ll.PushFront(entry)
		c.items[entry.key] = elem
		c.curSize += sz
	}
	for c.curSize > c.maxSize && c.ll.Len() > 0 {
		back := c.ll.Back()
		old := back.Value.(cachedMedia)
		c.ll.Remove(back)
		delete(c.items, old.key)
		c.curSize -= int64(len(old.data))
	}
}

// FolderPickerFunc abstracts opening the OS folder dialog (dispatched onto UI thread when available).
type FolderPickerFunc func(title string, initialDir string) (string, error)

// Server hosts the embedded desktop UI and local JSON/media APIs on 127.0.0.1.
type Server struct {
	cfgStore   *config.Store
	apiClient  *danbooru.Client
	dlManager  *downloader.Manager
	pickFolder FolderPickerFunc

	mediaMu     sync.Mutex
	mediaClient *http.Client
	mediaKey    string
	mediaCache  *mediaLRU

	mux *http.ServeMux
}

// New constructs a Server wired to the app services.
func New(
	cfgStore *config.Store,
	apiClient *danbooru.Client,
	dlManager *downloader.Manager,
	pickFolder FolderPickerFunc,
) *Server {
	if pickFolder == nil {
		pickFolder = func(title, initialDir string) (string, error) {
			return sysdialog.PickFolder(0, title, initialDir)
		}
	}
	s := &Server{
		cfgStore:   cfgStore,
		apiClient:  apiClient,
		dlManager:  dlManager,
		pickFolder: pickFolder,
		mediaCache: newMediaLRU(thumbCacheMaxBytes),
		mux:        http.NewServeMux(),
	}
	s.registerRoutes()
	return s
}

// Handler returns the root HTTP handler wrapped with local-origin safety checks.
func (s *Server) Handler() http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		// Guard state-mutating endpoints against cross-origin browser requests.
		if r.Method != http.MethodGet && r.Method != http.MethodHead {
			origin := r.Header.Get("Origin")
			if origin != "" {
				if u, err := url.Parse(origin); err != nil || !isLoopbackHost(u.Hostname()) {
					writeJSONError(w, http.StatusForbidden, "禁止跨站访问本地接口")
					return
				}
			}
		}
		s.mux.ServeHTTP(w, r)
	})
}

// ListenLocal binds an ephemeral loopback TCP listener and starts serving asynchronously.
func (s *Server) ListenLocal() (baseURL string, shutdown func(context.Context) error, err error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return "", nil, err
	}
	srv := &http.Server{
		Handler:           s.Handler(),
		ReadHeaderTimeout: 10 * time.Second,
	}
	go func() {
		_ = srv.Serve(ln)
	}()
	return "http://" + ln.Addr().String(), srv.Shutdown, nil
}

func (s *Server) registerRoutes() {
	s.mux.HandleFunc("/api/bootstrap", s.handleBootstrap)
	s.mux.HandleFunc("/api/settings", s.handleSettings)
	s.mux.HandleFunc("/api/test-connection", s.handleTestConnection)
	s.mux.HandleFunc("/api/search", s.handleSearch)
	s.mux.HandleFunc("/api/autocomplete", s.handleAutocomplete)
	s.mux.HandleFunc("/api/translate-tags", s.handleTranslateTags)
	s.mux.HandleFunc("/api/resolve-dir", s.handleResolveDir)
	s.mux.HandleFunc("/api/pick-folder", s.handlePickFolder)
	s.mux.HandleFunc("/api/open-folder", s.handleOpenFolder)
	s.mux.HandleFunc("/api/open-url", s.handleOpenURL)
	s.mux.HandleFunc("/api/download/start", s.handleDownloadStart)
	s.mux.HandleFunc("/api/download/status", s.handleDownloadStatus)
	s.mux.HandleFunc("/api/download/cancel", s.handleDownloadCancel)
	s.mux.HandleFunc("/api/download/retry", s.handleDownloadRetry)
	s.mux.HandleFunc("/api/illustrations/upload", s.handleIllustrationUpload)
	s.mux.HandleFunc("/api/illustrations/delete", s.handleIllustrationDelete)
	s.mux.HandleFunc("/api/illustrations/", s.handleIllustrationServe)
	s.mux.HandleFunc("/api/media", s.handleMediaProxy)

	// Embedded frontend UI
	fileServer := http.FileServer(http.FS(web.StaticFS()))
	s.mux.Handle("/", http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/" || strings.HasSuffix(r.URL.Path, ".html") || strings.HasSuffix(r.URL.Path, ".js") || strings.HasSuffix(r.URL.Path, ".css") {
			w.Header().Set("Cache-Control", "no-store")
		}
		fileServer.ServeHTTP(w, r)
	}))
}

func (s *Server) handleBootstrap(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	cfg := s.cfgStore.Get()
	proxyInfo, _, proxyErr := proxy.Resolve(cfg)
	proxyErrMsg := ""
	if proxyErr != nil {
		proxyErrMsg = proxyErr.Error()
	}

	tagsToTranslate := append([]string(nil), cfg.BlockedTags...)
	for _, qs := range cfg.QuickSearches {
		tagsToTranslate = append(tagsToTranslate, strings.Fields(qs.Query)...)
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"version":         AppVersion,
		"config":          cfg,
		"sources":         danbooru.BuiltinSources(),
		"proxy":           proxyInfo,
		"proxyError":      proxyErrMsg,
		"downloadStatus":  s.dlManager.Snapshot(),
		"configPath":      s.cfgStore.ConfigPath(),
		"cacheDir":        config.WebViewDataDir(),
		"tagTranslations": tagdict.Default().TranslateMany(tagsToTranslate),
	})
}

func (s *Server) handleSettings(w http.ResponseWriter, r *http.Request) {
	switch r.Method {
	case http.MethodGet:
		cfg := s.cfgStore.Get()
		proxyInfo, _, proxyErr := proxy.Resolve(cfg)
		proxyErrMsg := ""
		if proxyErr != nil {
			proxyErrMsg = proxyErr.Error()
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"config":     cfg,
			"proxy":      proxyInfo,
			"proxyError": proxyErrMsg,
		})

	case http.MethodPost:
		var next config.AppConfig
		if err := decodeJSON(r, &next); err != nil {
			writeJSONError(w, http.StatusBadRequest, "无效的配置数据: "+err.Error())
			return
		}
		if next.ProxyMode == "manual" && strings.TrimSpace(next.ProxyURL) != "" {
			if _, err := proxy.NormalizeProxyURL(next.ProxyURL); err != nil {
				writeJSONError(w, http.StatusBadRequest, err.Error())
				return
			}
		}
		saved, err := s.cfgStore.Update(next)
		if err != nil {
			writeJSONError(w, http.StatusInternalServerError, "保存配置失败: "+err.Error())
			return
		}
		s.resetMediaClient()
		s.apiClient.ResetPool()
		proxyInfo, _, proxyErr := proxy.Resolve(saved)
		proxyErrMsg := ""
		if proxyErr != nil {
			proxyErrMsg = proxyErr.Error()
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"config":     saved,
			"proxy":      proxyInfo,
			"proxyError": proxyErrMsg,
		})

	default:
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
	}
}

func (s *Server) handleTestConnection(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var override *config.AppConfig
	if r.Body != nil {
		body, _ := io.ReadAll(io.LimitReader(r.Body, 1<<20))
		if len(strings.TrimSpace(string(body))) > 0 {
			var cfg config.AppConfig
			if err := json.Unmarshal(body, &cfg); err == nil {
				override = &cfg
			}
		}
	}
	res := s.apiClient.TestConnection(r.Context(), override)
	writeJSON(w, http.StatusOK, res)
}

func (s *Server) handleSearch(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req danbooru.SearchRequest
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "搜索参数错误: "+err.Error())
		return
	}
	res, err := s.apiClient.SearchPosts(r.Context(), req)
	if err != nil {
		writeJSONError(w, http.StatusBadGateway, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, res)
}

func (s *Server) handleAutocomplete(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	if q == "" {
		writeJSON(w, http.StatusOK, []danbooru.AutocompleteItem{})
		return
	}
	sourceID := strings.TrimSpace(r.URL.Query().Get("sourceId"))
	items, err := s.apiClient.AutocompleteTagsForSource(r.Context(), q, 12, sourceID)
	if err != nil {
		writeJSONError(w, http.StatusBadGateway, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, items)
}

func (s *Server) handleTranslateTags(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		Tags []string `json:"tags"`
	}
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "参数错误: "+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"translations": tagdict.Default().TranslateMany(req.Tags),
	})
}

func (s *Server) handleResolveDir(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		SaveDir        string `json:"saveDir"`
		SubfolderByTag bool   `json:"subfolderByTag"`
		SearchQuery    string `json:"searchQuery"`
	}
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, err.Error())
		return
	}
	resolved := downloader.ResolveTargetDir(req.SaveDir, req.SubfolderByTag, req.SearchQuery)
	writeJSON(w, http.StatusOK, map[string]string{"targetDir": resolved})
}

func (s *Server) handlePickFolder(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		InitialDir string `json:"initialDir"`
		Persist    *bool  `json:"persist"`
	}
	_ = decodeJSON(r, &req)
	initial := strings.TrimSpace(req.InitialDir)
	if initial == "" {
		initial = s.cfgStore.Get().SaveDir
	}

	picked, err := s.pickFolder("选择图片保存目录", initial)
	if err != nil {
		if errors.Is(err, sysdialog.ErrCancelled) {
			writeJSON(w, http.StatusOK, map[string]any{"cancelled": true})
			return
		}
		writeJSONError(w, http.StatusInternalServerError, err.Error())
		return
	}

	shouldPersist := req.Persist == nil || *req.Persist
	if shouldPersist {
		cfg := s.cfgStore.Get()
		cfg.SaveDir = picked
		saved, _ := s.cfgStore.Update(cfg)
		writeJSON(w, http.StatusOK, map[string]any{
			"cancelled": false,
			"path":      picked,
			"config":    saved,
		})
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"cancelled": false,
		"path":      picked,
	})
}

func (s *Server) handleOpenFolder(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		Dir            string `json:"dir"`
		SubfolderByTag bool   `json:"subfolderByTag"`
		SearchQuery    string `json:"searchQuery"`
		Exact          bool   `json:"exact"`
	}
	_ = decodeJSON(r, &req)
	target := strings.TrimSpace(req.Dir)
	if target == "" {
		target = s.cfgStore.Get().SaveDir
	}
	if !req.Exact {
		target = downloader.ResolveTargetDir(target, req.SubfolderByTag, req.SearchQuery)
	}
	if err := sysdialog.OpenInExplorer(target); err != nil {
		writeJSONError(w, http.StatusInternalServerError, "打开文件夹失败: "+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "path": target})
}

func (s *Server) handleOpenURL(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		URL string `json:"url"`
	}
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, err.Error())
		return
	}
	if err := sysdialog.OpenExternalURL(req.URL); err != nil {
		writeJSONError(w, http.StatusBadRequest, "打开链接失败: "+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]bool{"ok": true})
}

func (s *Server) handleDownloadStart(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req downloader.StartRequest
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "下载请求参数错误: "+err.Error())
		return
	}
	snap, err := s.dlManager.Start(req)
	if err != nil {
		writeJSONError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, snap)
}

func (s *Server) handleDownloadStatus(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	writeJSON(w, http.StatusOK, s.dlManager.Snapshot())
}

func (s *Server) handleDownloadCancel(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	writeJSON(w, http.StatusOK, s.dlManager.Cancel())
}

func (s *Server) handleDownloadRetry(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	snap, err := s.dlManager.RetryFailed()
	if err != nil {
		writeJSONError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, snap)
}

func isValidRatingKey(r string) bool {
	return r == "g" || r == "s" || r == "q" || r == "e"
}

func allowedIllustrationExt(fileName, contentType string) string {
	ext := strings.ToLower(filepath.Ext(strings.TrimSpace(fileName)))
	switch ext {
	case ".png", ".webp", ".gif", ".avif", ".jpg", ".jpeg":
		return ext
	}
	ct := strings.ToLower(contentType)
	switch {
	case strings.Contains(ct, "png"):
		return ".png"
	case strings.Contains(ct, "webp"):
		return ".webp"
	case strings.Contains(ct, "gif"):
		return ".gif"
	case strings.Contains(ct, "avif"):
		return ".avif"
	case strings.Contains(ct, "jpeg"), strings.Contains(ct, "jpg"):
		return ".jpg"
	default:
		return ""
	}
}

var illusUploadSeq atomic.Uint64

func cleanIllustrationLabel(fileName string) string {
	base := filepath.Base(strings.TrimSpace(fileName))
	stem := strings.TrimSpace(strings.TrimSuffix(base, filepath.Ext(base)))
	if stem == "" || stem == "." || stem == ".." {
		return "插图"
	}
	if runes := []rune(stem); len(runes) > 24 {
		return string(runes[:24])
	}
	return stem
}

func (s *Server) handleIllustrationUpload(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	const maxUploadBytes = 16 << 20 // 16 MB
	r.Body = http.MaxBytesReader(w, r.Body, maxUploadBytes+4096)
	if err := r.ParseMultipartForm(maxUploadBytes); err != nil {
		writeJSONError(w, http.StatusBadRequest, "图片过大或上传数据无效（最大支持 16 MB）")
		return
	}
	scope := strings.ToLower(strings.TrimSpace(r.FormValue("scope")))
	if scope == "" {
		scope = "rating"
	}
	if scope != "rating" && scope != "filter" && scope != "settings" {
		writeJSONError(w, http.StatusBadRequest, "无效的插图作用域（仅支持 rating / filter / settings）")
		return
	}
	rating := strings.ToLower(strings.TrimSpace(r.FormValue("rating")))
	if scope == "rating" && !isValidRatingKey(rating) {
		writeJSONError(w, http.StatusBadRequest, "无效的分级标识（仅支持 g / s / q / e）")
		return
	}
	targetID := strings.TrimSpace(r.FormValue("id"))

	file, header, err := r.FormFile("file")
	if err != nil {
		writeJSONError(w, http.StatusBadRequest, "未检测到上传的图片文件")
		return
	}
	defer file.Close()

	data, err := io.ReadAll(io.LimitReader(file, maxUploadBytes+1))
	if err != nil || len(data) == 0 {
		writeJSONError(w, http.StatusBadRequest, "读取图片数据失败")
		return
	}
	if len(data) > maxUploadBytes {
		writeJSONError(w, http.StatusBadRequest, "图片体积超过 16 MB 上限")
		return
	}
	detectedCT := http.DetectContentType(data)
	ext := allowedIllustrationExt(header.Filename, detectedCT)
	if ext == "" {
		writeJSONError(w, http.StatusBadRequest, "仅支持 PNG / WebP / GIF / AVIF / JPG 格式图片")
		return
	}

	dir := s.cfgStore.IllustrationsDir()
	if err := os.MkdirAll(dir, 0o755); err != nil {
		writeJSONError(w, http.StatusInternalServerError, "创建插图目录失败: "+err.Error())
		return
	}

	var reqRefW, reqRefH float64
	if rawW := strings.TrimSpace(r.FormValue("refWidth")); rawW != "" {
		if parsed, err := strconv.ParseFloat(rawW, 64); err == nil && parsed > 0 && parsed < 100000 {
			reqRefW = parsed
		}
	}
	if rawH := strings.TrimSpace(r.FormValue("refHeight")); rawH != "" {
		if parsed, err := strconv.ParseFloat(rawH, 64); err == nil && parsed > 0 && parsed < 100000 {
			reqRefH = parsed
		}
	}

	cfg := s.cfgStore.Get()
	seq := illusUploadSeq.Add(1)

	if scope == "filter" || scope == "settings" {
		const maxPerSurface = 20
		list := cfg.FilterIllustrations
		if scope == "settings" {
			list = cfg.SettingsIllustrations
		}
		replaceIdx := -1
		if targetID != "" {
			for i := range list {
				if list[i].ID == targetID {
					replaceIdx = i
					break
				}
			}
		}
		if replaceIdx < 0 && len(list) >= maxPerSurface {
			writeJSONError(w, http.StatusBadRequest, fmt.Sprintf("该页面最多支持添加 %d 张常驻插图", maxPerSurface))
			return
		}

		fileName := fmt.Sprintf("illus_%s_%d_%d%s", scope, time.Now().UnixMilli(), seq, ext)
		destPath := filepath.Join(dir, fileName)
		if err := os.WriteFile(destPath, data, 0o600); err != nil {
			writeJSONError(w, http.StatusInternalServerError, "保存插图文件失败: "+err.Error())
			return
		}

		var item config.RatingIllustration
		if replaceIdx >= 0 {
			prev := list[replaceIdx]
			if prev.File != "" {
				_ = os.Remove(filepath.Join(dir, filepath.Base(prev.File)))
			}
			item = prev
			item.File = fileName
			if item.Name == "" {
				item.Name = cleanIllustrationLabel(header.Filename)
			}
			if item.Anchor == "" {
				item.Anchor = "drawer_br"
			}
			if !item.PivotCustom && item.PivotX == 0 && item.PivotY == 0 {
				item.PivotX, item.PivotY, item.PivotCustom = 50, 50, true
			}
			list[replaceIdx] = item
		} else {
			idx := len(list)
			stagger := [][2]float64{
				{-140, -150},
				{-20, -150},
				{100, -150},
				{-140, -40},
				{-20, -40},
			}
			if scope == "settings" {
				stagger = [][2]float64{
					{-140, -260},
					{-30, -260},
					{90, -260},
					{-140, -140},
					{-30, -140},
				}
			}
			pos := stagger[idx%len(stagger)]
			item = config.RatingIllustration{
				ID:          fmt.Sprintf("%s_%d_%d", scope, time.Now().UnixMilli(), seq),
				Name:        cleanIllustrationLabel(header.Filename),
				File:        fileName,
				Anchor:      "drawer_br",
				OffsetX:     pos[0],
				OffsetY:     pos[1],
				RefWidth:    reqRefW,
				RefHeight:   reqRefH,
				Scale:       1.0,
				Rotation:    0,
				FlipX:       false,
				FlipY:       false,
				PivotX:      50,
				PivotY:      50,
				PivotCustom: true,
				Opacity:     1.0,
			}
			list = append(list, item)
		}

		if scope == "settings" {
			cfg.SettingsIllustrations = list
		} else {
			cfg.FilterIllustrations = list
		}
		saved, err := s.cfgStore.Update(cfg)
		if err != nil {
			writeJSONError(w, http.StatusInternalServerError, "更新配置失败: "+err.Error())
			return
		}
		var savedItem config.RatingIllustration
		savedList := saved.FilterIllustrations
		if scope == "settings" {
			savedList = saved.SettingsIllustrations
		}
		for _, it := range savedList {
			if it.ID == item.ID {
				savedItem = it
				break
			}
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"config": saved,
			"scope":  scope,
			"id":     savedItem.ID,
			"item":   savedItem,
		})
		return
	}

	// Rating-bound illustration upload (Filter panel: g / s / q / e)
	if prev, ok := cfg.RatingIllustrations[rating]; ok && prev.File != "" {
		_ = os.Remove(filepath.Join(dir, filepath.Base(prev.File)))
	}

	fileName := fmt.Sprintf("rating_%s_%d_%d%s", rating, time.Now().UnixMilli(), seq, ext)
	destPath := filepath.Join(dir, fileName)
	if err := os.WriteFile(destPath, data, 0o600); err != nil {
		writeJSONError(w, http.StatusInternalServerError, "保存插图文件失败: "+err.Error())
		return
	}

	// Preserve existing placement or pick a clean default pixel offset anchored to panel bottom-right corner
	defaultPos := map[string][2]float64{
		"g": {-186, -150},
		"s": {-50, -150},
		"q": {140, -150},
		"e": {-140, -150},
	}[rating]
	prev := cfg.RatingIllustrations[rating]
	ox, oy, scale, rot, flipX, flipY, px, py, opacity := prev.OffsetX, prev.OffsetY, prev.Scale, prev.Rotation, prev.FlipX, prev.FlipY, prev.PivotX, prev.PivotY, prev.Opacity
	refW, refH := prev.RefWidth, prev.RefHeight
	if prev.File == "" || prev.Anchor != "drawer_br" {
		ox, oy, scale, rot, flipX, flipY, px, py, opacity = defaultPos[0], defaultPos[1], 1.0, 0, false, false, 50, 50, 1.0
		refW, refH = reqRefW, reqRefH
	} else if !prev.PivotCustom && px == 0 && py == 0 {
		px, py = 50, 50
	}
	if cfg.RatingIllustrations == nil {
		cfg.RatingIllustrations = map[string]config.RatingIllustration{}
	}
	cfg.RatingIllustrations[rating] = config.RatingIllustration{
		File:        fileName,
		Anchor:      "drawer_br",
		OffsetX:     ox,
		OffsetY:     oy,
		RefWidth:    refW,
		RefHeight:   refH,
		Scale:       scale,
		Rotation:    rot,
		FlipX:       flipX,
		FlipY:       flipY,
		PivotX:      px,
		PivotY:      py,
		PivotCustom: true,
		Opacity:     opacity,
	}
	saved, err := s.cfgStore.Update(cfg)
	if err != nil {
		writeJSONError(w, http.StatusInternalServerError, "更新配置失败: "+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"config": saved,
		"scope":  "rating",
		"rating": rating,
		"item":   saved.RatingIllustrations[rating],
	})
}

func (s *Server) handleIllustrationDelete(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	var req struct {
		Scope  string `json:"scope"`
		Rating string `json:"rating"`
		ID     string `json:"id"`
	}
	if err := decodeJSON(r, &req); err != nil {
		writeJSONError(w, http.StatusBadRequest, err.Error())
		return
	}
	scope := strings.ToLower(strings.TrimSpace(req.Scope))
	if scope == "" {
		scope = "rating"
	}
	cfg := s.cfgStore.Get()

	if scope == "filter" || scope == "settings" {
		targetID := strings.TrimSpace(req.ID)
		if targetID == "" {
			writeJSONError(w, http.StatusBadRequest, "缺少要删除的插图 ID")
			return
		}
		list := cfg.FilterIllustrations
		if scope == "settings" {
			list = cfg.SettingsIllustrations
		}
		next := make([]config.RatingIllustration, 0, len(list))
		for _, it := range list {
			if it.ID == targetID {
				if it.File != "" {
					_ = os.Remove(filepath.Join(s.cfgStore.IllustrationsDir(), filepath.Base(it.File)))
				}
				continue
			}
			next = append(next, it)
		}
		if scope == "settings" {
			cfg.SettingsIllustrations = next
		} else {
			cfg.FilterIllustrations = next
		}
		saved, err := s.cfgStore.Update(cfg)
		if err != nil {
			writeJSONError(w, http.StatusInternalServerError, "更新配置失败: "+err.Error())
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"config": saved})
		return
	}

	rating := strings.ToLower(strings.TrimSpace(req.Rating))
	if !isValidRatingKey(rating) {
		writeJSONError(w, http.StatusBadRequest, "无效的分级标识")
		return
	}
	if prev, ok := cfg.RatingIllustrations[rating]; ok && prev.File != "" {
		_ = os.Remove(filepath.Join(s.cfgStore.IllustrationsDir(), filepath.Base(prev.File)))
	}
	delete(cfg.RatingIllustrations, rating)
	saved, err := s.cfgStore.Update(cfg)
	if err != nil {
		writeJSONError(w, http.StatusInternalServerError, "更新配置失败: "+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"config": saved})
}

func (s *Server) handleIllustrationServe(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	rawName := strings.TrimPrefix(r.URL.Path, "/api/illustrations/")
	baseName := filepath.Base(strings.TrimSpace(rawName))
	if baseName == "" || baseName == "." || baseName == ".." || strings.ContainsAny(rawName, "/\\") {
		http.NotFound(w, r)
		return
	}
	fullPath := filepath.Join(s.cfgStore.IllustrationsDir(), baseName)
	w.Header().Set("Cache-Control", "no-store")
	http.ServeFile(w, r, fullPath)
}

// handleMediaProxy streams Danbooru images/GIFs/videos through the configured Go proxy client.
func (s *Server) handleMediaProxy(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}

	rawURL := strings.TrimSpace(r.URL.Query().Get("url"))
	if rawURL == "" {
		http.Error(w, "missing url", http.StatusBadRequest)
		return
	}

	cfg := s.cfgStore.Get()
	parsed, err := url.Parse(rawURL)
	if err != nil || !isAllowedMediaURL(parsed, cfg.BaseURL) {
		http.Error(w, "forbidden media host", http.StatusForbidden)
		return
	}

	canCache := r.Method == http.MethodGet && r.Header.Get("Range") == ""
	cacheKey := parsed.String()
	if canCache && s.mediaCache != nil {
		if hit, ok := s.mediaCache.Get(cacheKey); ok {
			if hit.contentType != "" {
				w.Header().Set("Content-Type", hit.contentType)
			}
			w.Header().Set("Content-Length", strconv.Itoa(len(hit.data)))
			w.Header().Set("Cache-Control", "public, max-age=86400")
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write(hit.data)
			return
		}
	}

	httpClient, err := s.getMediaClient(cfg)
	if err != nil {
		http.Error(w, err.Error(), http.StatusBadGateway)
		return
	}

	upReq, err := http.NewRequestWithContext(r.Context(), r.Method, parsed.String(), nil)
	if err != nil {
		http.Error(w, err.Error(), http.StatusBadRequest)
		return
	}
	upReq.Header.Set("User-Agent", danbooru.UserAgent)
	upReq.Header.Set("Referer", danbooru.RefererForMediaURL(parsed.String(), cfg.BaseURL))
	if rng := r.Header.Get("Range"); rng != "" {
		upReq.Header.Set("Range", rng)
	}

	resp, err := httpClient.Do(upReq)
	if err != nil {
		http.Error(w, fmt.Sprintf("proxy fetch failed: %v", err), http.StatusBadGateway)
		return
	}
	defer resp.Body.Close()

	ct := resp.Header.Get("Content-Type")
	isSmallImage := canCache && resp.StatusCode == http.StatusOK &&
		strings.HasPrefix(strings.ToLower(ct), "image/") &&
		resp.ContentLength > 0 && resp.ContentLength <= thumbCacheMaxObject

	if isSmallImage && s.mediaCache != nil {
		data, readErr := io.ReadAll(io.LimitReader(resp.Body, thumbCacheMaxObject+1))
		if readErr == nil && int64(len(data)) <= thumbCacheMaxObject {
			s.mediaCache.Put(cachedMedia{
				key:         cacheKey,
				contentType: ct,
				data:        data,
			})
			w.Header().Set("Content-Type", ct)
			w.Header().Set("Content-Length", strconv.Itoa(len(data)))
			w.Header().Set("Cache-Control", "public, max-age=86400")
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write(data)
			return
		}
	}

	for _, hdr := range []string{"Content-Type", "Content-Length", "Content-Range", "Accept-Ranges", "ETag", "Last-Modified"} {
		if v := resp.Header.Get(hdr); v != "" {
			w.Header().Set(hdr, v)
		}
	}
	if resp.StatusCode == http.StatusOK || resp.StatusCode == http.StatusPartialContent {
		w.Header().Set("Cache-Control", "public, max-age=86400")
	}

	w.WriteHeader(resp.StatusCode)
	if r.Method != http.MethodHead {
		_, _ = io.Copy(w, resp.Body)
	}
}

func (s *Server) getMediaClient(cfg config.AppConfig) (*http.Client, error) {
	info, _, err := proxy.Resolve(cfg)
	if err != nil {
		return nil, err
	}
	key := info.Mode + "|" + info.URL

	s.mediaMu.Lock()
	defer s.mediaMu.Unlock()
	if s.mediaClient != nil && s.mediaKey == key {
		return s.mediaClient, nil
	}
	cl, _, err := proxy.NewHTTPClient(cfg, 0)
	if err != nil {
		return nil, err
	}
	s.mediaClient = cl
	s.mediaKey = key
	return cl, nil
}

func (s *Server) resetMediaClient() {
	s.mediaMu.Lock()
	if s.mediaClient != nil {
		if tr, ok := s.mediaClient.Transport.(*http.Transport); ok {
			tr.CloseIdleConnections()
		}
	}
	s.mediaClient = nil
	s.mediaKey = ""
	s.mediaMu.Unlock()
}

// isAllowedMediaURL prevents SSRF by only allowing official media/CDN hosts of built-in booru sources or the configured baseUrl host.
func isAllowedMediaURL(u *url.URL, baseURL string) bool {
	return danbooru.IsAllowedMediaHost(u, baseURL)
}

func isLoopbackHost(host string) bool {
	h := strings.ToLower(strings.TrimSpace(host))
	return h == "127.0.0.1" || h == "localhost" || h == "::1"
}

func decodeJSON(r *http.Request, dst any) error {
	defer r.Body.Close()
	dec := json.NewDecoder(io.LimitReader(r.Body, 8<<20))
	return dec.Decode(dst)
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}

func writeJSONError(w http.ResponseWriter, status int, msg string) {
	writeJSON(w, status, map[string]string{"error": msg})
}
