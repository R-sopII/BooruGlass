package downloader

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"time"
	"unicode"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/danbooru"
	"danbooru-grabber/internal/proxy"
)

// DownloadItem describes one selected post to save to disk.
type DownloadItem struct {
	PostID      int64    `json:"postId"`
	URL         string   `json:"url"`
	SampleURL   string   `json:"sampleUrl"`
	FileExt     string   `json:"fileExt"`
	Artists     []string `json:"artists"`
	Characters  []string `json:"characters"`
	GeneralTags []string `json:"generalTags"`
	FileSize    int64    `json:"fileSize"`
}

// StartRequest initiates a batch download job.
type StartRequest struct {
	Items          []DownloadItem `json:"items"`
	SaveDir        string         `json:"saveDir"`
	SubfolderByTag *bool          `json:"subfolderByTag"`
	SearchQuery    string         `json:"searchQuery"`
	SkipExisting   *bool          `json:"skipExisting"`
	NamingMode     string         `json:"namingMode"`
	Quality        string         `json:"quality"` // "original" | "sample"
}

// TaskStatus reports progress of a single file in the active/latest batch.
type TaskStatus struct {
	PostID       int64  `json:"postId"`
	FileName     string `json:"fileName"`
	DestPath     string `json:"destPath"`
	Status       string `json:"status"` // queued, downloading, done, skipped, failed, cancelled
	BytesWritten int64  `json:"bytesWritten"`
	TotalBytes   int64  `json:"totalBytes"`
	Error        string `json:"error,omitempty"`
}

// BatchSnapshot is returned to the UI for live progress rendering.
type BatchSnapshot struct {
	BatchID       string       `json:"batchId"`
	Active        bool         `json:"active"`
	TargetDir     string       `json:"targetDir"`
	Total         int          `json:"total"`
	Done          int          `json:"done"`
	Skipped       int          `json:"skipped"`
	Failed        int          `json:"failed"`
	Cancelled     int          `json:"cancelled"`
	ActiveWorkers int          `json:"activeWorkers"`
	BytesTotal    int64        `json:"bytesTotal"`
	BytesDone     int64        `json:"bytesDone"`
	SpeedBPS      int64        `json:"speedBps"`
	Tasks         []TaskStatus `json:"tasks"`
}

// Manager coordinates concurrent batch downloads and progress tracking.
type Manager struct {
	cfgStore *config.Store

	mu          sync.RWMutex
	batchID     string
	active      bool
	targetDir   string
	cancelFn    context.CancelFunc
	tasks       []TaskStatus
	itemsByID   map[int64]DownloadItem
	lastReqMeta StartRequest
	startedAt   time.Time
	bytesDone   atomic.Int64
	activeCount atomic.Int32
}

// NewManager creates a download manager backed by the config store.
func NewManager(cfgStore *config.Store) *Manager {
	return &Manager{
		cfgStore:  cfgStore,
		itemsByID: map[int64]DownloadItem{},
	}
}

// ResolveTargetDir computes the final save folder path, optionally appending a sanitized tag subfolder.
func ResolveTargetDir(baseDir string, subfolderByTag bool, searchQuery string) string {
	cleanBase := strings.TrimSpace(baseDir)
	if cleanBase == "" {
		cleanBase = config.DefaultSaveDir()
	}
	cleanBase = filepath.Clean(cleanBase)
	if !subfolderByTag {
		return cleanBase
	}
	sub := SanitizePathSegment(searchQuery, 80)
	if sub == "" {
		return cleanBase
	}
	return filepath.Join(cleanBase, sub)
}

var windowsReservedNames = map[string]bool{
	"CON": true, "PRN": true, "AUX": true, "NUL": true,
	"COM1": true, "COM2": true, "COM3": true, "COM4": true, "COM5": true,
	"COM6": true, "COM7": true, "COM8": true, "COM9": true,
	"LPT1": true, "LPT2": true, "LPT3": true, "LPT4": true, "LPT5": true,
	"LPT6": true, "LPT7": true, "LPT8": true, "LPT9": true,
}

// SanitizePathSegment cleans arbitrary text into a safe Windows file or folder name.
func SanitizePathSegment(input string, maxRunes int) string {
	s := strings.TrimSpace(input)
	if s == "" {
		return ""
	}
	var b strings.Builder
	b.Grow(len(s))
	prevSpace := false
	for _, r := range s {
		if unicode.IsControl(r) {
			continue
		}
		switch r {
		case '<', '>', ':', '"', '/', '\\', '|', '?', '*':
			b.WriteByte('_')
			prevSpace = false
		default:
			if unicode.IsSpace(r) {
				if !prevSpace {
					b.WriteByte(' ')
					prevSpace = true
				}
			} else {
				b.WriteRune(r)
				prevSpace = false
			}
		}
	}
	cleaned := strings.Trim(strings.TrimSpace(b.String()), ". ")
	if cleaned == "" {
		return ""
	}
	if maxRunes > 0 {
		runes := []rune(cleaned)
		if len(runes) > maxRunes {
			cleaned = strings.Trim(strings.TrimSpace(string(runes[:maxRunes])), ". _-")
		}
	}
	if cleaned == "" {
		return ""
	}
	if windowsReservedNames[strings.ToUpper(cleaned)] {
		cleaned = "_" + cleaned
	}
	return cleaned
}

// BuildFileName produces a safe Windows filename according to the selected naming template.
func BuildFileName(item DownloadItem, namingMode string, downloadURL string) string {
	ext := strings.ToLower(strings.TrimPrefix(strings.TrimSpace(item.FileExt), "."))
	if ext == "" {
		if idx := strings.LastIndex(downloadURL, "."); idx != -1 {
			candidate := downloadURL[idx+1:]
			if qIdx := strings.IndexAny(candidate, "?#"); qIdx != -1 {
				candidate = candidate[:qIdx]
			}
			ext = SanitizePathSegment(candidate, 8)
		}
	}
	if ext == "" {
		ext = "jpg"
	}

	idStr := fmt.Sprintf("%d", item.PostID)

	switch namingMode {
	case "id":
		return fmt.Sprintf("%s.%s", idStr, ext)

	case "id_tags":
		parts := make([]string, 0, 5)
		if len(item.Artists) > 0 {
			parts = append(parts, item.Artists[0])
		}
		for i := 0; i < len(item.Characters) && i < 2; i++ {
			parts = append(parts, item.Characters[i])
		}
		for i := 0; i < len(item.GeneralTags) && len(parts) < 5; i++ {
			parts = append(parts, item.GeneralTags[i])
		}
		suffix := SanitizePathSegment(strings.Join(parts, "_"), 70)
		if suffix == "" {
			return fmt.Sprintf("%s.%s", idStr, ext)
		}
		return fmt.Sprintf("%s_%s.%s", idStr, suffix, ext)

	default: // "id_artist"
		if len(item.Artists) > 0 {
			artist := SanitizePathSegment(item.Artists[0], 48)
			if artist != "" {
				return fmt.Sprintf("%s_%s.%s", idStr, artist, ext)
			}
		}
		return fmt.Sprintf("%s.%s", idStr, ext)
	}
}

// Start launches a new batch download asynchronously.
func (m *Manager) Start(req StartRequest) (BatchSnapshot, error) {
	if len(req.Items) == 0 {
		return BatchSnapshot{}, fmt.Errorf("未选择任何图片")
	}

	m.mu.Lock()
	if m.active {
		m.mu.Unlock()
		return BatchSnapshot{}, fmt.Errorf("当前已有下载任务在进行中，请等待完成或先取消")
	}

	cfg := m.cfgStore.Get()
	baseDir := strings.TrimSpace(req.SaveDir)
	if baseDir == "" {
		baseDir = cfg.SaveDir
	}
	subfolderByTag := cfg.SubfolderByTag
	if req.SubfolderByTag != nil {
		subfolderByTag = *req.SubfolderByTag
	}
	skipExisting := cfg.SkipExisting
	if req.SkipExisting != nil {
		skipExisting = *req.SkipExisting
	}
	namingMode := req.NamingMode
	if namingMode == "" {
		namingMode = cfg.NamingMode
	}
	quality := req.Quality
	if quality == "" {
		quality = cfg.DownloadQuality
	}

	targetDir := ResolveTargetDir(baseDir, subfolderByTag, req.SearchQuery)
	if err := os.MkdirAll(targetDir, 0o755); err != nil {
		m.mu.Unlock()
		return BatchSnapshot{}, fmt.Errorf("创建保存目录失败 (%s): %w", targetDir, err)
	}

	httpClient, _, err := proxy.NewHTTPClient(cfg, 0)
	if err != nil {
		m.mu.Unlock()
		return BatchSnapshot{}, err
	}

	ctx, cancel := context.WithCancel(context.Background())
	m.batchID = fmt.Sprintf("%d", time.Now().UnixNano())
	m.active = true
	m.targetDir = targetDir
	m.cancelFn = cancel
	m.startedAt = time.Now()
	m.bytesDone.Store(0)
	m.activeCount.Store(0)
	m.itemsByID = make(map[int64]DownloadItem, len(req.Items))
	m.lastReqMeta = StartRequest{
		SaveDir:        baseDir,
		SubfolderByTag: &subfolderByTag,
		SearchQuery:    req.SearchQuery,
		SkipExisting:   &skipExisting,
		NamingMode:     namingMode,
		Quality:        quality,
	}

	tasks := make([]TaskStatus, 0, len(req.Items))
	dedup := make(map[int64]bool, len(req.Items))
	workItems := make([]DownloadItem, 0, len(req.Items))

	for _, item := range req.Items {
		if item.PostID <= 0 || dedup[item.PostID] {
			continue
		}
		dedup[item.PostID] = true
		dlURL := selectDownloadURL(item, quality)
		if dlURL == "" {
			continue
		}
		// Keep extension aligned with actual downloaded URL if sample changed extension (e.g. png -> jpg)
		effectiveItem := item
		if quality == "sample" && item.SampleURL != "" && dlURL == item.SampleURL {
			if ext := extractURLExt(dlURL); ext != "" {
				effectiveItem.FileExt = ext
			}
		}
		fileName := BuildFileName(effectiveItem, namingMode, dlURL)
		destPath := filepath.Join(targetDir, fileName)
		tasks = append(tasks, TaskStatus{
			PostID:     item.PostID,
			FileName:   fileName,
			DestPath:   destPath,
			Status:     "queued",
			TotalBytes: item.FileSize,
		})
		m.itemsByID[item.PostID] = effectiveItem
		workItems = append(workItems, effectiveItem)
	}

	if len(tasks) == 0 {
		m.active = false
		cancel()
		m.mu.Unlock()
		return BatchSnapshot{}, fmt.Errorf("所选项目中没有有效的下载地址")
	}

	m.tasks = tasks
	snapshot := m.snapshotLocked()
	m.mu.Unlock()

	workers := cfg.Concurrency
	if workers < 1 {
		workers = 3
	}
	if workers > len(workItems) {
		workers = len(workItems)
	}

	go m.runBatch(ctx, httpClient, cfg, workItems, quality, skipExisting, workers)

	return snapshot, nil
}

// RetryFailed starts a new batch containing only failed/cancelled items from the previous batch.
func (m *Manager) RetryFailed() (BatchSnapshot, error) {
	m.mu.RLock()
	if m.active {
		m.mu.RUnlock()
		return BatchSnapshot{}, fmt.Errorf("当前有任务正在下载中")
	}
	var retryItems []DownloadItem
	for _, t := range m.tasks {
		if t.Status == "failed" || t.Status == "cancelled" {
			if item, ok := m.itemsByID[t.PostID]; ok {
				retryItems = append(retryItems, item)
			}
		}
	}
	req := m.lastReqMeta
	req.Items = retryItems
	m.mu.RUnlock()

	if len(retryItems) == 0 {
		return BatchSnapshot{}, fmt.Errorf("没有需要重试的失败任务")
	}
	return m.Start(req)
}

// Cancel aborts the active batch download cleanly.
func (m *Manager) Cancel() BatchSnapshot {
	m.mu.Lock()
	if m.active && m.cancelFn != nil {
		m.cancelFn()
	}
	snap := m.snapshotLocked()
	m.mu.Unlock()
	return snap
}

// Snapshot returns a thread-safe snapshot of the current or most recent batch.
func (m *Manager) Snapshot() BatchSnapshot {
	m.mu.RLock()
	defer m.mu.RUnlock()
	return m.snapshotLocked()
}

func (m *Manager) snapshotLocked() BatchSnapshot {
	tasksCopy := make([]TaskStatus, len(m.tasks))
	copy(tasksCopy, m.tasks)

	var done, skipped, failed, cancelled int
	var bytesTotal int64
	for _, t := range tasksCopy {
		if t.TotalBytes > 0 {
			bytesTotal += t.TotalBytes
		}
		switch t.Status {
		case "done":
			done++
		case "skipped":
			skipped++
		case "failed":
			failed++
		case "cancelled":
			cancelled++
		}
	}

	bytesDone := m.bytesDone.Load()
	var speed int64
	if m.active && !m.startedAt.IsZero() {
		elapsed := time.Since(m.startedAt).Seconds()
		if elapsed > 0.2 {
			speed = int64(float64(bytesDone) / elapsed)
		}
	}

	return BatchSnapshot{
		BatchID:       m.batchID,
		Active:        m.active,
		TargetDir:     m.targetDir,
		Total:         len(tasksCopy),
		Done:          done,
		Skipped:       skipped,
		Failed:        failed,
		Cancelled:     cancelled,
		ActiveWorkers: int(m.activeCount.Load()),
		BytesTotal:    bytesTotal,
		BytesDone:     bytesDone,
		SpeedBPS:      speed,
		Tasks:         tasksCopy,
	}
}

func (m *Manager) runBatch(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	items []DownloadItem,
	quality string,
	skipExisting bool,
	workers int,
) {
	defer func() {
		m.mu.Lock()
		m.active = false
		m.cancelFn = nil
		m.mu.Unlock()
	}()

	jobs := make(chan int, len(items))
	for i := range items {
		jobs <- i
	}
	close(jobs)

	var wg sync.WaitGroup
	for w := 0; w < workers; w++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for idx := range jobs {
				if ctx.Err() != nil {
					m.updateTask(idx, func(t *TaskStatus) {
						if t.Status == "queued" {
							t.Status = "cancelled"
						}
					})
					continue
				}
				m.processOne(ctx, httpClient, cfg, idx, items[idx], quality, skipExisting)
			}
		}()
	}
	wg.Wait()
}

func (m *Manager) processOne(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	idx int,
	item DownloadItem,
	quality string,
	skipExisting bool,
) {
	m.activeCount.Add(1)
	defer m.activeCount.Add(-1)

	m.mu.RLock()
	destPath := m.tasks[idx].DestPath
	m.mu.RUnlock()

	// Deduplication: skip if target file already exists and is non-empty
	if skipExisting {
		if info, err := os.Stat(destPath); err == nil && !info.IsDir() && info.Size() > 0 {
			m.updateTask(idx, func(t *TaskStatus) {
				t.Status = "skipped"
				t.BytesWritten = info.Size()
				t.TotalBytes = info.Size()
			})
			return
		}
	}

	dlURL := selectDownloadURL(item, quality)
	m.updateTask(idx, func(t *TaskStatus) {
		t.Status = "downloading"
		t.Error = ""
		t.BytesWritten = 0
	})

	var lastErr error
	for attempt := 0; attempt < 3; attempt++ {
		if attempt > 0 {
			wait := time.Duration(attempt) * 1500 * time.Millisecond
			select {
			case <-ctx.Done():
				m.updateTask(idx, func(t *TaskStatus) {
					t.Status = "cancelled"
				})
				return
			case <-time.After(wait):
			}
		}

		written, total, retryable, err := m.downloadFileOnce(ctx, httpClient, cfg, idx, dlURL, destPath)
		if err == nil {
			m.updateTask(idx, func(t *TaskStatus) {
				t.Status = "done"
				t.BytesWritten = written
				if total > 0 {
					t.TotalBytes = total
				} else {
					t.TotalBytes = written
				}
			})
			return
		}
		if ctx.Err() != nil {
			m.updateTask(idx, func(t *TaskStatus) {
				t.Status = "cancelled"
				t.Error = ""
			})
			return
		}
		lastErr = err
		if !retryable {
			break
		}
	}

	m.updateTask(idx, func(t *TaskStatus) {
		t.Status = "failed"
		if lastErr != nil {
			t.Error = lastErr.Error()
		}
	})
}

func (m *Manager) downloadFileOnce(
	ctx context.Context,
	httpClient *http.Client,
	cfg config.AppConfig,
	idx int,
	rawURL string,
	destPath string,
) (int64, int64, bool, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, rawURL, nil)
	if err != nil {
		return 0, 0, false, err
	}
	req.Header.Set("User-Agent", danbooru.UserAgent)
	req.Header.Set("Referer", danbooru.RefererForMediaURL(rawURL, cfg.BaseURL))

	resp, err := httpClient.Do(req)
	if err != nil {
		return 0, 0, true, err
	}
	defer resp.Body.Close()

	if resp.StatusCode == http.StatusTooManyRequests || resp.StatusCode >= 500 {
		return 0, 0, true, fmt.Errorf("服务器响应 %d", resp.StatusCode)
	}
	if resp.StatusCode != http.StatusOK {
		return 0, 0, false, fmt.Errorf("下载失败 (HTTP %d)", resp.StatusCode)
	}

	totalBytes := resp.ContentLength
	if totalBytes > 0 {
		m.updateTask(idx, func(t *TaskStatus) {
			t.TotalBytes = totalBytes
		})
	}

	partPath := destPath + ".part"
	f, err := os.Create(partPath)
	if err != nil {
		return 0, totalBytes, false, fmt.Errorf("创建文件失败: %w", err)
	}

	cleanup := func() {
		_ = f.Close()
		_ = os.Remove(partPath)
	}

	buf := make([]byte, 32*1024)
	var written int64
	lastTick := time.Now()

	for {
		n, readErr := resp.Body.Read(buf)
		if n > 0 {
			wn, writeErr := f.Write(buf[:n])
			if writeErr != nil {
				cleanup()
				return written, totalBytes, false, fmt.Errorf("写入文件失败: %w", writeErr)
			}
			written += int64(wn)
			m.bytesDone.Add(int64(wn))

			if time.Since(lastTick) > 120*time.Millisecond {
				wSnap := written
				m.updateTask(idx, func(t *TaskStatus) {
					t.BytesWritten = wSnap
				})
				lastTick = time.Now()
			}
		}
		if readErr == io.EOF {
			break
		}
		if readErr != nil {
			cleanup()
			return written, totalBytes, true, fmt.Errorf("网络传输中断: %w", readErr)
		}
	}

	if err := f.Close(); err != nil {
		_ = os.Remove(partPath)
		return written, totalBytes, false, err
	}

	if err := os.Rename(partPath, destPath); err != nil {
		_ = os.Remove(destPath)
		if err2 := os.Rename(partPath, destPath); err2 != nil {
			_ = os.Remove(partPath)
			return written, totalBytes, false, fmt.Errorf("保存文件失败: %w", err2)
		}
	}

	return written, totalBytes, false, nil
}

func (m *Manager) updateTask(idx int, fn func(t *TaskStatus)) {
	m.mu.Lock()
	if idx >= 0 && idx < len(m.tasks) {
		fn(&m.tasks[idx])
	}
	m.mu.Unlock()
}

func selectDownloadURL(item DownloadItem, quality string) string {
	if quality == "sample" && item.SampleURL != "" {
		return item.SampleURL
	}
	if item.URL != "" {
		return item.URL
	}
	return item.SampleURL
}

func extractURLExt(rawURL string) string {
	cleaned := rawURL
	if qIdx := strings.IndexAny(cleaned, "?#"); qIdx != -1 {
		cleaned = cleaned[:qIdx]
	}
	if dot := strings.LastIndex(cleaned, "."); dot != -1 && dot < len(cleaned)-1 {
		ext := strings.ToLower(cleaned[dot+1:])
		if len(ext) <= 6 {
			return ext
		}
	}
	return ""
}
