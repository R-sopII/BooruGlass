//go:build windows

package sysdialog

import (
	"runtime"
	"syscall"
	"testing"
	"unsafe"

	"golang.org/x/sys/windows"
)

// TestFileOpenDialogCOMInstantiation verifies CLSID_FileOpenDialog, IID_IFileOpenDialog,
// and IFileOpenDialog vtable calls succeed on Windows without popping up a blocking UI.
func TestFileOpenDialogCOMInstantiation(t *testing.T) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()

	hr, _, _ := procCoInitializeEx.Call(0, coinitApartmentThreaded|coinitDisableOLE1DDE)
	hr32 := uint32(hr)
	if hr32 == 0 || hr32 == 1 {
		defer procCoUninitialize.Call()
	} else if hr32 != rpcEChangedMode {
		t.Fatalf("CoInitializeEx failed: 0x%08x", hr32)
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
		t.Fatalf("CoCreateInstance(IFileOpenDialog) failed: 0x%08x", uint32(hr))
	}

	vt := dialog.vtbl
	dialogPtr := uintptr(unsafe.Pointer(dialog))
	defer syscall.SyscallN(vt.Release, dialogPtr)

	var opts uint32
	hr, _, _ = syscall.SyscallN(vt.GetOptions, dialogPtr, uintptr(unsafe.Pointer(&opts)))
	if int32(hr) < 0 {
		t.Fatalf("GetOptions failed: 0x%08x", uint32(hr))
	}
	hr, _, _ = syscall.SyscallN(vt.SetOptions, dialogPtr, uintptr(opts|fosPickFolders|fosForceFileSystem))
	if int32(hr) < 0 {
		t.Fatalf("SetOptions failed: 0x%08x", uint32(hr))
	}

	titlePtr, _ := windows.UTF16PtrFromString("选择图片保存目录")
	hr, _, _ = syscall.SyscallN(vt.SetTitle, dialogPtr, uintptr(unsafe.Pointer(titlePtr)))
	if int32(hr) < 0 {
		t.Fatalf("SetTitle failed: 0x%08x", uint32(hr))
	}
}
