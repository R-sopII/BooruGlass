package main

import (
	"bytes"
	"encoding/binary"
	"flag"
	"fmt"
	"image"
	"image/color"
	"image/png"
	"math"
	"os"
	"path/filepath"
)

type rgbaF struct {
	r, g, b, a float64
}

func hexColor(hex uint32, alpha float64) rgbaF {
	return rgbaF{
		r: float64((hex>>16)&0xFF) / 255.0,
		g: float64((hex>>8)&0xFF) / 255.0,
		b: float64(hex&0xFF) / 255.0,
		a: alpha,
	}
}

func lerp(a, b, t float64) float64 {
	if t <= 0 {
		return a
	}
	if t >= 1 {
		return b
	}
	return a + (b-a)*t
}

func lerpColor(c1, c2 rgbaF, t float64) rgbaF {
	return rgbaF{
		r: lerp(c1.r, c2.r, t),
		g: lerp(c1.g, c2.g, t),
		b: lerp(c1.b, c2.b, t),
		a: lerp(c1.a, c2.a, t),
	}
}

func clamp01(v float64) float64 {
	if v < 0 {
		return 0
	}
	if v > 1 {
		return 1
	}
	return v
}

func smoothstep(edge0, edge1, x float64) float64 {
	if edge0 == edge1 {
		if x < edge0 {
			return 0
		}
		return 1
	}
	t := clamp01((x - edge0) / (edge1 - edge0))
	return t * t * (3 - 2*t)
}

// Porter-Duff source-over compositing in linear light for crisp AA edges
func toLinear(v float64) float64 {
	if v <= 0.04045 {
		return v / 12.92
	}
	return math.Pow((v+0.055)/1.055, 2.4)
}

func toSRGB(v float64) float64 {
	v = clamp01(v)
	if v <= 0.0031308 {
		return v * 12.92
	}
	return 1.055*math.Pow(v, 1.0/2.4) - 0.055
}

func over(dst, src rgbaF) rgbaF {
	if src.a <= 0 {
		return dst
	}
	if dst.a <= 0 {
		return src
	}
	sa := clamp01(src.a)
	da := clamp01(dst.a)
	outA := sa + da*(1-sa)
	if outA <= 1e-9 {
		return rgbaF{}
	}
	sr, sg, sb := toLinear(src.r), toLinear(src.g), toLinear(src.b)
	dr, dg, db := toLinear(dst.r), toLinear(dst.g), toLinear(dst.b)
	or := (sr*sa + dr*da*(1-sa)) / outA
	og := (sg*sa + dg*da*(1-sa)) / outA
	ob := (sb*sa + db*da*(1-sa)) / outA
	return rgbaF{toSRGB(or), toSRGB(og), toSRGB(ob), outA}
}

// Analytical Signed Distance Fields (in 0..108 coordinate space)
func sdRoundedBox(px, py, cx, cy, halfW, halfH, r float64) float64 {
	qx := math.Abs(px-cx) - (halfW - r)
	qy := math.Abs(py-cy) - (halfH - r)
	mx := math.Max(qx, 0)
	my := math.Max(qy, 0)
	outside := math.Hypot(mx, my)
	inside := math.Min(math.Max(qx, qy), 0)
	return outside + inside - r
}

func sdCircle(px, py, cx, cy, r float64) float64 {
	return math.Hypot(px-cx, py-cy) - r
}

func sdSegment(px, py, ax, ay, bx, by float64) float64 {
	pax, pay := px-ax, py-ay
	bax, bay := bx-ax, by-ay
	denom := bax*bax + bay*bay
	h := 0.0
	if denom > 1e-12 {
		h = clamp01((pax*bax + pay*bay) / denom)
	}
	return math.Hypot(pax-bax*h, pay-bay*h)
}

// Rounded open-bottom gallery frame stroke SDF:
// Rectangle centered at (cx, cy) with half-size (hw, hh) and corner radius r,
// opened cleanly along the bottom edge from cx-gapHalf to cx+gapHalf.
func sdOpenBottomFrame(px, py, cx, cy, hw, hh, r, gapHalf float64) float64 {
	// Left vertical segment
	d := sdSegment(px, py, cx-hw, cy-hh+r, cx-hw, cy+hh-r)
	// Right vertical segment
	d = math.Min(d, sdSegment(px, py, cx+hw, cy-hh+r, cx+hw, cy+hh-r))
	// Top horizontal segment
	d = math.Min(d, sdSegment(px, py, cx-hw+r, cy-hh, cx+hw-r, cy-hh))
	// Bottom-left foot segment
	d = math.Min(d, sdSegment(px, py, cx-hw+r, cy+hh, cx-gapHalf, cy+hh))
	// Bottom-right foot segment
	d = math.Min(d, sdSegment(px, py, cx+gapHalf, cy+hh, cx+hw-r, cy+hh))

	// Four 90-degree corner arcs
	corners := [4][4]float64{
		{cx - hw + r, cy - hh + r, -1, -1}, // top-left
		{cx + hw - r, cy - hh + r, 1, -1},  // top-right
		{cx - hw + r, cy + hh - r, -1, 1},  // bottom-left
		{cx + hw - r, cy + hh - r, 1, 1},   // bottom-right
	}
	for _, c := range corners {
		ox, oy, sx, sy := c[0], c[1], c[2], c[3]
		dx := (px - ox) * sx
		dy := (py - oy) * sy
		if dx >= 0 && dy >= 0 {
			d = math.Min(d, math.Abs(math.Hypot(dx, dy)-r))
		} else {
			// Distance to arc endpoints (already covered by adjacent segments,
			// but min ensures seamless joins)
			e1 := math.Hypot(px-(ox+sx*r), py-oy)
			e2 := math.Hypot(px-ox, py-(oy+sy*r))
			d = math.Min(d, math.Min(e1, e2))
		}
	}
	return d
}

type renderMode int

const (
	modeSquareTile renderMode = iota // Windows .ico / favicon / Android legacy ic_launcher.png
	modeCircleTile                   // Android legacy ic_launcher_round.png
	modeFullBleed                    // Android adaptive full canvas preview
	modeMonoPreview                  // Android 13+ monochrome preview
)

// sampleIcon evaluates the exact brand icon color at coordinate (u, v) in [0..108].
// strokeBoost slightly thickens strokes at tiny sizes (16..24px) for razor-sharp pixel legibility.
func sampleIcon(u, v float64, mode renderMode, strokeBoost float64) rgbaF {
	const cx, cy = 54.0, 54.0

	// 1. Outer tile mask (for square tile or circle tile)
	tileAlpha := 1.0
	var tileDist float64
	switch mode {
	case modeSquareTile:
		// Full confident squircle [4..104] (100x100 on 108 canvas, rx=23)
		tileDist = sdRoundedBox(u, v, cx, cy, 50.0, 50.0, 23.0)
		tileAlpha = 1.0 - smoothstep(-0.6, 0.6, tileDist)
		if tileAlpha <= 0 {
			return rgbaF{}
		}
	case modeCircleTile:
		tileDist = sdCircle(u, v, cx, cy, 50.0)
		tileAlpha = 1.0 - smoothstep(-0.6, 0.6, tileDist)
		if tileAlpha <= 0 {
			return rgbaF{}
		}
	case modeMonoPreview:
		// Solid dark-on-light preview for Android 13+ themed monochrome icon
		bg := hexColor(0xF2EDE4, 1.0)
		maskD := sdCircle(u, v, cx, cy, 50.0)
		ma := 1.0 - smoothstep(-0.6, 0.6, maskD)
		if ma <= 0 {
			return rgbaF{}
		}
		monoAlpha := evalMonoForegroundAlpha(u, v, strokeBoost)
		c := over(bg, hexColor(0x1E1B16, monoAlpha))
		c.a *= ma
		return c
	}

	// 2. Obsidian Graphite Architectural Background
	gradT := clamp01((u*0.35 + v*0.65) / 108.0)
	base := lerpColor(hexColor(0x1E2029, 1.0), hexColor(0x101116, 1.0), gradT)

	// Soft top architectural glass sheen (subtle linear falloff, no harsh spotlight)
	topSheen := math.Pow(clamp01(1.0-v/62.0), 2.2) * 0.055
	base = over(base, hexColor(0xFFFFFF, topSheen))

	// Signature warm amber radial aura behind the grab arrow
	auraDist := math.Hypot((u-54.0)/42.0, (v-68.0)/42.0)
	auraGlow := math.Pow(clamp01(1.0-auraDist), 2.1) * 0.22
	base = over(base, hexColor(0xE79821, auraGlow))

	// Subtle editorial orbit ring echoing Welcome Hero canvas
	orbitD := math.Abs(sdCircle(u, v, 54.0, 54.0, 41.5)) - 0.55
	orbitA := (1.0 - smoothstep(-0.5, 0.5, orbitD)) * 0.06
	base = over(base, hexColor(0xFFFFFF, orbitA))

	// Crisp frosted inset rim highlight strictly inside the dark obsidian silhouette
	if mode == modeSquareTile || mode == modeCircleTile {
		rimD := math.Abs(tileDist+1.65) - 0.55
		rimMask := 1.0 - smoothstep(-0.45, 0.45, rimD)
		if rimMask > 0 {
			rimT := clamp01(v / 108.0)
			rimA := lerp(0.16, 0.05, rimT) * rimMask
			base = over(base, hexColor(0xFFFFFF, rimA))
		}
	}

	// 3. Foreground Emblem (strictly inside Android 66dp safe circle!)
	// 3a. Top stacked gallery card deck bar (subtle multi-image batch cue)
	deckD := sdSegment(u, v, 40.5, 25.5, 67.5, 25.5) - (1.85 + strokeBoost*0.35)
	deckA := (1.0 - smoothstep(-0.5, 0.5, deckD)) * 0.40
	base = over(base, hexColor(0xF4F4F6, deckA))

	// 3b. Subtle darkened glass card interior behind frame
	innerD := sdRoundedBox(u, v, 54.0, 54.0, 25.5, 20.5, 9.2)
	innerA := (1.0 - smoothstep(-0.6, 0.6, innerD)) * 0.36
	base = over(base, hexColor(0x090A0E, innerA))

	// 3c. Crisp Editorial Ivory Open-Bottom Gallery Frame (clean wide bottom gate for arrow breathing room)
	frameHalfStroke := 2.85 + strokeBoost*0.65
	frameD := sdOpenBottomFrame(u, v, 54.0, 54.0, 25.5, 20.5, 9.0, 15.4) - frameHalfStroke
	frameA := 1.0 - smoothstep(-0.5, 0.5, frameD)
	if frameA > 0 {
		frameT := clamp01((v - 32.0) / 44.0)
		frameCol := lerpColor(hexColor(0xFFFFFF, frameA), hexColor(0xE8E9EE, frameA), frameT)
		base = over(base, frameCol)
	}

	// 3d. Signature Warm Amber Focal Dot (upper-left inside frame — gallery sun + cursor dot)
	dotR := 3.45 + strokeBoost*0.45
	dotD := sdCircle(u, v, 40.4, 45.6, dotR)
	dotA := 1.0 - smoothstep(-0.5, 0.5, dotD)
	if dotA > 0 {
		dotT := clamp01((v - 42.0) / 7.5)
		dotCol := lerpColor(hexColor(0xFBD480, dotA), hexColor(0xE79821, dotA), dotT)
		base = over(base, dotCol)
	}

	// 3e. Bold Warm Amber-Gold Downward Grab Arrow cleanly clearing the open bottom gate
	arrowHalfStroke := 3.0 + strokeBoost*0.65
	stemD := sdSegment(u, v, 54.0, 45.8, 54.0, 81.2)
	wingL := sdSegment(u, v, 45.0, 71.8, 54.0, 81.2)
	wingR := sdSegment(u, v, 63.0, 71.8, 54.0, 81.2)
	arrowD := math.Min(stemD, math.Min(wingL, wingR)) - arrowHalfStroke
	// Soft drop shadow behind arrow for crisp depth separation
	shadowStem := sdSegment(u, v-2.0, 54.0, 45.8, 54.0, 81.2)
	shadowWL := sdSegment(u, v-2.0, 45.0, 71.8, 54.0, 81.2)
	shadowWR := sdSegment(u, v-2.0, 63.0, 71.8, 54.0, 81.2)
	shadowD := math.Min(shadowStem, math.Min(shadowWL, shadowWR)) - arrowHalfStroke
	shadowA := (1.0 - smoothstep(-1.0, 3.6, shadowD)) * 0.34
	base = over(base, hexColor(0x050507, shadowA))

	arrowA := 1.0 - smoothstep(-0.5, 0.5, arrowD)
	if arrowA > 0 {
		arrowT := clamp01((v - 45.0) / 38.0)
		var arrowCol rgbaF
		if arrowT < 0.58 {
			arrowCol = lerpColor(hexColor(0xFAD070, arrowA), hexColor(0xE79821, arrowA), arrowT/0.58)
		} else {
			arrowCol = lerpColor(hexColor(0xE79821, arrowA), hexColor(0xDF6A18, arrowA), (arrowT-0.58)/0.42)
		}
		base = over(base, arrowCol)
	}

	base.a *= tileAlpha
	return base
}

func evalMonoForegroundAlpha(u, v, strokeBoost float64) float64 {
	deckD := sdSegment(u, v, 40.5, 25.5, 67.5, 25.5) - (1.85 + strokeBoost*0.35)
	frameD := sdOpenBottomFrame(u, v, 54.0, 54.0, 25.5, 20.5, 9.0, 15.4) - (2.85 + strokeBoost*0.65)
	dotD := sdCircle(u, v, 40.4, 45.6, 3.45+strokeBoost*0.45)
	stemD := sdSegment(u, v, 54.0, 45.8, 54.0, 81.2)
	wingL := sdSegment(u, v, 45.0, 71.8, 54.0, 81.2)
	wingR := sdSegment(u, v, 63.0, 71.8, 54.0, 81.2)
	arrowD := math.Min(stemD, math.Min(wingL, wingR)) - (3.0 + strokeBoost*0.65)
	d := math.Min(math.Min(deckD, frameD), math.Min(dotD, arrowD))
	return 1.0 - smoothstep(-0.5, 0.5, d)
}

func renderIcon(size int, mode renderMode) *image.NRGBA {
	img := image.NewNRGBA(image.Rect(0, 0, size, size))
	ss := 4
	if size <= 48 {
		ss = 6
	} else if size >= 256 {
		ss = 3
	}
	// Slight optical stroke boost for small icon sizes (16px..32px) so lines stay bold & crisp
	strokeBoost := 0.0
	if size <= 16 {
		strokeBoost = 1.45
	} else if size <= 24 {
		strokeBoost = 0.85
	} else if size <= 32 {
		strokeBoost = 0.45
	}
	scale := 108.0 / float64(size)
	invSamples := 1.0 / float64(ss*ss)

	for y := 0; y < size; y++ {
		for x := 0; x < size; x++ {
			var accR, accG, accB, accA float64
			for sy := 0; sy < ss; sy++ {
				v := (float64(y) + (float64(sy)+0.5)/float64(ss)) * scale
				for sx := 0; sx < ss; sx++ {
					u := (float64(x) + (float64(sx)+0.5)/float64(ss)) * scale
					c := sampleIcon(u, v, mode, strokeBoost)
					a := clamp01(c.a)
					accR += toLinear(c.r) * a
					accG += toLinear(c.g) * a
					accB += toLinear(c.b) * a
					accA += a
				}
			}
			a := clamp01(accA * invSamples)
			if a <= 1e-6 {
				continue
			}
			r := toSRGB((accR * invSamples) / a)
			g := toSRGB((accG * invSamples) / a)
			b := toSRGB((accB * invSamples) / a)
			img.SetNRGBA(x, y, color.NRGBA{
				R: uint8(math.Round(r * 255.0)),
				G: uint8(math.Round(g * 255.0)),
				B: uint8(math.Round(b * 255.0)),
				A: uint8(math.Round(a * 255.0)),
			})
		}
	}
	return img
}

type icoFrame struct {
	size int
	data []byte
}

// encodeICOFrame encodes <=128px frames as universal 32-bit DIB BMP+AND mask, and 256px as PNG.
func encodeICOFrame(img *image.NRGBA) icoFrame {
	sz := img.Bounds().Dx()
	if sz >= 256 {
		var buf bytes.Buffer
		_ = png.Encode(&buf, img)
		return icoFrame{size: sz, data: buf.Bytes()}
	}

	// BITMAPINFOHEADER (40 bytes) + bottom-up BGRA pixels + 1-bit AND mask padded to 4-byte rows
	andRowBytes := ((sz + 31) / 32) * 4
	pixelBytes := sz * sz * 4
	maskBytes := andRowBytes * sz
	buf := bytes.NewBuffer(make([]byte, 0, 40+pixelBytes+maskBytes))

	_ = binary.Write(buf, binary.LittleEndian, uint32(40))         // biSize
	_ = binary.Write(buf, binary.LittleEndian, int32(sz))          // biWidth
	_ = binary.Write(buf, binary.LittleEndian, int32(sz*2))        // biHeight (XOR + AND)
	_ = binary.Write(buf, binary.LittleEndian, uint16(1))          // biPlanes
	_ = binary.Write(buf, binary.LittleEndian, uint16(32))         // biBitCount
	_ = binary.Write(buf, binary.LittleEndian, uint32(0))          // biCompression (BI_RGB)
	_ = binary.Write(buf, binary.LittleEndian, uint32(pixelBytes)) // biSizeImage
	_ = binary.Write(buf, binary.LittleEndian, int32(0))           // biXPelsPerMeter
	_ = binary.Write(buf, binary.LittleEndian, int32(0))           // biYPelsPerMeter
	_ = binary.Write(buf, binary.LittleEndian, uint32(0))          // biClrUsed
	_ = binary.Write(buf, binary.LittleEndian, uint32(0))          // biClrImportant

	for y := sz - 1; y >= 0; y-- {
		for x := 0; x < sz; x++ {
			c := img.NRGBAAt(x, y)
			buf.WriteByte(c.B)
			buf.WriteByte(c.G)
			buf.WriteByte(c.R)
			buf.WriteByte(c.A)
		}
	}

	andRow := make([]byte, andRowBytes)
	for y := sz - 1; y >= 0; y-- {
		for i := range andRow {
			andRow[i] = 0
		}
		for x := 0; x < sz; x++ {
			if img.NRGBAAt(x, y).A < 128 {
				andRow[x/8] |= 1 << uint(7-(x%8))
			}
		}
		buf.Write(andRow)
	}

	return icoFrame{size: sz, data: buf.Bytes()}
}

func buildICO(frames []icoFrame) []byte {
	var buf bytes.Buffer
	_ = binary.Write(&buf, binary.LittleEndian, uint16(0))           // idReserved
	_ = binary.Write(&buf, binary.LittleEndian, uint16(1))           // idType (1 = ICO)
	_ = binary.Write(&buf, binary.LittleEndian, uint16(len(frames))) // idCount

	offset := uint32(6 + len(frames)*16)
	for _, f := range frames {
		dim := byte(f.size)
		if f.size >= 256 {
			dim = 0
		}
		buf.WriteByte(dim)
		buf.WriteByte(dim)
		buf.WriteByte(0) // bColorCount
		buf.WriteByte(0) // bReserved
		_ = binary.Write(&buf, binary.LittleEndian, uint16(1))
		_ = binary.Write(&buf, binary.LittleEndian, uint16(32))
		_ = binary.Write(&buf, binary.LittleEndian, uint32(len(f.data)))
		_ = binary.Write(&buf, binary.LittleEndian, offset)
		offset += uint32(len(f.data))
	}
	for _, f := range frames {
		buf.Write(f.data)
	}
	return buf.Bytes()
}

// buildWindowsAMD64Syso writes a valid x86-64 COFF .rsrc object file containing
// RT_ICON (IDs 1..N) and RT_GROUP_ICON (ID 1) for native Windows .exe embedding.
func buildWindowsAMD64Syso(frames []icoFrame) []byte {
	const (
		rtIcon      = 3
		rtGroupIcon = 14
		langENUS    = 0x0409
		subDirFlag  = 0x80000000
	)

	// Build RT_GROUP_ICON payload (NEWHEADER + N * GRPICONDIRENTRY)
	var grp bytes.Buffer
	_ = binary.Write(&grp, binary.LittleEndian, uint16(0))
	_ = binary.Write(&grp, binary.LittleEndian, uint16(1))
	_ = binary.Write(&grp, binary.LittleEndian, uint16(len(frames)))
	for i, f := range frames {
		dim := byte(f.size)
		if f.size >= 256 {
			dim = 0
		}
		grp.WriteByte(dim)
		grp.WriteByte(dim)
		grp.WriteByte(0)
		grp.WriteByte(0)
		_ = binary.Write(&grp, binary.LittleEndian, uint16(1))
		_ = binary.Write(&grp, binary.LittleEndian, uint16(32))
		_ = binary.Write(&grp, binary.LittleEndian, uint32(len(f.data)))
		_ = binary.Write(&grp, binary.LittleEndian, uint16(i+1))
	}
	groupBytes := grp.Bytes()

	type resLeaf struct {
		typeID uint32
		nameID uint32
		data   []byte
	}
	leaves := make([]resLeaf, 0, len(frames)+1)
	for i, f := range frames {
		leaves = append(leaves, resLeaf{typeID: rtIcon, nameID: uint32(i + 1), data: f.data})
	}
	leaves = append(leaves, resLeaf{typeID: rtGroupIcon, nameID: 1, data: groupBytes})

	// Layout inside .rsrc section:
	// 1. Root directory (2 entries: RT_ICON=3, RT_GROUP_ICON=14)
	// 2. Type=3 Name directory (N entries: 1..N)
	// 3. Type=14 Name directory (1 entry: 1)
	// 4. N+1 Language directories (each 1 entry: 0x0409)
	// 5. N+1 IMAGE_RESOURCE_DATA_ENTRY structs (each 16 bytes)
	// 6. Raw payloads (each 4-byte aligned)
	dirSize := func(n int) uint32 { return uint32(16 + n*8) }

	rootOff := uint32(0)
	typeIconOff := rootOff + dirSize(2)
	typeGroupOff := typeIconOff + dirSize(len(frames))
	langStartOff := typeGroupOff + dirSize(1)
	dataEntryStartOff := langStartOff + uint32(len(leaves))*dirSize(1)
	payloadStartOff := dataEntryStartOff + uint32(len(leaves))*16

	payloadOffsets := make([]uint32, len(leaves))
	cur := payloadStartOff
	for i, lf := range leaves {
		payloadOffsets[i] = cur
		cur += uint32(len(lf.data))
		cur = (cur + 3) &^ 3
	}
	totalRsrcSize := cur

	var rsrc bytes.Buffer
	writeDirHdr := func(numIDs uint16) {
		_ = binary.Write(&rsrc, binary.LittleEndian, uint32(0)) // Characteristics
		_ = binary.Write(&rsrc, binary.LittleEndian, uint32(0)) // TimeDateStamp
		_ = binary.Write(&rsrc, binary.LittleEndian, uint16(0)) // MajorVersion
		_ = binary.Write(&rsrc, binary.LittleEndian, uint16(0)) // MinorVersion
		_ = binary.Write(&rsrc, binary.LittleEndian, uint16(0)) // NumberOfNamedEntries
		_ = binary.Write(&rsrc, binary.LittleEndian, numIDs)    // NumberOfIdEntries
	}
	writeDirEnt := func(id, off uint32) {
		_ = binary.Write(&rsrc, binary.LittleEndian, id)
		_ = binary.Write(&rsrc, binary.LittleEndian, off)
	}

	// 1. Root
	writeDirHdr(2)
	writeDirEnt(rtIcon, typeIconOff|subDirFlag)
	writeDirEnt(rtGroupIcon, typeGroupOff|subDirFlag)

	// 2. RT_ICON names
	writeDirHdr(uint16(len(frames)))
	for i := range frames {
		writeDirEnt(uint32(i+1), (langStartOff+uint32(i)*dirSize(1))|subDirFlag)
	}

	// 3. RT_GROUP_ICON name
	writeDirHdr(1)
	writeDirEnt(1, (langStartOff+uint32(len(frames))*dirSize(1))|subDirFlag)

	// 4. Language dirs
	for i := range leaves {
		writeDirHdr(1)
		writeDirEnt(langENUS, dataEntryStartOff+uint32(i)*16)
	}

	// 5. Data entries + collect IMAGE_REL_AMD64_ADDR32NB relocations
	relocs := make([]uint32, 0, len(leaves))
	for i, lf := range leaves {
		relocs = append(relocs, uint32(rsrc.Len()))
		_ = binary.Write(&rsrc, binary.LittleEndian, payloadOffsets[i])
		_ = binary.Write(&rsrc, binary.LittleEndian, uint32(len(lf.data)))
		_ = binary.Write(&rsrc, binary.LittleEndian, uint32(0))
		_ = binary.Write(&rsrc, binary.LittleEndian, uint32(0))
	}

	// 6. Raw payloads (4-byte padded)
	for _, lf := range leaves {
		rsrc.Write(lf.data)
		for rsrc.Len()%4 != 0 {
			rsrc.WriteByte(0)
		}
	}
	if uint32(rsrc.Len()) != totalRsrcSize {
		panic(fmt.Sprintf("rsrc size mismatch: got %d want %d", rsrc.Len(), totalRsrcSize))
	}
	rsrcBytes := rsrc.Bytes()

	// Assemble COFF object file (AMD64)
	const (
		coffHdrSize    = 20
		secHdrSize     = 40
		relocEntrySize = 10
	)
	rawDataPtr := uint32(coffHdrSize + secHdrSize)
	relocPtr := rawDataPtr + uint32(len(rsrcBytes))
	symTabPtr := relocPtr + uint32(len(relocs))*relocEntrySize

	var obj bytes.Buffer
	// COFF Header
	_ = binary.Write(&obj, binary.LittleEndian, uint16(0x8664)) // Machine: AMD64
	_ = binary.Write(&obj, binary.LittleEndian, uint16(1))      // NumberOfSections
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0))      // TimeDateStamp
	_ = binary.Write(&obj, binary.LittleEndian, symTabPtr)      // PointerToSymbolTable
	_ = binary.Write(&obj, binary.LittleEndian, uint32(1))      // NumberOfSymbols
	_ = binary.Write(&obj, binary.LittleEndian, uint16(0))      // SizeOfOptionalHeader
	_ = binary.Write(&obj, binary.LittleEndian, uint16(0))      // Characteristics

	// Section Header (.rsrc)
	secName := [8]byte{'.', 'r', 's', 'r', 'c', 0, 0, 0}
	obj.Write(secName[:])
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0))          // VirtualSize
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0))          // VirtualAddress
	_ = binary.Write(&obj, binary.LittleEndian, uint32(len(rsrcBytes)))
	_ = binary.Write(&obj, binary.LittleEndian, rawDataPtr)
	_ = binary.Write(&obj, binary.LittleEndian, relocPtr)
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0)) // PointerToLinenumbers
	_ = binary.Write(&obj, binary.LittleEndian, uint16(len(relocs)))
	_ = binary.Write(&obj, binary.LittleEndian, uint16(0))          // NumberOfLinenumbers
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0x40000040)) // INITIALIZED_DATA | MEM_READ

	// Section Data
	obj.Write(rsrcBytes)

	// Relocations (IMAGE_REL_AMD64_ADDR32NB = 0x0003)
	for _, va := range relocs {
		_ = binary.Write(&obj, binary.LittleEndian, va)
		_ = binary.Write(&obj, binary.LittleEndian, uint32(0)) // SymbolTableIndex (.rsrc)
		_ = binary.Write(&obj, binary.LittleEndian, uint16(3)) // IMAGE_REL_AMD64_ADDR32NB
	}

	// Symbol Table (1 entry: .rsrc static section symbol)
	obj.Write(secName[:])
	_ = binary.Write(&obj, binary.LittleEndian, uint32(0)) // Value
	_ = binary.Write(&obj, binary.LittleEndian, int16(1))  // SectionNumber (1-based)
	_ = binary.Write(&obj, binary.LittleEndian, uint16(0)) // Type
	obj.WriteByte(3)                                       // IMAGE_SYM_CLASS_STATIC
	obj.WriteByte(0)                                       // NumberOfAuxSymbols

	// String Table (4 bytes minimum length)
	_ = binary.Write(&obj, binary.LittleEndian, uint32(4))

	return obj.Bytes()
}

func savePNG(path string, img image.Image) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	f, err := os.Create(path)
	if err != nil {
		return err
	}
	defer f.Close()
	return png.Encode(f, img)
}

func blit(dst *image.NRGBA, src *image.NRGBA, ox, oy int) {
	b := src.Bounds()
	for y := 0; y < b.Dy(); y++ {
		for x := 0; x < b.Dx(); x++ {
			sc := src.NRGBAAt(x, y)
			if sc.A == 0 {
				continue
			}
			dc := dst.NRGBAAt(ox+x, oy+y)
			out := over(
				rgbaF{float64(dc.R) / 255, float64(dc.G) / 255, float64(dc.B) / 255, float64(dc.A) / 255},
				rgbaF{float64(sc.R) / 255, float64(sc.G) / 255, float64(sc.B) / 255, float64(sc.A) / 255},
			)
			dst.SetNRGBA(ox+x, oy+y, color.NRGBA{
				R: uint8(math.Round(out.r * 255)),
				G: uint8(math.Round(out.g * 255)),
				B: uint8(math.Round(out.b * 255)),
				A: uint8(math.Round(out.a * 255)),
			})
		}
	}
}

func buildPreviewSheet(outPath string) error {
	const W, H = 960, 520
	sheet := image.NewNRGBA(image.Rect(0, 0, W, H))
	// Top half dark Win11/Android dark background (#14151B), bottom half light background (#F3F2EE)
	for y := 0; y < H; y++ {
		var c color.NRGBA
		if y < H/2 {
			c = color.NRGBA{0x14, 0x15, 0x1B, 0xFF}
		} else {
			c = color.NRGBA{0xF3, 0xF2, 0xEE, 0xFF}
		}
		for x := 0; x < W; x++ {
			sheet.SetNRGBA(x, y, c)
		}
	}

	sq192 := renderIcon(192, modeSquareTile)
	circ192 := renderIcon(192, modeCircleTile)
	mono128 := renderIcon(128, modeMonoPreview)
	sizes := []int{64, 48, 32, 24, 16}

	for row, baseY := range []int{34, H/2 + 34} {
		blit(sheet, sq192, 36, baseY)
		blit(sheet, circ192, 260, baseY)
		if row == 1 {
			blit(sheet, mono128, 492, baseY+32)
		} else {
			full128 := renderIcon(128, modeFullBleed)
			blit(sheet, full128, 492, baseY+32)
		}
		curX := 656
		for _, sz := range sizes {
			im := renderIcon(sz, modeSquareTile)
			blit(sheet, im, curX, baseY+96-sz/2)
			curX += sz + 18
		}
	}
	return savePNG(outPath, sheet)
}

func main() {
	previewPath := flag.String("preview", "", "optional path to write visual QA preview sheet")
	flag.Parse()

	// 1. Render PC multi-resolution ICO frames + master 512px PNG
	icoSizes := []int{16, 24, 32, 48, 64, 128, 256}
	frames := make([]icoFrame, 0, len(icoSizes))
	for _, sz := range icoSizes {
		im := renderIcon(sz, modeSquareTile)
		frames = append(frames, encodeICOFrame(im))
	}
	icoBytes := buildICO(frames)
	sysoBytes := buildWindowsAMD64Syso(frames)

	if err := os.MkdirAll("assets/icon", 0o755); err != nil {
		panic(err)
	}
	if err := savePNG("assets/icon/app_icon_512.png", renderIcon(512, modeSquareTile)); err != nil {
		panic(err)
	}
	if err := os.WriteFile("assets/icon/app_icon.ico", icoBytes, 0o644); err != nil {
		panic(err)
	}
	if err := os.WriteFile("web/static/favicon.ico", icoBytes, 0o644); err != nil {
		panic(err)
	}
	if err := os.WriteFile("rsrc_windows_amd64.syso", sysoBytes, 0o644); err != nil {
		panic(err)
	}

	// 2. Render Android mipmap PNGs (fallback & APK inspector icons across all 5 densities)
	androidDensities := map[string]int{
		"mipmap-mdpi":    48,
		"mipmap-hdpi":    72,
		"mipmap-xhdpi":   96,
		"mipmap-xxhdpi":  144,
		"mipmap-xxxhdpi": 192,
	}
	for dir, sz := range androidDensities {
		base := filepath.Join("android", "app", "src", "main", "res", dir)
		if err := savePNG(filepath.Join(base, "ic_launcher.png"), renderIcon(sz, modeSquareTile)); err != nil {
			panic(err)
		}
		if err := savePNG(filepath.Join(base, "ic_launcher_round.png"), renderIcon(sz, modeCircleTile)); err != nil {
			panic(err)
		}
	}

	if *previewPath != "" {
		if err := buildPreviewSheet(*previewPath); err != nil {
			panic(err)
		}
	}

	fmt.Printf("Generated ICO (%d bytes), SYSO (%d bytes), 512px PNG, favicon.ico, and Android mipmaps.\n", len(icoBytes), len(sysoBytes))
}
