package sndh

import (
	"bytes"
	"fmt"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"unicode/utf16"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Layout returns the record of BINARIES.md 6: it reads a file that this
// repository writes, and reports each part as a line of JSON.
//
// It uses only the file, as someone does who implements the document. If two
// of these records differ, the document was therefore read in two ways. A
// read after the end of the file is the error of tools.md 9.7.
func Layout(file []byte) (string, error) {
	record := ""
	past := fmt.Errorf("the record runs past the file's %d bytes", len(file))
	err := Inside(past, func() (err error) {
		record, err = layoutOf(file)
		return err
	})
	if err != nil {
		return "", err
	}
	return record, nil
}

// Inside returns the error of read. If read uses an offset after the end of a
// slice, it returns past instead.
func Inside(past error, read func() error) (err error) {
	defer func() {
		if r := recover(); r != nil {
			wrong, ok := r.(runtime.Error)
			if !ok || !(strings.Contains(wrong.Error(), "index out of range") ||
				strings.Contains(wrong.Error(), "slice bounds out of range")) {
				panic(r)
			}
			err = past
		}
	}()
	return read()
}

// inside tests that these parts of an SNDH file end in it: the subtune table,
// the first 24 bytes of each bound tune, its image with the header of its
// table, and the workspace, the last part of the file (BINARIES.md 2.6, 3.1).
// core is where the core begins. The offsets do not have a sign, except that
// of an image.
//
// It reads the last byte of each part. If that byte is after the end of the
// file, the read is the error of Inside.
func inside(file []byte, core int) {
	part := func(at, bytes int) int {
		// This is an index, because a slice up to the capacity of the array
		// is not an error.
		_ = file[at+bytes-1]
		return at
	}
	table := part(core+ymxr.GetLong(file, core+coreTableAt), 2)
	subtunes := ymxr.GetWord(file, table)
	part(table, 2+4*subtunes)
	state := 0
	for i := range subtunes {
		tune := part(core+ymxr.GetLong(file, table+2+4*i), BoundIndexAt)
		image := part(tune+signedLong(file, tune+ImageAt), 1)
		part(image+ymxr.GetLong(file, tune+BoundTableAt), dtx.HeaderLength)
		state = max(state, ymxr.GetLong(file, tune+StateAt))
	}
	part(core+ymxr.GetLong(file, core+coreWorkAt),
		ymxr.Align(ymxr.GetWord(file, core+CoreFixedAt)+state)+WorkRounding)
}

func layoutOf(file []byte) (string, error) {
	kind, err := kindOf(file)
	if err != nil {
		return "", err
	}
	var out bytes.Buffer
	fmt.Fprintf(&out, "{\"kind\":\"%s\",\"bytes\":%d}\n", kind, len(file))
	switch kind {
	case "multi":
		err = layoutMulti(&out, file)
	case "bound":
		layoutBound(&out, file)
	case "hosttune":
		layoutHostTune(&out, file)
	case "bank":
		layoutBank(&out, file)
	case "hostplayer":
		layoutHostPlayer(&out, file)
	case "program":
		err = layoutProgram(&out, file)
	default:
		err = layoutSndh(&out, file, 0, len(file))
	}
	return out.String(), err
}

// kindOf returns the kind of a file (6.1) from its first bytes. It tests the
// seven kinds in the order of that clause.
func kindOf(file []byte) (string, error) {
	if ascii(file, 0, 4) == "YMXM" {
		return "multi", nil
	}
	if ascii(file, 0, 4) == "YMXB" {
		return "bound", nil
	}
	if ascii(file, 0, 4) == string(hostTuneMagic) {
		return "hosttune", nil
	}
	if ascii(file, 0, 4) == string(bankMagic) {
		return "bank", nil
	}
	if len(file) >= 2 && ymxr.GetWord(file, 0) == PrgMagic {
		return "program", nil
	}
	if ascii(file, 12, 4) == "YMXH" {
		return "hostplayer", nil
	}
	if ascii(file, 12, 4) == "SNDH" {
		return "sndh", nil
	}
	return "", fmt.Errorf("not a file BINARIES.md defines: no YMXM, YMXB, YMXT, YMXI, $601A," +
		" YMXH or SNDH")
}

// layoutMulti reports a tune set (6.2): the header, and then a line for each
// tune.
func layoutMulti(out *bytes.Buffer, file []byte) error {
	read, err := ymxr.ReadMulti(file)
	if err != nil {
		return err
	}
	fmt.Fprintf(out, "{\"part\":\"header\",\"version\":%d,\"tunes\":%d}\n",
		ymxr.GetWord(file, 4), len(read.Names))
	for i, name := range read.Names {
		fmt.Fprintf(out, "{\"part\":\"tune\",\"number\":%d,\"at\":%d,\"bytes\":%d,"+
			"\"name\":%s}\n", i+1, ymxr.GetLong(file, 8+8*i),
			ymxr.GetLong(file, 12+8*i), jsonText(name))
	}
	return nil
}

// layoutBound reports a bound tune (6.3): the header, the claim list, the cut
// index and the pitch block if the tune has them, the sources, the image, and
// the transformation block if the tune has mappings.
func layoutBound(out *bytes.Buffer, file []byte) {
	fmt.Fprintf(out, "{\"part\":\"header\"%s}\n", boundFields(file, 0))
	layoutClaims(out, file, 0)
	layoutCuts(out, file, 0)
	layoutPitch(out, file, 0)
	layoutSources(out, file, 0)
	block := 0
	if ymxr.GetWord(file, 4) >= ymxr.Version {
		block = signedLong(file, BoundTransformationsAt)
	}
	if image := signedLong(file, 16); image > 0 {
		// The image ends at the transformation block if the long at 24 is
		// set, and otherwise at the end of the file.
		ends := len(file)
		if block > 0 {
			ends = block
		}
		fmt.Fprintf(out, "{\"part\":\"image\",\"at\":%d,\"bytes\":%d}\n",
			image, ends-image)
	}
	if block > 0 {
		fmt.Fprintf(out, "{\"part\":\"transformations\",\"at\":%d,\"count\":%d,"+
			"\"bytes\":%d}\n", block, ymxr.GetWord(file, block), len(file)-block)
	}
}

// layoutProgram reports a program (6.5): the PRG header, the stub, where the
// SNDH file begins, and the lines of that file. The SNDH file ends at 28 plus
// the long at 2, where the relocation table begins.
func layoutProgram(out *bytes.Buffer, file []byte) error {
	at := 28
	// Find the first SNDH at an even offset. If the file is cut off before
	// it, the search stops at the end, and the read of the tags below then
	// fails (tools.md 9.7).
	for at+16 <= len(file) && ascii(file, at+12, 4) != "SNDH" {
		at += 2
	}
	fmt.Fprintf(out, "{\"part\":\"prg\",\"text\":%d}\n", ymxr.GetLong(file, 2))
	version := ymxr.GetWord(file, 28+8)
	fmt.Fprintf(out, "{\"part\":\"stub\",\"at\":28,\"bytes\":%d,\"version\":%d,"+
		"\"subtunes\":%d,\"flags\":%d,\"rate\":%d,\"rows\":%d,\"core\":%d",
		at-28, version, ymxr.GetWord(file, 28+10),
		ymxr.GetWord(file, 28+12), ymxr.GetWord(file, 28+14),
		ymxr.GetLong(file, 28+16), at+ymxr.GetLong(file, 28+20))
	if version >= 2 {
		// the timer that the stub starts (4.10), for which a program of an
		// older version does not have a field
		fmt.Fprintf(out, ",\"prescaler\":%d,\"count\":%d,\"ticks\":%d",
			ymxr.GetWord(file, 28+stubPrescalerAt), ymxr.GetWord(file, 28+stubCountAt),
			ymxr.GetWord(file, 28+stubTicksAt))
	}
	if version >= clocksVersion && ymxr.GetWord(file, 28+StubFlagsAt)&FlagClocks != 0 {
		layoutClocks(out, file)
	}
	out.WriteString("}\n")
	fmt.Fprintf(out, "{\"part\":\"sndh\",\"at\":%d}\n", at)
	ends := 28 + ymxr.GetLong(file, 2)
	if zeros := ymxr.GetLong(file, 28+StubZerosAt); version >= stubVersion && ends <= len(file) &&
		zeros > 0 && zeros <= mostZeros {
		// the SNDH file with the zero bytes that the BSS has (4.4)
		file = append(file[:ends:ends], make([]byte, zeros)...)
		ends += zeros
	}
	return layoutSndh(out, file, at, ends)
}

// A program has clocks from version 7 of the descriptor. mostZeros is the
// largest number of zero bytes for which the layout is that of the whole SNDH
// file, 4 MB, the memory of the machine.
const (
	clocksVersion = 7
	mostZeros     = 4 << 20
)

// layoutClocks reports the clock of each subtune, at the start of the data of
// a program (4.15).
func layoutClocks(out *bytes.Buffer, file []byte) {
	data := 28 + ymxr.GetLong(file, 2)
	for i := 0; i < ymxr.GetWord(file, 28+stubSubtunesAt); i++ {
		before := ","
		if i == 0 {
			before = ",\"clocks\":["
		}
		at := data + ClockBytes*i
		fmt.Fprintf(out, "%s{\"rate\":%d,\"flags\":%d,\"prescaler\":%d,\"count\":%d,"+
			"\"ticks\":%d,\"frame\":%d}", before, ymxr.GetWord(file, at),
			ymxr.GetWord(file, at+2), ymxr.GetWord(file, at+4), ymxr.GetWord(file, at+6),
			ymxr.GetWord(file, at+8), ymxr.GetLong(file, at+10))
	}
	out.WriteString("]")
}

// layoutSndh reports an SNDH file (6.4): the three entries, the tags, the
// core, the front, the page area and the room if it has them, the subtune
// table, the subtunes with their claims, cuts, pitch block and sources, the
// tables of shared sources, the images, and the workspace.
//
// The SNDH file runs from from to ends, and every offset counts from its
// first byte. A tag block that fails the check of 4.5 is an error, and one
// that is cut off is read to the end of the file (tools.md 9.7).
func layoutSndh(out *bytes.Buffer, file []byte, from, ends int) error {
	if from+16 <= len(file) {
		if _, err := ReadTags(file[from:]); err != nil && err != errNoEnd {
			return err
		}
	}
	layoutEntries(out, file, from)
	hdns := layoutTags(out, file, from)
	core := CoreAt(file, even(hdns+4))
	inside(file[:min(ends, len(file))], core)
	table := core + ymxr.GetLong(file, core+28)
	work := core + ymxr.GetLong(file, core+32)
	pages := layoutCore(out, file, core, work)
	// the front of a set, and its room (BINARIES.md 3.5)
	words := 0
	if behind := InnerCore(file, core); behind != core {
		words = frontWords
		fmt.Fprintf(out, "{\"part\":\"front\",\"at\":%d,\"bytes\":%d}\n", core, behind-core)
	}
	room, roomBytes := RoomOf(file, core)
	if pages != 0 {
		upto := table
		if room != 0 {
			upto = room
		}
		fmt.Fprintf(out, "{\"part\":\"pages\",\"at\":%d,\"bytes\":%d}\n", core+pages,
			upto-core-pages)
	}
	if room != 0 {
		fmt.Fprintf(out, "{\"part\":\"room\",\"at\":%d,\"bytes\":%d}\n", room, roomBytes)
	}
	n := ymxr.GetWord(file, table)
	tunes := make([]int, n)
	for i := 0; i < n; i++ {
		tunes[i] = core + ymxr.GetLong(file, table+2+4*i)
	}
	fmt.Fprintf(out, "{\"part\":\"subtunes\",\"at\":%d,\"tunes\":[", table)
	for i, at := range tunes {
		if i > 0 {
			out.WriteString(",")
		}
		fmt.Fprintf(out, "%d", at)
	}
	out.WriteString("]}\n")
	var images []int
	for _, at := range tunes {
		image := at + signedLong(file, at+16)
		if !has(images, image) {
			images = append(images, image)
		}
	}
	sort.Ints(images)
	// A subtune ends where the next one begins, and the last at the shared
	// sources or the first image. The sources are shared if a subtune before
	// the last has one that lies after the next subtune.
	placed := append([]int(nil), tunes...)
	sort.Ints(placed)
	after := func(at int) int {
		if k := sort.SearchInts(placed, at+1); k < n {
			return placed[k]
		}
		return 0
	}
	first, shared := images[0], false
	for _, at := range tunes {
		index := at + BoundIndex(ymxr.GetWord(file, at+4))
		for j := 0; j < int(file[at+9]); j++ {
			source := at + (ymxr.GetLong(file, index+4*j) &^ ymxr.Counted)
			first = min(first, source)
			shared = shared || after(at) > 0 && source >= after(at)
		}
	}
	poolAt := images[0]
	if shared {
		poolAt = first
	}
	for i, at := range tunes {
		upto := poolAt
		if next := after(at); next > 0 {
			upto = next - words
		}
		fmt.Fprintf(out, "{\"part\":\"tune\",\"number\":%d,\"at\":%d,\"bytes\":%d%s}\n",
			i+1, at, upto-at, boundFields(file, at))
		layoutClaims(out, file, at)
		layoutCuts(out, file, at)
		layoutPitch(out, file, at)
		layoutSources(out, file, at)
	}
	if poolAt < images[0] {
		fmt.Fprintf(out, "{\"part\":\"sourcepool\",\"at\":%d,\"bytes\":%d}\n",
			poolAt, images[0]-poolAt)
	}
	for i, at := range images {
		fmt.Fprintf(out, "{\"part\":\"image\",\"number\":%d,\"at\":%d}\n", i+1, at)
	}
	fmt.Fprintf(out, "{\"part\":\"workspace\",\"at\":%d,\"bytes\":%d}\n", work, ends-work)
	return nil
}

// layoutEntries reports where the three branches at from go to.
func layoutEntries(out *bytes.Buffer, file []byte, from int) {
	out.WriteString("{\"part\":\"entry\",\"to\":[")
	for i := 0; i < 3; i++ {
		if i > 0 {
			out.WriteString(",")
		}
		fmt.Fprintf(out, "%d", from+4*i+2+int(int16(ymxr.GetWord(file, from+4*i+2))))
	}
	out.WriteString("]}\n")
}

// layoutCore reports the descriptor of the core at core (2.2), and returns
// the offset of its page area from the start of the core, or 0. work is where
// the workspace is, and -1 leaves it out of the line.
func layoutCore(out *bytes.Buffer, file []byte, core, work int) int {
	fmt.Fprintf(out, "{\"part\":\"core\",\"at\":%d,\"version\":%d,\"binds\":%d,"+
		"\"fixed\":%d,\"flags\":%d,\"state\":%d,\"subtunetable\":%d",
		core, ymxr.GetWord(file, core+16), ymxr.GetWord(file, core+18),
		ymxr.GetWord(file, core+20), ymxr.GetWord(file, core+22),
		core+ymxr.GetWord(file, core+24), core+signedLong(file, core+28))
	if work >= 0 {
		fmt.Fprintf(out, ",\"work\":%d", work)
	}
	// with the lookup, the offset of the page area is at 36 (BINARIES.md 2.2)
	pages := 0
	if ymxr.GetWord(file, core+22)&coreMap != 0 {
		pages = ymxr.GetLong(file, core+CorePagesAt)
		at := 0
		if pages != 0 {
			at = core + pages
		}
		fmt.Fprintf(out, ",\"pages\":%d", at)
	}
	out.WriteString("}\n")
	return pages
}

// layoutTags reports the tags (3.2), a line for each from 16 to HDNS, and
// returns where HDNS is.
func layoutTags(out *bytes.Buffer, file []byte, from int) int {
	at := from + 16
	subtunes := 0
	for {
		if file[at] == 0 {
			at++
			continue
		}
		name := ascii(file, at, 4)
		switch {
		case name == "HDNS":
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"HDNS\",\"at\":%d}\n", at)
			return at
		case name[:2] == "##":
			subtunes, _ = strconv.Atoi(name[2:])
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"##\",\"at\":%d,"+
				"\"count\":%d}\n", at, subtunes)
			at += 5
		case name[:2] == ClockTimerC || name[:2] == ClockVBL:
			to := zeroFrom(file, at+2)
			rate := 0
			for i := at + 2; i < to && file[i] >= '0' && file[i] <= '9'; i++ {
				rate = rate*10 + int(file[i]-'0')
			}
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"%s\",\"at\":%d,"+
				"\"rate\":%d}\n", name[:2], at, rate)
			at = to + 1
		case name == "FRMS":
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"FRMS\",\"at\":%d,"+
				"\"frames\":[", at)
			for i := 0; i < subtunes; i++ {
				if i > 0 {
					out.WriteString(",")
				}
				fmt.Fprintf(out, "%d", uint32(ymxr.GetLong(file, at+4+4*i)))
			}
			out.WriteString("]}\n")
			at += 4 + 4*subtunes
		case name == "TIME":
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"TIME\",\"at\":%d,"+
				"\"seconds\":[", at)
			for i := 0; i < subtunes; i++ {
				if i > 0 {
					out.WriteString(",")
				}
				fmt.Fprintf(out, "%d", ymxr.GetWord(file, at+4+2*i))
			}
			out.WriteString("]}\n")
			at += 4 + 2*subtunes
		case name == "!#SN":
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"!#SN\",\"at\":%d,"+
				"\"names\":[", at)
			named := at + 4 + 2*subtunes
			for i := 0; i < subtunes; i++ {
				if i > 0 {
					out.WriteString(",")
				}
				to := zeroFrom(file, named)
				out.WriteString(jsonText(ymxr.Text(file[named:to])))
				named = to + 1
			}
			out.WriteString("]}\n")
			at = named
		default:
			to := zeroFrom(file, at+4)
			fmt.Fprintf(out, "{\"part\":\"tag\",\"name\":\"%s\",\"at\":%d,"+
				"\"text\":%s}\n", name, at, jsonText(ymxr.Text(file[at+4:to])))
			at = to + 1
		}
	}
}

// layoutSources reports the sources of the bound tune at at, in the order of
// the index. The index is at 24, or at 28 in version 10, at 32 in version 11,
// at 36 in version 12 or at 40 in version 13. Bit 31 of an entry marks a
// counted source, and is not part of the offset.
func layoutSources(out *bytes.Buffer, file []byte, at int) {
	index := at + BoundIndex(ymxr.GetWord(file, at+4))
	for i := 0; i < int(file[at+9]); i++ {
		fmt.Fprintf(out, "{\"part\":\"source\",\"number\":%d,\"at\":%d}\n",
			i+1, at+ymxr.GetLong(file, index+4*i)&^ymxr.Counted)
	}
}

// boundFields reports the fields of the bound tune at at, with where they
// point to: the image, and if the tune has them the transformation block, the
// cut index and the pitch block (BINARIES.md 1.2).
func boundFields(file []byte, at int) string {
	fields := fmt.Sprintf(",\"version\":%d,\"rate\":%d,\"effects\":%d,\"sources\":%d,"+
		"\"stateblock\":%d,\"image\":%d,\"table\":%d",
		ymxr.GetWord(file, at+4), ymxr.GetWord(file, at+6), file[at+8], file[at+9],
		ymxr.GetLong(file, at+12), at+signedLong(file, at+16),
		ymxr.GetLong(file, at+20))
	version := ymxr.GetWord(file, at+4)
	if version == ymxr.Version || version > ymxr.Version && ymxr.HasMapping(int(file[at+8])) {
		fields += fmt.Sprintf(",\"transformations\":%d",
			at+signedLong(file, at+BoundTransformationsAt))
	}
	if hasCutIndex(file, at) {
		fields += fmt.Sprintf(",\"cuts\":%d", at+signedLong(file, at+BoundCutsAt))
	}
	if version >= BoundPitch {
		fields += fmt.Sprintf(",\"pitch\":%d", at+signedLong(file, at+BoundPitchAt))
	}
	return fields
}

// hasCutIndex reports whether the bound tune at at has a cut index: each one
// of version 11, and one of version 12 or 13 with cuts (BINARIES.md 1.2).
func hasCutIndex(file []byte, at int) bool {
	version := ymxr.GetWord(file, at+4)
	return version == ymxr.VersionCut || version >= BoundPitch && ymxr.HasCuts(int(file[at+8]))
}

// layoutClaims reports the claim list of the bound tune at at, if bit 5 of
// byte 10 is set: where it is, which is after the source index, its count N,
// and its size of 4 + 6N bytes (BINARIES.md 1.2).
func layoutClaims(out *bytes.Buffer, file []byte, at int) {
	if file[at+SyncAt]&ClaimMark == 0 {
		return
	}
	claims := at + BoundIndex(ymxr.GetWord(file, at+4)) + 4*int(file[at+9])
	count := ymxr.GetWord(file, claims)
	fmt.Fprintf(out, "{\"part\":\"claims\",\"at\":%d,\"count\":%d,\"bytes\":%d}\n",
		claims, count, ymxr.ClaimHead+ymxr.ClaimEntryBytes*count)
}

// layoutCuts reports the cut index of the bound tune at at, if it has one:
// where it is, its count U, and its size of 2 + 8U bytes.
func layoutCuts(out *bytes.Buffer, file []byte, at int) {
	if !hasCutIndex(file, at) {
		return
	}
	cuts := at + signedLong(file, at+BoundCutsAt)
	count := ymxr.GetWord(file, cuts)
	fmt.Fprintf(out, "{\"part\":\"cuts\",\"at\":%d,\"count\":%d,\"bytes\":%d}\n", cuts,
		count, 2+8*count)
}

// layoutPitch reports the pitch block of the bound tune at at, from version 12
// on: where it is, its number of pairs, and its size, the word at 18 of the
// block (BINARIES.md 1.2).
func layoutPitch(out *bytes.Buffer, file []byte, at int) {
	if ymxr.GetWord(file, at+4) < BoundPitch {
		return
	}
	pitch := at + signedLong(file, at+BoundPitchAt)
	fmt.Fprintf(out, "{\"part\":\"pitch\",\"at\":%d,\"count\":%d,\"bytes\":%d}\n", pitch,
		ymxr.GetWord(file, pitch+16), ymxr.GetWord(file, pitch+PitchSizeAt))
}

// signedLong returns the long at at as a signed number, as BINARIES.md 1.2
// defines the fields at 16 and 24.
func signedLong(b []byte, at int) int {
	return int(int32(uint32(ymxr.GetLong(b, at))))
}

// zeroFrom returns where the next zero byte is, from from on.
func zeroFrom(file []byte, from int) int {
	at := from
	for file[at] != 0 {
		at++
	}
	return at
}

// jsonText returns a JSON string, with its quotes. A quote and a backslash get
// a backslash before them. A character below a space or above $7E is written
// as \uXXXX, and one above $FFFF as the two halves of its surrogate pair
// (BINARIES.md 6.1).
func jsonText(said string) string {
	out := []byte{'"'}
	for _, one := range utf16.Encode([]rune(said)) {
		switch {
		case one == '"' || one == '\\':
			out = append(out, '\\', byte(one))
		case one < ' ' || one > 0x7E:
			out = fmt.Appendf(out, "\\u%04x", one)
		default:
			out = append(out, byte(one))
		}
	}
	return string(append(out, '"'))
}

func ascii(file []byte, at, bytes int) string {
	if at < 0 || at+bytes > len(file) {
		return ""
	}
	return string(file[at : at+bytes])
}

func has(of []int, one int) bool {
	for _, each := range of {
		if each == one {
			return true
		}
	}
	return false
}
