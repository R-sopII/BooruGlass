//go:build windows

package nativewin

import "testing"

func TestNormalizeBackdropAndResizeHitCodes(t *testing.T) {
	if got := NormalizeBackdrop(""); got != BackdropMica {
		t.Fatalf("empty backdrop should default to mica, got %q", got)
	}
	if got := NormalizeBackdrop("MICA_ALT"); got != BackdropMicaAlt {
		t.Fatalf("expected mica_alt, got %q", got)
	}
	if got := NormalizeBackdrop("acrylic"); got != BackdropAcrylic {
		t.Fatalf("expected acrylic, got %q", got)
	}
	if got := NormalizeBackdrop("none"); got != BackdropNone {
		t.Fatalf("expected none, got %q", got)
	}
	if got := NormalizeBackdrop("unknown"); got != BackdropMica {
		t.Fatalf("unknown backdrop should fallback to mica, got %q", got)
	}

	for _, name := range []string{"left", "right", "top", "bottom", "topleft", "topright", "bottomleft", "bottomright"} {
		if code := resizeHitCode(name); code == 0 {
			t.Fatalf("expected non-zero hit code for %q", name)
		}
	}
	if code := resizeHitCode("invalid"); code != 0 {
		t.Fatalf("expected 0 hit code for invalid edge, got %d", code)
	}
}
