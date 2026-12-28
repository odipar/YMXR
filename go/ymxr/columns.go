// Package ymxr has the columns of a tune, its sources, and the reader and
// writer of tune files and multi files (SPEC.md 1 to 3).
package ymxr

import "github.com/odipar/dtx/go/dtx"

// C is the number of columns that every tune has, and all of them in versions
// 7 to 9 (SPEC.md 1).
const C = 30

// MappingColumn is the first mapping column. Effect i has column 30 + i
// (SPEC.md 1.10).
const MappingColumn = 30

// Mapped is the number of columns with the mapping columns, as in version 10
// (SPEC.md 3.3.5).
const Mapped = 34

// Maps is bit 5 of the effects used: the table has mapping columns, and the
// file has transformations (SPEC.md 3.3).
const Maps = 0x20

// Cuts is bit 6 of the effects used: the table has cut columns, and the file
// has a cut index (SPEC.md 3.3).
const Cuts = 0x40

// Copies is bit 7 of the effects used: a row starts copy from frame, which is
// the last entry of the source index (SPEC.md 3.1.7, 3.3).
const Copies = 0x80

// Syncs means that a row syncs a voice, at its frame or by a sync target
// (SPEC.md 1.12, 3.3.5). This bit and the ones below are above the effects
// byte, so they are not part of the byte in the file. There the version marks
// them, or in version 16 the word at 10.
const Syncs = 0x100

// Sync is bit 5 of a coarse column, 1, 3 or 5, from version 13 on: this row
// syncs the voice. The bit is read in every row (SPEC.md 1.2.2, 1.12).
const Sync = 0x20

// Evens means that the file is of version 14, in which bit 4 of a coarse
// column is a sync length of 2 (SPEC.md 1.12.2, 3.3.5).
const Evens = 0x200

// Even is bit 4 of a coarse column, 1, 3 or 5, in version 14: the sync length
// of the voice in this row is 2 if it is set, and 1 if not (SPEC.md 1.2.2,
// 1.12.2).
const Even = 0x10

// Lengths means that the table has the three sync length columns, because a
// row has a sync length above 1 (SPEC.md 1.12.2, 3.3.5).
const Lengths = 0x400

// ClaimList means that the tune has a claim list (SPEC.md 3.3.5, 3.6).
const ClaimList = 0x800

// Bar means that the table has the bar column, which is always the last
// (SPEC.md 1.13, 3.3.5).
const Bar = 0x1000

// Pitch means that the table has the three depth columns, and that a row can
// start a source on a pitch target (SPEC.md 9). It is a proposal: only the
// core with the pitch table plays such a tune.
const Pitch = 0x2000

// PitchTarget is the first pitch target, pitchToneA. 29 and 30 are pitchToneB
// and pitchToneC (SPEC.md 9.1).
const PitchTarget = 28

// PitchPosition is bit 4 of a coarse column, 1, 3 or 5, in a tune with pitch
// tables: the two tone columns of the voice are a position in this row, and
// not a period (SPEC.md 9.2).
const PitchPosition = 0x10

// BarRows is the number of frames for one value of the bar column. Each group
// starts at a row that is a multiple of 4.
const BarRows = 4

// BarShift is the unit of the bar column as a shift: a value of 1 is 1,024
// cycles, which is two lines of 512.
const BarShift = 10

// SyncTarget is the first sync target, syncToneA. 26 and 27 are syncToneB and
// syncToneC (SPEC.md 2.1).
const SyncTarget = 25

// CutColumn is the first cut column in a table that also has mapping columns.
// Without these, the cut columns are 30 to 33. All is the number of columns
// with both groups (SPEC.md 3.3.5).
const (
	CutColumn = 34
	All       = 38
)

// LengthColumn is the first sync length column, that of voice A, in a table
// with all 41 columns, and Whole is that number (SPEC.md 1.12.2). A writer
// first makes such a table, and then removes the groups that the tune does
// not use.
const (
	LengthColumn = 38
	Whole        = 41
)

// MostSyncLength is the longest sync length n. A sync waits 2n steps of the
// tone generator at period 2 (YMXS, SPEC.md 3.9.1). A sync length column has
// n - 1, in four bits (SPEC.md 1.12.2).
const MostSyncLength = 16

// MostCuts is the highest cut number. Numbers 1 to 127 select a cut of the
// index, and 0 the whole table (SPEC.md 1.11).
const MostCuts = 127

// MostCountedRows is the highest number of rows that a tick handler counts,
// in a word. This is a limit for a cut, and for a source without a marker
// (SPEC.md section 8).
const MostCountedRows = 65535

// MostWideRows is the highest number of rows of a source with two or three
// columns. The player has the distance between the columns, align(R), in a
// word (SPEC.md 3.1.3, section 8).
const MostWideRows = 65534

// Cut is a cut of a source: its first and its last row (SPEC.md 3.5).
type Cut struct {
	First, Last int
}

// HasMapping reports whether a table with these effects has mapping columns.
func HasMapping(effects int) bool {
	return effects&Maps != 0
}

// HasCuts reports whether it has cut columns.
func HasCuts(effects int) bool {
	return effects&Cuts != 0
}

// HasCopies reports whether a row starts copy from frame.
func HasCopies(effects int) bool {
	return effects&Copies != 0
}

// HasSyncs reports whether a row syncs a voice, at its frame or by a sync
// target (SPEC.md 3.3.5).
func HasSyncs(effects int) bool {
	return effects&Syncs != 0
}

// HasEvens reports whether the file is of version 14, with sync lengths in
// bit 4 of the coarse columns (SPEC.md 3.3.5).
func HasEvens(effects int) bool {
	return effects&Evens != 0
}

// HasLengths reports whether the table has sync length columns (SPEC.md
// 1.12.2, 3.3.5).
func HasLengths(effects int) bool {
	return effects&Lengths != 0
}

// HasClaims reports whether the tune has a claim list (SPEC.md 3.3.5, 3.6).
func HasClaims(effects int) bool {
	return effects&ClaimList != 0
}

// HasPitch reports whether the table has the depth columns (SPEC.md 9.3).
func HasPitch(effects int) bool {
	return effects&Pitch != 0
}

// HasBar reports whether the table has the bar column (SPEC.md 3.3.5).
func HasBar(effects int) bool {
	return effects&Bar != 0
}

// TableColumns returns every column of a table. Column makes a copy at each
// call, so a loop over the rows should use these.
func TableColumns(table *dtx.Table) [][]byte {
	columns := make([][]byte, table.Columns())
	for c := range columns {
		columns[c] = table.Column(c)
	}
	return columns
}

// ColumnCount returns the number of columns of a table with these effects:
// 30, plus 4 for mappings, 4 for cuts, 3 for sync lengths and 1 for the bar
// (SPEC.md 3.3.5).
func ColumnCount(effects int) int {
	count := C
	if HasMapping(effects) {
		count += 4
	}
	if HasCuts(effects) {
		count += 4
	}
	if HasLengths(effects) {
		count += 3
	}
	if HasPitch(effects) {
		count += 3
	}
	if HasBar(effects) {
		count++
	}
	return count
}

// LengthColumnOf returns the sync length column of voice v, or -1 if the
// table does not have one (SPEC.md 1.12.2).
func LengthColumnOf(effects, v int) int {
	if !HasLengths(effects) {
		return -1
	}
	at := C + v
	if HasMapping(effects) {
		at += 4
	}
	if HasCuts(effects) {
		at += 4
	}
	return at
}

// DepthColumnOf returns the depth column of voice v, or -1 if the table does
// not have one. The three depth columns come after the sync length columns
// (SPEC.md 9.3).
func DepthColumnOf(effects, v int) int {
	if !HasPitch(effects) {
		return -1
	}
	return ColumnCount(effects&^(Pitch|Bar)) + v
}

// MappingColumnOf returns the mapping column of effect i, or -1 if the table
// does not have one (SPEC.md 1.10).
func MappingColumnOf(effects, i int) int {
	if !HasMapping(effects) {
		return -1
	}
	return MappingColumn + i
}

// CutColumnOf returns the cut column of effect i, or -1 if the table does not
// have one. It is 34 + i after mapping columns, and 30 + i without them
// (SPEC.md 1.11.1).
func CutColumnOf(effects, i int) int {
	if !HasCuts(effects) {
		return -1
	}
	if HasMapping(effects) {
		return CutColumn + i
	}
	return MappingColumn + i
}

// MostTransformations is the highest transformation number. Numbers 1 to 127
// select a lookup table, and 0 uses the value unchanged (SPEC.md 1.10).
const MostTransformations = 127

// MostEntries is the highest number of entries of a transformation, one for
// each value of a byte (SPEC.md 3.4).
const MostEntries = 256

// Effect is the target column of effect 0. Each effect has four columns.
const Effect = 14

// The two resets in a control column (SPEC.md 1.9).
const (
	TimerReset = 0x40
	PlaceReset = 0x20
)

// Deferred is bit 3 of a control column: a deferred start (SPEC.md 1.9, 4.8).
const Deferred = 0x08

// Defers is bit 4 of the effects used: a row has a deferred start (SPEC.md
// 3.3).
const Defers = 0x10

// CountValue is bit 4 of a control column: the 0 in the count column is a
// value, with which the MFP counts 256, and does not mean that the column is
// not set (SPEC.md 1.1, 1.9).
const CountValue = 0x10

// Mask has the bits of each register that belong to it. The other bits are
// flags in a YM dump.
var Mask = [14]int{0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0x3F,
	0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F}

// Ports is bits 7 and 6 of R7, the directions of the two I/O ports, which
// must be 1 on an Atari ST (SPEC.md 1.4.2). When a row sets R7, the player
// adds them. A tick of a source on setR7 writes the byte as it is, so there
// the writer must set them in every row (rule 2(f)).
const Ports = 0xC0

// MixerTarget is the target for R7, the mixer (SPEC.md 2.1).
const MixerTarget = 7

// MostMixerKey is the highest key of a transformation for setR7. A key has
// the mixer in bits 5 to 0. In the file it is 192 higher, since both port
// bits are set (SPEC.md 6, rule 2(f)).
const MostMixerKey = 0xFF &^ Ports

// Marker is, for each target, the column of a source with the marker, or -1
// if the source is counted (SPEC.md 2.1, 3.1.6). The marker is bit 7, so it
// must be in a column for a register that does not use that bit. Targets 0 to
// 13 set one register, and are counted if it uses all eight bits. 14 to 19
// have the marker in the coarse period, 21 in the envelope shape, 22 to 24 in
// the noise period, and the sync targets 25 to 27 in the coarse period. 20,
// setEnvelope, sets two registers of eight bits, so it is counted.
var Marker = []int{-1, 0, -1, 0, -1, 0, 0, -1, 0, 0, 0, -1, -1, 0,
	1, 1, 1, 1, 1, 1, -1, 2, 0, 0, 0, 1, 1, 1}

// BesideColumn and BesideBit are for the columns that use all eight bits. A 0
// in such a column is a value if this bit in this other column is set, and
// otherwise it means that the register is not set (SPEC.md 1.1).
var (
	BesideColumn = [13]int{1, -1, 3, -1, 5, -1, -1, -1, -1, -1, -1, 13, 13}
	BesideBit    = [13]int{0x40, 0, 0x40, 0, 0x40, 0, 0, 0, 0, 0, 0, 0x40, 0x20}
)

// MFP is the clock of the timer chip, in Hz.
const MFP = 2457600

// Prescaler has, for each prescaler select, the number by which the clock is
// divided (SPEC.md 1.9).
var Prescaler = [8]int{0, 4, 10, 16, 50, 64, 100, 200}

// Columns has the columns of a tune and what belongs to them: the repeat row,
// the effects used, and the optional transformations, cuts and claims
// (SPEC.md 1.10, 1.11, 3.4 to 3.6). The schema package makes them from a YMXS
// tune, and the ym package makes such a tune from a YM dump.
type Columns struct {
	// Column[c][frame].
	Column [][]byte

	// Repeat is the repeat row, or R for a tune that plays once.
	Repeat int

	// Effects has the effects used: bits 3 to 0 for the effects, bit 4 for
	// deferred starts, bits 5 to 7 for mappings, cuts and copy from frame
	// (SPEC.md 3.3), and above these Syncs to Bar.
	Effects int

	// Transformations has the lookup tables. Transformation n is at index n -
	// 1, and its entry k is the result for value k (SPEC.md 3.4).
	Transformations [][]byte

	// Cuts has the cuts. Cut n is at index n - 1 (SPEC.md 3.5).
	Cuts []Cut

	// Claims is the claim list (SPEC.md 3.6). If it is not empty, Effects has
	// ClaimList set.
	Claims Claims
}

// Duration returns how many frames a source of this many rows runs, rounded
// up. A sixteenth of a frame is added first, because the source starts a
// little after the beginning of its frame. A count of 0 is 256 (SPEC.md
// 1.9.1, 6.4).
func Duration(rows, selects, count, frameRate int) int {
	counted := count
	if counted == 0 {
		counted = 256
	}
	divisor := int64(Prescaler[selects]) * int64(counted)
	scaled := int64(rows)*divisor*int64(frameRate) + MFP/16
	return int((scaled + MFP - 1) / MFP)
}

// NameIn returns the name of a column in a report, for a table with these
// effects. The groups that it does not have are left out, so the later ones
// have lower numbers (SPEC.md 1.12.2, 1.13, 3.3.5).
func NameIn(c, effects int) string {
	if HasBar(effects) && c == ColumnCount(effects)-1 {
		return "the bar"
	}
	if length := LengthColumnOf(effects, 0); length >= 0 && c >= length {
		return Name(LengthColumn + c - length)
	}
	if c >= MappingColumn && HasCuts(effects) && !HasMapping(effects) {
		return "effect " + itoa(c-MappingColumn) + " cut"
	}
	return Name(c)
}

// Name returns the name of a column in a report, for a table that has the
// mapping and the cut columns: the number of a register, or the effect and
// which of its columns it is.
func Name(c int) string {
	if c < Effect {
		return "R" + itoa(c)
	}
	if c >= LengthColumn {
		return "voice " + string(rune('A'+c-LengthColumn)) + " sync length"
	}
	if c >= CutColumn {
		return "effect " + itoa(c-CutColumn) + " cut"
	}
	if c >= MappingColumn {
		return "effect " + itoa(c-MappingColumn) + " mapping"
	}
	effect := (c - Effect) / 4
	part := ""
	switch (c - Effect) % 4 {
	case 0:
		part = "target"
	case 1:
		part = "source"
	case 2:
		part = "timer control"
	default:
		part = "timer count"
	}
	return "effect " + itoa(effect) + " " + part
}

func itoa(n int) string {
	if n < 10 {
		return string(rune('0' + n))
	}
	return string(rune('0'+n/10)) + string(rune('0'+n%10))
}
