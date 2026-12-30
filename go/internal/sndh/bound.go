// Package sndh binds tune files with DTX's reader, and makes SNDH files and
// host players from them (doc/BINARIES.md).
package sndh

import (
	"fmt"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/pack"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

//   A bound tune is a tune file prepared for the player, with DTX's reader and
//   the table together in an image (doc/BINARIES.md 1). The sources come before
//   the image, and the transformations after it. Only frames read the
//   transformations. The ticks read the sources, and the lookup pages that the
//   frames made.
//
//	offset  bytes  what it is
//	0       4      YMXB
//	4       2      the version, $0007 to $000D
//	6       2      the frame rate, in Hz
//	8       1      the effects used, as in the tune file
//	9       1      S, the number of sources with a table, 0 to 127
//	10      2      flags in bits 7 to 4 of the first byte, below
//	12      4      the size of the state block for the reader
//	16      4      the offset of the image, signed
//	20      4      the offset of the table in the image
//	24      4      from version 10: the offset of the transformation
//	               block, signed
//	28      4      from version 11: the offset of the cut index, signed
//	32      4      from version 12: the offset of the pitch block, signed
//	36      4      version 13: 0
//	I       4S     the source index: the offset of the DTX1 table of each
//	               source. I is 24, 28 in version 10, 32 in version 11, 36 in
//	               version 12 and 40 in version 13
//	        ..     the claim list, the cut index, the pitch block and the
//	               DTX1 tables
//	        ..     in a separate bound tune: the image
//	        ..     in a separate bound tune: the transformation block,
//	               which is that of the tune file and then the list of
//	               its lookup pages (Pages)
//
//   An offset is from the first byte of the bound tune. In a set, the image and
//   the transformation block are elsewhere in the file, since tunes can share
//   them.

// BoundMagic is the first four bytes of a bound tune.
var BoundMagic = []byte{'Y', 'M', 'X', 'B'}

// The offsets of the header fields. The source index is at BoundIndexAt in
// versions 7 to 9. Version 10 has the offset of the transformation block
// there, version 11 also that of the cut index after it, and versions 12 and 13
// that of the pitch block after these. Version 13 has a long more, which is 0.
// The source index of each of them comes later.
const (
	StateAt                = 12
	ImageAt                = 16
	BoundTableAt           = 20
	BoundIndexAt           = 24
	BoundTransformationsAt = 24
	BoundCutsAt            = 28
	BoundPitchAt           = 32
)

// BoundPitch is the version of a bound tune with a pitch block, and
// BoundPitchCut that of one with a cut or a deferred start on a pitch source.
const (
	BoundPitch    = ymxr.BoundPitch
	BoundPitchCut = ymxr.BoundPitchCut
)

// SyncAt is the offset of the byte with flags. SyncMark, bit 7, means that
// the tune syncs a voice, and LengthMark, bit 6, that the table has sync
// length columns (BINARIES.md 1.1, 1.2). In a tune file this is the high byte
// of the offset of the name, which a bound tune does not need.
const (
	SyncAt     = 10
	SyncMark   = 0x80
	LengthMark = 0x40
)

// ClaimMark is bit 5 of that byte: a claim list follows the source index
// (BINARIES.md 1.2; SPEC.md 3.6).
const ClaimMark = 0x20

// BarMark is bit 4 of that byte: the last column of the table is the bar
// column (SPEC.md 3.3.5).
const BarMark = 0x10

// RestartsAt is the offset of the byte with a bit for each effect that starts
// the envelope before its timer (BINARIES.md 1.1, SPEC.md 4.3.4). In a tune
// file this is the low byte of the offset of the name.
const RestartsAt = 11

// PitchSizeAt is the word of a pitch block that has its size in a bound tune,
// and PitchStateAt the long with the size of the state block of the table, a
// multiple of 4 (BINARIES.md 1.1). In a tune file both are 0.
const (
	PitchSizeAt  = 18
	PitchStateAt = 20
)

// claimBytes returns the size of the claim list at at, the end of the source
// index, or 0 without one (BINARIES.md 1.2).
func claimBytes(bound []byte, at int) int {
	if bound[SyncAt]&ClaimMark == 0 {
		return 0
	}
	return ymxr.ClaimHead + ymxr.ClaimEntryBytes*ymxr.GetWord(bound, at)
}

// BoundIndex returns the offset of the source index: 24 in versions 7 to 9,
// 28 in version 10, 32 in version 11, 36 in version 12 and 40 in version 13
// (BINARIES.md 1.2). From version 9 on it is 4 bytes more for each version, and
// the player calculates it from the version.
func BoundIndex(version int) int {
	switch version {
	case BoundPitchCut:
		return BoundPitchAt + 8
	case BoundPitch:
		return BoundPitchAt + 4
	case ymxr.VersionCut:
		return BoundCutsAt + 4
	case ymxr.Version:
		return BoundTransformationsAt + 4
	}
	return BoundIndexAt
}

// Where the format block is in an image, and where in that block are the size
// of the state block and the offset of the first table (DTX, abi.md 1).
const (
	FormatAt      = 16
	FormatStateAt = 4
	FormatTableAt = 8
)

// Set is a set of bound tunes in the order of the tune files, with their
// images. Tunes with the same kind of table share an image, and with it the
// code of the reader (DTX abi.md 1). The bound tunes here do not have an
// image or a transformation block in them. ImageAt and BoundTransformationsAt
// are 0 until the caller has put these in the file.
type Set struct {
	Images []([]byte)
	Shapes []string
	Tunes  [][]byte

	// Image has, for each tune, the number of its image, and Table the offset
	// of its table in that image.
	Image []int
	Table []int

	// Periods has the period of each tune, if a front writes it into the
	// reader (OneReader), and is nil otherwise.
	Periods []int

	// Blocks has the transformation block of each tune, or nil below version
	// 10.
	Blocks [][]byte

	sources sourcePool
}

// sourcePool has the shared source tables: each different table once, for
// each source of each tune the number of its table, and the size of all
// tables together, each rounded up to a multiple of four.
type sourcePool struct {
	tables [][]byte
	tune   [][]int
	bytes  int
}

// of returns the numbers of the tables for the sources of tune i, or none if
// the set does not share tables.
func (pool sourcePool) of(i int) []int {
	if pool.bytes == 0 {
		return nil
	}
	return pool.tune[i]
}

// TuneBytes returns the size of tune i in the file, without the shared source
// tables.
func (set Set) TuneBytes(i int) int {
	tune := set.Tunes[i]
	if set.sources.bytes == 0 {
		return len(tune)
	}
	// with shared sources a subtune only has its header, the source index,
	// the claim list, in version 11 the cut index, and from version 12 on the
	// pitch block (BINARIES.md 1.2, 3.1)
	switch ymxr.GetWord(tune, 4) {
	case BoundPitch, BoundPitchCut:
		pitch := ymxr.GetLong(tune, BoundPitchAt)
		return pitch + ymxr.GetWord(tune, pitch+PitchSizeAt)
	case ymxr.VersionCut:
		cuts := ymxr.GetLong(tune, BoundCutsAt)
		return cuts + 2 + 8*ymxr.GetWord(tune, cuts)
	}
	index := BoundIndex(ymxr.GetWord(tune, 4)) + 4*len(set.sources.tune[i])
	return index + claimBytes(tune, index)
}

// SharedSourceBytes returns the size of the shared source tables, with the
// padding between them.
func (set Set) SharedSourceBytes() int {
	return set.sources.bytes
}

// poolSources returns the source tables of a set in the order of their first
// use, if at least two tunes have the same table. Whether a source is counted
// is in the index entry, not in the table, so it does not matter here.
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

// readable reads the tune file, as everything that binds does.
func readable(tuneFile []byte) (ymxr.File, error) {
	return ymxr.Read(tuneFile)
}

// BoundVersion returns the version for the bound tune, which determines its
// header (BINARIES.md 1.2). For tune files up to version 11 it is the same.
// After that it is 13 for version 18, 12 if the tune has a pitch block, 11 if
// it has cuts, 10 if it only has transformations, and otherwise 9. The rest is
// in flags: copy from frame in bit 7 of the effects used, and syncs, sync
// lengths, claims and the bar column in byte 10. Copy from frame does not have
// an entry in the source index here. It is the source after the last table
// (SPEC.md 3.1.7).
func BoundVersion(tune ymxr.File) int {
	switch {
	case tune.Version < ymxr.VersionCopy:
		return tune.Version
	case ymxr.HasPitchCuts(tune.Effects):
		return BoundPitchCut
	case ymxr.HasPitch(tune.Effects):
		return BoundPitch
	case ymxr.HasCuts(tune.Effects):
		return ymxr.VersionCut
	case ymxr.HasMapping(tune.Effects):
		return ymxr.Version
	}
	return ymxr.Unmapped
}

// Bind returns these tunes as a set, bound with as few images as possible.
func Bind(tuneFiles [][]byte) (Set, error) {
	lists := make([]ymxr.Claims, len(tuneFiles))
	for i, file := range tuneFiles {
		read, err := readable(file)
		if err != nil {
			return Set{}, err
		}
		lists[i] = read.Claims
	}
	return BindClaims(tuneFiles, lists, 0)
}

// BindClaims does the same with a claim list for each tune, in which a tool
// has filled in the implicit timers (doc/claims.md 4.3), for a player in
// which the effects in loops have a handler for each row of a short loop
// (LoopsOf).
//
// One tune has the reader and its state block for itself. If it is a DTX7 tune
// with a ring of 128 bytes or less, that reader can have two rings in a page of
// 256 bytes, and a smaller state block (ymxr.Alone, SPEC.md 3.3.3). Several
// tunes share the state block, and have one ring in a page.
func BindClaims(tuneFiles [][]byte, lists []ymxr.Claims, loops int) (Set, error) {
	if len(tuneFiles) == 1 {
		return bindWith(tuneFiles, lists, loops, ymxr.Alone)
	}
	return bindWith(tuneFiles, lists, loops, pack.Images)
}

// bindWith does the same with the images that a function of DTX's packager
// makes.
func bindWith(tuneFiles [][]byte, lists []ymxr.Claims, loops int,
	imagesOf func(tables [][]byte) ([]byte, []int, error)) (Set, error) {
	// A tune joins the group with the same kind of table. The shape marks the
	// kind, and has everything for which DTX's packager would not accept two
	// tables in one image.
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
		made, at, err := imagesOf(tables)
		if err != nil {
			return Set{}, err
		}
		if ymxr.Paired(made) {
			keys[len(images)] += ymxr.TwoRings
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
		blocks[i] = Block(file, loops)
	}
	return Set{Images: images, Shapes: keys, Tunes: tunes, Image: image, Table: table,
		Blocks: blocks, sources: poolSources(tunes)}, nil
}

// shape returns what all tables of an image must have in common, as text,
// which is also used in the report: the variant, the unit, the number of
// columns, the period multiple, and the size of a value (DTX abi.md 1).
// Thirty columns and a multiple of 1 are not mentioned. Tables with other
// rings, depths or copies can share an image: each table has its ring and
// depth, and the image has the code for copies if one of its tables needs it.
// DTX7 tables can also have other numbers of columns, since their period
// does not depend on it.
func shape(packed []byte) (string, error) {
	header, err := dtx.ReadHeader(packed)
	if err != nil {
		return "", err
	}
	if header.Variant == dtx.DTX7 {
		payload, err := dtx.ReadPayload7(packed, header)
		if err != nil {
			return "", err
		}
		return fmt.Sprintf("DTX7 at unit %d, values of %d", payload.Rows.Unit,
			header.Width), nil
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

// Bound returns a tune file as a bound tune with its image and transformation
// block (doc/BINARIES.md 1). The DTX1 tables stay as they are. The image is
// for this tune alone, as in BindClaims.
func Bound(tuneFile []byte) ([]byte, error) {
	return BoundFilled(tuneFile, ymxr.NoFill)
}

// BoundFilled does the same with claims added for the implicit timers, as
// fill selects them (doc/claims.md 4.3).
func BoundFilled(tuneFile []byte, fill ymxr.Fill) ([]byte, error) {
	read, err := readable(tuneFile)
	if err != nil {
		return nil, err
	}
	tune, err := ymxr.Filled(read, fill)
	if err != nil {
		return nil, err
	}
	image, _, err := ymxr.Alone([][]byte{tune.Packed})
	if err != nil {
		return nil, err
	}
	return build(tuneFile, image, ymxr.GetLong(image, FormatAt+FormatTableAt),
		ymxr.GetLong(image, FormatAt+FormatStateAt), tune.Claims)
}

// Block returns the transformation block of the bound tune, or nil for a tune
// without transformations. It is the block of the tune file, and then the
// list of the lookup pages (Pages, BINARIES.md 1.1). The block of the tune
// file begins at the offset at 16 in its header and ends after the index or
// the last table, whichever comes later. The offsets inside it are from its
// first byte, so they stay correct when it moves. The reader has already
// checked them (SPEC.md 3.4.2). The list is for a player in which the effects
// in loops have a handler for each row of a short loop.
func Block(tuneFile []byte, loops int) []byte {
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
		block = append(block, Pages(read, loops)...)
	}
	return block
}

// Transformations returns the transformation blocks of a set together, and
// the offset of each tune's block in them, or -1 for a tune without one
// (BINARIES.md 3.1). First come the indexes of all different blocks, and then
// the transformations, each different one only once.
//
// Init finds the list of a block after the last byte of its index and its
// transformations (BINARIES.md 1.1, 1.5). The list is therefore directly
// after the last transformation that this block adds. If a block does not add
// one, because earlier blocks already have all of them, a copy of its
// shortest is added for this.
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

// build writes a bound tune: the header, the source index, the claim list,
// the cut index, the pitch block and the DTX1 tables. With an image, this and
// the transformation block follow. With a nil image, the caller puts these
// elsewhere and writes ImageAt and BoundTransformationsAt.
func build(tuneFile, image []byte, table, state int, list ymxr.Claims) ([]byte, error) {
	read, err := ymxr.Read(tuneFile)
	if err != nil {
		return nil, err
	}
	version := BoundVersion(read)
	// only the sources with a table, so without copy from frame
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
	// The sources come before the image, because ticks can only reach them
	// with a signed word as displacement. The transformation block is last,
	// because only frames read it. The cut index and the pitch block come
	// directly after the source index and the claim list, as they do when the
	// sources are shared (BINARIES.md 1.2, 3.1).
	here := ymxr.Align(index + 4*count)
	// The claim list is directly after the source index, at a multiple of
	// four, also when the sources are shared (BINARIES.md 1.2).
	var claims []byte
	if !list.Empty() {
		claims = list.Bytes()
	}
	here = ymxr.Align(here + len(claims))
	var cuts []byte
	cutsAt := 0
	if ymxr.HasCuts(read.Effects) {
		at := ymxr.GetLong(tuneFile, ymxr.CutsAt)
		cuts = tuneFile[at : at+2+8*ymxr.GetWord(tuneFile, at)]
		cutsAt = here
		here = ymxr.Align(here + len(cuts))
	}
	// The scales and the tick handlers of the pitch sources come after the
	// state block of this table. Its size is in the pitch block, because an
	// image can have the reader and the size of another table.
	pitchAt := here
	var pitch []byte
	if version >= BoundPitch {
		pitch = read.Pitch.Bytes()
		ymxr.PutWord(pitch, PitchSizeAt, len(pitch))
		ymxr.PutLong(pitch, PitchStateAt, ymxr.Align(state))
		here = ymxr.Align(here + len(pitch))
		state = ymxr.Align(state) + read.Pitch.Room(read.Sources, version == BoundPitchCut)
	}
	sourceAt := make([]int, count)
	for i := 0; i < count; i++ {
		sourceAt[i] = here
		here = ymxr.Align(here + len(tables[i]))
	}
	imageAt := 0
	blockAt := 0
	block := Block(tuneFile, 0)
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
	// In a tune file bytes 10 and 11 have the offset of the name. Here they are
	// flags, so they are cleared first (BINARIES.md 1.1).
	bound[SyncAt] = 0
	bound[RestartsAt] = 0
	for i := 0; i < 4; i++ {
		if RestartsOf(read, i) {
			bound[RestartsAt] |= 1 << i
		}
	}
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
	if version >= BoundPitch {
		ymxr.PutLong(bound, BoundPitchAt, pitchAt)
		copy(bound[pitchAt:], pitch)
	}
	bound[ymxr.CountAt] = byte(count)
	ymxr.PutLong(bound, StateAt, state)
	ymxr.PutLong(bound, ImageAt, imageAt)
	// The offset of this table in its image. The format block of an image
	// only has that of the first table, so every bound tune has the offset of
	// its table here.
	ymxr.PutLong(bound, BoundTableAt, table)
	if block != nil {
		ymxr.PutLong(bound, BoundTransformationsAt, blockAt)
	}
	if ymxr.HasCuts(read.Effects) {
		ymxr.PutLong(bound, BoundCutsAt, cutsAt)
		copy(bound[cutsAt:], cuts)
	}
	for i := 0; i < count; i++ {
		// bit 31 of the entry means that the source is counted, and it stays
		// set here for the player (SPEC.md 3.1)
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

// ReadBound reads the bound tune at at in a file, which is an SNDH file or a
// single bound tune. It reads the rate, the effects, the claim list, the
// sources, the cuts, the pitch block, and the table, unpacked from the image
// (BINARIES.md 1.2). The packed table and the transformations are left empty.
// The version is that of the bound tune, and a tune file of version 14 reads
// as one of version 13, with the same rows.
//
// It returns an error if there is not a bound tune at at, if something in it
// is outside the file, or if its table has more rows than a tune can have
// (SPEC.md 3.3.3).
func ReadBound(file []byte, at int) (ymxr.File, error) {
	if at < 0 || at+BoundIndexAt+8 > len(file) ||
		string(file[at:at+4]) != string(BoundMagic) {
		return ymxr.File{}, fmt.Errorf("no bound tune at %d", at)
	}
	header := file[at:]
	version := ymxr.GetWord(header, 4)
	if version < ymxr.Oldest || version > BoundPitchCut {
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
		from := at + entry&^ymxr.Counted
		if from > len(file) {
			return ymxr.File{}, fmt.Errorf("%d is outside the file", from)
		}
		source, err := dtx.ReadDtx1(file[from:])
		if err != nil {
			return ymxr.File{}, err
		}
		tune.Sources = append(tune.Sources, source)
		tune.Counted = append(tune.Counted, entry&ymxr.Counted != 0)
	}
	if ymxr.HasCuts(tune.Effects) {
		if tune.Cuts, err = ymxr.ReadCuts(file, at+signed(header, BoundCutsAt)); err != nil {
			return ymxr.File{}, err
		}
	}
	if version >= BoundPitch {
		from := at + signed(header, BoundPitchAt)
		if from < 0 || from+ymxr.PitchHead > len(file) {
			return ymxr.File{}, fmt.Errorf("the pitch block at %d is outside the file", from)
		}
		tune.Effects |= ymxr.Pitches
		if version == BoundPitchCut {
			tune.Effects |= ymxr.PitchCuts
		}
		if tune.Pitch, err = ymxr.ReadPitch(file, from,
			from+ymxr.GetWord(file, from+PitchSizeAt), count,
			version == BoundPitchCut); err != nil {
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

// tableAt reads the table of the tune at at in the file. The bytes after its
// end are ignored. A table with too many rows is an error before it is
// unpacked.
func tableAt(file []byte, at int) (*dtx.Table, error) {
	if at < 0 || at > len(file) {
		return nil, fmt.Errorf("%d is outside the file", at)
	}
	shape, err := dtx.ReadHeader(file[at:])
	if err != nil {
		return nil, err
	}
	if shape.Rows > ymxr.MostRows {
		return nil, ymxr.TooManyRows(shape.Rows)
	}
	return dtx.Read(file[at:])
}

// signed reads a signed long at at.
func signed(b []byte, at int) int {
	return int(int32(ymxr.GetLong(b, at)))
}
