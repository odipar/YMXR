package ymxr

import (
	"cmp"
	"slices"
)

// TimerRow has the operation of a row on one timer, for WaitsOf: a start, a
// stop or a restore, or without these a change. Repeats is about the source of
// the start. Select, Count and Rows are the rate and the rows of the cut after
// the row, each -1 if the row leaves it as it is. A start always has Rows.
// Timer and Place are the two resets.
type TimerRow struct {
	Starts, Deferred, Repeats bool
	Stops, Restores           bool
	Select, Count, Rows       int
	Timer, Place              bool
}

// Waits has the starts on one timer whose source can still run although there
// is a later start, because that one is deferred and can still wait for its
// switch (SPEC.md 4.8). A start has the number of its row.
//
// Before has these starts for each row before its operation, and After those
// after it. Places has the starts, before the operation, whose source can be the
// last one that ran although there is a later start. These are the starts of
// Before, and after a stop or a restore those that could still run when it came:
// it is not known whether the deferred start was performed.
//
// The first list is for the first pass, and the second one for all later passes
// together, where the rows before the repeat row are those of the first pass.
type Waits struct {
	Before, After, Places [2][][]int
}

// WaitsOf finds the waits in a table with these rows and this repeat row, for a
// tune at rate Hz. at returns what a row does in the first pass, 0, and in the
// loop, 1.
//
// The rows do not determine the tick of the switch, so this counts how late it
// can be. A start waits for the ticks of all rows of the cut that runs, and
// one tick more. Each row that resets the timer in that time adds a tick. The
// rate is the one after each row. A new count is used from the next period on
// (YMXS, SPEC.md 3.3.5), so the period that runs can be longer than the ones
// after it. A timer that runs goes on at its rate through a start that leaves
// the rate as it is.
//
// If a source plays once and can have ended, the start can be performed at its
// row, and can also wait as long as for another source.
func WaitsOf(rows, repeat, rate int, at func(pass, row int) TimerRow) Waits {
	var out Waits
	now := waiting{last: running{row: -1}, rate: int64(max(1, rate))}
	play := func(pass, from int) {
		for f := from; f < rows; f++ {
			row := at(pass, f)
			out.Before[pass][f] = also(out.Before[pass][f], now.earlier)
			out.Places[pass][f] = also(also(out.Places[pass][f], now.earlier), now.dropped)
			now.plays(f, row)
			out.After[pass][f] = also(out.After[pass][f], now.earlier)
			if row.Restores {
				now.stops()
			}
			now.frame()
		}
	}
	lists := []*[2][][]int{&out.Before, &out.After, &out.Places}
	for _, list := range lists {
		list[0] = make([][]int, rows)
	}
	play(0, 0)
	for _, list := range lists {
		list[1] = make([][]int, rows)
		copy(list[1][:repeat], list[0])
	}
	for repeat < rows {
		before := now
		before.earlier = slices.Clone(now.earlier)
		for n := range now.earlier {
			now.earlier[n].loops = true
		}
		play(1, repeat)
		if now.within(before) {
			break
		}
	}
	return out
}

// also returns the rows of the starts in a list with those of these sources,
// each once.
func also(list []int, sources []running) []int {
	for _, one := range sources {
		if !slices.Contains(list, one.row) {
			list = append(list, one.row)
		}
	}
	return list
}

// waiting is a timer after a row: the last start, as if it was performed at
// its row, and the earlier ones that can still run while it waits, the first
// one first. The row of the last start is -1 if the timer is stopped. dropped
// then has the earlier ones that could still run at the stop. selects and
// count are the last ones that a row set, for a start on a stopped timer.
type waiting struct {
	last             running
	earlier, dropped []running
	selects, count   int
	rate             int64
}

// running is a source that a start runs. row is the row of the start, and rows
// the number of rows of the cut. The times are in units of which a frame has
// MFP.
type running struct {
	row                  int
	repeats              bool
	rows, divisor, count int64

	// rest is the most time up to the tick of the last row, and extra the time
	// by which the period that runs can be longer than the ones after it.
	rest, extra int64

	// loops reports that the source has run since the last wrap.
	loops bool
}

// plays performs the operation of a row.
func (w *waiting) plays(f int, row TimerRow) {
	if row.Select >= 0 {
		w.selects = row.Select
	}
	if row.Count >= 0 {
		w.count = row.Count
	}
	switch {
	case row.Stops:
		w.stops()
	case row.Starts:
		w.starts(f, row)
	case w.last.row >= 0:
		for n := range w.earlier {
			w.earlier[n].changes(row, w.rate)
		}
		changed := w.last
		changed.changes(row, w.rate)
		if len(w.earlier) > 0 {
			changed.or(w.last, w.rate)
		}
		w.last = changed
	}
}

// stops ends the source and every wait.
func (w *waiting) stops() {
	if len(w.earlier) > 0 {
		w.dropped = w.earlier
	}
	w.last, w.earlier = running{row: -1}, nil
}

// starts begins a source, at once or after the one that runs. A timer without
// a reset goes on with its period, which has the count of the source before.
// If an immediate start leaves the select or the count as it is, the timer has
// that of the source before, and the largest one if this can be one of
// several.
func (w *waiting) starts(f int, row TimerRow) {
	next := running{row: f, repeats: row.Repeats, rows: int64(row.Rows),
		divisor: divisor(w.selects), count: steps(w.count)}
	var runs []running
	if w.last.row >= 0 {
		runs = append(slices.Clone(w.earlier), w.last)
	}
	goes := len(runs) > 0 && !row.Deferred
	if goes && row.Select < 0 {
		next.divisor = slices.MaxFunc(runs, func(a, b running) int {
			return cmp.Compare(a.divisor, b.divisor)
		}).divisor
	}
	if goes && row.Count < 0 {
		next.count = slices.MaxFunc(runs, func(a, b running) int {
			return cmp.Compare(a.count, b.count)
		}).count
	}
	next.rest = next.whole(w.rate)
	for _, one := range runs {
		if !row.Timer {
			next.extra = max(next.extra, one.left(next.divisor, w.rate)-next.period(w.rate))
		}
	}
	w.dropped, w.earlier = nil, nil
	if row.Deferred {
		w.earlier = runs
	}
	w.last = next
}

// frame is the time of one frame. A source that plays once then can have ended
// for certain, so that its timer is stopped.
func (w *waiting) frame() {
	if len(w.earlier) == 0 && w.last.row >= 0 {
		w.last.passes()
		if w.last.repeats {
			w.last.rest = w.last.whole(w.rate)
		} else if w.last.rest <= 0 {
			w.stops()
		}
	}
	for n := range w.earlier {
		w.earlier[n].passes()
	}
	w.earlier = slices.DeleteFunc(w.earlier, func(one running) bool { return one.rest <= 0 })
}

// within reports whether each wait after this state also comes after another
// one. An earlier source that has run since the last wrap was already in each
// row of the loop.
func (w waiting) within(other waiting) bool {
	if !w.last.within(other.last) {
		return false
	}
	for _, one := range w.dropped {
		if !slices.ContainsFunc(other.dropped, func(was running) bool { return was.row == one.row }) {
			return false
		}
	}
	for _, one := range w.earlier {
		if !one.loops && !slices.ContainsFunc(other.earlier, one.within) {
			return false
		}
	}
	return true
}

func (r running) within(other running) bool {
	return r.row == other.row && r.rows <= other.rows && r.divisor <= other.divisor &&
		r.count <= other.count && r.rest <= other.rest && r.extra <= other.extra
}

// steps returns the number of steps of a count.
func steps(count int) int64 {
	if count == 0 {
		return 256
	}
	return int64(count)
}

// divisor returns the number by which a select divides the clock. A file has no
// select of 0, which stops the timer, and the slowest one is used for it.
func divisor(selects int) int64 {
	if selects == 0 {
		selects = len(Prescaler) - 1
	}
	return int64(Prescaler[selects])
}

// period returns the time of a period.
func (r running) period(rate int64) int64 {
	return r.divisor * r.count * rate
}

// whole returns the most time that a start waits for a source whose place can
// be any row. The time in a frame at which a row comes varies, so the tick more
// is at least a sixteenth of a frame. A frame of a VBL is about a thousandth
// shorter than one of 50 Hz, for which each 512 rows add a tick.
func (r running) whole(rate int64) int64 {
	return (r.rows+r.rows/512)*r.period(rate) + max(r.period(rate), MFP/16)
}

// left returns the most time that the period that runs can still have if the
// clock is divided by divisor from now on. It has 256 steps at most, which then
// have another length.
func (r running) left(divisor, rate int64) int64 {
	step := r.divisor * rate
	time := min(r.period(rate)+r.extra, 256*step)
	if divisor == r.divisor {
		return time
	}
	return (time + step - 1) / step * divisor * rate
}

// passes is the time of a frame for this source.
func (r *running) passes() {
	used := min(r.extra, MFP)
	r.extra -= used
	r.rest -= MFP - used
}

// changes performs a change on this source, whose ticks that are left then have
// the new rate. A row with the rate of the source and without a reset leaves the
// times as they are.
func (r *running) changes(row TimerRow, rate int64) {
	if row.Select >= 0 || row.Count >= 0 || row.Timer {
		was, by := r.divisor*r.count, r.divisor
		if row.Select >= 0 {
			by = divisor(row.Select)
		}
		left := r.left(by, rate)
		r.divisor = by
		if row.Count >= 0 {
			r.count = steps(row.Count)
		}
		now := r.divisor * r.count
		r.rest = r.rest/was*now + (r.rest%was*now+was-1)/was
		if row.Timer {
			r.rest, r.extra = r.rest+r.period(rate), 0
		} else {
			r.extra = max(0, left-r.period(rate))
		}
	}
	if row.Rows >= 0 {
		r.rows = int64(row.Rows)
	}
	if row.Rows >= 0 || row.Place {
		r.rest = r.whole(rate)
	}
	r.rest = min(r.rest, r.whole(rate))
}

// or changes this source to the slower of two, if a change can be one of the
// source that a start waits for alone.
func (r *running) or(other running, rate int64) {
	r.rows, r.divisor = max(r.rows, other.rows), max(r.divisor, other.divisor)
	r.count, r.extra = max(r.count, other.count), max(r.extra, other.extra)
	r.rest = r.whole(rate)
}
