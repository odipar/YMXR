package schedule

import "math"

// Clock is the MFP's clock in cycles a second, 2,457,600 Hz (SPEC.md 2.3).
const Clock = 2457600

// Prescalers is the MFP's divisor of each select, 0 for a stopped timer
// (SPEC.md 1.9.2).
var Prescalers = [8]int{0, 4, 10, 16, 50, 64, 100, 200}

// Timers is the MFP's four timers in the conventions of the rig's timers
// (odipar/YMXR#473, decision 9): a select written to a stopped timer
// starts it from the count the stop left, or from the data register where
// a write loaded it since; a select written to a running timer keeps its
// count, its time to the next tick scaled by the two prescalers; a data
// register written to a running timer loads at the next tick. Times are
// MFP cycles in float64, from the play call of the frame being played,
// as the rig computes them, so a figure here is the rig's to the bit.
type Timers struct {
	// mode is each control field, the select in bits 2 to 0, 0 stopped.
	mode [4]int
	// count is each data register, 1 to 256.
	count [4]int
	// pending is a count written to a running timer, 0 where there is
	// none.
	pending [4]int
	// phase is the time of each next tick.
	phase [4]float64
	// left is the count a stop left, 0 where a data write loaded the
	// counter since.
	left [4]int
	// restarts counts the selects written to a stopped timer.
	restarts [4]int
	// now is the time of the write: 0 at the play call, a tick's time
	// within the frame.
	now float64
	// live marks the timers of the tune's effects.
	live [4]bool
}

// NewTimers is the four timers stopped, each data register at count,
// those of the effects bits 0 to 3 of effects mark live.
func NewTimers(effects int, count [4]int) *Timers {
	t := &Timers{count: count}
	for e := 0; e < 4; e++ {
		t.live[e] = effects&(1<<e) != 0
	}
	return t
}

// Counts reports whether timer e counts.
func (t *Timers) Counts(e int) bool {
	return t.mode[e] != 0
}

// Restarts is the selects written to timer e while it was stopped.
func (t *Timers) Restarts(e int) int {
	return t.restarts[e]
}

// Period is the cycles from one tick of timer e to the next.
func (t *Timers) Period(e int) float64 {
	return float64(Prescalers[t.mode[e]&7] * t.count[e])
}

// Control writes mode to timer e's four bits of its control register.
func (t *Timers) Control(e, mode int) {
	was := t.mode[e]
	if was != 0 && mode == 0 {
		t.left[e] = t.counter(e)
	}
	if mode != 0 && was != 0 && mode != was {
		scaled := (t.phase[e] - t.now) * float64(Prescalers[mode&7]) /
			float64(Prescalers[was&7])
		t.phase[e] = t.now + scaled
	}
	t.mode[e] = mode
	if mode != 0 && was == 0 {
		t.restarts[e]++
		left := t.left[e]
		if left == 0 {
			left = t.count[e]
		}
		t.phase[e] = t.now + float64(Prescalers[mode&7]*left)
		t.left[e] = 0
	}
}

// Data writes value to timer e's data register, 0 for a count of 256.
func (t *Timers) Data(e, value int) {
	if value == 0 {
		value = 256
	}
	if t.mode[e] == 0 {
		t.count[e] = value
		t.pending[e] = 0
		t.left[e] = 0
		return
	}
	t.pending[e] = value
}

// counter is timer e's main counter as a read finds it: for a running
// timer the prescaler's periods to its next tick, rounded up, at least 1;
// for a stopped one the count the stop left or the data register loaded.
func (t *Timers) counter(e int) int {
	if t.mode[e] != 0 {
		p := float64(Prescalers[t.mode[e]&7])
		return max(1, int(-floorDiv(-(t.phase[e]-t.now), p)))
	}
	if t.left[e] != 0 {
		return t.left[e]
	}
	return t.count[e]
}

// Due fires the ticks of the frame of length clocks in their order: for
// each, the timer whose next tick is earliest among the live running ones
// below clocks, its pending count loaded, now at the tick's time, then
// tick. A tick may write the timers. Every running timer's time then
// moves to the next frame's play call.
func (t *Timers) Due(clocks float64, tick func(e int)) {
	for {
		soonest := -1
		for e := 0; e < 4; e++ {
			if t.live[e] && t.mode[e] != 0 && t.phase[e] < clocks &&
				(soonest < 0 || t.phase[e] < t.phase[soonest]) {
				soonest = e
			}
		}
		if soonest < 0 {
			break
		}
		e := soonest
		if t.pending[e] != 0 {
			t.count[e] = t.pending[e]
			t.pending[e] = 0
		}
		t.now = t.phase[e]
		t.phase[e] += t.Period(e)
		tick(e)
		t.now = 0
	}
	for e := 0; e < 4; e++ {
		if t.mode[e] != 0 {
			t.phase[e] -= clocks
		}
	}
}

// Now is the time of the tick being fired, 0 at the play call.
func (t *Timers) Now() float64 {
	return t.now
}

// floorDiv is a // b of two floats as Python computes it, the rig's
// language: from the remainder, so a quotient a rounding moves to a whole
// number reads as the rig reads it.
func floorDiv(a, b float64) float64 {
	mod := math.Mod(a, b)
	div := (a - mod) / b
	if mod != 0 && (b < 0) != (mod < 0) {
		div -= 1
	}
	if div == 0 {
		return math.Copysign(0, a/b)
	}
	floor := math.Floor(div)
	if div-floor > 0.5 {
		floor++
	}
	return floor
}
