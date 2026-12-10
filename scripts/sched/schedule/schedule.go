// Package schedule builds the timer schedule of a subtune
// (odipar/YMXR#473, decision 14). The buffered player prepares a frame
// before its play call, so where a frame reads whether a timer counts, the
// advance answers from a model of the timers. Following, pass 3a's model,
// answers from the rows and the halt of a source that plays once started
// with both resets. For a subtune where following answers a read wrong,
// the tools run the exact model of the MFP's timers over the subtune at
// its nominal frame length and write, per row, the effects whose timer
// halts between the play call before the row and the row's: the schedule.
// Each halt records the frames since its timer's last restart and its time
// from the play call before it, which a host frame length off the nominal
// one moves. Build reports the verdict first: a subtune is hard where
// following answers a read other than the exact model.
package schedule

import (
	"errors"
	"math"
	"sort"

	"github.com/odipar/ymxr/go/ymxr"
)

// TauMost is the most tau a schedule records, in cycles: the block's
// word in 1/16 of a cycle, 65,535 at most.
const TauMost = 4095

// Verdict is how the buffered player answers the reads of a subtune.
type Verdict int

const (
	// Following answers every read: the subtune has no schedule.
	Following Verdict = iota
	// Scheduled is a subtune with a schedule.
	Scheduled
	// Tracking is a subtune whose halts in the loop's second pass differ
	// from the first pass's: the advance models the timers from row to
	// row, and the subtune has no schedule.
	Tracking
)

var verdictNames = []string{"following", "scheduled", "tracking"}

func (v Verdict) String() string {
	return verdictNames[v]
}

// Change is a halt of the schedule, at the row whose play call follows it.
type Change struct {
	Row int
	Halt
}

// Schedule is a subtune's timer schedule and the figures it is built from.
type Schedule struct {
	// Rate is the tune's frame rate, and Length the nominal frame length,
	// Clock over Rate MFP cycles.
	Rate   int
	Length float64
	// Runs is the effects the tune runs, bit e for effect e.
	Runs int
	// Frames is the frames played: the first pass, and one pass of the
	// loop where the tune repeats.
	Frames int
	// Counting is, at each play call before its row, the timers that
	// count, bit e for effect e; and Followed following's answers there.
	Counting []byte
	Followed []byte
	// Halts is every halt of every timer, in time order.
	Halts []Halt
	// Reads is every read of whether a timer counts, in play order.
	Reads []Read
	// Hard is the effects where following answers a read other than the
	// exact model, of the reads whose answer the frame uses, bit e for
	// effect e (stage3e-design.md, section 3, step 2). A subtune is hard
	// where Hard is not 0.
	Hard int
	// Strict is Hard with the reads whose answer the frame leaves unused
	// counted: the rule as the buffered core of pass 3e reads its records,
	// the rig's verdict.
	Strict int
	// Effects is the effects of the schedule of a hard subtune: Hard, and
	// since such a subtune runs no following, each effect where the rows
	// alone answer a read wrong (section 3, step 3).
	Effects int
	// Follows is the effects whose rows start a source that plays once,
	// which following runs for, and Tracked those of them pass 3a tracks
	// from row to row: a start of such a source without both resets, or a
	// select or a count while it runs (ymxr_mscan). Following costs
	// cycles each frame in a subtune where Follows is not 0: the input of
	// a rule that writes the schedule on cost for a subtune that is not
	// hard.
	Follows, Tracked int
	// Verdict is Scheduled or Tracking for a hard subtune, and Following
	// for every other.
	Verdict Verdict
	// Bits is a byte a row of the table where the verdict is Scheduled:
	// bit e set where effect e's timer halts between the play call before
	// the row and the row's, in a pass that reaches the row.
	Bits []byte
	// Changes is the halts of the schedule's effects, in time order.
	Changes []Change
	// Tau is the largest error of a host's frame length, in MFP cycles,
	// that leaves each halt on its side of a read's play call: the least
	// of (margin - G) / frames since the restart over the reads of the
	// schedule's effects, TauMost at most. +Inf for a subtune that is not
	// hard.
	Tau float64
}

// Build is the timer schedule of tune at its nominal frame length; g is
// G of decision 12, the MFP cycles an event near a frame's start moves by,
// 0 in the rig.
func Build(tune ymxr.File, g float64) (*Schedule, error) {
	if tune.FrameRate == 0 {
		return nil, errors.New("a tune of frame rate 0")
	}
	p, err := newPlayer(tune)
	if err != nil {
		return nil, err
	}
	m := &following{tune: tune}
	alone := &following{tune: tune, alone: true}
	rows, repeat := tune.Table.Rows(), tune.Table.Repeat()
	frames := rows + rows - repeat
	length := float64(Clock) / float64(tune.FrameRate)
	var followed []byte
	for f := 0; f < frames; f++ {
		c := float64(f) * length
		r := p.current()
		m.pass(c)
		alone.pass(c)
		first := len(p.reads)
		if !p.frame(f, length) {
			break
		}
		var mask byte
		for e := 0; e < 4; e++ {
			if m.counts(e) {
				mask |= 1 << e
			}
		}
		followed = append(followed, mask)
		for i := first; i < len(p.reads); i++ {
			e := p.reads[i].Effect
			p.reads[i].Following, p.reads[i].Rows = m.counts(e), alone.counts(e)
		}
		m.row(c, r)
		alone.row(c, r)
	}
	played := len(followed)
	p.counting = append(p.counting, p.mask())
	s := &Schedule{Rate: tune.FrameRate, Length: length, Runs: tune.Effects & 0x0F,
		Frames: played, Counting: p.counting[:played], Followed: followed,
		Halts: p.halts, Reads: p.reads, Tau: math.Inf(1)}
	s.Follows, s.Tracked = classify(tune)
	sort.SliceStable(s.Halts, func(i, j int) bool {
		return s.at(s.Halts[i]) < s.at(s.Halts[j])
	})
	s.margins(p.stops)
	for _, read := range s.Reads {
		if read.Counts != read.Following {
			s.Strict |= 1 << read.Effect
			if read.Kind.Used() {
				s.Hard |= 1 << read.Effect
			}
		}
	}
	if s.Hard == 0 {
		return s, nil
	}
	s.Effects = s.Hard
	for _, read := range s.Reads {
		if read.Kind.Used() && read.Counts != read.Rows {
			s.Effects |= 1 << read.Effect
		}
	}
	if s.Effects == 0 {
		return s, nil
	}
	for _, read := range s.Reads {
		if s.Effects&(1<<read.Effect) != 0 && read.Kind.Used() && read.Margin >= 0 &&
			read.Since > 0 {
			s.Tau = math.Min(s.Tau, (read.Margin-g)/float64(read.Since))
		}
	}
	s.Tau = math.Min(s.Tau, TauMost)
	s.bits(p.counting, rows, repeat)
	return s, nil
}

// at is the time of a halt, from frame 0's play call, as the rig adds it.
func (s *Schedule) at(h Halt) float64 {
	return float64(h.Frame)*s.Length + h.At
}

// margins sets each read's margin: the MFP cycles from its play call to
// the nearer of the halts before and after it, of the same timer, with no
// play call between the two that starts or stops the timer. A halt after
// a play call that starts or stops the timer is out of reach.
func (s *Schedule) margins(stops [4][]int) {
	var times [4][]float64
	for _, h := range s.Halts {
		times[h.Effect] = append(times[h.Effect], s.at(h))
	}
	for i := range s.Reads {
		read := &s.Reads[i]
		e := read.Effect
		at := float64(read.Frame) * s.Length
		k := sort.SearchFloat64s(times[e], at)
		for _, j := range []int{k - 1, k} {
			if j < 0 || j >= len(times[e]) {
				continue
			}
			h := times[e][j]
			lo, hi := math.Min(h, at), math.Max(h, at)
			blocked := false
			for _, f := range stops[e] {
				x := float64(f) * s.Length
				if lo < x && x < hi || x == at && h > at {
					blocked = true
					break
				}
			}
			if d := math.Abs(h - at); !blocked && (read.Margin < 0 || d < read.Margin) {
				read.Margin = d
			}
		}
	}
}

// bits sets the schedule's bits and changes, or the verdict Tracking. A
// halt between play calls f and f + 1 is a bit of the row of frame f + 1.
// A row has one byte for every pass, so a bit set in one pass is set in
// every pass; the bit is a stop of a stopped timer in a pass where the
// timer is stopped at the row's play call, and where the timer counts
// there, the passes differ and the advance tracks the subtune.
func (s *Schedule) bits(counting []byte, rows, repeat int) {
	row := func(f int) int {
		if f < rows || repeat == rows {
			return f
		}
		return repeat + (f-rows)%(rows-repeat)
	}
	s.Bits = make([]byte, rows)
	for _, h := range s.Halts {
		if f := h.Frame + 1; s.Effects&(1<<h.Effect) != 0 && f < len(counting) &&
			row(f) < rows {
			s.Bits[row(f)] |= 1 << h.Effect
			s.Changes = append(s.Changes, Change{Row: row(f), Halt: h})
		}
	}
	for f := range counting {
		if r := row(f); r < rows && s.Bits[r]&counting[f] != 0 &&
			!s.halted(f-1, s.Bits[r]&counting[f]) {
			s.Verdict = Tracking
			s.Bits = nil
			s.Changes = nil
			return
		}
	}
	s.Verdict = Scheduled
}

// halted reports whether every timer of mask halts between play calls f
// and f + 1.
func (s *Schedule) halted(f int, mask byte) bool {
	for _, h := range s.Halts {
		if h.Frame == f {
			mask &^= 1 << h.Effect
		}
	}
	return mask == 0
}

// classify is the effects that start a source that plays once, and those
// of them pass 3a tracks from row to row (ymxr_mscan): a start of such a
// source with bit 6 or bit 5 of the control column clear or the column
// unset, or a row that sets the control column or a count while the
// effect's last start is of such a source. The rows of the first pass,
// then those of the loop's second pass.
func classify(tune ymxr.File) (follows, tracked int) {
	table := tune.Table
	rows, repeat := table.Rows(), table.Repeat()
	once := func(s int) bool {
		if s < 1 || s > len(tune.Sources) {
			return false
		}
		return tune.Sources[s-1].Repeat() == tune.Sources[s-1].Rows()
	}
	last := 0
	for f := 0; f < rows+rows-repeat; f++ {
		r := f
		if f >= rows {
			r = repeat + f - rows
		}
		for e := 0; e < 4; e++ {
			if tune.Effects&(1<<e) == 0 {
				continue
			}
			at := ymxr.Effect + 4*e
			s, k, n := table.Column(at + 1)[r], table.Column(at + 2)[r], table.Column(at + 3)[r]
			switch {
			case s&0x80 != 0 && s&0x7F != 0 && once(int(s&0x7F)):
				last |= 1 << e
				follows |= 1 << e
				if k&0xE0 != 0xE0 {
					tracked |= 1 << e
				}
			case s&0x80 != 0 && s&0x7F != 0:
				last &^= 1 << e
			case s&0x80 == 0 && last&(1<<e) != 0 && (k&0x80 != 0 || n != 0):
				tracked |= 1 << e
			}
		}
	}
	return follows, tracked
}
