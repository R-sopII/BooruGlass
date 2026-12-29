//go:build windows

package sysdialog

import (
	"errors"
	"fmt"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
)

// ErrCancelled is returned when the user dismisses the folder picker dialog.
var ErrCancelled = errors.New("cancelled")

var (
	ole32   = windows.NewLazySystemDLL("ole32.dll")
	shell32 = windows.NewLazySystemDLL("shell32.dll")
	user32  = windows.NewLazySystemDLL("user32.dll")

	procCoInitializeEx              = ole32.NewProc("CoInitializeEx")
	procCoUninitialize              = ole32.NewProc("CoUninitialize")
	procCoCreateInstance            = ole32.NewProc("CoCreateInstance")
	procCoTaskMemFree               = ole32.NewProc("CoTaskMemFree")
	procSHCreateItemFromParsingName = shell32.NewProc("SHCreateItemFromParsingName")
	procShellExecuteW               = shell32.NewProc("ShellExecuteW")
	procSetProcessDpiAwarenessCtx   = user32.NewProc("SetProcessDpiAwarenessContext")
	procSetProcessDPIAware          = user32.NewProc("SetProcessDPIAware")
	procGetSystemMetrics            = user32.NewProc("GetSystemMetrics")
	procSetWindowPos                = user32.NewProc("SetWindowPos")
)

var (
	// CLSID_FileOpenDialog: {DC1C5A9C-E88A-4dde-A5A1-60F82A20AEF7}
	clsidFileOpenDialog = windows.GUID{
		Data1: 0xdc1c5a9c,
		Data2: 0xe88a,
		Data3: 0x4dde,
		Data4: [8]byte{0xa5, 0xa1, 0x60, 0xf8, 0x2a, 0x20, 0xae, 0xf7},
	}
	// IID_IFileOpenDialog: {D57C7288-D4AD-4768-BE02-9D969532D960}
	iidIFileOpenDialog = windows.GUID{
		Data1: 0xd57c7288,
		Data2: 0xd4ad,
		Data3: 0x4768,
		Data4: [8]byte{0xbe, 0x02, 0x9d, 0x96, 0x95, 0x32, 0xd9, 0x60},
	}
	// IID_IShellItem: {43826D1E-E718-42EE-BC55-A1E261C37BFE}
	iidIShellItem = windows.GUID{
		Data1: 0x43826d1e,
		Data2: 0xe718,
		Data3: 0x42ee,
		Data4: [8]byte{0xbc, 0x55, 0xa1, 0xe2, 0x61, 0xc3, 0x7b, 0xfe},
	}
)

const (
	coinitApartmentThreaded = 0x2
	coinitDisableOLE1DDE    = 0x4
	clsctxInprocServer      = 0x1

	fosPickFolders     = 0x00000020
	fosForceFileSystem = 0x00000040
	fosPathMustExist   = 0x00000800
	sigdnFileSysPath   = 0x80058000

	// HRESULT_FROM_WIN32(ERROR_CANCELLED) where ERROR_CANCELLED = 1223 (0x04C7)
	hrCancelled = 0x800704C7

	rpcEChangedMode = 0x80010106
)

type vtIFileOpenDialog struct {
	QueryInterface      uintptr
	AddRef              uintptr
	Release             uintptr
	Show                uintptr
	SetFileTypes        uintptr
	SetFileTypeIndex    uintptr
	GetFileTypeIndex    uintptr
	Advise              uintptr
	Unadvise            uintptr
	SetOptions          uintptr
	GetOptions          uintptr
	SetDefaultFolder    uintptr
	SetFolder           uintptr
	GetFolder           uintptr
	GetCurrentSelection uintptr
	SetFileName         uintptr
	GetFileName         uintptr
	SetTitle            uintptr
	SetOkButtonLabel    uintptr
	SetFileNameLabel    uintptr
	GetResult           uintptr
}

type vtIShellItem struct {
	QueryInterface uintptr
	AddRef         uintptr
	Release        uintptr
	BindToHandler  uintptr
	GetParent      uintptr
	GetDisplayName uintptr
	GetAttributes  uintptr
}

// SetDPIAwareness configures Per-Monitor V2 DPI awareness for crisp HiDPI rendering.
func SetDPIAwareness() {
	// DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2 = (DPI_AWARENESS_CONTEXT)-4
	if procSetProcessDpiAwarenessCtx.Find() == nil {
		neg4 := ^uintptr(3)
		r, _, _ := procSetProcessDpiAwarenessCtx.Call(neg4)
		if r != 0 {
			return
		}
	}
	if procSetProcessDPIAware.Find() == nil {
		_, _, _ = procSetProcessDPIAware.Call()
	}
}

// FitAndCenterWindow clamps the window dimensions to the primary screen and centers it.
func FitAndCenterWindow(hwnd uintptr, desiredW, desiredH int) {
	if hwnd == 0 {
		return
	}
	sw, _, _ := procGetSystemMetrics.Call(0) // SM_CXSCREEN
	sh, _, _ := procGetSystemMetrics.Call(1) // SM_CYSCREEN
	if sw == 0 || sh == 0 {
		return
	}
	w := desiredW
	h := desiredH
	if maxW := int(sw) - 60; maxW > 640 && w > maxW {
		w = maxW
	}
	if maxH := int(sh) - 80; maxH > 480 && h > maxH {
		h = maxH
	}
	x := (int(sw) - w) / 2
	y := (int(sh) - h) / 2
	if x < 0 {
		x = 0
	}
	if y < 0 {
		y = 0
	}
	const swpNoZOrder = 0x0004
	_, _, _ = procSetWindowPos.Call(hwnd, 0, uintptr(x), uintptr(y), uintptr(w), uintptr(h), swpNoZOrder)
}

// PickFolderSync opens the native Windows folder picker synchronously on the caller's thread.
// Call this from the UI thread (e.g. via WebView.Dispatch) when passing an owner HWND.
func PickFolderSync(ownerHWND uintptr, title string, initialDir string) (string, error) {
	return pickFolderOnThread(ownerHWND, title, initialDir)
}

// PickFolder opens the native Windows modern folder picker on a dedicated STA OS thread.
func PickFolder(ownerHWND uintptr, title string, initialDir string) (string, error) {
	type result struct {
		path string
		err  error
	}
	ch := make(chan result, 1)

	// Run on a dedicated locked OS thread so COM STA apartment rules are strictly respected.
	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()

		p, err := pickFolderOnThread(ownerHWND, title, initialDir)
		ch <- result{path: p, err: err}
	}()

	res := <-ch
	return res.path, res.err
}

type comFileOpenDialog struct {
	vtbl *vtIFileOpenDialog
}

type comShellItem struct {
	vtbl *vtIShellItem
}

func pickFolderOnThread(ownerHWND uintptr, title string, initialDir string) (string, error) {
	hr, _, _ := procCoInitializeEx.Call(0, coinitApartmentThreaded|coinitDisableOLE1DDE)
	hr32 := uint32(hr)
	needUninit := false
	if hr32 == 0 || hr32 == 1 {
		needUninit = true
	} else if hr32 != rpcEChangedMode {
		return "", fmt.Errorf("CoInitializeEx 失败: 0x%08x", hr32)
	}
	if needUninit {
		defer procCoUninitialize.Call()
	}

	var dialog *comFileOpenDialog
	hr, _, _ = procCoCreateInstance.Call(
		uintptr(unsafe.Pointer(&clsidFileOpenDialog)),
		0,
		clsctxInprocServer,
		uintptr(unsafe.Pointer(&iidIFileOpenDialog)),
		uintptr(unsafe.Pointer(&dialog)),
	)
	if int32(hr) < 0 || dialog == nil {
		return "", fmt.Errorf("创建文件夹选择窗口失败: 0x%08x", uint32(hr))
	}

	vt := dialog.vtbl
	dialogPtr := uintptr(unsafe.Pointer(dialog))
	defer syscall.SyscallN(vt.Release, dialogPtr)

	var opts uint32
	_, _, _ = syscall.SyscallN(vt.GetOptions, dialogPtr, uintptr(unsafe.Pointer(&opts)))
	opts |= fosPickFolders | fosForceFileSystem | fosPathMustExist
	_, _, _ = syscall.SyscallN(vt.SetOptions, dialogPtr, uintptr(opts))

	if title != "" {
		if titlePtr, err := windows.UTF16PtrFromString(title); err == nil {
			_, _, _ = syscall.SyscallN(vt.SetTitle, dialogPtr, uintptr(unsafe.Pointer(titlePtr)))
		}
	}

	if initialDir != "" {
		cleanDir := filepath.Clean(initialDir)
		if info, err := os.Stat(cleanDir); err == nil && info.IsDir() {
			if dirPtr, err := windows.UTF16PtrFromString(cleanDir); err == nil {
				var folderItem *comShellItem
				shHR, _, _ := procSHCreateItemFromParsingName.Call(
					uintptr(unsafe.Pointer(dirPtr)),
					0,
					uintptr(unsafe.Pointer(&iidIShellItem)),
					uintptr(unsafe.Pointer(&folderItem)),
				)
				if int32(shHR) >= 0 && folderItem != nil {
					itemPtr := uintptr(unsafe.Pointer(folderItem))
					_, _, _ = syscall.SyscallN(vt.SetFolder, dialogPtr, itemPtr)
					_, _, _ = syscall.SyscallN(folderItem.vtbl.Release, itemPtr)
				}
			}
		}
	}

	hr, _, _ = syscall.SyscallN(vt.Show, dialogPtr, ownerHWND)
	if uint32(hr) == hrCancelled {
		return "", ErrCancelled
	}
	if int32(hr) < 0 {
		return "", fmt.Errorf("打开文件夹选择窗口失败: 0x%08x", uint32(hr))
	}

	var resultItem *comShellItem
	hr, _, _ = syscall.SyscallN(vt.GetResult, dialogPtr, uintptr(unsafe.Pointer(&resultItem)))
	if int32(hr) < 0 || resultItem == nil {
		return "", fmt.Errorf("获取所选目录失败: 0x%08x", uint32(hr))
	}

	resultPtr := uintptr(unsafe.Pointer(resultItem))
	defer syscall.SyscallN(resultItem.vtbl.Release, resultPtr)

	var pathPtr *uint16
	hr, _, _ = syscall.SyscallN(resultItem.vtbl.GetDisplayName, resultPtr, sigdnFileSysPath, uintptr(unsafe.Pointer(&pathPtr)))
	if int32(hr) < 0 || pathPtr == nil {
		return "", fmt.Errorf("解析所选目录路径失败: 0x%08x", uint32(hr))
	}
	defer procCoTaskMemFree.Call(uintptr(unsafe.Pointer(pathPtr)))

	return windows.UTF16PtrToString(pathPtr), nil
}

// OpenInExplorer opens the specified folder in Windows File Explorer.
func OpenInExplorer(dir string) error {
	cleanDir := filepath.Clean(dir)
	if err := os.MkdirAll(cleanDir, 0o755); err != nil {
		return err
	}
	return exec.Command("explorer.exe", cleanDir).Start()
}

// OpenExternalURL opens an http/https URL in the user's default browser.
func OpenExternalURL(rawURL string) error {
	u, err := url.Parse(rawURL)
	if err != nil || (u.Scheme != "http" && u.Scheme != "https") {
		return fmt.Errorf("invalid url scheme")
	}
	verb, _ := windows.UTF16PtrFromString("open")
	target, _ := windows.UTF16PtrFromString(u.String())
	r, _, _ := procShellExecuteW.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(target)), 0, 0, 1)
	if r <= 32 {
		return fmt.Errorf("ShellExecuteW failed: %d", r)
	}
	return nil
}
