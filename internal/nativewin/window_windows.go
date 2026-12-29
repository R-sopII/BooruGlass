//go:build windows

package nativewin

import (
	"encoding/json"
	"fmt"
	"runtime"
	"strings"
	"sync"
	"unsafe"

	"github.com/jchv/go-webview2/pkg/edge"
	"golang.org/x/sys/windows"
)

// BackdropMode identifies the Windows 11 DWM system backdrop material.
type BackdropMode string

const (
	BackdropMica    BackdropMode = "mica"
	BackdropMicaAlt BackdropMode = "mica_alt"
	BackdropAcrylic BackdropMode = "acrylic"
	BackdropNone    BackdropMode = "none"
)

// NormalizeBackdrop sanitizes a persisted backdrop string to a valid BackdropMode.
func NormalizeBackdrop(raw string) BackdropMode {
	switch strings.ToLower(strings.TrimSpace(raw)) {
	case "mica", "":
		return BackdropMica
	case "mica_alt", "tabbed":
		return BackdropMicaAlt
	case "acrylic":
		return BackdropAcrylic
	case "none", "solid":
		return BackdropNone
	default:
		return BackdropMica
	}
}

// Options configures the native Windows 11 frameless DWM + WebView2 window.
type Options struct {
	Title     string
	Width     int
	Height    int
	MinWidth  int
	MinHeight int
	DataPath  string
	Debug     bool
	DarkMode  bool
	Backdrop  BackdropMode
}

// Window hosts an embedded Edge WebView2 inside a native Win32 frameless DWM window
// with Windows 11 rounded corners, native shadow, Mica/Acrylic backdrop, Aero Snap,
// and instant JS-to-Win32 drag/resize/caption controls.
type Window struct {
	hwnd       uintptr
	chromium   *edge.Chromium
	minW       int32
	minH       int32
	darkMode   bool
	backdrop   BackdropMode
	micaActive bool
	maximized  bool
	focused    bool
	ready      bool

	mu        sync.Mutex
	dispatchq []func()
}

// ptrFromUintptr converts a Win32 LPARAM pointer (owned by the OS, never moved by the Go GC)
// into an unsafe.Pointer without tripping go vet's unsafeptr check.
func ptrFromUintptr(p uintptr) unsafe.Pointer {
	return *(*unsafe.Pointer)(unsafe.Pointer(&p))
}

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	gdi32    = windows.NewLazySystemDLL("gdi32.dll")
	dwmapi   = windows.NewLazySystemDLL("dwmapi.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")

	procRegisterClassExW         = user32.NewProc("RegisterClassExW")
	procCreateWindowExW          = user32.NewProc("CreateWindowExW")
	procDefWindowProcW           = user32.NewProc("DefWindowProcW")
	procDestroyWindow            = user32.NewProc("DestroyWindow")
	procShowWindow               = user32.NewProc("ShowWindow")
	procUpdateWindow             = user32.NewProc("UpdateWindow")
	procSetFocus                 = user32.NewProc("SetFocus")
	procGetMessageW              = user32.NewProc("GetMessageW")
	procTranslateMessage         = user32.NewProc("TranslateMessage")
	procDispatchMessageW         = user32.NewProc("DispatchMessageW")
	procPostMessageW             = user32.NewProc("PostMessageW")
	procSendMessageW             = user32.NewProc("SendMessageW")
	procPostQuitMessage          = user32.NewProc("PostQuitMessage")
	procGetSystemMetrics         = user32.NewProc("GetSystemMetrics")
	procSetWindowPos             = user32.NewProc("SetWindowPos")
	procGetWindowRect            = user32.NewProc("GetWindowRect")
	procIsZoomed                 = user32.NewProc("IsZoomed")
	procReleaseCapture           = user32.NewProc("ReleaseCapture")
	procGetAsyncKeyState         = user32.NewProc("GetAsyncKeyState")
	procMonitorFromWindow        = user32.NewProc("MonitorFromWindow")
	procGetMonitorInfoW          = user32.NewProc("GetMonitorInfoW")
	procGetDpiForWindow          = user32.NewProc("GetDpiForWindow")
	procLoadImageW               = user32.NewProc("LoadImageW")
	procGetAncestor              = user32.NewProc("GetAncestor")
	procIsDialogMessageW         = user32.NewProc("IsDialogMessageW")
	procGetDpiForSystem          = user32.NewProc("GetDpiForSystem")
	procGetStockObject           = gdi32.NewProc("GetStockObject")
	procDwmExtendFrameIntoClient = dwmapi.NewProc("DwmExtendFrameIntoClientArea")
	procDwmSetWindowAttribute    = dwmapi.NewProc("DwmSetWindowAttribute")
)

const (
	wsOverlapped  = 0x00000000
	wsCaption     = 0x00C00000
	wsThickFrame  = 0x00040000
	wsMinimizeBox = 0x00020000
	wsMaximizeBox = 0x00010000
	// Omit WS_SYSMENU so Win11 DWM never paints ghost system — □ × buttons behind our transparent titlebar,
	// while keeping WS_CAPTION + WS_THICKFRAME + MIN/MAX boxes for native rounded corners, shadow, Mica, and Aero Snap.
	wsFramelessNative = wsOverlapped | wsCaption | wsThickFrame | wsMinimizeBox | wsMaximizeBox

	swShow     = 5
	swMinimize = 6
	swMaximize = 3
	swRestore  = 9

	wmDestroy       = 0x0002
	wmMove          = 0x0003
	wmSize          = 0x0005
	wmActivate      = 0x0006
	wmClose         = 0x0010
	wmQuit          = 0x0012
	wmEraseBkgnd    = 0x0014
	wmGetMinMaxInfo = 0x0024
	wmSetIcon       = 0x0080
	wmNCCalcSize    = 0x0083
	wmNCHitTest     = 0x0084
	wmNCLButtonDown = 0x00A1
	wmMoving        = 0x0216
	wmApp           = 0x8000

	waInactive = 0

	sizeMaximized = 2

	htClient      = 1
	htCaption     = 2
	htLeft        = 10
	htRight       = 11
	htTop         = 12
	htTopLeft     = 13
	htTopRight    = 14
	htBottom      = 15
	htBottomLeft  = 16
	htBottomRight = 17

	vkLButton = 0x01

	swpNoSize       = 0x0001
	swpNoMove       = 0x0002
	swpNoZOrder     = 0x0004
	swpNoActivate   = 0x0010
	swpFrameChanged = 0x0020

	smCXScreen = 0
	smCYScreen = 1
	smCXIcon   = 11
	smCYIcon   = 12
	smCXSmIcon = 49
	smCYSmIcon = 50

	imageIcon       = 1
	lrDefaultColor  = 0x0000
	lrShared        = 0x8000
	iconSmall       = 0
	iconBig         = 1
	idiApplication  = 32512
	appIconResID    = 1

	gaRoot                  = 2
	blackBrush              = 4
	monitorDefaultToNearest = 2

	// DWM attributes (dwmapi.h)
	dwmwaUseImmersiveDarkModeBefore20H1 = 19
	dwmwaUseImmersiveDarkMode           = 20
	dwmwaWindowCornerPreference         = 33
	dwmwaSystemBackdropType             = 38
	dwmwaMicaEffect                     = 1029

	dwmwcpRound = 2

	dwmsbtNone            = 1
	dwmsbtMainWindow      = 2 // Mica
	dwmsbtTransientWindow = 3 // Acrylic
	dwmsbtTabbedWindow    = 4 // Mica Alt
)

type point struct {
	X int32
	Y int32
}

type rect struct {
	Left   int32
	Top    int32
	Right  int32
	Bottom int32
}

type minMaxInfo struct {
	PtReserved     point
	PtMaxSize      point
	PtMaxPosition  point
	PtMinTrackSize point
	PtMaxTrackSize point
}

type ncCalcSizeParams struct {
	Rgrc  [3]rect
	Lppos uintptr
}

type monitorInfo struct {
	CbSize    uint32
	RcMonitor rect
	RcWork    rect
	DwFlags   uint32
}

type margins struct {
	CxLeftWidth    int32
	CxRightWidth   int32
	CyTopHeight    int32
	CyBottomHeight int32
}

type msg struct {
	Hwnd    uintptr
	Message uint32
	WParam  uintptr
	LParam  uintptr
	Time    uint32
	Pt      point
}

type wndClassExW struct {
	CbSize        uint32
	Style         uint32
	LpfnWndProc   uintptr
	CbClsExtra    int32
	CbWndExtra    int32
	HInstance     windows.Handle
	HIcon         windows.Handle
	HCursor       windows.Handle
	HbrBackground uintptr
	LpszMenuName  *uint16
	LpszClassName *uint16
	HIconSm       windows.Handle
}

var (
	winCtxMu sync.RWMutex
	winCtx   = map[uintptr]*Window{}

	classOnce sync.Once
	className = windows.StringToUTF16Ptr("DanbooruGrabberWin11Host")
)

func getWin(hwnd uintptr) *Window {
	winCtxMu.RLock()
	w := winCtx[hwnd]
	winCtxMu.RUnlock()
	return w
}

func setWin(hwnd uintptr, w *Window) {
	winCtxMu.Lock()
	if w == nil {
		delete(winCtx, hwnd)
	} else {
		winCtx[hwnd] = w
	}
	winCtxMu.Unlock()
}

// New creates and initializes a native Windows 11 frameless DWM window with embedded WebView2.
// Must be called from the main UI thread (locks the OS thread for Win32 message pumping).
func New(opts Options) *Window {
	runtime.LockOSThread()

	w := &Window{
		minW:     int32(opts.MinWidth),
		minH:     int32(opts.MinHeight),
		darkMode: opts.DarkMode,
		backdrop: NormalizeBackdrop(string(opts.Backdrop)),
		focused:  true,
	}
	if w.minW <= 0 {
		w.minW = 900
	}
	if w.minH <= 0 {
		w.minH = 600
	}

	var hInstance windows.Handle
	_ = windows.GetModuleHandleEx(0, nil, &hInstance)

	loadAppIcon := func(cx, cy uintptr) uintptr {
		h, _, _ := procLoadImageW.Call(uintptr(hInstance), appIconResID, imageIcon, cx, cy, lrDefaultColor|lrShared)
		if h == 0 {
			h, _, _ = procLoadImageW.Call(0, idiApplication, imageIcon, cx, cy, lrDefaultColor|lrShared)
		}
		return h
	}
	bigW, _, _ := procGetSystemMetrics.Call(smCXIcon)
	bigH, _, _ := procGetSystemMetrics.Call(smCYIcon)
	smW, _, _ := procGetSystemMetrics.Call(smCXSmIcon)
	smH, _, _ := procGetSystemMetrics.Call(smCYSmIcon)
	bigIcon := loadAppIcon(bigW, bigH)
	smallIcon := loadAppIcon(smW, smH)

	classOnce.Do(func() {
		bgBrush, _, _ := procGetStockObject.Call(blackBrush)

		wc := wndClassExW{
			CbSize:        uint32(unsafe.Sizeof(wndClassExW{})),
			HInstance:     hInstance,
			LpszClassName: className,
			HIcon:         windows.Handle(bigIcon),
			HIconSm:       windows.Handle(smallIcon),
			HbrBackground: bgBrush,
			LpfnWndProc:   windows.NewCallback(wndProc),
		}
		_, _, _ = procRegisterClassExW.Call(uintptr(unsafe.Pointer(&wc)))
	})

	desiredW := opts.Width
	desiredH := opts.Height
	if desiredW <= 0 {
		desiredW = 1360
	}
	if desiredH <= 0 {
		desiredH = 860
	}
	x, y, width, height := calcCenteredRect(desiredW, desiredH)

	titlePtr, _ := windows.UTF16PtrFromString(opts.Title)
	hwnd, _, _ := procCreateWindowExW.Call(
		0,
		uintptr(unsafe.Pointer(className)),
		uintptr(unsafe.Pointer(titlePtr)),
		wsFramelessNative,
		uintptr(x),
		uintptr(y),
		uintptr(width),
		uintptr(height),
		0,
		0,
		uintptr(hInstance),
		0,
	)
	if hwnd == 0 {
		return nil
	}
	w.hwnd = hwnd
	setWin(hwnd, w)
	if bigIcon != 0 {
		_, _, _ = procSendMessageW.Call(hwnd, wmSetIcon, iconBig, bigIcon)
	}
	if smallIcon != 0 {
		_, _, _ = procSendMessageW.Call(hwnd, wmSetIcon, iconSmall, smallIcon)
	}

	// Apply Win11 DWM rounded corners, sheet-of-glass frame extension, dark/light mode, and Mica backdrop
	w.applyDWM()
	_, _, _ = procSetWindowPos.Call(
		hwnd, 0, 0, 0, 0, 0,
		swpNoMove|swpNoSize|swpNoZOrder|swpNoActivate|swpFrameChanged,
	)

	// Show the frameless DWM window BEFORE embedding WebView2 (matching go-webview2's proven sequence)
	// so CreateCoreWebView2Controller initializes with IsVisible = true and non-zero host bounds.
	_, _, _ = procShowWindow.Call(hwnd, swShow)
	_, _, _ = procUpdateWindow.Call(hwnd)
	_, _, _ = procSetFocus.Call(hwnd)

	chromium := edge.NewChromium()
	chromium.DataPath = opts.DataPath
	chromium.MessageCallback = w.handleWebMessage
	chromium.NavigationCompletedCallback = func(_ *edge.ICoreWebView2, _ *edge.ICoreWebView2NavigationCompletedEventArgs) {
		w.Dispatch(func() {
			if w.chromium != nil {
				_ = w.chromium.Show()
				w.chromium.Resize()
			}
			w.pushStateToJS()
		})
	}
	chromium.SetPermission(edge.CoreWebView2PermissionKindClipboardRead, edge.CoreWebView2PermissionStateAllow)
	w.chromium = chromium

	if !chromium.Embed(hwnd) {
		_, _, _ = procDestroyWindow.Call(hwnd)
		setWin(hwnd, nil)
		return nil
	}

	// Explicitly ensure the WebView2 controller visual tree is visible
	_ = chromium.Show()

	if settings, err := chromium.GetSettings(); err == nil && settings != nil {
		_ = settings.PutAreDefaultContextMenusEnabled(opts.Debug)
		_ = settings.PutAreDevToolsEnabled(opts.Debug)
		_ = settings.PutIsStatusBarEnabled(false)
		_ = settings.PutIsZoomControlEnabled(false)
	}

	// Enable transparent WebView2 compositing so native Win11 Mica/Acrylic shines smoothly through
	w.syncWebViewBackground()

	// Inject native window state before document scripts execute
	initJSON, _ := json.Marshal(w.statePayload())
	chromium.Init(fmt.Sprintf("window.__NATIVE_WIN__ = %s;", string(initJSON)))

	w.ready = true
	chromium.Resize()
	chromium.Focus()
	return w
}

func calcCenteredRect(desiredW, desiredH int) (x, y, w, h int) {
	sw, _, _ := procGetSystemMetrics.Call(smCXScreen)
	sh, _, _ := procGetSystemMetrics.Call(smCYScreen)
	scale := 1.0
	if procGetDpiForSystem.Find() == nil {
		if dpi, _, _ := procGetDpiForSystem.Call(); dpi > 0 {
			scale = float64(dpi) / 96.0
		}
	}
	w, h = int(float64(desiredW)*scale), int(float64(desiredH)*scale)
	if sw > 0 && sh > 0 {
		if maxW := int(sw) - 60; maxW > 640 && w > maxW {
			w = maxW
		}
		if maxH := int(sh) - 80; maxH > 480 && h > maxH {
			h = maxH
		}
		x = (int(sw) - w) / 2
		y = (int(sh) - h) / 2
		if x < 0 {
			x = 0
		}
		if y < 0 {
			y = 0
		}
	}
	return x, y, w, h
}

// HWND returns the underlying Win32 window handle.
func (w *Window) HWND() uintptr {
	return w.hwnd
}

// Show displays and focuses the window and ensures the WebView2 controller is visible.
func (w *Window) Show() {
	if w.hwnd == 0 {
		return
	}
	_, _, _ = procShowWindow.Call(w.hwnd, swShow)
	_, _, _ = procUpdateWindow.Call(w.hwnd)
	_, _, _ = procSetFocus.Call(w.hwnd)
	if w.chromium != nil {
		_ = w.chromium.Show()
		w.chromium.Resize()
		w.chromium.Focus()
	}
}

// Navigate loads the specified URL inside the embedded WebView2.
func (w *Window) Navigate(url string) {
	w.chromium.Navigate(url)
}

// Destroy closes the native window cleanly.
func (w *Window) Destroy() {
	if w.hwnd != 0 {
		_, _, _ = procPostMessageW.Call(w.hwnd, wmClose, 0, 0)
	}
}

// Dispatch schedules a callback to run on the Win32 UI thread.
func (w *Window) Dispatch(fn func()) {
	if fn == nil || w.hwnd == 0 {
		return
	}
	w.mu.Lock()
	w.dispatchq = append(w.dispatchq, fn)
	w.mu.Unlock()
	_, _, _ = procPostMessageW.Call(w.hwnd, wmApp, 0, 0)
}

// Run pumps the Win32 message loop until the window exits.
func (w *Window) Run() {
	var m msg
	for {
		r, _, _ := procGetMessageW.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			return
		}
		if m.Message == wmApp {
			w.drainDispatchQueue()
			continue
		}
		if m.Message == wmQuit {
			return
		}
		root, _, _ := procGetAncestor.Call(m.Hwnd, gaRoot)
		if dlg, _, _ := procIsDialogMessageW.Call(root, uintptr(unsafe.Pointer(&m))); dlg != 0 {
			continue
		}
		_, _, _ = procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		_, _, _ = procDispatchMessageW.Call(uintptr(unsafe.Pointer(&m)))
	}
}

func (w *Window) drainDispatchQueue() {
	if !w.ready {
		return // keep queued until WebView2 finishes embedding
	}
	w.mu.Lock()
	q := w.dispatchq
	w.dispatchq = nil
	w.mu.Unlock()
	for _, fn := range q {
		fn()
	}
}

// SetDarkMode dynamically switches Windows 11 DWM immersive dark/light mode for Mica & caption sync.
func (w *Window) SetDarkMode(dark bool) {
	if w.darkMode == dark {
		return
	}
	w.darkMode = dark
	w.applyDarkMode()
	if !w.micaActive {
		w.syncWebViewBackground()
	}
}

// SetBackdrop dynamically switches Windows 11 DWM Mica / Mica Alt / Acrylic / Solid backdrop.
func (w *Window) SetBackdrop(mode BackdropMode) {
	w.backdrop = NormalizeBackdrop(string(mode))
	w.applyDWM()
	w.syncWebViewBackground()
	w.pushStateToJS()
}

func (w *Window) applyDarkMode() {
	if w.hwnd == 0 {
		return
	}
	darkVal := uint32(0)
	if w.darkMode {
		darkVal = 1
	}
	hr, _, _ := procDwmSetWindowAttribute.Call(
		w.hwnd,
		dwmwaUseImmersiveDarkMode,
		uintptr(unsafe.Pointer(&darkVal)),
		unsafe.Sizeof(darkVal),
	)
	if int32(hr) < 0 {
		_, _, _ = procDwmSetWindowAttribute.Call(
			w.hwnd,
			dwmwaUseImmersiveDarkModeBefore20H1,
			uintptr(unsafe.Pointer(&darkVal)),
			unsafe.Sizeof(darkVal),
		)
	}
}

func (w *Window) applyDWM() {
	if w.hwnd == 0 {
		return
	}

	// 1. Native Windows 11 rounded corners
	corner := uint32(dwmwcpRound)
	_, _, _ = procDwmSetWindowAttribute.Call(
		w.hwnd,
		dwmwaWindowCornerPreference,
		uintptr(unsafe.Pointer(&corner)),
		unsafe.Sizeof(corner),
	)

	// 2. Immersive Dark/Light Mode (controls Dark Mica vs Light Mica & system border tint)
	w.applyDarkMode()

	// 3. Extend DWM sheet of glass across the entire client area (required for Mica/Acrylic)
	m := margins{CxLeftWidth: -1, CxRightWidth: -1, CyTopHeight: -1, CyBottomHeight: -1}
	_, _, _ = procDwmExtendFrameIntoClient.Call(w.hwnd, uintptr(unsafe.Pointer(&m)))

	// 4. System Backdrop Material (Windows 11 22H2+ DWMWA_SYSTEMBACKDROP_TYPE, fallback Win11 21H2 Mica)
	var sbt uint32
	switch w.backdrop {
	case BackdropMica:
		sbt = dwmsbtMainWindow
	case BackdropMicaAlt:
		sbt = dwmsbtTabbedWindow
	case BackdropAcrylic:
		sbt = dwmsbtTransientWindow
	case BackdropNone:
		sbt = dwmsbtNone
	default:
		sbt = dwmsbtMainWindow
	}

	w.micaActive = false
	hr, _, _ := procDwmSetWindowAttribute.Call(
		w.hwnd,
		dwmwaSystemBackdropType,
		uintptr(unsafe.Pointer(&sbt)),
		unsafe.Sizeof(sbt),
	)
	if int32(hr) >= 0 {
		w.micaActive = w.backdrop != BackdropNone
		return
	}

	// Fallback for Windows 11 21H2 (build 22000)
	micaFlag := uint32(0)
	if w.backdrop != BackdropNone {
		micaFlag = 1
	}
	hr2, _, _ := procDwmSetWindowAttribute.Call(
		w.hwnd,
		dwmwaMicaEffect,
		uintptr(unsafe.Pointer(&micaFlag)),
		unsafe.Sizeof(micaFlag),
	)
	if int32(hr2) >= 0 && micaFlag == 1 {
		w.micaActive = true
	}
}

func (w *Window) syncWebViewBackground() {
	if w.chromium == nil {
		return
	}
	ctrl := w.chromium.GetController()
	if ctrl == nil {
		return
	}
	ctrl2 := ctrl.GetICoreWebView2Controller2()
	if ctrl2 == nil {
		return
	}
	if w.micaActive {
		// Fully transparent WebView2 canvas so native DWM Mica/Acrylic composites underneath
		_ = ctrl2.PutDefaultBackgroundColor(edge.COREWEBVIEW2_COLOR{A: 0, R: 0, G: 0, B: 0})
	} else if w.darkMode {
		_ = ctrl2.PutDefaultBackgroundColor(edge.COREWEBVIEW2_COLOR{A: 255, R: 18, G: 19, B: 23})
	} else {
		_ = ctrl2.PutDefaultBackgroundColor(edge.COREWEBVIEW2_COLOR{A: 255, R: 255, G: 255, B: 255})
	}
}

func (w *Window) statePayload() map[string]any {
	return map[string]any{
		"frameless": true,
		"mica":      w.micaActive,
		"backdrop":  string(w.backdrop),
		"maximized": w.maximized,
		"focused":   w.focused,
	}
}

func (w *Window) pushStateToJS() {
	if w.chromium == nil || !w.ready {
		return
	}
	b, err := json.Marshal(w.statePayload())
	if err != nil {
		return
	}
	w.chromium.Eval(fmt.Sprintf("window.__NATIVE_WIN__ = %s; if (window.__onNativeWindowState) window.__onNativeWindowState(%s);", string(b), string(b)))
}

func (w *Window) handleWebMessage(raw string) {
	msgStr := strings.TrimSpace(raw)
	if !strings.HasPrefix(msgStr, "win:") {
		return
	}
	switch {
	case msgStr == "win:drag":
		w.Dispatch(func() {
			if isLeftMouseDown() {
				_, _, _ = procReleaseCapture.Call()
				_, _, _ = procPostMessageW.Call(w.hwnd, wmNCLButtonDown, htCaption, 0)
			}
		})
	case msgStr == "win:min":
		w.Dispatch(func() {
			_, _, _ = procShowWindow.Call(w.hwnd, swMinimize)
		})
	case msgStr == "win:toggleMax":
		w.Dispatch(func() {
			zoomed, _, _ := procIsZoomed.Call(w.hwnd)
			if zoomed != 0 {
				_, _, _ = procShowWindow.Call(w.hwnd, swRestore)
			} else {
				_, _, _ = procShowWindow.Call(w.hwnd, swMaximize)
			}
		})
	case msgStr == "win:close":
		w.Dispatch(func() {
			_, _, _ = procPostMessageW.Call(w.hwnd, wmClose, 0, 0)
		})
	case strings.HasPrefix(msgStr, "win:resize:"):
		edgeName := strings.TrimPrefix(msgStr, "win:resize:")
		hit := resizeHitCode(edgeName)
		if hit != 0 {
			w.Dispatch(func() {
				if zoomed, _, _ := procIsZoomed.Call(w.hwnd); zoomed != 0 {
					return
				}
				if isLeftMouseDown() {
					_, _, _ = procReleaseCapture.Call()
					_, _, _ = procPostMessageW.Call(w.hwnd, wmNCLButtonDown, hit, 0)
				}
			})
		}
	case msgStr == "win:theme:dark":
		w.Dispatch(func() { w.SetDarkMode(true) })
	case msgStr == "win:theme:light":
		w.Dispatch(func() { w.SetDarkMode(false) })
	case strings.HasPrefix(msgStr, "win:backdrop:"):
		mode := NormalizeBackdrop(strings.TrimPrefix(msgStr, "win:backdrop:"))
		w.Dispatch(func() { w.SetBackdrop(mode) })
	case msgStr == "win:sync":
		w.Dispatch(func() { w.pushStateToJS() })
	}
}

func isLeftMouseDown() bool {
	st, _, _ := procGetAsyncKeyState.Call(vkLButton)
	return (st & 0x8000) != 0
}

func resizeHitCode(name string) uintptr {
	switch name {
	case "left":
		return htLeft
	case "right":
		return htRight
	case "top":
		return htTop
	case "bottom":
		return htBottom
	case "topleft":
		return htTopLeft
	case "topright":
		return htTopRight
	case "bottomleft":
		return htBottomLeft
	case "bottomright":
		return htBottomRight
	default:
		return 0
	}
}

func wndProc(hwnd, uMsg, wp, lp uintptr) uintptr {
	w := getWin(hwnd)
	if w == nil {
		r, _, _ := procDefWindowProcW.Call(hwnd, uMsg, wp, lp)
		return r
	}

	switch uMsg {
	case wmNCCalcSize:
		if wp != 0 {
			params := (*ncCalcSizeParams)(ptrFromUintptr(lp))
			if zoomed, _, _ := procIsZoomed.Call(hwnd); zoomed != 0 {
				mon, _, _ := procMonitorFromWindow.Call(hwnd, monitorDefaultToNearest)
				if mon != 0 {
					var mi monitorInfo
					mi.CbSize = uint32(unsafe.Sizeof(mi))
					if ok, _, _ := procGetMonitorInfoW.Call(mon, uintptr(unsafe.Pointer(&mi))); ok != 0 {
						params.Rgrc[0] = mi.RcWork
						// Preserve 1px edge when Windows taskbar is set to auto-hide
						if mi.RcWork == mi.RcMonitor {
							params.Rgrc[0].Bottom -= 1
						}
					}
				}
			}
			// Returning 0 removes the standard top titlebar while keeping Win11 rounded corners & shadow
			return 0
		}

	case wmNCHitTest:
		if zoomed, _, _ := procIsZoomed.Call(hwnd); zoomed == 0 {
			x := int32(int16(lp & 0xFFFF))
			y := int32(int16((lp >> 16) & 0xFFFF))
			var wr rect
			_, _, _ = procGetWindowRect.Call(hwnd, uintptr(unsafe.Pointer(&wr)))
			const border = int32(6)
			onLeft := x < wr.Left+border
			onRight := x >= wr.Right-border
			onTop := y < wr.Top+border
			onBottom := y >= wr.Bottom-border
			switch {
			case onTop && onLeft:
				return htTopLeft
			case onTop && onRight:
				return htTopRight
			case onBottom && onLeft:
				return htBottomLeft
			case onBottom && onRight:
				return htBottomRight
			case onLeft:
				return htLeft
			case onRight:
				return htRight
			case onTop:
				return htTop
			case onBottom:
				return htBottom
			}
		}
		return htClient

	case wmApp:
		w.drainDispatchQueue()
		return 0

	case wmMove, wmMoving:
		if w.chromium != nil {
			_ = w.chromium.NotifyParentWindowPositionChanged()
		}
		return 0

	case wmSize:
		if w.chromium != nil {
			w.chromium.Resize()
		}
		isMax := wp == sizeMaximized
		if isMax != w.maximized {
			w.maximized = isMax
			w.Dispatch(func() { w.pushStateToJS() })
		}
		return 0

	case wmActivate:
		isFocused := (wp & 0xFFFF) != waInactive
		if isFocused != w.focused {
			w.focused = isFocused
			w.Dispatch(func() { w.pushStateToJS() })
		}
		if isFocused && w.chromium != nil {
			w.chromium.Focus()
		}
		return 0

	case wmGetMinMaxInfo:
		mmi := (*minMaxInfo)(ptrFromUintptr(lp))
		scale := 1.0
		if procGetDpiForWindow.Find() == nil {
			if dpi, _, _ := procGetDpiForWindow.Call(hwnd); dpi > 0 {
				scale = float64(dpi) / 96.0
			}
		}
		mmi.PtMinTrackSize.X = int32(float64(w.minW) * scale)
		mmi.PtMinTrackSize.Y = int32(float64(w.minH) * scale)
		return 0

	case wmClose:
		_, _, _ = procDestroyWindow.Call(hwnd)
		return 0

	case wmDestroy:
		setWin(hwnd, nil)
		_, _, _ = procPostQuitMessage.Call(0)
		return 0
	}

	r, _, _ := procDefWindowProcW.Call(hwnd, uMsg, wp, lp)
	return r
}
