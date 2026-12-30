package ymxr

import (
	"errors"
	"fmt"
	"slices"
	"sort"
	"strings"
	"sync/atomic"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/pack"
	"github.com/odipar/dtx/go/st4"
	"github.com/odipar/maat/go/maat"

	"github.com/odipar/ymxr/go/report"
)

// A tune file (SPEC.md 3.3) has, in this order: the header, the index of the
// sources, the name, the optional transformations, cuts and claim list, the
// DTX3 to DTX7 table of the tune, and a DTX1 table for each source. SPEC.md
// 3.3 has the offset of each field. A block begins on a long, and offsets are
// from the first byte of the file, except for those inside the transformation
// index.
//
// The file only has data. To play it, bind it first, which adds DTX's reader
// (doc/BINARIES.md).

// Magic is the first four bytes of a tune file.
var Magic = []byte{'Y', 'M', 'X', 'R'}

// Version is the version with transformations and without cuts. The table has
// the four mapping columns, and the header the offset of the transformation
// index, at 16 (SPEC.md 3.3.5).
const Version = 0x000A

// VersionCut is the version with a cut 1 to 127. The table has four cut
// columns, after the mapping columns if there are any, and the header the
// offset of the cut index, at 20 (SPEC.md 3.3.5).
const VersionCut = 0x000B

// VersionCopy is the version with copy from frame and without a sync. The
// header is that of version 11. The mapping and the cut columns are there if
// bits 5 and 6 of the effects used are set. Entry S of the source index is 0
// (SPEC.md 3.1.7, 3.3.5).
const VersionCopy = 0x000C

// VersionSync is the version with a sync, at a frame or by a sync target,
// with all sync lengths 1. The header is that of version 12, and bit 7 of the
// effects used is set if there is copy from frame. Bit 5 of the coarse
// columns is read in every row (SPEC.md 1.12, 3.3.5).
const VersionSync = 0x000D

// VersionEven is version 13 with a sync length of 1 or 2 in bit 4 of the
// coarse columns. A reader reads it, but a writer writes version 15 instead
// (SPEC.md 1.12.2, 3.3.5).
const VersionEven = 0x000E

// VersionLength is the version with a sync length above 1. It is version 13
// with three sync length columns, after the mapping and cut columns (SPEC.md
// 1.12.2, 3.3.5).
const VersionLength = 0x000F

// VersionClaim is the first version with a claim list or a bar column. The
// header has the offset of the claim list at 24, and the source index begins
// at 28. Bits 15 to 13 of the word at 10 are marks for syncs, sync length
// columns and the bar column (SPEC.md 3.3.5, 3.6).
const VersionClaim = 0x0010

// VersionPitch is the version with twelve pitch columns and a pitch block. The
// header has the offset of that block at 28, and the source index begins at 32.
// The rest is as in version 16 (SPEC.md 1.14, 3.3.5, 3.7).
const VersionPitch = 0x0011

// VersionPitchCut is the highest version, with a cut or a deferred start on a
// pitch source. The rest is as in version 17 (SPEC.md 1.11.1, 3.3.5, 3.7).
const VersionPitchCut = 0x0012

// From version 16 on, the marks in the word at 10: the tune has a sync, the
// table has sync length columns, the table has a bar column. The other bits
// are the offset of the name (SPEC.md 3.3).
const (
	SyncMark   = 0x8000
	LengthMark = 0x4000
	BarMark    = 0x2000
	NameBits   = 0x1FFF
)

// Unmapped is the version of a tune without any of these: thirty columns and
// no transformation index. It can have deferred starts (SPEC.md 3.3.5).
const Unmapped = 0x0009

// VersionDeferred is the first version with deferred starts. A file of
// version 8 is read as one of version 9 (SPEC.md 3.3.5).
const VersionDeferred = 0x0008

// Oldest is the oldest version that a reader reads. In version 7, bit 3 of
// every control column is 0 (SPEC.md 3.3.5).
const Oldest = 0x0007

// Reads has the versions that a reader reads, as text for an error.
var Reads = fmt.Sprintf("%d, %d, %d, %d, %d, %d, %d, %d, %d, %d, %d or %d", Oldest,
	VersionDeferred, Unmapped, Version, VersionCut, VersionCopy, VersionSync, VersionEven,
	VersionLength, VersionClaim, VersionPitch, VersionPitchCut)

// ReadsVersion reports whether a reader reads this version.
func ReadsVersion(version int) bool {
	return version >= Oldest && version <= VersionPitchCut
}

// VersionOf returns the version of a tune with these effects, the lowest one
// that has what the tune uses (SPEC.md 3.3.5). It is 18 for a cut or a deferred
// start on a pitch source, 17 for a pitch target, 16 for a claim list or a bar
// column, 15 for a sync length above 1, 13 for a sync, 12 for copy from frame,
// 11 for a cut, 10 for a transformation, and otherwise 9. Only columns that
// were read from a file of version 14 have that version again.
func VersionOf(effects int) int {
	switch {
	case HasPitchCuts(effects):
		return VersionPitchCut
	case HasPitch(effects):
		return VersionPitch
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

// ColumnsOf returns the number of columns of a table of this version with
// these effects (SPEC.md 3.3.3). Versions 7 to 9 have 30 and version 10 has
// 34. From version 11 on there are 30, plus 4 for mappings, 4 for cuts, 12 for
// pitches, 3 for sync lengths and 1 for the bar, for those that the table has.
func ColumnsOf(version, effects int) int {
	switch version {
	case VersionLength:
		return ColumnCount(effects | Lengths)
	case VersionPitch, VersionPitchCut:
		return ColumnCount(effects | Pitches)
	case VersionCut, VersionCopy, VersionSync, VersionEven, VersionClaim:
		return ColumnCount(effects)
	case Version:
		return Mapped
	}
	return C
}

// VersionDtx2 and VersionDtx2Last are the first and the last version with a
// DTX2 table. A reader reports these with the tool that writes the tune again
// (SPEC.md 3.3.4).
const (
	VersionDtx2     = 0x0003
	VersionDtx2Last = 0x0006
)

// Counted is bit 31 of an entry of the source index: the rows of the source
// are whole bytes, without a marker, and the player counts them (SPEC.md
// 3.1).
const Counted = 1 << 31

// IndexAt returns the offset of the source index. It comes after the header,
// which is a long larger for each optional block: 16 in versions 7 to 9, 20
// in version 10, 24 in versions 11 to 15, 28 in version 16 and 32 in versions
// 17 and 18 (SPEC.md 3.3).
func IndexAt(version int) int {
	switch version {
	case VersionPitch, VersionPitchCut:
		return PitchAt + 4
	case VersionClaim:
		return ClaimsAt + 4
	case VersionCut, VersionCopy, VersionSync, VersionEven, VersionLength:
		return CutsAt + 4
	case Version:
		return TransformationsAt + 4
	}
	return HeaderLength
}

// The offsets of the header fields.
const (
	FrameRateAt = 6

	// MostRate is the highest frame rate that fits the word at FrameRateAt.
	// YMXS permits rates up to 2,147,483,647 (YMXS, SPEC.md 1.3), so a writer
	// must check this.
	MostRate = 65535

	// MostRows is the highest number of rows of a table (SPEC.md 3.3.3). A
	// tune structure has at most 1,048,576. Padding can add 192: 3 rows
	// before the repeat row, and three copies of a loop of 63 rows (SPEC.md
	// 6.3).
	MostRows  = 1<<20 + 192
	EffectsAt = 8
	CountAt   = 9
	NameAt    = 10
	// MostName is the highest number of bytes of a name, without its zero.
	MostName = 255
	TableAt  = 12

	// HeaderLength is the size of the fields that every version has. A tune
	// file is at least this long.
	HeaderLength = 16

	// TransformationsAt is the offset of the field for the transformation
	// index, from version 10 on.
	TransformationsAt = 16

	// CutsAt is the offset of the field for the cut index, from version 11 on
	// (SPEC.md 3.3, 3.5.2).
	CutsAt = 20

	// ClaimsAt is the offset of the field for the claim list, from version 16
	// on (SPEC.md 3.3, 3.6).
	ClaimsAt = 24

	// PitchAt is the offset of the field for the pitch block, from version 17
	// on (SPEC.md 3.3, 3.7).
	PitchAt = 28
)

// Choose is the ring size with which the writer chooses one of Rings (SPEC.md
// 3.3.3).
const Choose = 0

// Period returns the period of a DTX3, DTX4 or DTX5 table with this number of
// columns at this unit: the number of columns, rounded up to a multiple of the
// unit. This is the shortest that DTX's packager writes (DTX abi.md 4). For
// example, 33 columns at unit 2 have a period of 34 rows.
func Period(columns, unit int) int {
	return PeriodAt(columns, unit, 1)
}

// Multiples has the multiples of the period that a payload can have: 1, 2 and
// 4 (DTX SPEC.md 2.4 to 2.7). A DTX7 table does not have one.
var Multiples = []int{1, 2, 4}

// IsUnit reports whether unit is 1, 2 or 4, the units that DTX packs at.
func IsUnit(unit int) bool {
	return unit == 1 || unit == 2 || unit == 4
}

// PeriodFlag is the flag for the multiple of the period, -periodQ.
const PeriodFlag = "-period"

// IsMultiple reports whether multiple is 1, 2 or 4.
func IsMultiple(multiple int) bool {
	return slices.Contains(Multiples, multiple)
}

// PeriodAt returns the same for a period multiple: the number of columns
// times multiple, rounded up to a multiple of the unit.
func PeriodAt(columns, unit, multiple int) int {
	return (multiple*columns + unit - 1) / unit * unit
}

// Rings returns the ring sizes from which a writer chooses: two periods, and
// that doubled again and again, up to 64 periods. At unit 2 that is 60 to
// 1,920 bytes for 30 columns, and 68 to 2,176 for 34.
func Rings(columns, unit int) []int {
	return RingsAt(columns, unit, 1)
}

// RingsAt returns the same for a period multiple.
func RingsAt(columns, unit, multiple int) []int {
	rings := make([]int, 6)
	for i := range rings {
		rings[i] = 2 * PeriodAt(columns, unit, multiple) << i
	}
	return rings
}

// Reach is how far from the row pointer the player can read a column, with a
// displacement of 16 bits.
const Reach = 32767

// Plain returns the default packer of a live column: ST4 without copies from
// the literal stream (SPEC.md 3.3.3).
func Plain() []dtx.Packer {
	return []dtx.Packer{st4.Packer{}}
}

// Packers returns the packers for -copies: ST4 without copies and with them,
// of which the smaller result is used. The search for copies runs for this
// number of seconds after the first passes of ST4.
func Packers(seconds float64) []dtx.Packer {
	return []dtx.Packer{st4.Packer{}, st4.Packer{CopiesFlag: true, Seconds: seconds}}
}

// Refill is the number of bytes in a refill of a DTX7 table. DTX also has
// refills of 16 bytes, but with one size a reader can play every DTX7 tune of
// its unit, as a host player and a set need (SPEC.md 3.3.3).
const Refill = 32

// Variant is the format of a tune's table, DTX3 to DTX7, as selected by
// -dtx3 to -dtx7, which is the default, with the limit T of -capT and the
// limit D of -dD, or 0 without these flags.
//
// Pairs is for the DTX7 table of a tune that has the player for itself. The
// bytes of its state block are then in the price of each ring, and the reader
// is that of Alone, with two rings in a page of 256 bytes if they are 128
// bytes or less (tools.md 4.2). The tunes of a set and of a host player share
// a state block.
//
// Extra is by how many thousandths the packer of DTX7 can make the streams
// longer for a shorter longest play call: the N of -extraN, by default Extra.
type Variant struct {
	DTX   int  // dtx.DTX3 to dtx.DTX7
	Cap   int  // 0 for DTX3, DTX6 and DTX7
	Depth int  // 0 for DTX3 and DTX4
	Pairs bool // false for DTX3 to DTX6
	Extra int  // 0 for DTX3 to DTX6
}

// PairsFlag is the flag for Variant.Pairs, DepthFlag the one for
// Variant.Depth, and ExtraFlag the one for Variant.Extra.
const (
	PairsFlag = "-pairs"
	DepthFlag = "-d"
	ExtraFlag = "-extra"
)

// Extra is Variant.Extra without ExtraFlag: 1% of the streams.
const Extra = 10

// IsDepth reports whether flag is -dD. The flags for the variants begin with
// -d too.
func IsDepth(flag string) bool {
	return strings.HasPrefix(flag, DepthFlag) && !strings.HasPrefix(flag, "-dtx")
}

// DTX3 is the variant whose columns are packed with ST4.
var DTX3 = Variant{DTX: dtx.DTX3}

// MAAT reports whether this variant packs with MAAT: DTX4 to DTX7.
func (v Variant) MAAT() bool {
	return v.DTX != dtx.DTX3
}

// Capped reports whether this variant can have a cap: DTX4 and DTX5.
func (v Variant) Capped() bool {
	return v.DTX == dtx.DTX4 || v.DTX == dtx.DTX5
}

// Nested reports whether this variant has nested calls: DTX5 to DTX7.
func (v Variant) Nested() bool {
	return v.DTX >= dtx.DTX5
}

// Open returns the most calls that are open at once in a table of a variant
// with nested calls: the D of -dD, by default dtx.DepthDtx5.
func (v Variant) Open() int {
	if v.Depth > 0 {
		return v.Depth
	}
	return dtx.DepthDtx5
}

// Periods reports whether this variant has a period multiple: DTX3 to DTX6.
func (v Variant) Periods() bool {
	return v.DTX != dtx.DTX7
}

// Unit returns the default unit for this variant: 1 for DTX7, and otherwise 2.
func (v Variant) Unit() int {
	if v.DTX == dtx.DTX7 {
		return 1
	}
	return 2
}

// CheckUnit returns an error for a unit that this variant does not have. DTX7
// has 1 and 2, and the others also have 4.
func (v Variant) CheckUnit(unit int) error {
	if v.DTX == dtx.DTX7 && unit != 1 && unit != 2 {
		return fmt.Errorf("the unit of DTX7 is 1 or 2, not %d", unit)
	}
	if !IsUnit(unit) {
		return fmt.Errorf("the unit is 1, 2 or 4, not %d", unit)
	}
	return nil
}

// ringNote returns the reason why the ring is at bytes and not the size of
// -m.
func (v Variant) ringNote(at int) string {
	why := ": a multiple of the period within the player's reach"
	switch v.DTX {
	case dtx.DTX6:
		why = ": the ring of DTX6"
	case dtx.DTX7:
		why = ": DTX7 has the multiples of 32 from 64 to 256"
	}
	return "the ring is " + report.Count(at, "byte", "bytes") + why
}

// packedAs returns the variant that these packers write: that of a Maat, or
// otherwise DTX3.
func packedAs(packers []dtx.Packer) Variant {
	if maat, ok := packers[0].(Maat); ok {
		return maat.Variant
	}
	return DTX3
}

// PackersOf returns the packers for a variant: for DTX4 to DTX7 a Maat, for
// which -copies does not have an effect, and for DTX3 those of Packers with
// copies, or of Plain without.
func PackersOf(variant Variant, copies bool, seconds float64) []dtx.Packer {
	if variant.MAAT() {
		return []dtx.Packer{Maat{Variant: variant}}
	}
	if copies {
		return Packers(seconds)
	}
	return Plain()
}

// VariantOf returns the variant that the flags select: the last of -dtx3 to
// -dtx7, or DTX7 without any. The cap is the T of -capT, or 0, and the depth
// the D of -dD, or 0. A flag that the variant does not have is not an error
// here (CheckFlags).
func VariantOf(args []string) (Variant, error) {
	variant, cap, depth, pairs, extra := dtx.DTX7, 0, 0, false, Extra
	for _, flag := range args {
		switch {
		case flag == PairsFlag:
			pairs = true
		case flag == "-dtx3":
			variant = dtx.DTX3
		case flag == "-dtx4":
			variant = dtx.DTX4
		case flag == "-dtx5":
			variant = dtx.DTX5
		case flag == "-dtx6":
			variant = dtx.DTX6
		case flag == "-dtx7":
			variant = dtx.DTX7
		case strings.HasPrefix(flag, "-dtx") || strings.HasPrefix(flag, PairsFlag):
			return Variant{}, fmt.Errorf("not a flag of the tool: %s", flag)
		case strings.HasPrefix(flag, "-cap"):
			var err error
			if cap, err = Number(flag[4:]); err != nil {
				return Variant{}, fmt.Errorf("not a number: %s", flag)
			}
			if cap < 0 || cap > 65535 {
				return Variant{}, fmt.Errorf("the cap is 0 to 65535, not %d", cap)
			}
		case strings.HasPrefix(flag, ExtraFlag):
			var err error
			if extra, err = Number(flag[len(ExtraFlag):]); err != nil {
				return Variant{}, fmt.Errorf("not a number: %s", flag)
			}
			if extra < 0 || extra > maat.RowExtraMost {
				return Variant{}, fmt.Errorf("the extra is 0 to %d thousandths, not %d",
					maat.RowExtraMost, extra)
			}
		case IsDepth(flag):
			var err error
			if depth, err = Number(flag[len(DepthFlag):]); err != nil {
				return Variant{}, fmt.Errorf("not a number: %s", flag)
			}
			if depth < 1 || depth > maat.DepthMost {
				return Variant{}, fmt.Errorf("the depth is 1 to %d, not %d", maat.DepthMost,
					depth)
			}
		}
	}
	named := Variant{DTX: variant, Cap: cap, Depth: depth,
		Pairs: pairs && variant == dtx.DTX7}
	if variant == dtx.DTX7 {
		named.Extra = extra
	}
	if !named.Capped() {
		named.Cap = 0
	}
	if !named.Nested() {
		named.Depth = 0
	}
	return named, nil
}

// CheckFlags returns an error for the first flag that this variant does not
// have (tools.md 4.9). The value of a flag is checked before this.
func (v Variant) CheckFlags(args []string) error {
	for _, flag := range args {
		name, fits, tables := "", true, ""
		switch {
		case strings.HasPrefix(flag, "-copies"):
			name, fits, tables = "-copies", !v.MAAT(), "DTX3"
		case strings.HasPrefix(flag, "-cap"):
			name, fits, tables = "-cap", v.Capped(), "DTX4 and DTX5"
		case strings.HasPrefix(flag, PeriodFlag):
			name, fits, tables = PeriodFlag, v.Periods(), "DTX3 to DTX6"
		case strings.HasPrefix(flag, ExtraFlag):
			name, fits, tables = ExtraFlag, v.DTX == dtx.DTX7, "DTX7"
		case flag == PairsFlag:
			name, fits, tables = PairsFlag, v.DTX == dtx.DTX7, "DTX7"
		case IsDepth(flag):
			name, fits, tables = DepthFlag, v.Nested(), "DTX5 to DTX7"
		case strings.HasPrefix(flag, "-m"):
			name, fits, tables = "-m", v.DTX != dtx.DTX6, "DTX3 to DTX5 and DTX7"
		}
		if !fits {
			return fmt.Errorf("%s is a flag for %s, and the table is DTX%d", name, tables, v.DTX)
		}
	}
	return nil
}

// Maat selects DTX4 to DTX7 in a list of packers. It does not pack a column
// itself: DTX packs all live columns of such a table in one call. packTable
// therefore writes the table itself if the first packer is a Maat, and Pack
// returns an error. Cap is the highest number of tokens in a refill, or 0
// (DTX SPEC.md 2.5). DTX5 to DTX7 have at most Variant.Open calls open at
// once (DTX SPEC.md 2.6 to 2.8). count, if it is set, advances by all live
// columns of a table at once, where with ST4 it advances by one. Rows, if it
// is set, packs the columns of a DTX7 table (dtx.OptionsDtx7).
type Maat struct {
	Variant
	Rows  func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error)
	count *watched
}

// Pack returns an error: DTX4 to DTX7 pack all live columns of a table in one
// call.
func (m Maat) Pack(column []byte, unit, ring, loop int) ([]byte, error) {
	return nil, fmt.Errorf("DTX%d packs the live columns of a table in one call", m.DTX)
}

// Copies returns false. A MAAT stream only copies within the ring.
func (Maat) Copies() bool {
	return false
}

// Chose and ChoseForSet are the words in the heading of a report if the
// writer chose the ring, for one tune or for a set (tools.md 4.5, 4.7).
const (
	Chose       = ", the one the writer chose"
	ChoseForSet = ", the one the writer chose for the set"
)

// Packed is a packed table and the size of the state block for its reader.
type Packed struct {
	Table []byte
	State int
}

// Written is a tune file, with the figures for the packing report (tools.md
// 4.5): the repeat row, or R for a tune that plays once, the table, whether it
// was packed with Pairs (Variant), its rows and unit, and the tables, rows and
// bytes of the sources. If the writer chose the ring, Plain has the table for
// each ring that it tried, packed without copies. The ring of a set is chosen
// from these (tools.md 4.7).
type Written struct {
	File        []byte
	Repeat      int
	Table       []byte
	Pairs       bool
	Frames      int
	Unit        int
	Multiple    int
	Sources     int
	SourceRows  int
	SourceBytes int
	Plain       map[int]Packed
}

// Write returns the tune file, with its table packed at unit, as DTX3, or as
// DTX4 to DTX7 if the first packer is a Maat. ring is the size of the ring,
// or Choose. A DTX6 table always has a ring of dtx.RingDtx6. The table has
// the rows of the tune, without padding. The number of rows and the repeat
// row must be multiples of the unit (DTX's R8.9), for which the rows are
// padded before the columns are made (SPEC.md 6, rule 6). A table for which
// they are not is packed at unit 1.
//
// A constant column is stored as its value. In DTX3 a live column is packed by
// each of the packers, and the smallest result is used. MAAT packs each live
// column separately for DTX4 to DTX6, and all of them together for DTX7. The
// period is the shortest that DTX permits, because a refill unpacks a period
// of one column at once, so a longer one costs more in a frame.
//
// If the writer chooses the ring, it packs the table with the first packer
// through each of the rings that the player can reach. It uses the one for
// which the table and the state block are smallest together. With a second
// packer, it packs again with all packers through the best two rings, and
// uses the better of these. For DTX7 it uses the ring that DTX chooses. A ring
// that the caller selects is rounded to the nearest multiple of the period that
// the player can reach, or for DTX7 of Refill. DTX's reader replays a loop that
// is longer than the ring.
func Write(columns Columns, sources *Sources, frameRate, unit, ring int,
	said *report.Report) (Written, error) {
	return WriteNamed(columns, sources, frameRate, unit, ring, Plain(), said, "")
}

// WriteWith does the same with these packers.
func WriteWith(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report) (Written, error) {
	return WriteNamed(columns, sources, frameRate, unit, ring, packers, said, "")
}

// namedBytes returns the bytes of a name in the file: UTF-8, at most MostName
// bytes, and a zero. Characters below a space are left out, since a name is
// shown on the screen of an ST and in an SNDH tag, and so are spaces at both
// ends. A name without any other character is left out of the file.
func namedBytes(name string) []byte {
	kept := make([]rune, 0, len(name))
	for _, one := range name {
		if one >= ' ' {
			kept = append(kept, one)
		}
	}
	said := []byte(Strip(string(kept)))
	if len(said) == 0 {
		return said
	}
	cut := len(said)
	if cut > MostName {
		cut = MostName
	}
	// do not cut inside a character of UTF-8
	for cut > 0 && cut < len(said) && said[cut]&0xC0 == 0x80 {
		cut--
	}
	out := make([]byte, cut+1)
	copy(out, said[:cut])
	return out
}

// TuneName returns the name in a tune file, or an empty string without one.
// In files from before there were names, the word is 0.
func TuneName(file []byte) string {
	if len(file) < HeaderLength {
		return ""
	}
	// from version 16 on the upper bits of this word are marks (SPEC.md 3.3)
	at := GetWord(file, NameAt)
	if GetWord(file, 4) >= VersionClaim {
		at &= NameBits
	}
	if at == 0 || at >= len(file) {
		return ""
	}
	end := at
	for end < len(file) && file[end] != 0 {
		end++
	}
	return Text(file[at:end])
}

// WriteNamed does the same with a name for the tune.
func WriteNamed(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	return WritePeriod(columns, sources, frameRate, unit, 1, ring, packers, said, name)
}

// WritePeriod does the same for a period multiple.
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

// Pack returns the file of WriteNamed without a packing report. The tunes of
// a set are reported later, when their ring has been chosen.
func Pack(columns Columns, sources *Sources, frameRate, unit, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	return PackPeriod(columns, sources, frameRate, unit, 1, ring, packers, said, name)
}

// PackPeriod does the same for a period multiple.
func PackPeriod(columns Columns, sources *Sources, frameRate, unit, multiple, ring int,
	packers []dtx.Packer, said *report.Report, name string) (Written, error) {
	if frameRate < 1 || frameRate > MostRate {
		return Written{}, fmt.Errorf("a frame rate of %d, and the frame rate is a"+
			" word, 1 to %d", frameRate, MostRate)
	}
	frames := len(columns.Column[0])
	if frames > MostRows {
		return Written{}, TooManyRows(frames)
	}
	repeat := columns.Repeat
	live := Live(columns.Column)
	columnCount := len(columns.Column)
	chosen := ring == Choose
	unit, rings := packingRings(frames, repeat, unit, multiple, ring, live, columnCount,
		packedAs(packers), said)
	// The search for copies is the slowest part. Every ring is therefore
	// tried with the first packer only, and just the best two with all
	// packers.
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
	busy := busyOf(packers, columns.Column, repeat, columns.Effects, sources.All(),
		columns.Pitch)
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
		plain, err = Candidates(columns.Column, frames, repeat, busy, unit, multiple, rings,
			first[0], said)
		if err != nil {
			return Written{}, err
		}
		// the sort is stable, so of two equal results the smaller ring is
		// first
		cheapest := sortedRings(plain)
		cost := func(one int) int { return len(plain[one].Table) + plain[one].State }
		sort.SliceStable(cheapest, func(a, b int) bool {
			return cost(cheapest[a]) < cost(cheapest[b])
		})
		least, table, at = cost(cheapest[0]), plain[cheapest[0]].Table, cheapest[0]
		if tried > len(cheapest) {
			tried = len(cheapest)
		}
		// With one packer, the table is already packed.
		if len(packers) > 1 {
			rings, least = cheapest[:tried], -1
		} else {
			rings = nil
		}
	}
	for _, one := range rings {
		made, err := packTable(columns.Column, frames, repeat, busy, unit, multiple, one, every)
		if err != nil {
			return Written{}, err
		}
		state, err := State(made, packedAs(packers).Pairs)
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
	// Copy from frame is entry S of the index, after the tables (SPEC.md
	// 3.1.7).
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
	// The transformations come after the name, then the cut index and the
	// claim list, and then the table. The table therefore always ends where
	// source 1 begins (SPEC.md 3.4.3, 3.5.3).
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
	if version >= VersionClaim {
		claims = columns.Claims.Bytes()
		here = Align(here + len(claims))
	}
	pitchAt := here
	var pitch []byte
	if version >= VersionPitch {
		pitch = columns.Pitch.Bytes()
		here = Align(here + len(pitch))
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
	// From version 16 on the word at 10 also has the marks (SPEC.md 3.3).
	marks := 0
	if version >= VersionClaim && HasSyncs(columns.Effects) {
		marks |= SyncMark
	}
	if version >= VersionClaim && HasLengths(columns.Effects) {
		marks |= LengthMark
	}
	if HasBar(columns.Effects) {
		marks |= BarMark
	}
	PutWord(file, NameAt, nameAt|marks)
	PutLong(file, TableAt, tableAt)
	if version >= VersionClaim {
		PutLong(file, ClaimsAt, claimsAt)
		copy(file[claimsAt:], claims)
	}
	if version >= VersionPitch {
		PutLong(file, PitchAt, pitchAt)
		copy(file[pitchAt:], pitch)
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
	return Written{File: file, Repeat: repeat, Table: table, Pairs: packedAs(packers).Pairs,
		Frames: frames, Unit: unit, Multiple: multiple, Sources: len(tables),
		SourceRows: sourceRows, SourceBytes: sourceBytes, Plain: plain}, nil
}

// transformationBlock returns the transformation index with its tables. It
// begins with a word T and T longs, the offsets of the tables from the start
// of the block. Each table begins on a long, with a word E and then E bytes
// (SPEC.md 3.4).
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

// CutIndex returns the cut index: a word U, and for each cut the first and
// the last row, a long each (SPEC.md 3.5.2).
func CutIndex(cuts []Cut) []byte {
	index := make([]byte, 2+8*len(cuts))
	PutWord(index, 0, len(cuts))
	for n, one := range cuts {
		PutLong(index, 2+8*n, one.First)
		PutLong(index, 6+8*n, one.Last)
	}
	return index
}

// Candidates packs the table with packer through each of the rings. A ring
// for which DTX has an error is left out, with a note. If all are, the error
// is the last one of DTX. busy is that of busyOf.
func Candidates(column [][]byte, frames, repeat int, busy []int, unit, multiple int,
	rings []int, packer dtx.Packer, said *report.Report) (map[int]Packed, error) {
	plain := map[int]Packed{}
	packers := []dtx.Packer{packer}
	var reason error
	for _, one := range rings {
		made, err := packTable(column, frames, repeat, busy, unit, multiple, one, packers)
		state := 0
		if err == nil {
			state, err = State(made, packedAs(packers).Pairs)
		}
		if err != nil && len(rings) == 1 {
			return nil, err
		}
		if err != nil {
			reason = err
			said.Note(fmt.Sprintf("no table through a ring of %d: %v", one, err))
			continue
		}
		plain[one] = Packed{Table: made, State: state}
	}
	if len(plain) == 0 {
		return nil, reason
	}
	return plain, nil
}

// RingsOf returns the rings of RingsAt that the player can reach with this
// number of live columns.
func RingsOf(live, columns, unit, multiple int) []int {
	var rings []int
	for _, one := range RingsAt(columns, unit, multiple) {
		if one <= ReachOf(live) {
			rings = append(rings, one)
		}
	}
	return rings
}

// sortedRings returns the rings of plain, from small to large.
func sortedRings(plain map[int]Packed) []int {
	rings := make([]int, 0, len(plain))
	for one := range plain {
		rings = append(rings, one)
	}
	sort.Ints(rings)
	return rings
}

// WithTable returns the file with another table. The source tables after it
// move, and their offsets in the index are changed. The entry of copy from
// frame stays 0 (SPEC.md 3.1.7, 3.3).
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

// packTable packs the columns as a DTX3 file, or as a DTX4 to DTX7 file if
// the first packer is a Maat. busy is that of busyOf.
func packTable(column [][]byte, frames, repeat int, busy []int, unit, multiple, ring int,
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
		case dtx.DTX7:
			options := dtx.DefaultDtx7()
			options.Unit, options.Ring, options.Refill = unit, ring, Refill
			options.Depth, options.Pairs, options.Pack = maat.Open(), maat.Pairs, maat.Rows
			options.Extra, options.Busy = maat.Extra, busy
			if maat.Pairs {
				if options.Shorter, err = pack.Shorter(unit, Refill); err != nil {
					return nil, err
				}
			}
			return dtx.WriteDtx7(table, options)
		case dtx.DTX6:
			return dtx.WriteDtx6Period(table, unit, maat.Open(), multiple)
		case dtx.DTX5:
			return dtx.WriteDtx5Period(table, unit, ring, maat.Cap, maat.Open(), multiple)
		}
		return dtx.WriteDtx4Period(table, unit, ring, maat.Cap, multiple)
	}
	return dtx.WriteDtx3Period(table, packers, unit, ring, multiple)
}

// Payload has the fields of the payload of a DTX3 to DTX7 table (DTX SPEC.md
// 2.4 to 2.8). The cap is 0 for a variant without one, and so is D. The
// multiple of DTX7 is 1. For each column there is the value, if it is
// constant, and the number of bytes of its stream, which is -1 for a constant
// column.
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

// Live returns the number of live columns.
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

// PayloadOf reads the payload of a DTX3 to DTX7 table.
func PayloadOf(table []byte) (Payload, error) {
	header, err := dtx.ReadHeader(table)
	if err != nil {
		return Payload{}, err
	}
	size := len(table) - dtx.HeaderLength
	if header.Variant == dtx.DTX7 {
		p, err := dtx.ReadPayload7(table, header)
		if err != nil {
			return Payload{}, err
		}
		// A stream ends where the next one in the file begins. The slots can be
		// in another order than their streams.
		sorted := append(slices.Clone(p.Rows.Starts), len(p.Rows.Bytes()))
		slices.Sort(sorted)
		bytes := make([]int, len(p.Map))
		for c := range bytes {
			bytes[c] = -1
			if p.IsLive(c) {
				start := p.Rows.Starts[p.Map[c]]
				next, _ := slices.BinarySearch(sorted, start+1)
				bytes[c] = sorted[next] - start
			}
		}
		return Payload{dtx.DTX7, p.Rows.Ring, p.Rows.Unit, 1, 0, p.Rows.Depth, p.Constants,
			bytes}, nil
	}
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

// playable returns an error for a DTX7 table that a tune cannot have. The
// player reads each live column from its slot, and one reader plays all tunes
// of a unit (SPEC.md 3.3.3).
func playable(packed []byte, header dtx.Header) error {
	payload, err := dtx.ReadPayload7(packed, header)
	switch {
	case err != nil:
		return err
	case payload.Groups() > 0:
		return fmt.Errorf("the table has columns in groups, and in a tune's DTX7 table" +
			" each live column has a slot (SPEC.md 3.3.3)")
	case payload.Rows.Refill != Refill:
		return fmt.Errorf("the table has refills of %d bytes, and a tune's DTX7 table has"+
			" refills of %d (SPEC.md 3.3.3)", payload.Rows.Refill, Refill)
	}
	return nil
}

// reachable returns an error if the player cannot reach the ring of each live
// column of a table in DTX3 to DTX6, with a displacement of 16 bits (SPEC.md
// 3.3.3). ReachOf is the limit for the packers. It is also at most 32,512, and
// a DTX4 or DTX5 table with one or two live columns can have a larger ring.
func reachable(packed []byte) error {
	payload, err := PayloadOf(packed)
	if err != nil {
		return err
	}
	live := payload.Live()
	if live > 1 && payload.Ring > Reach/(live-1) {
		return fmt.Errorf("the table has a ring of %d bytes for each of %d live columns, and"+
			" in a tune's table it is %d at most (SPEC.md 3.3.3)", payload.Ring, live,
			Reach/(live-1))
	}
	return nil
}

// State returns the size of the state block for a table, as DTX has it in the
// format block of the image (DTX abi.md 1). With pairs, the image is that of a
// tune that has the player for itself (Alone).
func State(table []byte, pairs bool) (int, error) {
	if pairs {
		image, _, err := Alone([][]byte{table})
		if err != nil {
			return 0, err
		}
		return stateIn(image), nil
	}
	header, err := dtx.ReadHeader(table)
	if err != nil {
		return 0, err
	}
	return pack.AnyStateBytes(table, header)
}

// stateIn returns the size of the state block from the format block of an
// image.
func stateIn(image []byte) int {
	return GetLong(image, pack.FormatAt+pack.StateAt)
}

// Alone returns the image for the table of a tune that has the player for
// itself, and where the table is in it. For a DTX7 table with a ring of 128
// bytes or less, DTX has a reader with one ring in a page of 256 bytes and one
// with two. This is the image with the smaller state block. It has two rings
// in a page, except for a table with one live column and for some tables with
// a D of 12 or more (DTX, abi.md 3). If the table is without the added match,
// the reader is the shorter one, which does not have that token.
func Alone(tables [][]byte) ([]byte, []int, error) {
	one, at, err := pack.ImagesWith(tables, pack.Reader{NoAdded: true})
	if err != nil {
		return nil, nil, err
	}
	two, places, err := pack.ImagesWith(tables, pack.Reader{Pairs: true, NoAdded: true})
	if err != nil {
		return nil, nil, err
	}
	if stateIn(two) < stateIn(one) {
		return two, places, nil
	}
	return one, at, nil
}

// Paired reports whether the reader of an image has two rings in a page. The
// stride in its format block is then less than that of one ring (DTX, abi.md
// 1).
func Paired(image []byte) bool {
	return image[pack.FormatAt+3] == dtx.DTX7 &&
		GetLong(image, pack.FormatAt+pack.StrideAt) < dtx.StrideDtx7
}

// Live returns the number of columns whose value changes. Only these are
// packed.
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

// packingRings returns the unit and the rings with which to pack a table.
func packingRings(frames, repeat, unit, multiple, ring, live, columns int, variant Variant,
	said *report.Report) (int, []int) {
	// The tools pad the rows before this (SPEC.md 6, rule 6). Otherwise the
	// table is packed at unit 1.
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

// PlainJobs calls visit for each live column and each ring that the writer
// will try, with the arguments for a DTX packer.
func PlainJobs(columns Columns, unit, multiple, ring int,
	visit func([]byte, int, int, int) error) error {
	frames := len(columns.Column[0])
	unit, rings := packingRings(frames, columns.Repeat, unit, multiple, ring,
		Live(columns.Column), len(columns.Column), DTX3, report.Of(false))
	if !IsUnit(unit) {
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

// ReachOf returns the largest ring that the player can reach with this number
// of live columns. The last slot is one ring less than that number from the
// first, and the displacement has 16 bits. DTX3 also has a limit of 32,512
// bytes. DTX4 and DTX5 permit 32,768, but the limit of DTX3 is used for them
// too, so that all have the same rings. The rings of DTX6 and DTX7 are always
// within reach.
func ReachOf(live int) int {
	if live < 2 || Reach/(live-1) > dtx.MaxRingDtx3 {
		return dtx.MaxRingDtx3
	}
	return Reach / (live - 1)
}

// watched is the progress of a packing. All packers of a file share one
// count, because DTX packs several columns at the same time.
type watched struct {
	said  *report.Report
	total int
	done  atomic.Int64
}

// counted is a packer that advances such a count.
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

// around returns packer with a count. A Maat advances it by a whole table,
// since DTX packs that in one call.
func around(packer dtx.Packer, count *watched) dtx.Packer {
	if maat, ok := packer.(Maat); ok {
		maat.count = count
		return maat
	}
	return counted{inner: packer, count: count}
}

// packed prints the result of the packing, for each column and in total.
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
	state, err := State(table, written.Pairs)
	if err != nil {
		return err
	}
	rings := ""
	if written.Pairs {
		if image, _, err := Alone([][]byte{table}); err != nil {
			return err
		} else if Paired(image) {
			rings = TwoRings
		}
	}
	chosen := chose
	if payload.Variant == dtx.DTX6 {
		chosen = ""
	} else if payload.Variant == dtx.DTX7 && chose != "" {
		chosen = Chose // for each table, also in a set (tools.md 4.7)
	}
	multiple := ""
	if payload.Multiple > 1 {
		multiple = fmt.Sprintf(" and period multiple %d", payload.Multiple)
	}
	said.Say(fmt.Sprintf("the table: %s of %s, %s, packed at unit %d%s through a ring of %d%s, %s",
		report.Count(columns, "column", "columns"), report.Count(frames, "row", "rows"),
		report.Count(columns*frames, "byte", "bytes"), written.Unit, multiple, payload.Ring,
		chosen,
		report.Count(payload.Live(), "live column", "live columns")) +
		variantOf(payload) + rings)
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

// variantOf returns the text for DTX4 to DTX7 in the report of a table: the
// variant, the cap if there is one, and D for DTX5 to DTX7.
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

// TwoRings is the text in a report for a reader with two rings in a page of
// 256 bytes (tools.md 4.5).
const TwoRings = ", two rings a page"

// RingOf returns the ring for a table if ring is asked with -m: the nearest
// multiple of the period, at least two periods, and at most what the player
// can reach with this number of live columns.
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

// ringsOf returns the rings to try for this variant. DTX6 has only one, and
// for DTX7 the choice is that of DTX, so Choose is the only one.
func (v Variant) ringsOf(live, columns, unit, multiple int) []int {
	switch v.DTX {
	case dtx.DTX6:
		return []int{dtx.RingDtx6}
	case dtx.DTX7:
		return []int{Choose}
	}
	return RingsOf(live, columns, unit, multiple)
}

// ringOf returns the ring for this variant if ring is selected with -m. DTX6
// has only one, and DTX7 has the multiples of Refill from two of them to 256.
func (v Variant) ringOf(ring, live, columns, unit, multiple int) int {
	switch v.DTX {
	case dtx.DTX6:
		return dtx.RingDtx6
	case dtx.DTX7:
		nearest := int((float64(ring)/Refill)+0.5) * Refill
		return max(2*Refill, min(nearest, dtx.StrideDtx7))
	}
	return RingOf(ring, live, columns, unit, multiple)
}

// unitOf returns the unit for a table that has this one in its file. DTX7 does
// not have a unit of 4, and packs such a table at 2.
func (v Variant) unitOf(unit int, said *report.Report) int {
	if v.DTX == dtx.DTX7 && unit > 2 {
		said.Note("packed at unit 2: the unit of DTX7 is 1 or 2")
		return 2
	}
	return unit
}

// Align rounds an offset up to a multiple of four.
func Align(at int) int {
	return (at + 3) &^ 3
}

// PutWord writes 16 bits, with the high byte first.
func PutWord(b []byte, at, value int) {
	b[at] = byte(value >> 8)
	b[at+1] = byte(value)
}

// PutLong writes 32 bits, with the high byte first.
func PutLong(b []byte, at, value int) {
	PutWord(b, at, int(uint32(value)>>16))
	PutWord(b, at+2, value)
}

// GetWord reads 16 bits.
func GetWord(b []byte, at int) int {
	return int(b[at])<<8 | int(b[at+1])
}

// GetLong reads 32 bits.
func GetLong(b []byte, at int) int {
	return GetWord(b, at)<<16 | GetWord(b, at+2)
}

// File is a tune file that was read: the header fields, the table as packed
// and unpacked, the sources, and the optional transformations, cuts and
// claims (SPEC.md 3.3 to 3.6). Copy from frame is source S, but it is not in
// the list of sources, since it does not have a table (SPEC.md 3.1.7).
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
	Pitch           Pitch
}

// WithClaims returns the tune with another claim list, for a tool that fills
// in the implicit timers (doc/claims.md 4.3).
func (f File) WithClaims(list Claims) File {
	f.Claims = list
	if list.Empty() {
		f.Effects &^= ClaimList
	} else {
		f.Effects |= ClaimList
	}
	return f
}

// Copies reports whether a row starts copy from frame (SPEC.md 3.1.7).
func (f File) Copies() bool {
	return HasCopies(f.Effects)
}

// Count returns S, the number of sources, with copy from frame if the tune
// has it (SPEC.md 3.1.7, 3.3).
func (f File) Count() int {
	if f.Copies() {
		return len(f.Sources) + 1
	}
	return len(f.Sources)
}

// Mapping returns the mapping column of effect i, or -1 if the table does not
// have one.
func (f File) Mapping(i int) int {
	return MappingColumnOf(f.Effects, i)
}

// CutColumn returns the cut column of effect i, or -1 if the table does not
// have one.
func (f File) CutColumn(i int) int {
	return CutColumnOf(f.Effects, i)
}

// Marked returns the effects byte of a tune file. From version 16 on, the
// marks for sync length columns and the bar column are added in the bits above
// it, from version 17 on also Pitches, and in version 18 PitchCuts (SPEC.md
// 3.3).
func Marked(file []byte) int {
	effects := int(file[EffectsAt])
	version := GetWord(file, 4)
	if version >= VersionPitch {
		effects |= Pitches
	}
	if version == VersionPitchCut {
		effects |= PitchCuts
	}
	if version >= VersionClaim {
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

// Read reads a tune file. It checks everything in the order of SPEC.md 3.3.4
// and stops at the first error.
func Read(file []byte) (File, error) {
	if len(file) < HeaderLength || string(file[:4]) != string(Magic) {
		return File{}, errors.New("not a YMXR file")
	}
	version := GetWord(file, 4)
	// Versions 3 to 6 have a DTX2 table, which a player of this version
	// cannot read. The tool that made the tune must write it again (SPEC.md
	// 3.3.5).
	if version >= VersionDtx2 && version <= VersionDtx2Last {
		return File{}, fmt.Errorf("version %d has a DTX2 table, and this reads %s: write"+
			" the tune again with ym-to-ymxr or ymxs-to-ymxr", version, Reads)
	}
	if !ReadsVersion(version) {
		return File{}, fmt.Errorf("version %d is not %s", version, Reads)
	}
	effects := int(file[EffectsAt])
	// Bits 5, 6 and 7 of the effects used are for mappings, cuts and copy
	// from frame. Each is 1 in the version that added it, 10, 11 and 12, is 0
	// in the versions before that, and can be either in later ones (SPEC.md
	// 3.3).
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
		version == VersionClaim && len(file) < ClaimsAt+4 ||
		version >= VersionPitch && len(file) < PitchAt+4 {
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
	if version >= VersionClaim {
		read, err := ReadClaims(file, GetLong(file, ClaimsAt))
		if err != nil {
			return File{}, err
		}
		claims = read
	}
	// From version 16 on the word at 10 has marks for syncs, sync length
	// columns and the bar column (SPEC.md 3.3).
	marks := 0
	if version >= VersionClaim {
		marks = GetWord(file, NameAt)
	}
	index := IndexAt(version)
	count := int(file[CountAt])
	// the source index must be inside the file; this comes before the table,
	// which ends at the first entry of the index (SPEC.md 3.3.4)
	if index+4*count > len(file) {
		return File{}, fmt.Errorf("the source index at %d is outside the file", index)
	}
	// with bit 7 set, entry S of the index is 0, for copy from frame, and all
	// others are offsets of tables (SPEC.md 3.1.7)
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
	var pitch Pitch
	if version >= VersionPitch {
		read, err := ReadPitch(file, GetLong(file, PitchAt), tableAt, tables,
			version == VersionPitchCut)
		if err != nil {
			return File{}, err
		}
		pitch = read
	}
	packed := file[tableAt:end]
	variant := 0
	if len(packed) > 3 {
		variant = int(packed[3])
	}
	if variant < dtx.DTX3 || variant > dtx.DTX7 {
		return File{}, fmt.Errorf("the table is DTX%d, and a tune's table is DTX3 to"+
			" DTX7 (SPEC.md 3.3.3)", variant)
	}
	// The number of columns is checked before the payload is read. A payload
	// has one byte for each column, so with another number it would not be a
	// valid one (DTX, SPEC.md 2.4 to 2.8).
	shape, err := dtx.ReadHeader(packed)
	if err != nil {
		return File{}, err
	}
	marked := 0
	if marks&LengthMark != 0 {
		marked = Lengths
	}
	// and bit 13 for the bar column
	if marks&BarMark != 0 {
		marked |= Bar
	}
	columns := ColumnsOf(version, effects|marked)
	if shape.Columns != columns || shape.Width != 1 {
		return File{}, fmt.Errorf("the table is %d columns of %d bytes, and a tune's"+
			" table is %d of one (SPEC.md 3.3.3)", shape.Columns, shape.Width, columns)
	}
	// A payload with a loop can be a few bytes for any number of rows. The
	// limit is therefore checked before a column is unpacked.
	if shape.Rows > MostRows {
		return File{}, TooManyRows(shape.Rows)
	}
	if variant == dtx.DTX7 {
		if err := playable(packed, shape); err != nil {
			return File{}, err
		}
	}
	table, err := dtx.Read(packed)
	if err != nil {
		return File{}, err
	}
	if variant != dtx.DTX7 {
		if err := reachable(packed); err != nil {
			return File{}, err
		}
	}
	if version >= VersionClaim {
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
		source, err := dtx.ReadDtx1(file[at:to])
		if err != nil {
			return File{}, err
		}
		// A source has one, two or three columns of one byte, as its target
		// needs (SPEC.md 2.1, 3.1.3). The player would read wider values
		// wrongly, so they are an error here.
		if source.Columns() < 1 || source.Columns() > 3 || source.Width() != 1 {
			return File{}, fmt.Errorf("source %d is %d columns of %d bytes, and a"+
				" source is one, two or three columns of one (SPEC.md 3.1)", i+1,
				source.Columns(), source.Width())
		}
		sources = append(sources, source)
	}
	// The columns of a tune also have these marks in the bits above the
	// effects byte (SPEC.md 3.3.5): version 13 has a sync, 14 also a sync
	// length in bit 4 of the coarse columns, 15 sync length columns, 17 pitch
	// columns, and 18 also cuts and deferred starts on their sources. From
	// version 16 on the word at 10 has the marks, and there is a claim list.
	if version >= VersionPitch {
		effects |= Pitches
	}
	if version == VersionPitchCut {
		effects |= PitchCuts
	}
	if version >= VersionClaim {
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
		Claims: claims, Pitch: pitch}, nil
}

// TooManyRows is the error for a table with more rows than MostRows.
func TooManyRows(rows int) error {
	return fmt.Errorf("the table is %d rows, and a tune's table is %d at most (SPEC.md"+
		" 3.3.3)", rows, MostRows)
}

// ReadClaims reads the claim list at at, in a tune file from version 16 on or
// in a bound tune. It checks, in this order, the first four bytes, the size,
// the claims at init, and then each entry: its effect, its operation, and that
// it comes after the entry before it (SPEC.md 3.3.4, 3.6).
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

// owners checks the claim list against the table. The row of each entry must
// be below R. A claim must be for a timer that the host has, and a restore
// for one that the tune has, in the order of the list from init on. In a tune
// that repeats, each timer must have the same owner after the last row as at
// the repeat row in the first pass (SPEC.md 3.3.4, 3.6).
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
	// the owners at row RR in the first pass, after all calls before it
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

// ReadCuts reads the cut index at at, in a tune file or in a bound tune. It
// checks, in this order, the count U, the size, and then the two rows of each
// cut (SPEC.md 3.3.4, 3.5).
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
// columns. It checks, in this order, the offset in the header, the index and
// its count, and then the position and the size of each table (SPEC.md
// 3.3.4). An offset is an unsigned number, and is checked before it is used.
func readTransformations(file []byte) ([][]byte, error) {
	// from version 10 on, the header has the offset at 16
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
