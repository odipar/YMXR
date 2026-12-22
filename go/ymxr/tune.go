package ymxr

import (
	"errors"
	"fmt"
	"slices"
	"sort"
	"strconv"
	"strings"
	"sync/atomic"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/pack"
	"github.com/odipar/dtx/go/st4"

	"github.com/odipar/ymxr/go/report"
)

// A tune file: metadata, DTX3 to DTX6 tune table and DTX1 sources
// (SPEC.md 3.3).
// Version 10 adds optional transformation tables; identity-only tunes use
// version 9. Files contain data alone; binding adds DTX's reader for
// playback (doc/BINARIES.md).
//
//	offset  bytes  what it is
//	0       4      YMXR
//	4       2      the version, $0009, or $000A where a row maps a value
//	6       2      the frame rate, in Hz
//	8       1      effects used: bits 3 to 0 the effects, bit 4 a
//	               deferred start, bit 5 the mapping columns
//	9       1      S, the source count, 0 to 127
//	10      2      where the name begins, or zero where the tune has none
//	12      4      where the DTX3 to DTX6 table begins
//	16      4S     versions 7 to 9: the source index, where source 1 to
//	               S's DTX1 table begins
//	16      4      version 10: where the transformation index begins
//	20      4S     version 10: the source index
//	        ..     the name, its bytes and a zero, where there is one
//	        ..     version 10: the transformation index, on a long: T,
//	               a word, then T longs, where transformation 1 to T
//	               begins from the index's first byte
//	        ..     version 10: transformation 1 to T, each on a long: E,
//	               a word, then E bytes, entry k the value of key k
//	        ..     the DTX3 to DTX6 table, on a long
//	        ..     the DTX1 tables, each on a long
//
// Every other offset counts from the file's first byte.

// Magic is the four bytes a tune file opens with.
var Magic = []byte{'Y', 'M', 'X', 'R'}

// Version is the version written when a row selects a transformation and
// every cut is the whole table. Its table has Mapped columns and the file
// includes transformation tables (SPEC.md 3.3.5).
const Version = 0x000A

// VersionCut is the version written when a row selects a cut 1 to 127:
// four cut columns, after the mapping columns where bit 5 of the effects
// used is set, and the cut index at the header's long at 20 (SPEC.md
// 3.3.5).
const VersionCut = 0x000B

// VersionCopy is the version written where a row starts copy from frame
// and syncs no voice: the header of version 11, the mapping and the cut
// columns where bits 5 and 6 of the effects used are set, and index entry S
// 0 (SPEC.md 3.1.7, 3.3.5).
const VersionCopy = 0x000C

// VersionSync is the version written where a row syncs a voice, at its frame
// or through a target of a sync, and every sync length is 1: the header of
// version 12, bit 7 of the effects used where a row starts copy from frame,
// and bit 5 of each coarse column read on every row (SPEC.md 1.12, 3.3.5).
const VersionSync = 0x000D

// VersionEven is version 13 with bit 4 of each coarse column read on every
// row, a sync length of 2 or 1, which a reader reads and a writer writes as
// version 15 (SPEC.md 1.12.2, 3.3.5).
const VersionEven = 0x000E

// VersionLength is the version written where a row has a sync length
// above 1: version 13 with the three sync length columns after the mapping
// and the cut columns (SPEC.md 1.12.2, 3.3.5).
const VersionLength = 0x000F

// VersionClaim is the highest supported version, written where a row
// claims or restores a timer: version 15 with the claim list at the
// header's long at 24 and the source index at 28, bit 15 of the word at 10
// where a row syncs a voice and bit 14 where the table has the sync length
// columns (SPEC.md 3.3.5, 3.6).
const VersionClaim = 0x0010

// In version 16, the bits of the word at 10 that mark a tune that syncs a
// voice, a table with the sync length columns and a table with the bar
// column, and the bits of the name's offset (SPEC.md 3.3).
const (
	SyncMark   = 0x8000
	LengthMark = 0x4000
	BarMark    = 0x2000
	NameBits   = 0x1FFF
)

// Unmapped is the writer version for identity-only tunes. It uses
// thirty DTX3 columns without a transformation index. Deferred starts
// remain available (SPEC.md 3.3.5).
const Unmapped = 0x0009

// VersionDeferred is the first version with a deferred start: a file of
// version 8 reads as version 9 (SPEC.md 3.3.5).
const VersionDeferred = 0x0008

// Oldest is the oldest version a reader reads: a file of version 7 has bit
// 3 of every control column at 0 (SPEC.md 3.3.5).
const Oldest = 0x0007

// Reads is the versions a reader reads, as its report names them.
var Reads = fmt.Sprintf("%d, %d, %d, %d, %d, %d, %d, %d, %d or %d", Oldest,
	VersionDeferred, Unmapped, Version, VersionCut, VersionCopy, VersionSync, VersionEven,
	VersionLength, VersionClaim)

// ReadsVersion is whether a reader reads a file of that version.
func ReadsVersion(version int) bool {
	return version >= Oldest && version <= VersionClaim
}

// VersionOf is the version of a table of those effects: 16 where the tune
// has a claim list, 15 where a row has a sync length above 1, 13 where a
// row syncs a voice, 12 where it copies from frame, 11 where it cuts a
// source, 10 where it maps a value and cuts none, and 9 otherwise (SPEC.md
// 3.3.5); and 14 for the columns of a file of version 14 read back.
func VersionOf(effects int) int {
	switch {
	case HasClaims(effects), HasBar(effects):
		return VersionClaim
	case HasLengths(effects):
		return VersionLength
	case HasEvens(effects):
		return VersionEven
	case HasSyncs(effects):
		return VersionSync
	case HasCopies(effects):
		return VersionCopy
	case HasCuts(effects):
		return VersionCut
	case HasMapping(effects):
		return Version
	}
	return Unmapped
}

// ColumnsOf is the column count of a table of that version and effects
// byte: 34 in version 10, 34 or 38 in version 11 by bit 5, 30, 34 or 38 in
// versions 12 to 14 by bits 5 and 6, 33, 37 or 41 in version 15, the count
// of version 14 or 15 in version 16 by the mark of the sync length columns,
// the bit Lengths of the effects, and 30 in 7 to 9 (SPEC.md 3.3.3).
func ColumnsOf(version, effects int) int {
	switch version {
	case VersionLength:
		return ColumnCount(effects | Lengths)
	case VersionCut, VersionCopy, VersionSync, VersionEven, VersionClaim:
		return ColumnCount(effects)
	case Version:
		return Mapped
	}
	return C
}

// VersionDtx2 and VersionDtx2Last are the first and the last version whose
// table is DTX2, which a reader reports with the tool that writes the tune
// again (SPEC.md 3.3.4).
const (
	VersionDtx2     = 0x0003
	VersionDtx2Last = 0x0006
)

// Counted is bit 31 of a source's index entry: the source's rows are
// whole bytes and a player counts them (SPEC.md 3.1).
const Counted = 1 << 31

// IndexAt returns the source-index offset: 16 in versions 7 to 9; 20 in
// version 10, after the transformation-index pointer; 24 in versions 11 to
// 15, after the cut-index pointer; 28 in version 16, after the claim list's
// pointer (SPEC.md 3.3).
func IndexAt(version int) int {
	switch version {
	case VersionClaim:
		return ClaimsAt + 4
	case VersionCut, VersionCopy, VersionSync, VersionEven, VersionLength:
		return CutsAt + 4
	case Version:
		return TransformationsAt + 4
	}
	return HeaderLength
}

// Where each header field is.
const (
	FrameRateAt = 6

	// MostRate is the largest frame rate the word at FrameRateAt reads. A
	// YMXS rate reaches 2,147,483,647 (YMXS, SPEC.md 1.3), so a writer
	// reads this bound rather than writing the low sixteen bits of a rate
	// above it.
	MostRate = 65535

	// MostRows is the most rows of a tune's table (SPEC.md 3.3.3): the
	// 1,048,576 of a tune structure and the 192 of its padding, 3 rows
	// before the repeat row and three copies of a loop of 63 (6.3).
	MostRows  = 1<<20 + 192
	EffectsAt = 8
	CountAt   = 9
	NameAt    = 10
	// MostName is the most bytes a name reaches, its zero aside.
	MostName = 255
	TableAt  = 12

	// HeaderLength is the bytes of the fields every version has, which a
	// tune file is at least.
	HeaderLength = 16

	// TransformationsAt is the header offset of the version 10
	// transformation-index pointer.
	TransformationsAt = 16

	// CutsAt is the header offset of the version 11 cut-index pointer
	// (SPEC.md 3.3, 3.5.2).
	CutsAt = 20

	// ClaimsAt is the header offset of the version 16 claim list's pointer
	// (SPEC.md 3.3, 3.6).
	ClaimsAt = 24
)

// Choose, as a writer's ring, has the writer choose one of Rings (SPEC.md
// 3.3.3): no ring is named.
const Choose = 0

// Period is the period of a table of that many columns packed at that
// unit: the column count rounded up to a multiple of the unit, the least
// period DTX's packager writes at that unit (DTX abi.md 4). At unit 2 it
// is the column count where that is even, and one row more for the 33, 37
// or 41 columns of version 15.
func Period(columns, unit int) int {
	return PeriodAt(columns, unit, 1)
}

// Multiples is the period multiples a payload records: 1, 2 and 4 (DTX
// SPEC.md 2.4 to 2.7).
var Multiples = []int{1, 2, 4}

// PeriodFlag is the flag of the period multiple, -periodQ.
const PeriodFlag = "-period"

// IsMultiple reports whether a payload records multiple: 1, 2 or 4.
func IsMultiple(multiple int) bool {
	return slices.Contains(Multiples, multiple)
}

// PeriodAt is the period of the same table at a period multiple of
// multiple: the multiple of the column count rounded up to a multiple of
// the unit.
func PeriodAt(columns, unit, multiple int) int {
	return (multiple*columns + unit - 1) / unit * unit
}

// Rings is the rings a writer chooses among for a table of that many
// columns packed at that unit: two periods and each double of that, to 64
// periods; at unit 2, 60 to 1,920 for C columns and 68 to 2,176 for Mapped.
// The packager finds the period for each.
func Rings(columns, unit int) []int {
	return RingsAt(columns, unit, 1)
}

// RingsAt is the same at a period multiple of multiple.
func RingsAt(columns, unit, multiple int) []int {
	rings := make([]int, 6)
	for i := range rings {
		rings[i] = 2 * PeriodAt(columns, unit, multiple) << i
	}
	return rings
}

// Reach is the furthest the player reads a column from the row pointer: a
// 16-bit displacement.
const Reach = 32767

// Plain is the packer of a live column by default: ST4 without copies
// from the literal stream (SPEC.md 3.3.3).
func Plain() []dtx.Packer {
	return []dtx.Packer{st4.Packer{}}
}

// Packers are the packers a live column packs with under -copies: ST4 with
// copies and without, the smaller kept, the copies searched for seconds
// beyond ST4's opening passes.
func Packers(seconds float64) []dtx.Packer {
	return []dtx.Packer{st4.Packer{}, st4.Packer{CopiesFlag: true, Seconds: seconds}}
}

// Variant is the variant of a tune's table the flags name, and its cap:
// DTX3 under -dtx3, the default, DTX4 under -dtx4, DTX5 under -dtx5 and
// DTX6 under -dtx6, and under -dtx4 and -dtx5 the T of -capT, 0 for no cap.
type Variant struct {
	DTX int // dtx.DTX3 to dtx.DTX6
	Cap int // 0 under DTX3 and DTX6
}

// DTX3 is the variant of -dtx3, the default.
var DTX3 = Variant{DTX: dtx.DTX3}

// MAAT reports whether the variant packs a live column with MAAT: DTX4 to
// DTX6.
func (v Variant) MAAT() bool {
	return v.DTX != dtx.DTX3
}

// Capped reports whether the variant has a cap: DTX4 and DTX5.
func (v Variant) Capped() bool {
	return v.DTX == dtx.DTX4 || v.DTX == dtx.DTX5
}

// Nested reports whether the variant has calls inside a call: DTX5 and
// DTX6.
func (v Variant) Nested() bool {
	return v.DTX >= dtx.DTX5
}

// ringNote is why a table packs through a ring of at bytes where -m names
// another.
func (v Variant) ringNote(at int) string {
	why := ": a multiple of the period within the player's reach"
	if v.DTX == dtx.DTX6 {
		why = ": the ring of DTX6"
	}
	return "the ring is " + report.Count(at, "byte", "bytes") + why
}

// packedAs is the variant the packers write: that of the mark under -dtx4
// to -dtx6, and otherwise DTX3.
func packedAs(packers []dtx.Packer) Variant {
	if maat, ok := packers[0].(Maat); ok {
		return maat.Variant
	}
	return DTX3
}

// PackersOf returns the packers the flags name: under -dtx4 to -dtx6 the
// mark of the variant with its cap, where -copies is ignored, and under
// -dtx3 ST4 as Plain and Packers pack.
func PackersOf(variant Variant, copies bool, seconds float64) []dtx.Packer {
	if variant.MAAT() {
		return []dtx.Packer{Maat{Variant: variant}}
	}
	if copies {
		return Packers(seconds)
	}
	return Plain()
}

// VariantOf returns the variant the flags name: the last of -dtx3, -dtx4,
// -dtx5 and -dtx6, DTX3 where none is named, and under -dtx4 and -dtx5 the
// T of -capT, 0 where -cap is absent. -capT is ignored under -dtx3 and
// -dtx6.
func VariantOf(args []string) (Variant, error) {
	variant, cap := dtx.DTX3, 0
	for _, flag := range args {
		switch {
		case flag == "-dtx3":
			variant = dtx.DTX3
		case flag == "-dtx4":
			variant = dtx.DTX4
		case flag == "-dtx5":
			variant = dtx.DTX5
		case flag == "-dtx6":
			variant = dtx.DTX6
		case strings.HasPrefix(flag, "-dtx"):
			return Variant{}, fmt.Errorf("not a flag of the tool: %s", flag)
		case strings.HasPrefix(flag, "-cap"):
			var err error
			if cap, err = strconv.Atoi(flag[4:]); err != nil {
				return Variant{}, fmt.Errorf("not a number: %s", flag)
			}
			if cap < 0 || cap > 65535 {
				return Variant{}, fmt.Errorf("the cap is 0 to 65535, not %d", cap)
			}
		}
	}
	named := Variant{DTX: variant, Cap: cap}
	if !named.Capped() {
		named.Cap = 0
	}
	return named, nil
}

// Maat is the mark of DTX4 to DTX6 among the packers: the table is written
// as the variant, every live column a MAAT stream and at most Cap tokens a
// refill of P rows reads, 0 for no cap (DTX SPEC.md 2.5), and under DTX5
// and DTX6 at most dtx.DepthDtx5 calls open at once (DTX SPEC.md 2.6,
// 2.7). DTX packs the live columns of a table in one call, so packTable
// writes the table where the first packer is a Maat, and the call of Pack
// is an error. count, where it is set, advances by the live columns of a
// table before it is written, so the progress advances by a table where
// ST4 advances it by a column.
type Maat struct {
	Variant
	count *watched
}

// Pack is an error: DTX4 to DTX6 pack the live columns of a table in one
// call.
func (m Maat) Pack(column []byte, unit, ring, loop int) ([]byte, error) {
	return nil, fmt.Errorf("DTX%d packs the live columns of a table in one call", m.DTX)
}

// Copies reports false: a MAAT stream copies within the ring.
func (Maat) Copies() bool {
	return false
}

// Chose and ChoseForSet are the heading's words for a ring the writer
// chose: for the tune, and for the set it is a subtune of (tools.md 4.5,
// 4.7).
const (
	Chose       = ", the one the writer chose"
	ChoseForSet = ", the one the writer chose for the set"
)

// Packed is a table packed: its bytes, and the state block its reader
// needs.
type Packed struct {
	Table []byte
	State int
}

// Written is a tune file written: the file, the row it repeats to, R where
// it plays once, its table, the table's rows and unit, and the
// sources' tables, rows and bytes the packing report reads (tools.md 4.5).
// Plain is the table packed without copies through each ring the writer
// chose among, by ring, and empty where a ring was named: a set's rings are
// chosen among these (tools.md 4.7).
type Written struct {
	File        []byte
	Repeat      int
	Table       []byte
	Frames      int
	Unit        int
	Multiple    int
	Sources     int
	SourceRows  int
	SourceBytes int
	Plain       map[int]Packed
}

// Write is the file: its table packed at unit through a ring of that many
// bytes, or the ring the writer chooses where ring is Choose, as a DTX3
// file, or as a DTX4 to DTX6 file where the first packer is a Maat. A DTX6
// table packs through its one ring, dtx.RingDtx6.
//
// The table is the tune's rows, the row it repeats to the tune's, and
// this adds no row. A column's bytes and its loop begin on a unit (DTX's
// R8.9), which PadToUnit provides before the columns are made (SPEC.md 6,
// rule 6); a table that does not divide packs at unit 1. A constant
// column is its value, and each live column is packed by every packer
// named, the smallest kept: with copies from the literal stream and
// without, the smaller kept, where -copies names both. The table packs at a
// period of its column count's rows, the smallest DTX allows, since a
// refill decodes a period's rows of one column at once and a refill costs
// a period; the ring is a multiple of the column count for that. The
// writer packs the table with the first packer through each of Rings the
// player reaches and keeps the one whose bytes and state block come to the
// least; with a second packer, it packs with every packer through the two
// that came to the least and keeps the one of those two that comes to the
// less. A ring named is the multiple of the column count nearest it within
// that reach. A loop longer than the ring is replayed at its exact rows by
// DTX's reader.
//
// A table with Mapped columns produces version 10, with transformation
// tables after the name. Identity-only tables produce version 9.
func Write(columns Columns, sources *Sources, frameRate, unit, ring int,
	said *report.Report) (Written, error) {
	return WriteNamed(columns, sources, frameRate, unit, ring, Plain(), said, "")
}

// WriteWith is the same, packed by the packers the tool's flags asked for.
func WriteWith(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report) (Written, error) {
	return WriteNamed(columns, sources, frameRate, unit, ring, packers, said, "")
}

// namedBytes is a name as the file has it: its UTF-8 and a zero,
// cut to MostName bytes. A name of no printable characters writes none,
// and the file records zero for it. Bytes under a space are dropped, since
// a name reaches an ST screen and an SNDH tag.
func namedBytes(name string) []byte {
	kept := make([]rune, 0, len(name))
	for _, one := range name {
		if one >= ' ' {
			kept = append(kept, one)
		}
	}
	said := []byte(strings.TrimSpace(string(kept)))
	if len(said) == 0 {
		return said
	}
	cut := len(said)
	if cut > MostName {
		cut = MostName
	}
	// a cut lands on a whole character, so the name stays UTF-8
	for cut > 0 && cut < len(said) && said[cut]&0xC0 == 0x80 {
		cut--
	}
	out := make([]byte, cut+1)
	copy(out, said[:cut])
	return out
}

// TuneName is the name a tune file records, or an empty string where it
// records none. A file written before the name reads as none, since the
// word was zero there.
func TuneName(file []byte) string {
	if len(file) < HeaderLength {
		return ""
	}
	// in version 16 bits 15 and 14 of the word mark the sync (3.3)
	at := GetWord(file, NameAt)
	if GetWord(file, 4) == VersionClaim {
		at &= NameBits
	}
	if at == 0 || at >= len(file) {
		return ""
	}
	end := at
	for end < len(file) && file[end] != 0 {
		end++
	}
	return string(file[at:end])
}

// WriteNamed is the same, with the tune named.
func WriteNamed(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	return WritePeriod(columns, sources, frameRate, unit, 1, ring, packers, said, name)
}

// WritePeriod is the same at a period multiple of multiple: the table packs
// at the least period of multiple times its column count's rows or more.
func WritePeriod(columns Columns, sources *Sources, frameRate, unit, multiple, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	written, err := PackPeriod(columns, sources, frameRate, unit, multiple, ring, packers,
		said, name)
	if err != nil {
		return Written{}, err
	}
	chose := ""
	if ring == Choose {
		chose = Chose
	}
	if err := packed(said, written, chose); err != nil {
		return Written{}, err
	}
	return written, nil
}

// Pack is the tune file WriteNamed writes, without the packing report: a
// set reports its tunes once their rings are chosen for it.
func Pack(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	return PackPeriod(columns, sources, frameRate, unit, 1, ring, packers, said, name)
}

// PackPeriod is the same at a period multiple of multiple.
func PackPeriod(columns Columns, sources *Sources, frameRate, unit, multiple, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	if frameRate < 1 || frameRate > MostRate {
		return Written{}, fmt.Errorf("a frame rate of %d, and the frame rate is a"+
			" word, 1 to %d", frameRate, MostRate)
	}
	frames := len(columns.Column[0])
	if frames > MostRows {
		return Written{}, tooManyRows(frames)
	}
	repeat := columns.Repeat
	live := Live(columns.Column)
	columnCount := len(columns.Column)
	chosen := ring == Choose
	unit, rings := packingRings(frames, repeat, unit, multiple, ring, live, columnCount,
		packedAs(packers), said)
	// The copies search is the most of a packing's time, so every ring is
	// tried with the first packer alone, and the two that come to the least
	// with every packer, where there is a second.
	tried := 1
	if len(packers) > 1 && len(rings) > 1 {
		tried = 2
	}
	total := 0
	if len(packers) > 1 || !chosen {
		total = live * len(packers) * tried
	}
	if chosen {
		total += live * len(rings)
	}
	count := &watched{said: said, total: total}
	first := []dtx.Packer{around(packers[0], count)}
	every := make([]dtx.Packer, len(packers))
	for i, packer := range packers {
		every[i] = around(packer, count)
	}
	var table []byte
	at := 0
	least := -1
	plain := map[int]Packed{}
	if chosen {
		var err error
		plain, err = Candidates(columns.Column, frames, repeat, unit, multiple, rings, first[0],
			said)
		if err != nil {
			return Written{}, err
		}
		// in ring order, and the sort is stable: of two that come to the
		// same, the smaller ring is first
		cheapest := sortedRings(plain)
		cost := func(one int) int { return len(plain[one].Table) + plain[one].State }
		sort.SliceStable(cheapest, func(a, b int) bool {
			return cost(cheapest[a]) < cost(cheapest[b])
		})
		least, table, at = cost(cheapest[0]), plain[cheapest[0]].Table, cheapest[0]
		if tried > len(cheapest) {
			tried = len(cheapest)
		}
		// With one packer the pass above is the packing: its least is the
		// table.
		if len(packers) > 1 {
			rings, least = cheapest[:tried], -1
		} else {
			rings = nil
		}
	}
	for _, one := range rings {
		made, err := packTable(columns.Column, frames, repeat, unit, multiple, one, every)
		if err != nil {
			return Written{}, err
		}
		state, err := State(made)
		if err != nil {
			return Written{}, err
		}
		if cost := len(made) + state; least < 0 || cost < least ||
			cost == least && one < at {
			least, table, at = cost, made, one
		}
	}
	all := sources.All()
	tables := make([][]byte, len(all))
	sourceRows := 0
	sourceBytes := 0
	for i, one := range all {
		built, err := dtx.NewTable(one.Rows(), one.Repeat, 1, one.Columns)
		if err != nil {
			return Written{}, err
		}
		tables[i] = dtx.WriteDtx1(built)
		sourceRows += one.Rows()
		sourceBytes += len(tables[i])
	}
	named := namedBytes(name)
	version := VersionOf(columns.Effects)
	index := IndexAt(version)
	// Copy from frame is index entry S, after the tables (SPEC.md 3.1.7).
	entries := len(tables)
	if HasCopies(columns.Effects) {
		entries++
	}
	after := index + 4*entries
	nameAt := 0
	if len(named) != 0 {
		nameAt = after
	}
	here := Align(after + len(named))
	// Place the transformations after the name, then the version 11 cut
	// index, and the table after both. The table then ends at source
	// 1, as in version 9 (SPEC.md 3.4.3, 3.5.3).
	maps := HasMapping(columns.Effects)
	transformationsAt := here
	var block []byte
	if maps {
		block = transformationBlock(columns.Transformations)
		here = Align(here + len(block))
	}
	cutsAt := here
	var cuts []byte
	if HasCuts(columns.Effects) {
		cuts = CutIndex(columns.Cuts)
		here = Align(here + len(cuts))
	}
	claimsAt := here
	var claims []byte
	if version == VersionClaim {
		claims = columns.Claims.Bytes()
		here = Align(here + len(claims))
	}
	tableAt := here
	here = Align(here + len(table))
	sourceAt := make([]int, len(tables))
	for i := range tables {
		sourceAt[i] = here
		here = Align(here + len(tables[i]))
	}
	file := make([]byte, here)
	copy(file, Magic)
	PutWord(file, 4, version)
	PutWord(file, FrameRateAt, frameRate)
	file[EffectsAt] = byte(columns.Effects)
	file[CountAt] = byte(entries)
	// In version 16 the word at 10 marks the sync beside the name's offset,
	// as the bound tune does (SPEC.md 3.3).
	marks := 0
	if version == VersionClaim && HasSyncs(columns.Effects) {
		marks |= SyncMark
	}
	if version == VersionClaim && HasLengths(columns.Effects) {
		marks |= LengthMark
	}
	if HasBar(columns.Effects) {
		marks |= BarMark
	}
	PutWord(file, NameAt, nameAt|marks)
	PutLong(file, TableAt, tableAt)
	if version == VersionClaim {
		PutLong(file, ClaimsAt, claimsAt)
		copy(file[claimsAt:], claims)
	}
	if maps {
		PutLong(file, TransformationsAt, transformationsAt)
		copy(file[transformationsAt:], block)
	}
	if HasCuts(columns.Effects) {
		PutLong(file, CutsAt, cutsAt)
		copy(file[cutsAt:], cuts)
	}
	copy(file[nameAt:], named)
	for i := range tables {
		entry := sourceAt[i]
		if all[i].Counted {
			entry |= Counted
		}
		PutLong(file, index+4*i, entry)
	}
	copy(file[tableAt:], table)
	for i := range tables {
		copy(file[sourceAt[i]:], tables[i])
	}
	if repeat > frames {
		repeat = frames
	}
	return Written{File: file, Repeat: repeat, Table: table, Frames: frames, Unit: unit,
		Multiple: multiple, Sources: len(tables), SourceRows: sourceRows,
		SourceBytes: sourceBytes, Plain: plain}, nil
}

// transformationBlock encodes from offset 0: word T, then T long
// offsets relative to the block. Each aligned table has a word E
// followed by E byte entries (SPEC.md 3.4).
func transformationBlock(tables [][]byte) []byte {
	at := make([]int, len(tables))
	here := Align(2 + 4*len(tables))
	for n, table := range tables {
		at[n] = here
		here = Align(here + 2 + len(table))
	}
	block := make([]byte, here)
	PutWord(block, 0, len(tables))
	for n, table := range tables {
		PutLong(block, 2+4*n, at[n])
		PutWord(block, at[n], len(table))
		copy(block[at[n]+2:], table)
	}
	return block
}

// CutIndex is the cut index from offset 0: a word U, then each cut's first
// row and last row, a long each (SPEC.md 3.5.2).
func CutIndex(cuts []Cut) []byte {
	index := make([]byte, 2+8*len(cuts))
	PutWord(index, 0, len(cuts))
	for n, one := range cuts {
		PutLong(index, 2+8*n, one.First)
		PutLong(index, 6+8*n, one.Last)
	}
	return index
}

// Candidates is the table packed with packer through each of rings, by
// ring. A ring with no period at this unit and period multiple is left
// out, with a note (DTX abi.md 4): at a unit of 4 a period divides by 4.
// Where no ring has a period it is an error: DTX's message where there is
// one ring, as DTX6 has.
func Candidates(column [][]byte, frames, repeat, unit, multiple int, rings []int,
	packer dtx.Packer, said *report.Report) (map[int]Packed, error) {
	plain := map[int]Packed{}
	for _, one := range rings {
		made, err := packTable(column, frames, repeat, unit, multiple, one,
			[]dtx.Packer{packer})
		state := 0
		if err == nil {
			state, err = State(made)
		}
		if err != nil && len(rings) == 1 {
			return nil, err
		}
		if err != nil {
			said.Note(fmt.Sprintf("a ring of %d has no period at unit %d", one, unit))
			continue
		}
		plain[one] = Packed{Table: made, State: state}
	}
	if len(plain) == 0 {
		return nil, fmt.Errorf("no ring the writer chooses among has a period"+
			" at unit %d (DTX abi.md 4)", unit)
	}
	return plain, nil
}

// RingsOf is the rings the writer chooses among for a table of that many
// columns packed at that unit and period multiple, live of them live: each
// of RingsAt the player reaches.
func RingsOf(live, columns, unit, multiple int) []int {
	var rings []int
	for _, one := range RingsAt(columns, unit, multiple) {
		if one <= ReachOf(live) {
			rings = append(rings, one)
		}
	}
	return rings
}

// sortedRings is the rings of plain, in ascending order.
func sortedRings(plain map[int]Packed) []int {
	rings := make([]int, 0, len(plain))
	for one := range plain {
		rings = append(rings, one)
	}
	sort.Ints(rings)
	return rings
}

// WithTable is the tune file with table in place of its table, every
// other part as it is: the source tables after it move by what the table's
// length moves them, and the index records where each now begins; the entry
// of copy from frame stays 0 (SPEC.md 3.1.7, 3.3).
func WithTable(file, table []byte) []byte {
	tableAt := GetLong(file, TableAt)
	count := int(file[CountAt])
	if HasCopies(int(file[EffectsAt])) {
		count--
	}
	index := IndexAt(GetWord(file, 4))
	from := len(file)
	if count > 0 {
		from = GetLong(file, index) &^ Counted
	}
	to := Align(tableAt + len(table))
	out := make([]byte, to+len(file)-from)
	copy(out, file[:tableAt])
	copy(out[tableAt:], table)
	copy(out[to:], file[from:])
	for i := 0; i < count; i++ {
		entry := GetLong(out, index+4*i)
		PutLong(out, index+4*i, (entry&^Counted)+to-from|entry&Counted)
	}
	return out
}

// packTable is the columns as a DTX3 file, packed, or as a DTX4 to DTX6
// file where the first packer is a Maat.
func packTable(column [][]byte, frames, repeat, unit, multiple, ring int,
	packers []dtx.Packer) ([]byte, error) {
	table, err := dtx.NewTable(frames, min(repeat, frames), 1, column)
	if err != nil {
		return nil, err
	}
	if maat, ok := packers[0].(Maat); ok {
		if maat.count != nil {
			live := int64(Live(column))
			maat.count.said.Progress("packing the columns",
				int(maat.count.done.Add(live)-live), maat.count.total)
		}
		switch maat.DTX {
		case dtx.DTX6:
			return dtx.WriteDtx6Period(table, unit, dtx.DepthDtx5, multiple)
		case dtx.DTX5:
			return dtx.WriteDtx5Period(table, unit, ring, maat.Cap, dtx.DepthDtx5, multiple)
		}
		return dtx.WriteDtx4Period(table, unit, ring, maat.Cap, multiple)
	}
	return dtx.WriteDtx3Period(table, packers, unit, ring, multiple)
}

// Payload is the payload of a tune's table, under DTX3 to DTX6 (DTX
// SPEC.md 2.4 to 2.7): the variant, the ring, the unit, the period
// multiple, the cap of DTX4 and DTX5 or 0, D of DTX5 and DTX6 or 0, a
// constant column's value in its column, and a live column's stream bytes
// in its column, -1 in a constant column's.
type Payload struct {
	Variant   int
	Ring      int
	Unit      int
	Multiple  int
	Cap       int
	Depth     int
	Constants []uint32
	Bytes     []int
}

// Live returns the live columns.
func (p Payload) Live() int {
	live := 0
	for _, b := range p.Bytes {
		if b >= 0 {
			live++
		}
	}
	return live
}

// IsLive reports whether column c is live.
func (p Payload) IsLive(c int) bool {
	return p.Bytes[c] >= 0
}

// PayloadOf returns the Payload of the DTX3 to DTX6 table table.
func PayloadOf(table []byte) (Payload, error) {
	header, err := dtx.ReadHeader(table)
	if err != nil {
		return Payload{}, err
	}
	size := len(table) - dtx.HeaderLength
	if header.Variant != dtx.DTX3 {
		p, err := dtx.ReadPayload4(table, header)
		if err != nil {
			return Payload{}, err
		}
		bytes := make([]int, len(p.Map))
		for c := range bytes {
			bytes[c] = -1
			if p.IsLive(c) {
				bytes[c] = p.Bytes(p.Map[c], size)
			}
		}
		depth := 0
		if header.Variant != dtx.DTX4 {
			depth = p.Depth
		}
		return Payload{header.Variant, p.Ring, p.Unit, p.Multiple, p.Cap, depth, p.Constants,
			bytes}, nil
	}
	p, err := dtx.ReadPayload3(table, header)
	if err != nil {
		return Payload{}, err
	}
	bytes := make([]int, len(p.Map))
	for c := range bytes {
		bytes[c] = -1
		if p.IsLive(c) {
			bytes[c] = p.Bytes(p.Map[c], size)
		}
	}
	return Payload{dtx.DTX3, p.Ring, p.Unit, p.Multiple, 0, 0, p.Constants, bytes}, nil
}

// State is the state block a reader of this table needs, in bytes, as
// the format block of its image defines it (DTX abi.md 1).
func State(table []byte) (int, error) {
	header, err := dtx.ReadHeader(table)
	if err != nil {
		return 0, err
	}
	return pack.AnyStateBytes(table, header)
}

// Live is the columns whose values change, which DTX3 to DTX6 pack:
// every other is constant and is its value.
func Live(column [][]byte) int {
	live := 0
	for _, c := range column {
		if liveColumn(c) {
			live++
		}
	}
	return live
}

func liveColumn(column []byte) bool {
	for _, b := range column {
		if b != column[0] {
			return true
		}
	}
	return false
}

// packingRings selects the unit and the rings for a tune whose table is
// of that variant.
func packingRings(frames, repeat, unit, multiple, ring, live, columns int, variant Variant,
	said *report.Report) (int, []int) {
	// The tools pad before this step (SPEC.md 6, rule 6). A table that
	// does not divide packs at unit 1.
	if unit > 1 && (frames%unit != 0 || (repeat < frames && repeat%unit != 0)) {
		what := fmt.Sprintf("the repeat row %d", repeat)
		if frames%unit != 0 {
			what = fmt.Sprintf("the row count %d", frames)
		}
		said.Note(fmt.Sprintf("packed at unit 1: %s does not divide by %d", what, unit))
		unit = 1
	}
	if ring == Choose {
		return unit, variant.ringsOf(live, columns, unit, multiple)
	}
	at := variant.ringOf(ring, live, columns, unit, multiple)
	if at != ring {
		said.Note(variant.ringNote(at))
	}
	return unit, []int{at}
}

// PlainJobs visits the live columns at the rings the tune writer tries at
// that period multiple. The callback receives the same arguments as a DTX
// packer.
func PlainJobs(columns Columns, unit, multiple, ring int,
	visit func([]byte, int, int, int) error) error {
	frames := len(columns.Column[0])
	unit, rings := packingRings(frames, columns.Repeat, unit, multiple, ring,
		Live(columns.Column), len(columns.Column), DTX3, report.Of(false))
	if unit != 1 && unit != 2 && unit != 4 {
		return fmt.Errorf("unsupported packing unit %d", unit)
	}
	table, err := dtx.NewTable(frames, min(columns.Repeat, frames), 1, columns.Column)
	if err != nil {
		return err
	}
	loop, err := dtx.Loop(table, unit)
	if err != nil {
		return err
	}
	for _, column := range columns.Column {
		if liveColumn(column) {
			for _, ring := range rings {
				if err := visit(column, unit, ring, loop); err != nil {
					return err
				}
			}
		}
	}
	return nil
}

// ReachOf is the widest ring the player reaches with live live columns: the
// last slot is that many less one rings past the first, through a 16-bit
// displacement, and DTX3 bounds a ring at 32,512. DTX4 and DTX5 bound it
// at 32,768, and a DTX4 or DTX5 table is bound at DTX3's ring as well, so
// the rings of a writer are the same under each. The one ring of DTX6 is
// within the reach of any row.
func ReachOf(live int) int {
	if live < 2 || Reach/(live-1) > dtx.MaxRingDtx3 {
		return dtx.MaxRingDtx3
	}
	return Reach / (live - 1)
}

// watched counts how far through the packing a write is: the count runs
// over each pack of a live column. DTX packs the columns at once, so the
// count is one every pack shares.
type watched struct {
	said  *report.Report
	total int
	done  atomic.Int64
}

// counted is a packer that reports through a watched count.
type counted struct {
	inner dtx.Packer
	count *watched
}

func (c counted) Pack(column []byte, unit, ring, loop int) ([]byte, error) {
	c.count.said.Progress("packing the columns", int(c.count.done.Add(1)-1), c.count.total)
	return c.inner.Pack(column, unit, ring, loop)
}

func (c counted) Copies() bool {
	return c.inner.Copies()
}

// around is packer reporting through count: a Maat advances it by a
// table, since DTX packs the live columns in one call.
func around(packer dtx.Packer, count *watched) dtx.Packer {
	if maat, ok := packer.(Maat); ok {
		maat.count = count
		return maat
	}
	return counted{inner: packer, count: count}
}

// packed says what the packing came to, a column at a time and in all.
func packed(said *report.Report, written Written, chose string) error {
	if !said.Says() {
		return nil
	}
	table, frames := written.Table, written.Frames
	header, err := dtx.ReadHeader(table)
	if err != nil {
		return err
	}
	columns := header.Columns
	effects := Marked(written.File)
	payload, err := PayloadOf(table)
	if err != nil {
		return err
	}
	state, err := State(table)
	if err != nil {
		return err
	}
	chosen := chose
	if payload.Variant == dtx.DTX6 {
		chosen = ""
	}
	multiple := ""
	if payload.Multiple > 1 {
		multiple = fmt.Sprintf(" and period multiple %d", payload.Multiple)
	}
	said.Say(fmt.Sprintf("the table: %s of %s, %s, packed at unit %d%s through a ring of %d%s, %s",
		report.Count(columns, "column", "columns"), report.Count(frames, "row", "rows"),
		report.Count(columns*frames, "byte", "bytes"), written.Unit, multiple, payload.Ring,
		chosen,
		report.Count(payload.Live(), "live column", "live columns")) + variantOf(payload))
	for c := 0; c < columns; c++ {
		if !payload.IsLive(c) {
			said.Row(NameIn(c, effects), fmt.Sprintf("%7d -> constant %d", frames,
				payload.Constants[c]))
			continue
		}
		bytes := payload.Bytes[c]
		said.Row(NameIn(c, effects), fmt.Sprintf("%7d -> %6d bytes  (%5s%%)", frames, bytes,
			report.Fixed(100.0*float64(bytes)/float64(frames), 1)))
	}
	said.Say(fmt.Sprintf("the sources: %s of %s, %s",
		report.Count(written.Sources, "table", "tables"),
		report.Count(written.SourceRows, "row", "rows"),
		report.Count(written.SourceBytes, "byte", "bytes")))
	raw := columns * frames
	said.Say(fmt.Sprintf("packed %s into %d (%s%%), the state block %s, the file %s",
		report.Count(raw, "byte", "bytes"), len(table),
		report.Fixed(100.0*float64(len(table))/float64(raw), 1),
		report.Count(state, "byte", "bytes"),
		report.Count(len(written.File), "byte", "bytes")))
	return nil
}

// variantOf returns the text the table report adds for a DTX4 to DTX6
// table: the variant, the cap where the payload sets one, and D of DTX5
// and DTX6.
func variantOf(payload Payload) string {
	if payload.Variant == dtx.DTX3 {
		return ""
	}
	out := fmt.Sprintf(", as DTX%d", payload.Variant)
	if payload.Cap > 0 {
		out += fmt.Sprintf(" under a cap of %d", payload.Cap)
	}
	if payload.Depth > 0 {
		out += fmt.Sprintf(", D of %d", payload.Depth)
	}
	return out
}

// RingOf is the ring a table of that many columns packed at that unit and
// period multiple packs through: the multiple of the period nearest the one
// asked for, at least two periods and at most what the player reaches with
// live live columns.
func RingOf(ring, live, columns, unit, multiple int) int {
	period := PeriodAt(columns, unit, multiple)
	nearest := int((float64(ring)/float64(period))+0.5) * period
	if most := ReachOf(live) / period * period; nearest > most {
		nearest = most
	}
	if nearest < 2*period {
		nearest = 2 * period
	}
	return nearest
}

// ringsOf is RingsOf for a table of the variant: the one ring of DTX6, and
// otherwise the rings the writer chooses among.
func (v Variant) ringsOf(live, columns, unit, multiple int) []int {
	if v.DTX == dtx.DTX6 {
		return []int{dtx.RingDtx6}
	}
	return RingsOf(live, columns, unit, multiple)
}

// ringOf is RingOf for a table of the variant: under DTX6 its one ring.
func (v Variant) ringOf(ring, live, columns, unit, multiple int) int {
	if v.DTX == dtx.DTX6 {
		return dtx.RingDtx6
	}
	return RingOf(ring, live, columns, unit, multiple)
}

// Align rounds an offset up to a long.
func Align(at int) int {
	return (at + 3) &^ 3
}

// PutWord writes a 16-bit value, most significant byte first.
func PutWord(b []byte, at, value int) {
	b[at] = byte(value >> 8)
	b[at+1] = byte(value)
}

// PutLong writes a 32-bit value, most significant byte first.
func PutLong(b []byte, at, value int) {
	PutWord(b, at, int(uint32(value)>>16))
	PutWord(b, at+2, value)
}

// GetWord reads a 16-bit value.
func GetWord(b []byte, at int) int {
	return int(b[at])<<8 | int(b[at+1])
}

// GetLong reads a 32-bit value.
func GetLong(b []byte, at int) int {
	return GetWord(b, at)<<16 | GetWord(b, at+2)
}

// File contains decoded metadata, packed DTX3 to DTX6 table and the
// table it unpacks to, sources and optional transformation entries.
// Versions below 10 have an empty transformation list (SPEC.md 3.3, 3.4).
// The sources are the tables; in version 12 copy from frame is source S,
// after them, and has none (3.1.7).
type File struct {
	Version         int
	FrameRate       int
	Effects         int
	Packed          []byte
	Table           *dtx.Table
	Sources         []*dtx.Table
	Counted         []bool
	Transformations [][]byte
	Cuts            []Cut
	Claims          Claims
}

// WithClaims is the tune with list in place of its claim list, the list a
// tool fills in for the implicit timers (doc/claims.md 4.3).
func (f File) WithClaims(list Claims) File {
	f.Claims = list
	if list.Empty() {
		f.Effects &^= ClaimList
	} else {
		f.Effects |= ClaimList
	}
	return f
}

// Copies is whether a row starts copy from frame, source S (SPEC.md 3.1.7).
func (f File) Copies() bool {
	return HasCopies(f.Effects)
}

// Count is S, the source count: the tables, and copy from frame where a row
// starts it (SPEC.md 3.1.7, 3.3).
func (f File) Count() int {
	if f.Copies() {
		return len(f.Sources) + 1
	}
	return len(f.Sources)
}

// Mapping is the table's mapping column of effect i, or -1 where it has
// none.
func (f File) Mapping(i int) int {
	return MappingColumnOf(f.Effects, i)
}

// CutColumn is the table's cut column of effect i, or -1 where it has
// none.
func (f File) CutColumn(i int) int {
	return CutColumnOf(f.Effects, i)
}

// Marked is the effects byte of a tune file, with the bits above it of
// the marks of the word at 10 in version 16: the sync length columns and
// the bar column (SPEC.md 3.3).
func Marked(file []byte) int {
	effects := int(file[EffectsAt])
	if GetWord(file, 4) == VersionClaim {
		marks := GetWord(file, NameAt)
		if marks&LengthMark != 0 {
			effects |= Lengths
		}
		if marks&BarMark != 0 {
			effects |= Bar
		}
	}
	return effects
}

// Read is the tune file in those bytes.
func Read(file []byte) (File, error) {
	if len(file) < HeaderLength || string(file[:4]) != string(Magic) {
		return File{}, errors.New("not a YMXR file")
	}
	version := GetWord(file, 4)
	// SPEC.md 3.3.5: versions 3 to 6 have a DTX2 table, which a player of
	// this version reads wrongly, and the tools write the tune again from
	// what it was converted from.
	if version >= VersionDtx2 && version <= VersionDtx2Last {
		return File{}, fmt.Errorf("version %d has a DTX2 table, and this reads %s: write"+
			" the tune again with ym-to-ymxr or ymxs-to-ymxr", version, Reads)
	}
	if !ReadsVersion(version) {
		return File{}, fmt.Errorf("version %d is not %s", version, Reads)
	}
	effects := int(file[EffectsAt])
	// SPEC.md 3.3: bit 5 of the effects used is 1 in version 10, either in
	// versions 11 to 13, and 0 in versions 7 to 9; bit 6 is 1 in version 11,
	// either in versions 12 and 13, and 0 in every other version; bit 7 is 1
	// in version 12, either in version 13, and 0 in every other version.
	maps := HasMapping(effects)
	if version == Version && !maps || version < Version && maps {
		return File{}, fmt.Errorf("version %d with bit 5 of the effects used %s", version,
			setOrClear(maps))
	}
	cutting := HasCuts(effects)
	if version == VersionCut && !cutting || version < VersionCut && cutting {
		return File{}, fmt.Errorf("version %d with bit 6 of the effects used %s", version,
			setOrClear(cutting))
	}
	copies := HasCopies(effects)
	if version == VersionCopy && !copies || version < VersionCopy && copies {
		return File{}, fmt.Errorf("version %d with bit 7 of the effects used %s", version,
			setOrClear(copies))
	}
	if version >= VersionCut && len(file) < CutsAt+4 ||
		version == VersionClaim && len(file) < ClaimsAt+4 {
		return File{}, errors.New("not a YMXR file")
	}
	var transformations [][]byte
	if maps {
		read, err := readTransformations(file)
		if err != nil {
			return File{}, err
		}
		transformations = read
	}
	var cuts []Cut
	if cutting {
		read, err := ReadCuts(file, GetLong(file, CutsAt))
		if err != nil {
			return File{}, err
		}
		cuts = read
	}
	var claims Claims
	if version == VersionClaim {
		read, err := ReadClaims(file, GetLong(file, ClaimsAt))
		if err != nil {
			return File{}, err
		}
		claims = read
	}
	// In version 16 bits 15 and 14 of the word at 10 mark a tune that syncs
	// a voice and a table with the sync length columns (SPEC.md 3.3).
	marks := 0
	if version == VersionClaim {
		marks = GetWord(file, NameAt)
	}
	index := IndexAt(version)
	count := int(file[CountAt])
	// SPEC.md 3.3.4: the source index is read against the file's length
	// before the table, which ends at its first entry
	if index+4*count > len(file) {
		return File{}, fmt.Errorf("the source index at %d is outside the file", index)
	}
	// SPEC.md 3.1.7: where bit 7 is set index entry S is copy from frame, 0,
	// and every entry before it is the offset of a table.
	if copies && (count == 0 || GetLong(file, index+4*(count-1)) != 0) {
		return File{}, fmt.Errorf("version %d with source %d other than copy from frame",
			version, count)
	}
	tables := count
	if copies {
		tables--
		for i := 0; i < tables; i++ {
			if GetLong(file, index+4*i) == 0 {
				return File{}, fmt.Errorf("source %d is copy from frame, and copy from"+
					" frame is source %d", i+1, count)
			}
		}
	}
	tableAt := GetLong(file, TableAt)
	end := len(file)
	if tables != 0 {
		end = GetLong(file, index) &^ Counted
	}
	if tableAt < 0 || end > len(file) || tableAt > end {
		return File{}, fmt.Errorf("the table is at %d to %d, and the file has %d"+
			" bytes", tableAt, end, len(file))
	}
	packed := file[tableAt:end]
	variant := 0
	if len(packed) > 3 {
		variant = int(packed[3])
	}
	if variant < dtx.DTX3 || variant > dtx.DTX6 {
		return File{}, fmt.Errorf("the table is DTX%d, and a tune's table is DTX3 to"+
			" DTX6 (SPEC.md 3.3.3)", variant)
	}
	// The shape is read off the header before the payload: a DTX3 to DTX6
	// payload's map is a byte a column, so a table of another C reads as no
	// payload at all (DTX, SPEC.md 2.4 to 2.7).
	shape, err := dtx.ReadHeader(packed)
	if err != nil {
		return File{}, err
	}
	marked := 0
	if marks&LengthMark != 0 {
		marked = Lengths
	}
	// and bit 13 the bar column
	if marks&BarMark != 0 {
		marked |= Bar
	}
	columns := ColumnsOf(version, effects|marked)
	if shape.Columns != columns || shape.Width != 1 {
		return File{}, fmt.Errorf("the table is %d columns of %d bytes, and a tune's"+
			" table is %d of one (SPEC.md 3.3.3)", shape.Columns, shape.Width, columns)
	}
	// A payload that loops is a few bytes for any R, so R is read against
	// the most before a column is unpacked.
	if shape.Rows > MostRows {
		return File{}, tooManyRows(shape.Rows)
	}
	table, err := dtx.Read(packed)
	if err != nil {
		return File{}, err
	}
	if version == VersionClaim {
		if err := owners(claims, table.Rows(), table.Repeat()); err != nil {
			return File{}, err
		}
	}
	var sources []*dtx.Table
	var counted []bool
	for i := 0; i < tables; i++ {
		entry := GetLong(file, index+4*i)
		at := entry &^ Counted
		counted = append(counted, entry&Counted != 0)
		to := len(file)
		if i+1 < tables {
			to = GetLong(file, index+4*(i+1)) &^ Counted
		}
		if at < 0 || to > len(file) || at > to {
			return File{}, fmt.Errorf("source %d is at %d to %d, and the file has"+
				" %d bytes", i+1, at, to, len(file))
		}
		source, err := dtx.Read(file[at:to])
		if err != nil {
			return File{}, err
		}
		// SPEC.md 3.1.3: a source is one, two or three columns of one byte,
		// the row shape the target that runs it reads (2.1). A wider value
		// is a later version's, and the player would read its rows a byte
		// at a time and play something else, so it is rejected here as a
		// tune of another version is.
		if source.Columns() < 1 || source.Columns() > 3 || source.Width() != 1 {
			return File{}, fmt.Errorf("source %d is %d columns of %d bytes, and a"+
				" source is one, two or three columns of one (SPEC.md 3.1)", i+1,
				source.Columns(), source.Width())
		}
		sources = append(sources, source)
	}
	// SPEC.md 3.3.5: versions 13 to 15 are tunes that sync a voice, 14 one
	// whose bit 4 of a coarse column is a sync length and 15 one with the
	// sync length columns, which the effects carry in the bits above their
	// byte; version 16 a tune with a claim list, and the two others as bits
	// 15 and 14 of the word at 10 mark them.
	if version == VersionClaim {
		effects |= ClaimList | marked
		if marks&SyncMark != 0 {
			effects |= Syncs
		}
	} else {
		if version >= VersionSync {
			effects |= Syncs
		}
		if version == VersionEven {
			effects |= Evens
		}
		if version == VersionLength {
			effects |= Lengths
		}
	}
	return File{Version: version, FrameRate: GetWord(file, FrameRateAt),
		Effects: effects, Packed: packed, Table: table, Sources: sources,
		Counted: counted, Transformations: transformations, Cuts: cuts,
		Claims: claims}, nil
}

func tooManyRows(rows int) error {
	return fmt.Errorf("the table is %d rows, and a tune's table is %d at most (SPEC.md"+
		" 3.3.3)", rows, MostRows)
}

// ReadClaims reads the claim list at at, that of a tune file of version 16
// or of a bound tune, in validation order: its first four bytes, the
// entries' bytes, the claims at init, then each entry in order, its effect,
// its change and its place after the entry before it (SPEC.md 3.3.4, 3.6).
func ReadClaims(file []byte, at int) (Claims, error) {
	if at < 0 || at+ClaimHead > len(file) {
		return Claims{}, fmt.Errorf("the claim list at %d is outside the file", at)
	}
	n := GetWord(file, at)
	if at+ClaimHead+ClaimEntryBytes*n > len(file) {
		return Claims{}, fmt.Errorf("the claim list at %d is outside the file", at)
	}
	init := int(file[at+2])
	spare := int(file[at+3])
	if init > 15 || spare != 0 {
		return Claims{}, fmt.Errorf("the claim list begins with %d and %d, and a claim at"+
			" init is of effects 0 to 3 and the byte after it 0", init, spare)
	}
	entries := make([]ClaimEntry, 0, n)
	for k := 1; k <= n; k++ {
		entry := at + ClaimHead + ClaimEntryBytes*(k-1)
		row := GetLong(file, entry)
		effect := int(file[entry+4])
		change := int(file[entry+5])
		if effect > 3 || change > 1 {
			return Claims{}, fmt.Errorf("entry %d of the claim list is effect %d and"+
				" change %d, and an entry is of effect 0 to 3, a claim 0 or a restore 1",
				k, effect, change)
		}
		next := ClaimEntry{Row: row, Effect: effect, Restore: change == 1}
		if len(entries) > 0 && compareEntries(entries[len(entries)-1], next) >= 0 {
			return Claims{}, fmt.Errorf("entry %d of the claim list comes before entry %d:"+
				" the entries are in row order, and within a row the restores before the"+
				" claims, effects 0 to 3", k, k-1)
		}
		entries = append(entries, next)
	}
	return Claims{Init: init, Entries: entries}, nil
}

// owners reads each entry of the claim list against the table: its row
// below R, and which of the host and the tune has the timer it claims or
// restores, read in the list's order from init; then, in a tune that
// repeats, which has each timer after the last row's call against the
// frame of the repeat row in the first pass (SPEC.md 3.3.4, 3.6).
func owners(claims Claims, rows, repeat int) error {
	tune := claims.Init
	for k, entry := range claims.Entries {
		if entry.Row >= rows {
			return fmt.Errorf("entry %d of the claim list is at row %d, and the table"+
				" has %d rows", k+1, entry.Row, rows)
		}
		bit := 1 << entry.Effect
		has := tune&bit != 0
		if has != entry.Restore {
			verb, who := "restores", "host"
			if has {
				verb, who = "claims", "tune"
			}
			return fmt.Errorf("entry %d of the claim list %s the timer of effect %d at"+
				" row %d, which the %s has already", k+1, verb, entry.Effect, entry.Row,
				who)
		}
		tune ^= bit
	}
	if repeat >= rows {
		return nil
	}
	// the frame of row RR in the first pass reads the timers as the calls
	// before it left them
	before := claims.Init
	for _, entry := range claims.Entries {
		if entry.Row < repeat {
			before ^= 1 << entry.Effect
		}
	}
	for i := 0; i < 4; i++ {
		bit := 1 << i
		if tune&bit != before&bit {
			after, at := "host", "tune"
			if tune&bit != 0 {
				after, at = "tune", "host"
			}
			return fmt.Errorf("the %s has the timer of effect %d after the last row, and"+
				" the %s at the repeat row", after, i, at)
		}
	}
	return nil
}

func setOrClear(set bool) string {
	if set {
		return "set"
	}
	return "clear"
}

// ReadCuts reads the cut index at at, that of a tune file or of a bound
// tune, in validation order: the word U, its count, the 8U bytes after it,
// then each cut's two rows in number order (SPEC.md 3.3.4, 3.5).
func ReadCuts(file []byte, at int) ([]Cut, error) {
	if at < 0 || at+2 > len(file) {
		return nil, fmt.Errorf("the cut index at %d is outside the file", at)
	}
	count := GetWord(file, at)
	if count < 1 || count > MostCuts {
		return nil, fmt.Errorf("the file has %d cuts, and a version %d file has 1 to %d",
			count, VersionCut, MostCuts)
	}
	if at+2+8*count > len(file) {
		return nil, fmt.Errorf("the cut index at %d is outside the file", at)
	}
	cuts := make([]Cut, count)
	for n := 1; n <= count; n++ {
		first := GetLong(file, at+2+8*(n-1))
		last := GetLong(file, at+6+8*(n-1))
		if last < first {
			return nil, fmt.Errorf("cut %d is rows %d to %d, and a cut ends at or after the"+
				" row it begins at", n, first, last)
		}
		cuts[n-1] = Cut{First: first, Last: last}
	}
	return cuts, nil
}

// readTransformations reads the transformations of a file with mapping
// columns in validation order: header offset, index bounds and count,
// then each table's bounds and entry count in number order (SPEC.md
// 3.3.4). Offsets are unsigned and checked before reading entries.
func readTransformations(file []byte) ([][]byte, error) {
	// the header of version 10 has the long at 16 before the source index
	if len(file) < TransformationsAt+4 {
		return nil, errors.New("not a YMXR file")
	}
	at := GetLong(file, TransformationsAt)
	if at+2 > len(file) {
		return nil, fmt.Errorf("the transformation index at %d is outside the file", at)
	}
	count := GetWord(file, at)
	if count < 1 || count > MostTransformations {
		return nil, fmt.Errorf("the file has %d transformations, and a version %d file"+
			" has 1 to %d", count, Version, MostTransformations)
	}
	if at+2+4*count > len(file) {
		return nil, fmt.Errorf("the transformation index at %d is outside the file", at)
	}
	tables := make([][]byte, count)
	for n := 1; n <= count; n++ {
		table := at + GetLong(file, at+2+4*(n-1))
		if table+2 > len(file) {
			return nil, fmt.Errorf("transformation %d at %d is outside the file", n, table)
		}
		entries := GetWord(file, table)
		if entries < 1 || entries > MostEntries {
			return nil, fmt.Errorf("transformation %d has %d entries, and a"+
				" transformation has 1 to %d", n, entries, MostEntries)
		}
		if table+2+entries > len(file) {
			return nil, fmt.Errorf("transformation %d at %d is outside the file", n, table)
		}
		tables[n-1] = append([]byte(nil), file[table+2:table+2+entries]...)
	}
	return tables, nil
}
