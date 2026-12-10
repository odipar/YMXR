package schedule

import (
	"fmt"

	"github.com/odipar/ymxr/go/ymxr"
)

// The registers each target's tick writes, in the order it writes them
// (SPEC.md 2.1): a source's column k writes register k of its target, and
// the last column is the marker's, which the tick tests (5.1 step 3).
var targets = [][]int{
	{0}, {1}, {2}, {3}, {4}, {5}, {6}, {7}, {8}, {9}, {10}, {11}, {12}, {13},
	{0, 1}, {2, 3}, {4, 5},
	{0, 8, 1}, {2, 9, 3}, {4, 10, 5},
	{11, 12}, {11, 12, 13},
	{8, 6}, {9, 6}, {10, 6},
	{0, 1}, {2, 3}, {4, 5},
}

// lastColumn is the source column each target's tick writes last: the
// column of the marker's register (SPEC.md 2.1, 5.1 step 2).
var lastColumn = []int{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
	1, 1, 1, 1, 1, 1, 1, 2, 0, 0, 0, 1, 1, 1}

// Kind is the operation of a frame that reads whether a timer counts
// (odipar/YMXR#473, what the frame reads back).
type Kind int

const (
	// Remap is a row that sets the mapping column and leaves the source
	// column unset: a running timer ticks through the new mapping, a
	// stopped one keeps it for its next start (SPEC.md 4.3.1).
	Remap Kind = iota
	// Recut is a row that sets the cut column and leaves the source column
	// unset: a running timer moves to the cut (4.3.2).
	Recut
	// Arming is a deferred start: pending on a running timer, a start at
	// the frame on a stopped one (4.8).
	Arming
	// SyncStart is a select with bit 6 clear on an effect whose last start
	// is on a target of a sync: a stopped timer it starts syncs the voice
	// (4.3 step 7).
	SyncStart
	// Copy is a register the row writes and a running copy from frame
	// writes at its ticks in its place (3.1.7, 4.4).
	Copy
	// Busy is a voice the row syncs and a running effect writes the period
	// of (4.4.1).
	Busy
	// Reset is a row that resets the timer in a tune that maps a value:
	// the buffered core reads the select before the reset on each such
	// row and uses it only for the row's remap or recut, each a separate
	// read above.
	Reset
	// Voices is a row that syncs a voice: the buffered core reads every
	// effect's select and uses it only for an effect whose target writes
	// the voice's period, a Busy read.
	Voices
)

var kindNames = []string{"remap", "recut", "arming", "sync start", "copy", "busy", "reset",
	"voices"}

// Used reports whether the frame uses the answer of a read of that kind.
func (k Kind) Used() bool {
	return k != Reset && k != Voices
}

func (k Kind) String() string {
	return kindNames[k]
}

// Read is a read of whether a timer counts that a play call makes before
// the row writes that timer's control register.
type Read struct {
	Frame  int
	Effect int
	Kind   Kind
	// Counts is the exact answer: the MFP's timer at the play call.
	Counts bool
	// Following is the answer of following, pass 3a's model, and Rows
	// the answer of the rows alone, without following's halt.
	Following bool
	Rows      bool
	// Since is the frames since the timer's last restart at a play call,
	// 0 where it has none.
	Since int
	// Margin is the MFP cycles from the play call to the nearest halt that
	// changes the answer where it crosses the play call, -1 where none does.
	Margin float64
}

// Halt is a tick that stops its timer: the last row of a source that
// plays once (SPEC.md 5.1 step 5).
type Halt struct {
	// Frame is the play call before the halt: the halt is between it and
	// the next one.
	Frame  int
	Effect int
	// At is the MFP cycles from that play call.
	At float64
	// Since is the frames from the timer's last restart at a play call to
	// Frame: a host frame length Δ cycles off the nominal one moves the
	// halt Since times Δ against the play call of Frame.
	Since int
}

// pending is a deferred start (SPEC.md 4.8).
type pending struct {
	source, using, cut, count, selects int
	timerReset, placeReset             bool
}

// effect is the part of an effect's state that sets when its timer ticks
// and stops: SPEC.md 4.1 step 4, 4.3 and 5.1 without the chip.
type effect struct {
	target, using  int
	source         int
	count, selects int
	cut, crun      int
	place          int
	pending        *pending
}

// player is the reference player of the schedule: the tune's rows frame
// by frame and the timers tick by tick (SPEC.md 4, 5), each play call's
// reads of whether a timer counts with the exact answer.
type player struct {
	tune   ymxr.File
	timers *Timers
	fx     [4]effect
	row    int
	ended  bool
	// halts and reads are those of the frames played so far.
	halts []Halt
	reads []Read
	// counting is, at each play call before its row, which timers count,
	// bit e for effect e.
	counting []byte
	// restarted is the frame of each timer's last restart at a play call,
	// -1 before the first.
	restarted [4]int
	// stops is, for each timer, the play calls that start or stop it.
	stops [4][]int
}

// newPlayer is the player before the first frame: every timer stopped,
// each data register at the count the rig's host leaves (Timer C's 192,
// every other 256).
func newPlayer(tune ymxr.File) (*player, error) {
	if ymxr.HasClaims(tune.Effects) {
		return nil, fmt.Errorf("a tune with a claim list is left to a later" +
			" version of the schedule")
	}
	p := &player{tune: tune,
		timers: NewTimers(tune.Effects&0x0F, [4]int{256, 256, 256, 192})}
	for e := range p.restarted {
		p.restarted[e] = -1
	}
	return p, nil
}

// copySource is copy from frame's source number, 0 where the tune has none.
func (p *player) copySource() int {
	if p.tune.Copies() {
		return len(p.tune.Sources) + 1
	}
	return 0
}

// shape is source s's R and RR, 1 and 0 for copy from frame (SPEC.md
// 3.1.7).
func (p *player) shape(s int) (int, int) {
	if s == p.copySource() {
		return 1, 0
	}
	t := p.tune.Sources[s-1]
	return t.Rows(), t.Repeat()
}

// rowsOf is the first and the last row of a cut of a source of R rows
// (SPEC.md 1.11.4).
func (p *player) rowsOf(cut, rows int) (int, int) {
	if cut == 0 {
		return 0, rows - 1
	}
	c := p.tune.Cuts[cut-1]
	return c.First, c.Last
}

// last reports whether effect e's tick reads the last row of its running
// cut (SPEC.md 5.1 step 3).
func (p *player) last(e int) bool {
	fx := &p.fx[e]
	rows, _ := p.shape(fx.source)
	_, l := p.rowsOf(fx.crun, rows)
	if fx.crun != 0 || fx.source == p.copySource() || p.tune.Counted[fx.source-1] {
		return fx.place == l
	}
	source := p.tune.Sources[fx.source-1]
	c := source.Columns() - 1
	if fx.using < len(lastColumn) {
		c = min(c, lastColumn[fx.using])
	}
	return source.Column(c)[fx.place]&0x80 != 0
}

// tick is a tick of effect e's timer (SPEC.md 5.1, 5.2.1).
func (p *player) tick(e int) {
	fx := &p.fx[e]
	if fx.source == 0 {
		p.timers.Control(e, 0)
		return
	}
	if !p.last(e) {
		fx.place++
		return
	}
	rows, repeat := p.shape(fx.source)
	f, l := p.rowsOf(fx.crun, rows)
	if s := fx.pending; s != nil {
		if s.timerReset {
			p.timers.Control(e, 0)
		}
		p.timers.Data(e, s.count)
		p.timers.Control(e, s.selects)
		to, _ := p.shape(s.source)
		first, last := p.rowsOf(s.cut, to)
		place := (l + 1) % to
		if s.placeReset {
			place = first
		}
		if place < first || place > last {
			place = first
		}
		fx.source, fx.using, fx.crun, fx.place = s.source, s.using, s.cut, place
		fx.count, fx.selects = s.count, s.selects
		fx.pending = nil
		return
	}
	if repeat < rows {
		if f <= repeat && repeat <= l {
			fx.place = repeat
		} else {
			fx.place = f
		}
		return
	}
	p.timers.Control(e, 0)
}

// frame plays the current row (SPEC.md 4.2), then fires the ticks due
// before the next play call, clocks MFP cycles on. It reports false where
// the tune has ended.
func (p *player) frame(f int, clocks float64) bool {
	if p.ended {
		return false
	}
	p.counting = append(p.counting, p.mask())
	table := p.tune.Table
	r := p.current()
	var wrote [4]bool
	before := [4]int{}
	for e := 0; e < 4; e++ {
		before[e] = p.timers.Restarts(e)
		if p.tune.Effects&(1<<e) != 0 {
			wrote[e] = p.step(f, e, r)
		}
	}
	p.after(f, r, wrote)
	for e := 0; e < 4; e++ {
		if p.timers.Restarts(e) != before[e] {
			p.restarted[e] = f
		}
	}
	if p.row == table.Rows()-1 && table.Repeat() == table.Rows() {
		p.ended = true
	} else if p.row++; p.row == table.Rows() {
		p.row = table.Repeat()
	}
	p.timers.Due(clocks, func(e int) {
		was := p.timers.Counts(e)
		p.tick(e)
		if was && !p.timers.Counts(e) {
			p.halts = append(p.halts, Halt{Frame: f, Effect: e, At: p.timers.Now(),
				Since: f - p.restarted[e]})
		}
	})
	return true
}

// mask is the timers that count, bit e for effect e.
func (p *player) mask() byte {
	var m byte
	for e := 0; e < 4; e++ {
		if p.timers.Counts(e) {
			m |= 1 << e
		}
	}
	return m
}

// current is the row the next frame plays.
func (p *player) current() []byte {
	table := p.tune.Table
	r := make([]byte, table.Columns())
	for c := range r {
		r[c] = table.Column(c)[p.row]
	}
	return r
}

// read records a read of effect e's timer at frame f, whose answer is
// counts: whether the timer counted at the play call, before the step.
func (p *player) read(f, e int, kind Kind, counts bool) {
	since := 0
	if p.restarted[e] >= 0 {
		since = f - p.restarted[e]
	}
	p.reads = append(p.reads, Read{Frame: f, Effect: e, Kind: kind, Counts: counts,
		Since: since, Margin: -1})
}

// control writes effect e's control register at a play call, and keeps
// the frame where it starts or stops the timer.
func (p *player) control(f, e, mode int) {
	if p.timers.Counts(e) != (mode != 0) {
		p.stops[e] = append(p.stops[e], f)
	}
	p.timers.Control(e, mode)
}

// step is SPEC.md 4.3 on effect e's columns of row r at frame f, with the
// reads of whether the timer counts before the step writes it. It reports
// whether the step writes the timer's control register.
func (p *player) step(f, e int, r []byte) bool {
	fx := &p.fx[e]
	at := ymxr.Effect + 4*e
	t, s, k, n := r[at], r[at+1], r[at+2], int(r[at+3])
	var m, x byte
	if c := p.tune.Mapping(e); c >= 0 {
		m = r[c]
	}
	if c := p.tune.CutColumn(e); c >= 0 {
		x = r[c]
	}
	ks := k&0x80 != 0
	counts := p.timers.Counts(e)
	// a deferred start on a running timer with a source connected is
	// pending, and on a stopped one a start at the frame (4.8)
	deferred := ks && k&ymxr.Deferred != 0 && s&0x80 != 0 && s&0x7F != 0
	if deferred {
		p.read(f, e, Arming, counts)
	}
	arming := deferred && counts && fx.source != 0
	wrote := false
	// step 1: the timer's reset
	if ks && k&ymxr.TimerReset != 0 && k&ymxr.Deferred == 0 {
		if ymxr.HasMapping(p.tune.Effects) {
			p.read(f, e, Reset, counts)
		}
		p.control(f, e, 0)
		wrote = true
	}
	// step 2
	if t&0x80 != 0 {
		fx.target = int(t & 0x7F)
	}
	if x&0x80 != 0 && s != 0x80 {
		fx.cut = int(x & 0x7F)
	}
	// step 3
	if s&0x80 == 0 {
		if m&0x80 != 0 {
			p.read(f, e, Remap, counts)
		}
		if x&0x80 != 0 {
			p.read(f, e, Recut, counts)
			if counts {
				rows, _ := p.shape(fx.source)
				fx.crun = fx.cut
				first, last := p.rowsOf(fx.crun, rows)
				if fx.place < first || fx.place > last {
					fx.place = first
				}
			}
		}
	} else if s == 0x80 {
		fx.pending = nil
		p.control(f, e, 0)
		wrote = true
	} else if arming {
		count := fx.count
		if n != 0 || k&ymxr.CountValue != 0 {
			count = n
		}
		fx.pending = &pending{source: int(s & 0x7F), using: fx.target, cut: fx.cut,
			count: count, selects: int(k & 7), timerReset: k&ymxr.TimerReset != 0,
			placeReset: k&ymxr.PlaceReset != 0}
		return wrote
	} else {
		fx.pending = nil
		fx.source = int(s & 0x7F)
		rows, _ := p.shape(fx.source)
		fx.crun = fx.cut
		first, last := p.rowsOf(fx.crun, rows)
		if ks && k&ymxr.PlaceReset != 0 {
			fx.place = first
		} else {
			fx.place %= rows
			if fx.place < first || fx.place > last {
				fx.place = first
			}
		}
		fx.using = fx.target
	}
	// step 4
	if n != 0 || ks && k&ymxr.CountValue != 0 {
		fx.count = n
		p.timers.Data(e, n)
	} else if ks && k&ymxr.TimerReset != 0 {
		p.timers.Data(e, fx.count)
	}
	// step 5, and the read of step 7 where no reset stopped the timer
	if ks {
		if k&ymxr.TimerReset == 0 && fx.using >= ymxr.SyncTarget && fx.source != 0 &&
			ymxr.HasSyncs(p.tune.Effects) {
			p.read(f, e, SyncStart, counts)
		}
		fx.selects = int(k & 7)
		p.control(f, e, fx.selects)
		wrote = true
	}
	// step 6
	if ks && k&ymxr.PlaceReset != 0 && (s&0x80 == 0 || s == 0x80) && fx.source != 0 {
		rows, _ := p.shape(fx.source)
		fx.place, _ = p.rowsOf(fx.crun, rows)
	}
	return wrote
}

// after is the reads of the register columns (SPEC.md 4.4): copy from
// frame's registers the row writes, and the voices the row syncs, each
// of an effect whose step left its control register as it was.
func (p *player) after(f int, r []byte, wrote [4]bool) {
	written := rowRegisters(r)
	syncs := false
	for v := 0; ymxr.HasSyncs(p.tune.Effects) && v < 3; v++ {
		syncs = syncs || r[2*v+1]&ymxr.Sync != 0
	}
	for e := 0; e < 4; e++ {
		fx := &p.fx[e]
		if p.tune.Effects&(1<<e) == 0 || wrote[e] {
			continue
		}
		kind := Voices
		copies := fx.source != 0 && fx.source == p.copySource()
		copied := false
		for _, register := range targets[min(fx.using, len(targets)-1)] {
			if copies && written[register] && !copied {
				p.read(f, e, Copy, p.timers.Counts(e))
				copied = true
			}
			if v := register / 2; syncs && fx.source != 0 && register < 6 &&
				r[2*v+1]&ymxr.Sync != 0 {
				kind = Busy
			}
		}
		if syncs {
			p.read(f, e, kind, p.timers.Counts(e))
		}
	}
}

// rowRegisters marks the registers row r writes (SPEC.md 4.4).
func rowRegisters(r []byte) [14]bool {
	var w [14]bool
	for c := 0; c < 13; c++ {
		if ymxr.BesideColumn[c] >= 0 {
			w[c] = r[c] != 0 || r[ymxr.BesideColumn[c]]&byte(ymxr.BesideBit[c]) != 0
		} else {
			w[c] = r[c]&0x80 != 0
		}
	}
	w[13] = r[13]&0x80 != 0
	return w
}
