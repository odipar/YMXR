// Package sndh binds a tune file with DTX's reader and puts it behind the
// SNDH core and the program stub (doc/BINARIES.md).
package sndh

import (
	"fmt"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/pack"

	"github.com/odipar/ymxr/go/ymxr"
)

// A tune bound with DTX's reader for playback (doc/BINARIES.md 1).
// Sources precede the reader image; optional transformation tables follow
// it. Frames prepare lookups from those tables; ticks read source rows
// and prepared lookup pages.
//
//	offset  bytes  what it is
//	0       4      YMXB
//	4       2      the version, the tune file's, $0007 to $000A
//	6       2      the frame rate, in Hz
//	8       1      effects used, the tune file's
//	9       1      S, the source count, 0 to 127
//	10      2      bytes 10 and 11 of the tune file, which a player skips
//	12      4      the state block's bytes the image's reader needs
//	16      4      where the image begins, signed
//	20      4      where this tune's table is, from the image's first byte
//	24      4S     versions 7 to 9: the source index, where source 1 to
//	               S's DTX1 table begins
//	24      4      version 10: where the transformation block begins,
//	               signed
//	28      4S     version 10: the source index
//	        ..     the DTX1 tables, each on a long
//	        ..     the image, on a long, in a bound tune written alone
//	        ..     version 10: the transformation block, on a long, in a
//	               bound tune written alone: the tune file's transformation
//	               index and transformations, byte for byte, then the list
//	               of the pages the tune maps through (Pages)
//
// Every offset counts from the first byte.

// BoundMagic is the four bytes a bound tune opens with.
var BoundMagic = []byte{'Y', 'M', 'X', 'B'}

// Bound field offsets: BoundIndexAt is the source index in versions 7
// to 9; versions 10 and 11 replace that position with
// BoundTransformationsAt, the transformation-block pointer, and version
// 11 the next with BoundCutsAt, the cut-index pointer.
const (
	StateAt                = 12
	ImageAt                = 16
	BoundTableAt           = 20
	BoundIndexAt           = 24
	BoundTransformationsAt = 24
	BoundCutsAt            = 28
)

// SyncAt is the byte of the bound tune whose bit 7, SyncMark, marks a tune
// that syncs a voice, a tune file of version 13, 14 or 15, or of version 16
// with bit 15 of its word at 10 set, and bit 6, LengthMark, a table with
// the sync length columns, a tune file of version 15, or of version 16 with
// bit 14 of that word set: byte 10, the high byte of the name's offset,
// whose bit 5 is 0 in a tune file, and bits 7 and 6 in versions 7 to 15,
// the name being within 8,192 bytes of the start (BINARIES.md 1.1, 1.2).
const (
	SyncAt     = 10
	SyncMark   = 0x80
	LengthMark = 0x40
)

// ClaimMark is bit 5 of byte 10: the claim list follows the source index
// (BINARIES.md 1.2; SPEC.md 3.6).
const ClaimMark = 0x20

// BarMark is bit 4 of byte 10: the table has the bar column, the last
// (SPEC.md 3.3.5), the name being within 4,096 bytes of the start.
const BarMark = 0x10

// claimBytes is the bytes of the claim list of a bound tune at at, the end
// of its source index, and 0 where bit 5 of byte 10 is clear (BINARIES.md
// 1.2).
func claimBytes(bound []byte, at int) int {
	if bound[SyncAt]&ClaimMark == 0 {
		return 0
	}
	return ymxr.ClaimHead + ymxr.ClaimEntryBytes*ymxr.GetWord(bound, at)
}

// BoundIndex returns the source-index offset: 24 in versions 7 to 9; 28
// in version 10, after the transformation-block pointer; 32 in version 11,
// after the cut-index pointer.
func BoundIndex(version int) int {
	switch version {
	case ymxr.VersionCut:
		return BoundCutsAt + 4
	case ymxr.Version:
		return BoundTransformationsAt + 4
	}
	return BoundIndexAt
}

// The image's format block, and where the state block's bytes and the
// first table are in it (DTX, abi.md 1).
const (
	FormatAt      = 16
	FormatStateAt = 4
	FormatTableAt = 8
)

// Set contains shared images and bound tunes in input order. Tunes with
// the same image parameters share reader code (DTX abi.md 1). Each
// bound tune omits its image and transformation block; ImageAt and
// BoundTransformationsAt are 0 until the caller places and patches
// them.
type Set struct {
	Images []([]byte)
	Shapes []string
	Tunes  [][]byte

	// Image is which image each tune's table is in, and Table where it
	// is in that image.
	Image []int
	Table []int

	// Periods is each tune's period, which the front of the core writes
	// into the reader, in a set of OneReader and nil in another.
	Periods []int

	// Blocks contains each tune's transformation block, nil below version
	// 10.
	Blocks [][]byte

	sources sourcePool
}

// sourcePool is the shared source tables: each distinct table, which of
// them each source of each tune is, and the bytes of all, each on a long.
type sourcePool struct {
	tables [][]byte
	tune   [][]int
	bytes  int
}

// of is the shared table of each source of tune i, and none where the set
// shares none.
func (pool sourcePool) of(i int) []int {
	if pool.bytes == 0 {
		return nil
	}
	return pool.tune[i]
}

// TuneBytes is the number of bytes placed for tune i before any shared
// source tables.
func (set Set) TuneBytes(i int) int {
	tune := set.Tunes[i]
	if set.sources.bytes == 0 {
		return len(tune)
	}
	// with the sources pooled a subtune keeps its header, its index and the
	// claim list and, in version 11, the cut index after the index
	// (BINARIES.md 1.3)
	if ymxr.GetWord(tune, 4) == ymxr.VersionCut {
		cuts := ymxr.GetLong(tune, BoundCutsAt)
		return cuts + 2 + 8*ymxr.GetWord(tune, cuts)
	}
	index := BoundIndex(ymxr.GetWord(tune, 4)) + 4*len(set.sources.tune[i])
	return index + claimBytes(tune, index)
}

// SharedSourceBytes is the size of the shared source tables, including
// padding between tables.
func (set Set) SharedSourceBytes() int {
	return set.sources.bytes
}

// poolSources places whole DTX1 tables in first-use order when at least
// two tunes share a table. The counted bit belongs to the index entry.
func poolSources(tunes [][]byte) sourcePool {
	if len(tunes) < 2 {
		return sourcePool{}
	}
	type location struct {
		tune, table int
	}
	seen := make(map[string]location)
	pool := sourcePool{tune: make([][]int, len(tunes))}
	shared := false
	for i, tune := range tunes {
		index := BoundIndex(ymxr.GetWord(tune, 4))
		count := int(tune[ymxr.CountAt])
		pool.tune[i] = make([]int, count)
		for j := 0; j < count; j++ {
			at := ymxr.GetLong(tune, index+4*j) &^ ymxr.Counted
			end := len(tune)
			if j+1 < count {
				end = ymxr.GetLong(tune, index+4*(j+1)) &^ ymxr.Counted
			}
			table := tune[at:end]
			where, found := seen[string(table)]
			if !found {
				where = location{tune: i, table: len(pool.tables)}
				seen[string(table)] = where
				pool.tables = append(pool.tables, table)
				pool.bytes += ymxr.Align(len(table))
			}
			shared = shared || where.tune != i
			pool.tune[i][j] = where.table
		}
	}
	if !shared {
		return sourcePool{}
	}
	return pool
}

// readable is the tune file read, as every binder reads it.
func readable(tuneFile []byte) (ymxr.File, error) {
	return ymxr.Read(tuneFile)
}

// BoundVersion is the version a bound tune of the tune file records, the layout of
// its header and index (BINARIES.md 1.2): the tune file's, and for a tune
// file of version 12 to 15 the version of its columns, 11 where it cuts a
// source, 10 where it maps a value and cuts none, and 9 otherwise. Bit 7 of
// its effects byte marks copy from frame, which the index leaves out: copy
// from frame is source S, the tables plus 1 (SPEC.md 3.1.7). Bits 7 and 6
// of byte 10 mark a tune file of versions 13 to 15 and of version 15
// (SyncAt).
func BoundVersion(tune ymxr.File) int {
	switch {
	case tune.Version < ymxr.VersionCopy:
		return tune.Version
	case ymxr.HasCuts(tune.Effects):
		return ymxr.VersionCut
	case ymxr.HasMapping(tune.Effects):
		return ymxr.Version
	}
	return ymxr.Unmapped
}

// Bind is the set of tunes bound with as few images as the figures allow.
func Bind(tuneFiles [][]byte) (Set, error) {
	lists := make([]ymxr.Claims, len(tuneFiles))
	for i, file := range tuneFiles {
		read, err := readable(file)
		if err != nil {
			return Set{}, err
		}
		lists[i] = read.Claims
	}
	return BindClaims(tuneFiles, lists)
}

// BindClaims is the set of tunes bound with as few images as the figures
// allow, each tune with the claim list of lists at its place, the list a
// tool fills in (doc/claims.md 4.3).
func BindClaims(tuneFiles [][]byte, lists []ymxr.Claims) (Set, error) {
	// A tune joins the first group whose image would carry its table: the
	// packager reads a table that does not fit, so the key names what it
	// reads it against.
	var groups [][]int
	var keys []string
	image := make([]int, len(tuneFiles))
	table := make([]int, len(tuneFiles))
	for i, file := range tuneFiles {
		read, err := readable(file)
		if err != nil {
			return Set{}, err
		}
		key, err := shape(read.Packed)
		if err != nil {
			return Set{}, err
		}
		at := -1
		for k, one := range keys {
			if one == key {
				at = k
				break
			}
		}
		if at < 0 {
			at = len(keys)
			keys = append(keys, key)
			groups = append(groups, nil)
		}
		groups[at] = append(groups[at], i)
		image[i] = at
	}
	var images [][]byte
	for _, group := range groups {
		var tables [][]byte
		for _, i := range group {
			read, err := ymxr.Read(tuneFiles[i])
			if err != nil {
				return Set{}, err
			}
			tables = append(tables, read.Packed)
		}
		made, at, err := pack.Images(tables)
		if err != nil {
			return Set{}, err
		}
		images = append(images, made)
		for j, i := range group {
			table[i] = at[j]
		}
	}
	var tunes [][]byte
	blocks := make([][]byte, len(tuneFiles))
	for i, file := range tuneFiles {
		built, err := build(file, nil, table[i],
			ymxr.GetLong(images[image[i]], FormatAt+FormatStateAt), lists[i])
		if err != nil {
			return Set{}, err
		}
		tunes = append(tunes, built)
		blocks[i] = Block(file)
	}
	return Set{Images: images, Shapes: keys, Tunes: tunes, Image: image, Table: table,
		Blocks: blocks, sources: poolSources(tunes)}, nil
}

// shape is the values an image fixes once, as a key two tables are
// grouped by and as a reader of the report sees it: the variant, the width,
// the unit, and the column count of a table of 34 (DTX abi.md 1). Under
// DTX3 to DTX6 each table defines its ring, under DTX5 and DTX6 its D, and
// the image has the copy code where a table of it has copies, so none of
// the three separates two tables. The period follows C at the writer's unit, so
// tables of 30, 34 and 38 columns go into separate images, and the key of a
// table of 30 is the key of version 9.
func shape(packed []byte) (string, error) {
	header, err := dtx.ReadHeader(packed)
	if err != nil {
		return "", err
	}
	payload := header.Length()
	columns := ""
	if header.Columns != ymxr.C {
		columns = fmt.Sprintf(", %d columns", header.Columns)
	}
	if multiple := 1 << (int(packed[payload+3]) & dtx.MultipleBits >> 2); multiple > 1 {
		columns += fmt.Sprintf(", period multiple %d", multiple)
	}
	return fmt.Sprintf("DTX%d at unit %d%s, values of %d", header.Variant,
		int(packed[payload+2]), columns, header.Width), nil
}

// Bound binds a tune file: header, recomputed source index, unchanged
// DTX1 tables, packaged DTX3 image and, in version 10, transformation
// block (doc/BINARIES.md 1).
func Bound(tuneFile []byte) ([]byte, error) {
	return BoundFilled(tuneFile, ymxr.NoFill)
}

// BoundFilled is the bound tune of a tune file, with the claim list fill
// writes for its implicit timers (doc/claims.md 4.3).
func BoundFilled(tuneFile []byte, fill ymxr.Fill) ([]byte, error) {
	read, err := readable(tuneFile)
	if err != nil {
		return nil, err
	}
	tune, err := ymxr.Filled(read, fill)
	if err != nil {
		return nil, err
	}
	image, err := pack.Image(tune.Packed)
	if err != nil {
		return nil, err
	}
	return build(tuneFile, image, ymxr.GetLong(image, FormatAt+FormatTableAt),
		ymxr.GetLong(image, FormatAt+FormatStateAt), tune.Claims)
}

// Block is the bound tune's transformation block of a version 10 tune
// file, or nil for versions 7 to 9: the tune file's block, copied
// unchanged, then the list of the pages the tune maps through (Pages,
// BINARIES.md 1.2). The tune file's block begins at the header's long at
// 16 and ends after its index or last entry, whichever is later. Index
// offsets are relative to the block, so relocation preserves them. The
// reader has already checked bounds (SPEC.md 3.4.2).
func Block(tuneFile []byte) []byte {
	if !ymxr.HasMapping(int(tuneFile[ymxr.EffectsAt])) {
		return nil
	}
	at := ymxr.GetLong(tuneFile, ymxr.TransformationsAt)
	count := ymxr.GetWord(tuneFile, at)
	end := at + 2 + 4*count
	for n := 0; n < count; n++ {
		table := at + ymxr.GetLong(tuneFile, at+2+4*n)
		if last := table + 2 + ymxr.GetWord(tuneFile, table); last > end {
			end = last
		}
	}
	block := append([]byte{}, tuneFile[at:end]...)
	if read, err := ymxr.Read(tuneFile); err == nil {
		block = append(block, Pages(read)...)
	}
	return block
}

// Transformations is the transformation blocks of a set laid out from an
// offset on a long (BINARIES.md 3.1): the index of each distinct block, then
// each distinct transformation once, and each block's list right after the
// last transformation the block indexes first, or after a copy of its
// shortest where an earlier block indexes each of its transformations. A
// block's list is then past the furthest end of its index and of each
// transformation it indexes, where init reads it (1.1, 1.5), and a frame
// reads a transformation through its index entry at any offset. Returns the
// bytes and the offset of each tune's block in them, -1 for a tune without
// one.
func Transformations(blocks [][]byte) ([]byte, []int) {
	type parsed struct {
		entries [][]byte
		list    []byte
	}
	var distinct []parsed
	known := make(map[string]int)
	which := make([]int, len(blocks))
	for i, block := range blocks {
		which[i] = -1
		if len(block) == 0 {
			continue
		}
		d, found := known[string(block)]
		if !found {
			count := ymxr.GetWord(block, 0)
			one := parsed{entries: make([][]byte, count)}
			end := 2 + 4*count
			for n := 0; n < count; n++ {
				p := ymxr.GetLong(block, 2+4*n)
				one.entries[n] = block[p : p+2+ymxr.GetWord(block, p)]
				end = max(end, p+len(one.entries[n]))
			}
			one.list = block[end:]
			d = len(distinct)
			known[string(block)] = d
			distinct = append(distinct, one)
		}
		which[i] = d
	}
	size := 0
	index := make([]int, len(distinct))
	for d, one := range distinct {
		size = ymxr.Align(size)
		index[d] = size
		size += 2 + 4*len(one.entries)
	}
	placed := make(map[string]int)
	where := make([][]int, len(distinct))
	lists := make([]int, len(distinct))
	for d, one := range distinct {
		where[d] = make([]int, len(one.entries))
		added := false
		for n, entry := range one.entries {
			if p, found := placed[string(entry)]; found {
				where[d][n] = p
				continue
			}
			size = ymxr.Align(size)
			placed[string(entry)] = size
			where[d][n] = size
			size += len(entry)
			added = true
		}
		if !added {
			shortest := 0
			for n, entry := range one.entries {
				if len(entry) < len(one.entries[shortest]) {
					shortest = n
				}
			}
			size = ymxr.Align(size)
			where[d][shortest] = size
			size += len(one.entries[shortest])
		}
		lists[d] = size
		size += len(one.list)
	}
	out := make([]byte, size)
	for d, one := range distinct {
		ymxr.PutWord(out, index[d], len(one.entries))
		for n, entry := range one.entries {
			ymxr.PutLong(out, index[d]+2+4*n, where[d][n]-index[d])
			copy(out[where[d][n]:], entry)
		}
		copy(out[lists[d]:], one.list)
	}
	at := make([]int, len(blocks))
	for i, d := range which {
		at[i] = -1
		if d >= 0 {
			at[i] = index[d]
		}
	}
	return out, at
}

// build writes the bound header, source index, the claim list and DTX1
// tables. If image is supplied, append it and the version 10
// transformation block. With nil image, the caller places the shared image
// and block and patches ImageAt and BoundTransformationsAt.
func build(tuneFile, image []byte, table, state int, list ymxr.Claims) ([]byte, error) {
	read, err := ymxr.Read(tuneFile)
	if err != nil {
		return nil, err
	}
	version := BoundVersion(read)
	// the tables; copy from frame, source S, is the count plus 1
	count := len(read.Sources)
	from := ymxr.IndexAt(read.Version)
	index := BoundIndex(version)
	tables := make([][]byte, count)
	for i := 0; i < count; i++ {
		at := ymxr.GetLong(tuneFile, from+4*i) &^ ymxr.Counted
		to := len(tuneFile)
		if i+1 < count {
			to = ymxr.GetLong(tuneFile, from+4*(i+1)) &^ ymxr.Counted
		}
		tables[i] = tuneFile[at:to]
	}
	// Place sources before the image to preserve their reach through the
	// player's signed word displacements. Put the transformation block
	// last: frames read it, while ticks read sources and prepared lookup
	// pages. The cut index follows the source index, where a subtune whose
	// sources an SNDH file pools keeps it (BINARIES.md 1.3).
	here := ymxr.Align(index + 4*count)
	// The claim list follows the source index, on a long, as the cut index
	// does where a subtune's sources are pooled (BINARIES.md 1.2).
	var claims []byte
	if !list.Empty() {
		claims = list.Bytes()
	}
	here = ymxr.Align(here + len(claims))
	var cuts []byte
	cutsAt := 0
	if version == ymxr.VersionCut {
		at := ymxr.GetLong(tuneFile, ymxr.CutsAt)
		cuts = tuneFile[at : at+2+8*ymxr.GetWord(tuneFile, at)]
		cutsAt = here
		here = ymxr.Align(here + len(cuts))
	}
	sourceAt := make([]int, count)
	for i := 0; i < count; i++ {
		sourceAt[i] = here
		here = ymxr.Align(here + len(tables[i]))
	}
	imageAt := 0
	blockAt := 0
	block := Block(tuneFile)
	if image != nil {
		imageAt = here
		here = ymxr.Align(here + len(image))
		if block != nil {
			blockAt = here
			here = ymxr.Align(here + len(block))
		}
	}
	bound := make([]byte, here)
	copy(bound, tuneFile[:ymxr.TableAt])
	copy(bound, BoundMagic)
	ymxr.PutWord(bound, 4, version)
	// bits 7 to 4 of byte 10 are marks here and part of the name's offset in
	// a tune file of version 7 to 15, so the marks begin clear (BINARIES.md
	// 1.1)
	bound[SyncAt] &= 0x0F
	if ymxr.HasBar(read.Effects) {
		bound[SyncAt] |= BarMark
	}
	if ymxr.HasSyncs(read.Effects) {
		bound[SyncAt] |= SyncMark
	}
	if ymxr.HasLengths(read.Effects) {
		bound[SyncAt] |= LengthMark
	}
	if len(claims) > 0 {
		bound[SyncAt] |= ClaimMark
		copy(bound[index+4*count:], claims)
	}
	bound[ymxr.CountAt] = byte(count)
	ymxr.PutLong(bound, StateAt, state)
	ymxr.PutLong(bound, ImageAt, imageAt)
	// Where this tune's table is in the image it is packaged into. An
	// image of one names it in its format block; one of several names the
	// first, so a tune past the first records a separate offset.
	ymxr.PutLong(bound, BoundTableAt, table)
	if block != nil {
		ymxr.PutLong(bound, BoundTransformationsAt, blockAt)
	}
	if version == ymxr.VersionCut {
		ymxr.PutLong(bound, BoundCutsAt, cutsAt)
		copy(bound[cutsAt:], cuts)
	}
	for i := 0; i < count; i++ {
		// A counted source's mark is in the index a player reads, so
		// bit 31 is in the binding beside the offset (SPEC.md 3.1).
		entry := sourceAt[i]
		if read.Counted[i] {
			entry |= ymxr.Counted
		}
		ymxr.PutLong(bound, index+4*i, entry)
	}
	if image != nil {
		copy(bound[imageAt:], image)
		copy(bound[blockAt:], block)
	}
	for i := 0; i < count; i++ {
		copy(bound[sourceAt[i]:], tables[i])
	}
	return bound, nil
}

// ReadBound is the tune of the bound tune at at of file, an SNDH file or a
// bound tune written alone: its rate, its effects, its claim list as the
// file has it, its sources and its cuts, and its table unpacked from the
// image (BINARIES.md 1.2). The version is the bound tune's. The packed
// table and the transformations are left empty, and a tune file of version
// 14 reads as one of version 13, whose rows are the same.
//
// It is an error where at is not a bound tune, or an offset or a table of
// it is outside the file.
func ReadBound(file []byte, at int) (ymxr.File, error) {
	if at < 0 || at+BoundIndexAt+8 > len(file) ||
		string(file[at:at+4]) != string(BoundMagic) {
		return ymxr.File{}, fmt.Errorf("no bound tune at %d", at)
	}
	header := file[at:]
	version := ymxr.GetWord(header, 4)
	if version < ymxr.Oldest || version > ymxr.VersionCut {
		return ymxr.File{}, fmt.Errorf("no bound tune at %d", at)
	}
	count := int(header[ymxr.CountAt])
	index := at + BoundIndex(version)
	if index+4*count > len(file) {
		return ymxr.File{}, fmt.Errorf("the source index at %d is outside the file", index)
	}
	table, err := tableAt(file, at+signed(header, ImageAt)+ymxr.GetLong(header, BoundTableAt))
	if err != nil {
		return ymxr.File{}, err
	}
	tune := ymxr.File{Version: version, FrameRate: ymxr.GetWord(header, ymxr.FrameRateAt),
		Effects: int(header[ymxr.EffectsAt]), Table: table}
	for i := 0; i < count; i++ {
		entry := ymxr.GetLong(file, index+4*i)
		source, err := tableAt(file, at+entry&^ymxr.Counted)
		if err != nil {
			return ymxr.File{}, err
		}
		tune.Sources = append(tune.Sources, source)
		tune.Counted = append(tune.Counted, entry&ymxr.Counted != 0)
	}
	if version == ymxr.VersionCut {
		if tune.Cuts, err = ymxr.ReadCuts(file, at+signed(header, BoundCutsAt)); err != nil {
			return ymxr.File{}, err
		}
	}
	marks := header[SyncAt]
	if marks&SyncMark != 0 {
		tune.Effects |= ymxr.Syncs
	}
	if marks&LengthMark != 0 {
		tune.Effects |= ymxr.Lengths
	}
	if marks&BarMark != 0 {
		tune.Effects |= ymxr.Bar
	}
	if marks&ClaimMark != 0 {
		claims, err := ymxr.ReadClaims(file, index+4*count)
		if err != nil {
			return ymxr.File{}, err
		}
		tune = tune.WithClaims(claims)
	}
	return tune, nil
}

// tableAt is the table at at of file, which runs to the file's end or
// short of it.
func tableAt(file []byte, at int) (*dtx.Table, error) {
	if at < 0 || at > len(file) {
		return nil, fmt.Errorf("%d is outside the file", at)
	}
	return dtx.Read(file[at:])
}

// signed is the signed long at at of b.
func signed(b []byte, at int) int {
	return int(int32(ymxr.GetLong(b, at)))
}
