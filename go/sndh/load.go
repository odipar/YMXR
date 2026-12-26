package sndh

import (
	"fmt"

	"github.com/odipar/ymxr/go/ymxr"
)

// Finds the frames whose ticks do not leave enough time for play, so that a
// tool can warn about them (#356). Load in the Java tree does the same.
//
// If a timer comes again before its tick has ended, the next tick waits, and
// then runs before the program continues. If the ticks need all cycles of the
// CPU, a call of play therefore never ends. If a handler lowers the interrupt
// level, each tick then even starts inside the one before it, until the
// supervisor stack overflows.
//
// The model is the plain player of ticked.go. For each tick of a frame it
// adds the cycles of the handler, as measured on the ST (performance.md, The
// cycles of a tick on the ST). A frame has too little time left if that is
// less than LoadCall cycles.

// LoadCPU is the number of CPU cycles in a second on an 8 MHz ST.
const LoadCPU = 8_021_247

// LoadCall is the highest number of cycles that a call of play may need
// (requirements.md R4.5).
const LoadCall = 6_656

// The cycles of a tick on the ST. They include the interrupt entry, the rte
// and the waits for the bus. The first of each pair is for the normal core,
// and the second for the lean core. LoadOne is a source of one row, and
// LoadSquare a square. The next three have a pair for a row of one, two and
// three columns: LoadMarked for a source with a marker on its last row,
// LoadCounted for a counted source or a source with a cut, and LoadCopied for
// copy from frame. LoadSync is a target with sync and a sync length of 1, and
// LoadSyncCopied is copy from frame on such a target.
//
// LoadOne and LoadSquare are the same with a transformation, because the
// handler has the result. In a player with a handler for each row of a short
// loop, a short loop has the cycles of a square.
var (
	LoadOne        = [2]int{140, 104}
	LoadSquare     = [2]int{156, 120}
	LoadMarked     = [3][2]int{{184, 148}, {248, 212}, {312, 276}}
	LoadCounted    = [3][2]int{{204, 168}, {268, 232}, {332, 296}}
	LoadCopied     = [3][2]int{{192, 172}, {256, 236}, {320, 300}}
	LoadSync       = [2]int{440, 404}
	LoadSyncCopied = [2]int{300, 280}
)

// LoadHighest is the number of cycles that a tick of the highest effect of a
// tune saves on the normal core. It does not lower the interrupt level,
// because no other timer of the tune can interrupt it. A tick of copy from
// frame ends a pass, which never lowers the level.
const LoadHighest = 16

// loadPriority has the effects in the order of the priority of their timers
// in the MFP.
var loadPriority = [4]int{0, 2, 3, 1}

// The cycles that are added for each step of the sync length after the first,
// for a transformation, for the raster monitor, and for each column that is
// read through an absolute address.
const (
	LoadStep     = 64
	LoadMapped   = 24
	LoadMonitor  = 40
	LoadAbsolute = 12
)

// load is a subtune on the model of the plain player, with the cycles of the
// ticks in a frame.
type load struct {
	*plain
	tune                    ymxr.File
	loops                   int
	kinds                   []string
	lean, monitor, absolute int
	highest                 int
	steps                   [3]int
	mapping                 [4]int
	cycles                  int64
}

func newLoad(tune ymxr.File, s *song, length int64, flags, loops int) *load {
	l := &load{plain: newPlain(s, length), tune: tune, loops: loops, kinds: []string{""},
		steps: [3]int{1, 1, 1}}
	for i, source := range tune.Sources {
		l.kinds = append(l.kinds, Kind(source, tune.Counted[i]))
	}
	if flags&coreLean != 0 {
		l.lean = 1
	}
	if flags&coreMonitor != 0 {
		l.monitor = LoadMonitor
	}
	if flags&corePcrel == 0 {
		l.absolute = LoadAbsolute
	}
	l.highest = -1
	if l.lean == 0 {
		l.highest = highestOf(tune.Effects)
	}
	l.due = func(i int) {
		if fx := &l.fx[i]; fx.connected {
			l.cycles += int64(l.monitor + l.cost(i, l.mapping[i] != 0))
			if i == l.highest && fx.source != l.song.copy {
				l.cycles -= LoadHighest
			}
		}
	}
	return l
}

// highestOf returns the highest effect of a tune with these effects, or -1
// without any.
func highestOf(effects int) int {
	for _, i := range loadPriority {
		if effects>>i&1 != 0 {
			return i
		}
	}
	return -1
}

// next returns the cycles of the ticks in the next frame.
func (l *load) next() int64 {
	l.cycles = 0
	if !l.ended {
		s, effects := l.song, l.tune.Effects
		for v := range l.steps {
			l.steps[v] = 1
			if ymxr.HasLengths(effects) {
				l.steps[v] = s.at(l.row, ymxr.LengthColumnOf(effects, v))&15 + 1
			} else if ymxr.HasEvens(effects) && s.at(l.row, 1+2*v)&ymxr.Even != 0 {
				l.steps[v] = 2
			}
		}
		for i := 0; i < 4 && s.mappingAt >= 0; i++ {
			if m := s.at(l.row, s.mappingAt+i); m&0x80 != 0 {
				l.mapping[i] = m & 0x7F
			}
		}
	}
	l.step()
	return l.cycles
}

// cost returns the cycles of a tick of effect i, without those for the raster
// monitor. It is not the highest effect.
func (l *load) cost(i int, mapped bool) int {
	fx := &l.fx[i]
	copied := fx.source == l.song.copy
	if fx.using >= ymxr.SyncTarget {
		steps := LoadStep * (l.steps[fx.using-ymxr.SyncTarget] - 1)
		if copied {
			return LoadSyncCopied[l.lean] + steps
		}
		return LoadSync[l.lean] + 2*l.absolute + steps
	}
	if !copied {
		switch kind := l.kinds[fx.source]; {
		case kind == "one":
			return LoadOne[l.lean]
		case kind == "square" && fx.crun == 0,
			l.loops&(1<<i) != 0 && ShortLoop(l.tune, fx.source):
			return LoadSquare[l.lean]
		}
	}
	columns, row := CopyColumns(fx.using), LoadCopied
	if !copied {
		columns, row = l.tune.Sources[fx.source-1].Columns(), LoadMarked
		if fx.crun != 0 || l.tune.Counted[fx.source-1] {
			row = LoadCounted
		}
	}
	cost := row[columns-1][l.lean] + l.absolute*columns
	if mapped {
		cost += LoadMapped
	}
	return cost
}

// LoadVBLRate is the rate at which a program plays a tune from the VBL on a
// PAL display. Its frame has the length VBLLength.
const LoadVBLRate = 50

// LoadBar returns the bar column of a tune (SPEC.md 1.13), which shows how
// much time the ticks need. Every group of ymxr.BarRows rows has one value.
// It comes from the frame of the group whose ticks need the most cycles, on a
// core that reads rows through the program counter.
//
// The value is 0 if there are no ticks. Otherwise it is 1 plus the cycles
// divided by 1,024, and at most 255. A host draws a value V as 2V lines of
// 512 cycles.
//
// The model plays at least 3,000 frames, and at least the first pass and one
// pass of the loop. A frame of a tune at 50 Hz has the length of a PAL VBL.
// All values are 0 if a row starts a source or selects a cut that the file
// does not have, or has a target above 27.
func LoadBar(tune ymxr.File) []byte {
	rows := tune.Table.Rows()
	most := make([]int64, rows)
	if s, ok := songOf(tune); ok {
		length := LengthOf(tune.FrameRate)
		if tune.FrameRate == LoadVBLRate {
			length = VBLLength
		}
		l := newLoad(tune, s, length, corePcrel, 0)
		for f := 0; f < TickedFramesOf(tune); f++ {
			row, ended := l.row, l.ended
			ticks := l.next()
			if !ended && row >= 0 && row < rows {
				most[row] = max(most[row], ticks)
			}
		}
	}
	bar := make([]byte, rows)
	for first := 0; first < rows; first += ymxr.BarRows {
		end := min(rows, first+ymxr.BarRows)
		var peak int64
		for r := first; r < end; r++ {
			peak = max(peak, most[r])
		}
		value := int64(0)
		if peak != 0 {
			value = min(255, 1+peak>>ymxr.BarShift)
		}
		for r := first; r < end; r++ {
			bar[r] = byte(value)
		}
	}
	return bar
}

// LoadCycles returns the number of CPU cycles of an 8 MHz ST in a frame of
// this length, which is in units of 1/65,536 MFP cycle.
func LoadCycles(length int64) int64 {
	return length * LoadCPU / (65536 * ymxr.MFP)
}

// LoadWarning returns the warning for a subtune on a core with these flags
// and with frames of this length. The effects in loops have a handler for each
// row of a short loop. It returns "" if every frame leaves LoadCall cycles or
// more. It also does so if a row starts a source or selects a cut that the
// file does not have, or has a target above 27.
func LoadWarning(tune ymxr.File, length int64, flags, loops int) string {
	s, ok := songOf(tune)
	if !ok {
		return ""
	}
	l := newLoad(tune, s, length, flags, loops)
	frame := LoadCycles(length)
	var most int64
	var over []int
	for f := 0; f < TickedFramesOf(tune); f++ {
		ticks := l.next()
		most = max(most, ticks)
		if ticks+LoadCall > frame {
			over = append(over, f)
		}
	}
	if len(over) == 0 {
		return ""
	}
	return fmt.Sprintf("the ticks use up to %d%% of the cycles of an 8 MHz ST and leave the"+
		" play call less than %d cycles in %s", (100*most+frame/2)/frame, LoadCall,
		listed(over))
}

// LoadWarnings returns the warnings for the subtunes of a file on a core with
// these flags and short loops, a line for each subtune that needs one. A
// subtune is tested with the shortest of its lengths, which are in lengths[i].
// If there are several subtunes, the line begins with "tune N: ".
func LoadWarnings(tunes []ymxr.File, lengths [][]int64, flags, loops int) []string {
	var out []string
	for i, tune := range tunes {
		shortest := lengths[i][0]
		for _, length := range lengths[i] {
			shortest = min(shortest, length)
		}
		said := LoadWarning(tune, shortest, flags, loops)
		if said == "" {
			continue
		}
		if len(tunes) > 1 {
			said = fmt.Sprintf("tune %d: %s", i+1, said)
		}
		out = append(out, said)
	}
	return out
}
