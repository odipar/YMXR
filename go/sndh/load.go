package sndh

import (
	"fmt"

	"github.com/odipar/ymxr/go/ymxr"
)

// The warning of #356, as Load in the Java tree: the frames whose ticks
// leave the play call less than LoadCall of an 8 MHz ST's cycles. The
// model is the plain player of ticked.go, and each tick of a frame adds
// the cycles of the handler it runs, as measured on the ST (performance.md,
// The cycles of a tick on the ST).

// LoadCPU is the cycles of an 8 MHz ST's CPU a second.
const LoadCPU = 8_021_247

// LoadCall is the most cycles of a play call (requirements.md R4.5).
const LoadCall = 6_656

// The cycles of a tick on the ST, with its interrupt's entry, its rte and
// its waits on the bus, as the core is and on the lean core: of a source of
// one row and of a square; of a row of one, two and three columns, the last
// row marked; of a row of a counted source or under a cut; of copy from
// frame; and of a target of a sync at a sync length of 1, and of copy from
// frame on one.
var (
	LoadOne        = [2]int{140, 104}
	LoadSquare     = [2]int{164, 128}
	LoadMarked     = [3][2]int{{184, 148}, {248, 212}, {312, 276}}
	LoadCounted    = [3][2]int{{204, 168}, {268, 232}, {332, 296}}
	LoadCopied     = [3][2]int{{192, 172}, {256, 236}, {320, 300}}
	LoadSync       = [2]int{440, 404}
	LoadSyncCopied = [2]int{300, 280}
)

// The cycles added by each step of the sync length past the first, by a
// transformation, by the raster monitor, and by a column read through an
// absolute address.
const (
	LoadStep     = 64
	LoadMapped   = 24
	LoadMonitor  = 96
	LoadAbsolute = 12
)

// load is a subtune on the plain player's model, and the cycles of the
// ticks of a frame.
type load struct {
	*plain
	tune                    ymxr.File
	kinds                   []string
	lean, monitor, absolute int
	steps                   [3]int
	mapping                 [4]int
	cycles                  int64
}

func newLoad(tune ymxr.File, s *song, length int64, flags int) *load {
	l := &load{plain: newPlain(s, length), tune: tune, kinds: []string{""},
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
	l.due = func(i int) {
		if fx := &l.fx[i]; fx.connected {
			l.cycles += int64(l.monitor + l.cost(fx, l.mapping[i] != 0))
		}
	}
	return l
}

// next is the cycles of the ticks of the next frame.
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

// cost is the cycles of a tick of fx, the raster monitor's left out.
func (l *load) cost(fx *plainEffect, mapped bool) int {
	copied := fx.source == l.song.copy
	if fx.using >= ymxr.SyncTarget {
		steps := LoadStep * (l.steps[fx.using-ymxr.SyncTarget] - 1)
		if copied {
			return LoadSyncCopied[l.lean] + steps
		}
		return LoadSync[l.lean] + 2*l.absolute + steps
	}
	if !copied && !mapped {
		switch kind := l.kinds[fx.source]; {
		case kind == "one":
			return LoadOne[l.lean]
		case kind == "square" && fx.crun == 0:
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

// LoadCycles is the cycles of an 8 MHz ST in a frame of length, in
// 1 / 65,536 of an MFP cycle.
func LoadCycles(length int64) int64 {
	return length * LoadCPU / (65536 * ymxr.MFP)
}

// LoadWarning is the warning of a subtune on a core of those flags, each
// frame of length, or "" where every frame leaves the play call LoadCall
// and where a row starts a source or selects a cut the file does not have.
func LoadWarning(tune ymxr.File, length int64, flags int) string {
	s, ok := songOf(tune)
	if !ok {
		return ""
	}
	l := newLoad(tune, s, length, flags)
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

// LoadWarnings is the warnings of tunes, the subtunes of a file on a core
// of those flags, subtune i at the shortest of the lengths lengths[i]
// lists: a line a subtune, "tune N: " before it where there are several
// subtunes.
func LoadWarnings(tunes []ymxr.File, lengths [][]int64, flags int) []string {
	var out []string
	for i, tune := range tunes {
		shortest := lengths[i][0]
		for _, length := range lengths[i] {
			shortest = min(shortest, length)
		}
		said := LoadWarning(tune, shortest, flags)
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
