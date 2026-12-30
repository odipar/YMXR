package ymxr

import (
	"math/bits"

	"github.com/odipar/dtx/go/dtx"
)

// RowCycles returns the cycles of the player for each row of a tune, above
// those of a row that leaves every column unset. The advance to the next row
// is not in them. They are those of the player without -buffered.
//
// The rig counted them for each kind of row (tools.md 17). Some kinds have
// one average: a sync, a deferred start, a cut, and a start in a tune with a
// sync, of a counted source, of a source with several columns and of copy
// from frame. Those of a pitch source are in pitchCosts and pitchReset, and
// pitchCut has more for an effect whose pitch source has a cut or a deferred
// start.
func RowCycles(column [][]byte, effects int, sources []Source, pitch Pitch) []int {
	kinds, pitches := make([]int, len(sources)), make([]pitchCosts, len(sources))
	for n, source := range sources {
		kinds[n], pitches[n] = startKind(source, effects), pitchCostsOf(source)
	}
	var cuts [4]bool
	for _, pair := range pitch.Pairs {
		cuts[pair.Effect] = cuts[pair.Effect] || pair.Cuts
	}
	cycles := make([]int, len(column[0]))
	var running, pitched [4]int
	for row := range cycles {
		cycles[row] = registerCycles(column, row)
		if HasSyncs(effects) && (column[1][row]|column[3][row]|column[5][row])&Sync != 0 {
			cycles[row] += 700
		}
		for i := range running {
			var more int
			more, running[i] = effectCycles(column, effects, row, i, kinds, running[i])
			cycles[row] += more
			more, pitched[i] = pitchCycles(column, effects, row, i, pitches, cuts[i], pitched[i])
			cycles[row] += more
		}
	}
	for i := range running {
		addShapes(column, i, cycles)
	}
	return cycles
}

// busyOf returns the cycles of the player beside the advance to each row
// (tools.md 4.9), or nil if these packers do not write DTX7. The play call of
// a row ends with the advance to the next one. The advance to the repeat row
// is in two calls: that of the row before it, and that of the last row.
func busyOf(packers []dtx.Packer, column [][]byte, repeat, effects int,
	sources []Source, pitch Pitch) []int {
	if packedAs(packers).DTX != dtx.DTX7 {
		return nil
	}
	cycles := RowCycles(column, effects, sources, pitch)
	busy := make([]int, len(cycles))
	copy(busy[1:], cycles)
	if repeat < len(cycles) {
		busy[repeat] = max(busy[repeat], cycles[len(cycles)-1])
	}
	return busy
}

// busyOfFile does the same for the table of a tune file.
func busyOfFile(packers []dtx.Packer, one File) []int {
	sources := make([]Source, len(one.Sources))
	for n, source := range one.Sources {
		sources[n] = Source{Columns: TableColumns(source), Repeat: source.Repeat(),
			Counted: one.Counted[n]}
	}
	return busyOf(packers, TableColumns(one.Table), one.Table.Repeat(), one.Effects, sources,
		one.Pitch)
}

// shapeCycles has the cycles for an effect on R13: for a start without a timer
// reset and with one, and for a stop, which waits until after the four effects.
// begins and ends are for a row that also sets R13, with a start or a stop.
var shapeCycles = struct{ start, reset, begins, stop, ends int }{130, 350, 500, 500, 700}

// addShapes adds the cycles for effect i on R13 (SPEC.md 4.3 step 8), if a row
// needs the block buzzer for it (RampsOf in link.go).
func addShapes(column [][]byte, i int, cycles []int) {
	more, kept, on, needs := make([]int, len(cycles)), 0, false, false
	targets, sources, controls := column[Effect+4*i], column[Effect+4*i+1], column[Effect+4*i+2]
	for row := range cycles {
		source, control, shape := sources[row], controls[row], column[13][row]&0x80 != 0
		if targets[row]&0x80 != 0 {
			kept = int(targets[row] & 0x7F)
		}
		before := on
		if source > 0x80 {
			on = Shapes(kept)
		}
		switch {
		case source == 0x80 && control < 0x80 && on:
			more[row], needs = shapeCycles.stop, true
			if shape {
				more[row] += shapeCycles.ends
			}
		case source > 0x80 && (before || on):
			more[row] = shapeCycles.start
			if control&TimerReset != 0 {
				more[row] = shapeCycles.reset
				if shape {
					more[row] += shapeCycles.begins
				}
			}
		}
		needs = needs || (before || on) && shape && source|control >= 0x80
	}
	for row := range cycles {
		if needs {
			cycles[row] += more[row]
		}
	}
}

// registerCycles returns the cycles for columns 0 to 13 of a row.
func registerCycles(column [][]byte, row int) int {
	at := func(c int) byte { return column[c][row] }
	cycles := 0
	for _, c := range []int{1, 3, 5, 6, 7, 8, 9, 10, 13} {
		cycles += 26 * int(at(c)>>7)
	}
	for c := 0; c < 6; c += 2 {
		switch fine, coarse := at(c), at(c+1); {
		case fine != 0:
			cycles += 30
		case coarse&0x40 != 0:
			cycles += 66
		case coarse != 0:
			cycles += 40
		}
	}
	if at(11)|at(12)|at(13) == 0 {
		return cycles
	}
	switch {
	case at(11) != 0:
		cycles += 44
	case at(13)&0x40 != 0:
		cycles += 88
	default:
		cycles += 62
	}
	switch {
	case at(12) != 0:
		cycles += 10
	case at(13)&0x20 != 0:
		cycles += 26
	}
	return cycles
}

// pitchCosts has the cycles of a pitch source in a row, above those of the
// other columns of its effect: for a start, for a change of the note or the
// detune with the coarse bit, and for one without it. rows is the number of
// rows of the source.
type pitchCosts struct{ rows, start, whole, fine int }

// pitchReset is the number of cycles for a reset of the place without a start.
// pitchPlace is that for a start at the place of a pitch source that runs: with
// as many rows, and with another number of rows.
const pitchReset = 522

var pitchPlace = [2]int{170, 528}

// pitchCut has the cycles above these for an effect with a pair whose flag for
// a cut or a deferred start is set (SPEC.md 3.7): for a start, for a change
// with the coarse bit, and for one without it. waits is that for a deferred
// start of a pitch source, and other that for one of another source while a
// pitch source runs. They are averages over sources of 8 to 64 rows.
var pitchCut = struct{ start, whole, fine, waits, other int }{800, 960, 290, 1800, 1300}

// pitchCostsOf returns these cycles for a source. They depend on the number of
// its values, and on the number of rows whose value is not that of the row
// before. The first two are averages: the player needs more cycles if the
// handlers write other coarse halves than before (performance.md, A pitch
// source).
func pitchCostsOf(source Source) pitchCosts {
	var used [0x80]bool
	rows, values := 0, 0
	before := source.Columns[0][source.Rows()-1] & 0x7F
	for _, value := range source.Columns[0] {
		value &= 0x7F
		if value != before {
			rows++
		}
		if !used[value] {
			used[value] = true
			values++
		}
		before = value
	}
	return pitchCosts{rows: source.Rows(), start: 400 + 26*rows + 30*values,
		whole: 710 + 26*rows + 30*values, fine: 262 + 12*rows + 20*values}
}

// pitchCycles returns these cycles for effect i in a row, and the number of the
// pitch source that runs after it, or 0 without one. running is that number
// before the row. A row that starts a pitch source sets the note. With cuts, a
// start in a row that sets the cut column has the cycles of pitchCut already
// (effectCycles).
func pitchCycles(column [][]byte, effects, row, i int, costs []pitchCosts, cuts bool,
	running int) (int, int) {
	at := PitchColumnOf(effects)
	if at < 0 {
		return 0, 0
	}
	note, source, control := column[at+4+i][row], column[Effect+4*i+1][row], column[Effect+4*i+2][row]
	number, waits := int(source&0x7F), cuts && control&Deferred != 0
	if source&0x80 != 0 && number > 0 {
		if note&NoteSet == 0 || number > len(costs) {
			if waits && running > 0 {
				return pitchCut.other, 0
			}
			return 0, 0
		}
		cycles := costs[number-1].start
		switch {
		case running == 0 || control&PlaceReset != 0:
		case costs[number-1].rows == costs[running-1].rows:
			cycles += pitchPlace[0]
		default:
			cycles += pitchPlace[1]
		}
		if cut := CutColumnOf(effects, i); cuts && (cut < 0 || column[cut][row]&0x80 == 0) {
			cycles += pitchCut.start
		}
		if waits {
			cycles += pitchCut.waits
		}
		return cycles, number
	}
	cycles := 0
	if running > 0 && note&NoteSet != 0 {
		coarse := note&NoteCoarse != 0
		cycles = costs[running-1].fine
		if coarse {
			cycles = costs[running-1].whole
		}
		switch {
		case cuts && coarse:
			cycles += pitchCut.whole
		case cuts:
			cycles += pitchCut.fine
		}
	}
	if source&0x80 != 0 {
		return cycles, 0
	}
	if running > 0 && control&0x80 != 0 && control&PlaceReset != 0 {
		cycles += pitchReset
	}
	return cycles, running
}

// The kinds of a start with exact cycles, by the source: one row, a loop of
// two rows, and any other. For the other kinds, startKind returns the cycles.
const (
	startOne = 1 + iota
	startSquare
	startLong
)

func startKind(source Source, effects int) int {
	switch {
	case HasSyncs(effects):
		return 3000
	case source.Width() > 1:
		return 1250
	case source.Counted:
		return 850
	case source.Rows() == 1:
		return startOne
	case source.Rows() == 2 && source.Repeat == 0:
		return startSquare
	}
	return startLong
}

// effectCycles returns the cycles for the columns of effect i in a row, and
// the kind of the source that runs after it. running is the kind before the
// row. A kind is 0 while no source runs, and for copy from frame.
func effectCycles(column [][]byte, effects, row, i int, kinds []int, running int) (int, int) {
	set := func(c int) int {
		if c < 0 {
			return 0
		}
		return bits.OnesCount8(column[c][row] & 0x80)
	}
	target := Effect + 4*i
	source, control, counts := target+1, target+2, column[target+3][row] != 0
	mapped, cut := set(MappingColumnOf(effects, i)), set(CutColumnOf(effects, i))
	if set(target)+set(source)+set(control)+mapped+cut == 0 {
		if counts {
			return 52, running
		}
		return 0, running
	}
	flags := int(column[control][row])
	cycles := 98 + 38*set(target) + 18*mapped
	if set(control) == 1 {
		// timers C and D have one control register
		cycles += [4]int{0, 116, 0, 72}[i]
		switch reset := flags&TimerReset != 0; {
		case reset && counts:
			cycles += 160
		case reset:
			cycles += 188
		case counts && (i == 1 || i == 3):
			cycles += 138
		case counts:
			cycles += 172
		default:
			cycles += 134
		}
	}
	number := int(column[source][row] & 0x7F)
	switch {
	case set(source) == 0:
		return cycles + 240*mapped + 1000*cut, running
	case number == 0:
		return cycles + 56, 0
	case number > len(kinds):
		return cycles + 2000, 0
	}
	kind := kinds[number-1]
	again := kind == running && flags&PlaceReset == 0
	tables := HasMapping(effects) || HasCuts(effects) || HasPitch(effects)
	switch {
	case kind == startOne && tables:
		cycles += 356
	case kind == startOne:
		cycles += 226
	case kind == startSquare && again && tables:
		cycles += 306
	case kind == startSquare && again:
		cycles += 192
	case kind == startSquare && tables:
		cycles += 498
	case kind == startSquare:
		cycles += 306
	case kind == startLong && tables:
		cycles += 448 + 190*mapped
	case kind == startLong:
		cycles += 318
	default:
		cycles += kind + 1000*mapped
	}
	if flags&Deferred != 0 {
		cycles += 1000
	}
	return cycles + 1000*cut, kind
}
