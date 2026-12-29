//go:build windows

package config

import (
	"path/filepath"

	"golang.org/x/sys/windows"
)

// SystemPicturesDir queries Windows Known Folder FOLDERID_Pictures (respecting custom drive relocations).
func SystemPicturesDir() string {
	if p, err := windows.KnownFolderPath(windows.FOLDERID_Pictures, 0); err == nil && p != "" {
		return filepath.Clean(p)
	}
	return ""
}
