package main

import (
	"context"
	"flag"
	"fmt"
	"log"
	"os"
	"os/signal"
	"syscall"
	"time"

	"danbooru-grabber/internal/config"
	"danbooru-grabber/internal/danbooru"
	"danbooru-grabber/internal/downloader"
	"danbooru-grabber/internal/nativewin"
	"danbooru-grabber/internal/server"
	"danbooru-grabber/internal/sysdialog"
	"danbooru-grabber/internal/tagdict"
)

func main() {
	webMode := flag.Bool("web", false, "在默认浏览器中打开界面（不启动桌面窗口）")
	debugMode := flag.Bool("debug", false, "启用 WebView2 开发者工具 (F12)")
	flag.Parse()

	sysdialog.SetDPIAwareness()
	tagdict.Warmup()

	cfgStore, err := config.NewStore("")
	if err != nil {
		log.Fatalf("初始化配置失败: %v", err)
	}

	apiClient := danbooru.NewClient(cfgStore)
	dlManager := downloader.NewManager(cfgStore)

	var win *nativewin.Window

	pickFolder := func(title string, initialDir string) (string, error) {
		if win != nil {
			type pickRes struct {
				path string
				err  error
			}
			ch := make(chan pickRes, 1)
			win.Dispatch(func() {
				p, e := sysdialog.PickFolderSync(win.HWND(), title, initialDir)
				ch <- pickRes{path: p, err: e}
			})
			res := <-ch
			return res.path, res.err
		}
		return sysdialog.PickFolder(0, title, initialDir)
	}

	srv := server.New(cfgStore, apiClient, dlManager, pickFolder)
	localURL, shutdown, err := srv.ListenLocal()
	if err != nil {
		log.Fatalf("启动本地服务失败: %v", err)
	}
	defer func() {
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		defer cancel()
		_ = shutdown(ctx)
	}()

	if *webMode {
		runBrowserFallback(localURL)
		return
	}

	dataPath := config.WebViewDataDir()
	_ = os.MkdirAll(dataPath, 0o755)

	initialCfg := cfgStore.Get()
	win = nativewin.New(nativewin.Options{
		Title:     "Danbooru 图库批量下载器 v0.0.2",
		Width:     1360,
		Height:    860,
		MinWidth:  900,
		MinHeight: 600,
		DataPath:  dataPath,
		Debug:     *debugMode,
		DarkMode:  initialCfg.ThemeMode != "light",
		Backdrop:  nativewin.NormalizeBackdrop(initialCfg.WindowBackdrop),
	})
	if win == nil {
		// Graceful fallback if WebView2 Runtime is missing on an older Windows install
		runBrowserFallback(localURL)
		return
	}
	defer win.Destroy()

	win.Navigate(localURL)
	win.Show()
	win.Run()
}

func runBrowserFallback(localURL string) {
	fmt.Printf("Danbooru 图库批量下载器 v0.0.2 已启动：%s\n按 Ctrl+C 退出程序。\n", localURL)
	_ = sysdialog.OpenExternalURL(localURL)
	sig := make(chan os.Signal, 1)
	signal.Notify(sig, os.Interrupt, syscall.SIGTERM)
	<-sig
}
