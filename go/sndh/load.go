package sndh

import (
	"fmt"
	"math/bits"

	"github.com/odipar/dtx/go/dtx"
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
// copy from frame. LoadAimed is copy from frame after the frame has aimed the
// vector at its faster handler (aim). LoadSync is a target with sync and a
// sync length of 1, and LoadSyncCopied is copy from frame on such a target.
//
// LoadOne and LoadSquare are the same with a transformation, because the
// handler has the result. In a player with a handler for each row of a short
// loop, a short loop has the cycles of a square.
//
// LoadPitch is a pitch source in a row where the registers stay as they are,
// and LoadPitchWrite is added for each register that the row writes. Its
// handlers keep the interrupt level, so the figures are the same for the
// highest effect.
var (
	LoadOne        = [2]int{140, 104}
	LoadSquare     = [2]int{156, 120}
	LoadMarked     = [3][2]int{{184, 148}, {248, 212}, {312, 276}}
	LoadCounted    = [3][2]int{{204, 168}, {268, 232}, {332, 296}}
	LoadCopied     = [3][2]int{{192, 172}, {256, 236}, {320, 300}}
	LoadAimed      = [3][2]int{{140, 104}, {168, 132}, {196, 160}}
	LoadSync       = [2]int{440, 404}
	LoadSyncCopied = [2]int{300, 280}
	LoadPitch      = [2]int{112, 92}
)

// LoadPitchWrite is the number of cycles of a tick of a pitch source for each
// register that it writes.
const LoadPitchWrite = 28

// LoadHighest is the number of cycles that a tick of the highest effect of a
// tune saves on the normal core. It does not lower the interrupt level,
// because no other timer of the tune can interrupt it. A tick of copy from
// frame on the counted handler ends a pass, which never lowers the level.
const LoadHighest = 16

// loadPriority has the effects in the order of the priority of their timers
// in the MFP.
var loadPriority = [4]int{0, 2, 3, 1}

// The cycles that are added for each step of the sync length after the first,
// for a transformation, for the write of 15 before a tone period (raises), for
// the raster monitor, and for each column that is read through an absolute
// address.
const (
	LoadStep     = 64
	LoadMapped   = 24
	LoadRaised   = 28
	LoadMonitor  = 40
	LoadAbsolute = 12
)

// LoadAimedMonitor is the number of cycles that the raster monitor adds to a
// tick of copy from frame on its faster handler, more than to another tick.
// LoadPitchMonitor is that number for a tick of a pitch source. On the normal
// core that tick then lowers the interrupt level too, except on the highest
// effect.
const (
	LoadAimedMonitor = 12
	LoadPitchMonitor = 28
)

// The cycles that are added on a buffered core with deferred starts, for an
// effect that does not count its passes and for one that does. They are for
// the end of a pass, a source of one row, row 1 of a square, and copy from
// frame on its faster handler. The first of two pairs is for the highest
// effect, and the second for the others.
var (
	LoadPass       = [2][2]int{{24, 40}, {24, 48}}
	LoadPassOne    = [2][2]int{{32, 48}, {24, 40}}
	LoadPassSquare = [2][2]int{{0, 20}, {0, 20}}
	LoadPassAimed  = [2][2]int{{12, 20}, {12, 20}}
)

// load is a subtune on the model of the plain player, with the cycles of the
// ticks in a frame.
type load struct {
	*plain
	tune  ymxr.File
	loops int
	kinds []string
	// varies is set for each source whose second column has more than one
	// value, without the marker.
	varies                  []bool
	lean, monitor, absolute int
	highest                 int
	// steps has the sync lengths, and before those before the row of this
	// frame.
	steps, before [3]int
	// For each effect, kept is the kept mapping, waiting that of a start that
	// waits, and mapping the running one (SPEC.md 1.10.3).
	kept, waiting, mapping [4]int
	// counted is set if the handler of an effect compares its place with the
	// last row, as that of a counted source does. cut is the cut that the
	// effect had before the row, and was whether its timer was counting then.
	counted [4]bool
	cut     [4]int
	was     [4]bool
	// fresh is set if an effect has started since the last frame, and late if
	// its next tick has the sync length before the row (SPEC.md 5.1).
	fresh, late [4]bool
	// untested has the effects that the frame still has to test for the
	// faster handler of copy from frame, and aimed those that run it, a bit
	// for each.
	untested, aimed int
	// once is set if a buffered core starts a source of one column that plays
	// once on the counted handler.
	once bool
	// passes has 1 for each effect that counts its passes and 0 for each
	// other one. It is nil on a core without the count.
	passes []int
	cycles int64
}

// newLoad returns the model for a subtune. core has the features of a buffered
// core, and is nil for another one.
func newLoad(tune ymxr.File, s *song, length int64, flags, loops int, core *TickedCore) *load {
	l := &load{plain: newPlain(s, length), tune: tune, loops: loops, kinds: []string{""},
		varies: []bool{false}, steps: [3]int{1, 1, 1}, before: [3]int{1, 1, 1}}
	for i, source := range tune.Sources {
		l.kinds = append(l.kinds, Kind(source, tune.Counted[i]))
		l.varies = append(l.varies, varies(source, tune.Counted[i]))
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
	l.once = core != nil && core.Mapped && s.cutAt >= 0 && !earlyOf(s)
	if core != nil && core.Defers {
		l.passes = make([]int, 4)
		for i := range l.passes {
			if tune.Effects&ymxr.Defers != 0 {
				l.passes[i] = core.Defer >> i & 1
			}
		}
	}
	l.due = func(i int) {
		if l.fx[i].connected {
			l.cycles += int64(l.monitor + l.cost(i))
			l.late[i] = false
		}
	}
	l.played = l.follow
	l.switched = func(i int) {
		l.mapping[i] = l.waiting[i]
		l.started(i)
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
	for i := range l.was {
		l.was[i] = l.counting(i)
		l.cut[i] = l.fx[i].crun
	}
	if !l.ended {
		s, effects := l.song, l.tune.Effects
		l.before = l.steps
		for v := range l.steps {
			l.steps[v] = 1
			if ymxr.HasLengths(effects) {
				l.steps[v] = s.at(l.row, ymxr.LengthColumnOf(effects, v))&15 + 1
			} else if ymxr.HasEvens(effects) && s.at(l.row, 1+2*v)&ymxr.Even != 0 {
				l.steps[v] = 2
			}
		}
	}
	l.step()
	return l.cycles
}

// follow follows the mapping, the handler and the first sync of each effect
// over a row (SPEC.md 1.10.2, 1.10.3 and 5.1; 68k/player/cut.S).
func (l *load) follow(r int) {
	song := l.song
	set := false
	for i := range l.fx {
		if song.effects&(1<<i) == 0 {
			continue
		}
		fx := &l.fx[i]
		t := ymxr.Effect + 4*i
		s, k := song.at(r, t+1), song.at(r, t+2)
		m, x := 0, 0
		if song.mappingAt >= 0 {
			m = song.at(r, song.mappingAt+i)
		}
		if song.cutAt >= 0 {
			x = song.at(r, song.cutAt+i)
		}
		unset := s&0x80 == 0
		if m&0x80 != 0 && s != 0x80 {
			l.kept[i] = m & 0x7F
		}
		if !unset && s != 0x80 {
			if fx.pending != nil {
				l.waiting[i] = l.kept[i]
			} else {
				l.mapping[i] = l.kept[i]
				l.started(i)
			}
		} else if unset && l.was[i] && fx.connected {
			if m&0x80 != 0 {
				l.mapping[i] = l.kept[i]
			}
			if x&0x80 != 0 {
				l.recut(i)
			}
		}
		again := k&0x80 != 0 && k&7 != 0 && (k&0x40 != 0 || !l.was[i])
		l.late[i] = !l.fresh[i] && !again && fx.pending == nil
		l.fresh[i] = false
		if song.at(r, t)|s|k|m|x >= 0x80 || song.at(r, t+3) != 0 {
			set = true
			l.aimed &^= 1 << i
		}
		set = set || fx.pending != nil
	}
	if song.copy > 0 {
		l.aim(set)
	}
}

// started selects the handler for a start of effect i.
func (l *load) started(i int) {
	fx := &l.fx[i]
	l.fresh[i] = true
	if fx.source == l.song.copy {
		l.counted[i] = true
		return
	}
	source := l.tune.Sources[fx.source-1]
	l.counted[i] = fx.crun != 0 || l.tune.Counted[fx.source-1] ||
		l.once && l.mapping[i] == 0 && source.Columns() == 1 &&
			source.Repeat() == source.Rows()
}

// recut selects the handler of effect i after a recut. A square stays in its
// handler if the cut has both rows, and a source of one row for every cut,
// unless a start waits.
func (l *load) recut(i int) {
	fx := &l.fx[i]
	if l.cut[i]|fx.crun == 0 || fx.source == l.song.copy {
		return
	}
	kind := l.kinds[fx.source]
	rows := l.song.cutRows(fx.crun, l.song.rowsOf(fx.source))
	l.counted[i] = l.counted[i] || fx.pending != nil ||
		kind != "one" && !(kind == "square" && rows[0] == 0 && rows[1] == 1)
}

// aim tests one effect for the faster handler of copy from frame, as
// ymxr_cxon does (68k/player/copy.S). A frame with set marks all effects for
// the test: a row sets a column of an effect, or a start waits.
func (l *load) aim(set bool) {
	if set {
		l.untested = 0xF
		return
	}
	if l.untested == 0 {
		return
	}
	i := bits.Len(uint(l.untested)) - 1
	l.untested &^= 1 << i
	fx := &l.fx[i]
	if fx.source != l.song.copy || !l.live(i) || l.mapping[i] != 0 ||
		fx.using >= ymxr.SyncTarget {
		return
	}
	registers := registersOf(fx.using)
	if l.song.syncs && registers&0x3F != 0 {
		return
	}
	for j := range l.fx {
		if j != i && l.aimed>>j&1 != 0 && registers&registersOf(l.fx[j].using) != 0 {
			return
		}
	}
	l.aimed |= 1 << i
}

// registersOf returns the registers of a target below 25, a bit for each
// (SPEC.md 2.1).
func registersOf(target int) int {
	switch {
	case target < 14:
		return 1 << target
	case target < 17:
		return 3 << (2 * (target - 14))
	case target < 20:
		return 3<<(2*(target-17)) | 1<<(target-9)
	case target == 20:
		return 3 << 11
	case target == 21:
		return 7 << 11
	}
	return 1<<6 | 1<<(target-14)
}

// cost returns the cycles of a tick of effect i, without those for the raster
// monitor.
func (l *load) cost(i int) int {
	fx := &l.fx[i]
	copied := fx.source == l.song.copy
	saved := 0
	if i == l.highest {
		saved = LoadHighest
	}
	if ymxr.IsPitch(fx.using) {
		monitor := 0
		if l.monitor != 0 {
			monitor = LoadPitchMonitor
			if l.lean == 0 {
				monitor += LoadHighest - saved
			}
		}
		return LoadPitch[l.lean] + LoadPitchWrite*len(l.pitchTick(i)) + monitor
	}
	if fx.using >= ymxr.SyncTarget {
		steps := l.steps
		if l.late[i] {
			steps = l.before
		}
		more := LoadStep * (steps[fx.using-ymxr.SyncTarget] - 1)
		if copied {
			return LoadSyncCopied[l.lean] + more
		}
		return LoadSync[l.lean] + 2*l.absolute - saved + more
	}
	mapped := 0
	if l.mapping[i] != 0 {
		mapped = LoadMapped
	}
	if copied {
		columns := CopyColumns(fx.using)
		if l.aimed>>i&1 == 0 {
			return LoadCopied[columns-1][l.lean] + l.absolute*columns + mapped +
				l.pass(LoadPass, i)
		}
		monitor := 0
		if l.monitor != 0 {
			monitor = LoadAimedMonitor
		}
		return LoadAimed[columns-1][l.lean] + monitor - saved + l.pass(LoadPassAimed, i)
	}
	kind := l.kinds[fx.source]
	if kind == "one" && !l.counted[i] {
		return LoadOne[l.lean] - saved + l.pass(LoadPassOne, i)
	}
	if kind == "square" && !l.counted[i] ||
		l.loops&(1<<i) != 0 && ShortLoop(l.tune, fx.source) {
		return LoadSquare[l.lean] - saved + l.pass(LoadPassSquare, i)
	}
	columns, row := l.tune.Sources[fx.source-1].Columns(), LoadMarked
	if l.counted[i] {
		row = LoadCounted
	}
	raised := 0
	if l.raises(fx) {
		raised = LoadRaised
	}
	return row[columns-1][l.lean] + l.absolute*columns + mapped + raised - saved +
		l.pass(LoadPass, i)
}

// raises reports whether each tick of an effect first writes 15 to the coarse
// register of its voice. That is so on a target of a tone or a voice, for a
// source whose coarse column has more than one value (SPEC.md 5.1).
func (l *load) raises(fx *plainEffect) bool {
	return fx.using >= 14 && fx.using < 20 && l.varies[fx.source]
}

// varies reports whether the second column of a source has more than one value,
// without the marker of a source that is not counted.
func varies(source *dtx.Table, counted bool) bool {
	if source.Columns() < 2 {
		return false
	}
	column, bits := source.Column(1), byte(0x7F)
	if counted {
		bits = 0xFF
	}
	for _, one := range column {
		if (one^column[0])&bits != 0 {
			return true
		}
	}
	return false
}

// pass returns the cycles that a tick of effect i needs more if it ends a
// pass, on a buffered core with deferred starts.
func (l *load) pass(more [2][2]int, i int) int {
	if l.passes == nil || !l.last(i) {
		return 0
	}
	if i == l.highest {
		return more[0][l.passes[i]]
	}
	return more[1][l.passes[i]]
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
// does not have, or has a reserved target.
func LoadBar(tune ymxr.File) []byte {
	rows := tune.Table.Rows()
	most := make([]int64, rows)
	if s, ok := songOf(tune); ok {
		length := LengthOf(tune.FrameRate)
		if tune.FrameRate == LoadVBLRate {
			length = VBLLength
		}
		l := newLoad(tune, s, length, corePcrel, 0, nil)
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
// row of a short loop. core has the features of a buffered core, and is nil
// for another one. LoadWarning returns "" if every frame leaves LoadCall
// cycles or more. It also does so if a row starts a source or selects a cut
// that the file does not have, or has a reserved target.
func LoadWarning(tune ymxr.File, length int64, flags, loops int, core *TickedCore) string {
	s, ok := songOf(tune)
	if !ok {
		return ""
	}
	frame := LoadCycles(length)
	if LoadCall > frame {
		return fmt.Sprintf("a frame has %d cycles on an 8 MHz ST, and a play call can need %d",
			frame, LoadCall)
	}
	l := newLoad(tune, s, length, flags, loops, core)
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
func LoadWarnings(tunes []ymxr.File, lengths [][]int64, flags, loops int,
	core *TickedCore) []string {
	var out []string
	for i, tune := range tunes {
		shortest := lengths[i][0]
		for _, length := range lengths[i] {
			shortest = min(shortest, length)
		}
		said := LoadWarning(tune, shortest, flags, loops, core)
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
