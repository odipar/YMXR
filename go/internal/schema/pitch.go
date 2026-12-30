package schema

import (
	"fmt"
	"maps"
	"slices"

	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// pitches is the part of a tune on the pitch targets, 31 to 34 (SPEC.md 1.14,
// 2.1, 3.7). It makes another tune, whose sources on these targets are those
// of the file: one column, with new numbers for the levels. The encoder then
// writes these sources and their starts as it writes all others. The pitch
// columns and the pitch block come from here.
//
// A row of the file has one value for the first pass and for the loop. pass is
// 0 for the first one and 1 for the loop. Before the repeat row both are the
// same.
type pitches struct {
	tune   ymxs.Tune
	rows   []ymxs.Row
	repeat int
	passes passes

	// frames has the row of the original tune for each row, for the errors.
	frames []int

	// out has the rows of the tune that this makes.
	out []ymxs.Row

	// starts has the starts of the file by row, and in a row by timer, A to D.
	// at has the index of each by its row and its effect. shaped has the
	// source of each change in the tune that is a start in the file, and
	// begins the source of the new tune for it, both also by row and effect
	// (findShapes).
	starts         []timerStart
	at             map[[2]int]int
	shaped, begins map[[2]int]int

	// lasts has, for each pass, row and effect, the last start up to the row,
	// and runs the start whose effect runs when the row writes its registers.
	// Both are indexes in starts, or none. cuts has the cut of that effect. A
	// deferred start is here as if it was performed at its row, and waits has
	// the starts that can still run until then, for each effect with a pair.
	lasts, runs [2][][4]int
	cuts        [2][][4]ymxs.Cut
	waits       [4]ymxr.Waits

	// pairs has the pairs in the order in which they first start, and sources
	// the sources of the file for them.
	pairs   []*pair
	sources []*fileSource

	// notes has the rows that set a note, and conflicts the registers for the
	// warnings.
	notes     []noteRow
	conflicts []conflict

	// periods has the periods of the scale for the tones and of that for the
	// buzzer, and highest the highest entry of each that the tune uses, or
	// none.
	periods [2][]int
	highest [2]int
}

// timerStart is a start of the file. pair is nil if its target is not a pitch
// target. If shapes is true, the row has a change of the shape part in the
// tune, and start has only the source and this change.
type timerStart struct {
	row    int
	timer  ymxs.Timer
	start  ymxs.Start
	pair   *pair
	shapes bool

	// before is the start before this one on the same timer, and under the
	// one whose effect still runs, for each pass. Both are indexes in starts,
	// or none.
	before, under [2]int

	// waits reports whether a deferred start waits for its switch in both
	// passes, because the source before it is known to run.
	waits bool

	// ends has the values of this source when the next start comes, in one pass
	// or in each.
	ends []values

	// resets reports whether the start in the file resets the place, although
	// that of the tune does not (places).
	resets bool
}

// values has the values that the timer of a source keeps, and the cut that runs.
// pair is nil for a source on another target, which uses the cut alone.
type values struct {
	pair *pair
	kept ymxs.Kept
	cut  ymxs.Cut
}

// mapped is a detune of the tune through a level part, both by number. Level l
// has the entry of the level to which the part maps l (YMXS, SPEC.md 3.10.4).
// In the file it is one detune. The part is 0 if it leaves every level of the
// source as it is.
type mapped struct {
	part, detune int
}

// pair is a source of the tune that a timer starts on a pitch target (SPEC.md
// 3.7). shapes has the shape of each row on pitchBuzzer, through the shape
// part. The source is another one in the file for other shapes.
type pair struct {
	effect, source int
	target         ymxs.Target
	buzzer         bool
	shapes         []int

	// register is the first of the two registers of the period: R0, R2, R4 or
	// R11.
	register int

	// levels has the levels in the rows of the source, from the lowest number
	// on, and detunes the detunes that the rows select for it, in the order of
	// their first use.
	levels  []int
	detunes []mapped

	// cuts reports whether the effect plays the source under a cut of the cut
	// index, or whether a deferred start comes to the source or from it. waits
	// reports whether such a start waits while the source runs, and again whether
	// that is one of this pair (SPEC.md 3.7).
	cuts, waits, again bool

	file *fileSource
}

// fileSource is a source of the file for one pair, or for several on different
// effects. source is its number in the tune, and number that in the new tune.
// ranks has the levels of the tune for each level of the file: more than one
// if they have the same entry in every detune.
type fileSource struct {
	source, number int
	pairs          []*pair
	detunes        []mapped
	ranks          [][]int

	// list has the detunes with their numbers in the file, each as the
	// entries for the levels of the file. A number that is still free is nil.
	list [][]int
}

// noteRow is a row that sets the note and the detune of an effect. ons has the
// pair that runs in each pass, cuts its cut and detunes its detune. number is
// the number of the detune in the lists of both.
type noteRow struct {
	row, effect, note int
	ons               [2]*pair
	cuts              [2]ymxs.Cut
	detunes           [2]mapped
	coarse            bool
	number            int
}

// conflict is a register that rows set while a source on a pitch target of
// this timer writes it. rows has the rows of the original tune. The file leaves
// the register out if start is none. Otherwise the source runs only up to the
// switch to this deferred start, and the file has the register.
type conflict struct {
	timer    ymxs.Timer
	target   ymxs.Target
	register ymxs.Register
	start    int
	rows     []int
}

// pitched returns the tune with the sources of the file for its pitch
// targets, and the part for the columns and the block. That part is nil for a
// tune without a start on a pitch target.
func pitched(tune ymxs.Tune, repeat int, passes passes, frames []int) (ymxs.Tune, *pitches,
	error) {
	rows := ymxs.Rows(tune)
	p := &pitches{tune: tune, rows: rows, repeat: repeat, passes: passes, frames: frames,
		out: slices.Clone(rows), shaped: map[[2]int]int{}, begins: map[[2]int]int{},
		highest: [2]int{none, none}}
	if err := p.findStarts(); err != nil || len(p.pairs) == 0 {
		return tune, nil, err
	}
	p.walk()
	for _, step := range []func() error{p.findShapes, p.places, p.overlaps, p.findNotes,
		p.registers, p.values, p.share, p.lists} {
		if err := step(); err != nil {
			return tune, nil, err
		}
	}
	return p.tuned(), p, nil
}

// parted reports whether an effect plays a source on a pitch target under a
// cut, or has a deferred start to or from one, which needs version 18 of the
// file (SPEC.md 3.3.5).
func (p *pitches) parted() bool {
	return slices.ContainsFunc(p.pairs, func(one *pair) bool { return one.cuts })
}

// findStarts finds the starts and the pairs. An error is about a source or a
// start that the player does not have for a pitch target.
func (p *pitches) findStarts() error {
	p.starts, p.at, p.pairs = nil, map[[2]int]int{}, nil
	for f, row := range p.rows {
		for _, one := range ymxs.Operations(row) {
			at := [2]int{f, effectOf(one.Timer)}
			start, starts := one.Operation.(ymxs.Start)
			source, shapes := p.shaped[at]
			if shapes {
				start.Source, start.Change = source, one.Operation.(ymxs.Change)
			} else if !starts {
				continue
			}
			now := timerStart{row: f, timer: one.Timer, start: start, shapes: shapes}
			ons := p.passes.targets(f, one.Timer)
			if slices.ContainsFunc(ons, ymxs.IsPitch) {
				err := p.limits(now, ons)
				if err == nil {
					now.pair, err = p.pairOf(now, ons[0])
				}
				if err != nil {
					return err
				}
			}
			p.at[at] = len(p.starts)
			p.starts = append(p.starts, now)
		}
	}
	return nil
}

// limits returns an error if a start on a pitch target is not one that the
// player has. ons has its target in each pass.
func (p *pitches) limits(now timerStart, ons []ymxs.Target) error {
	at, name := p.frames[now.row], ymxs.TargetName(ons[0])
	if len(ons) > 1 {
		return fmt.Errorf("row %d: Timer %s starts on the target the timer keeps, %s in the"+
			" first pass and %s in the loop, and a start on a pitch target has one target", at,
			now.timer, name, ymxs.TargetName(ons[1]))
	}
	source := p.tune.Sources[now.start.Source-1]
	repeat, repeats := source.Table.Repeat()
	if !repeats {
		return fmt.Errorf("the source %s runs on %s and plays once, and a source there"+
			" repeats from row 0", source.Name, name)
	}
	if repeat != 0 {
		return fmt.Errorf("the source %s runs on %s and repeats from row %d, and a source"+
			" there repeats from row 0", source.Name, name, repeat)
	}
	if rows := ymxs.SourceSize(source); rows > ymxr.PitchRows {
		return fmt.Errorf("the source %s runs on %s and has %d rows, and a source there is %d"+
			" rows at most", source.Name, name, rows, ymxr.PitchRows)
	}
	return nil
}

// pairOf returns the pair of a start on this target. It is an error if the
// shape part that the timer keeps after the row makes other shapes in the loop
// than in the first pass.
func (p *pitches) pairOf(now timerStart, target ymxs.Target) (*pair, error) {
	out := &pair{effect: effectOf(now.timer), source: now.start.Source, target: target,
		buzzer:   target == ymxs.Target(ymxs.PitchBuzzer{}),
		register: ymxs.Number(ymxs.TargetRegisters(target)[0])}
	if out.buzzer {
		once, again := p.after(0, now.row, now.timer), p.after(1, now.row, now.timer)
		out.shapes = p.shapesOf(out.source, once)
		if !slices.Equal(out.shapes, p.shapesOf(out.source, again)) {
			return nil, p.keeps(now.row, now.timer, "through the shape part",
				ymxs.PartOf(once.ShapePart), ymxs.PartOf(again.ShapePart), "the shape part")
		}
	}
	for _, one := range p.pairs {
		if one.effect == out.effect && one.source == out.source && one.target == target &&
			slices.Equal(one.shapes, out.shapes) {
			return one, nil
		}
	}
	for _, row := range p.tune.Sources[out.source-1].Table.Rows {
		if !slices.Contains(out.levels, row[0]) {
			out.levels = append(out.levels, row[0])
		}
	}
	slices.Sort(out.levels)
	p.pairs = append(p.pairs, out)
	return out, nil
}

// shapesOf returns the shape of each row of a source on pitchBuzzer, through
// the shape part that its timer keeps (YMXS, SPEC.md 3.10.4).
func (p *pitches) shapesOf(source int, kept ymxs.Kept) []int {
	var out []int
	for _, row := range p.tune.Sources[source-1].Table.Rows {
		out = append(out, ymxs.ShapeOf(p.tune, kept, row))
	}
	return out
}

// findShapes finds the changes that set other shapes for a source that runs on
// pitchBuzzer. A source of the file has the shapes in its rows, so such a change
// is a start of another source there. That one has as many rows, and goes on
// with the place, the rate, the note, the detune and the cut of the one before
// it. The row has the rate and the resets of the change.
//
// While a deferred start can still wait, such a change is an error
// (meanwhile). It is also one if it is for the source of one pass alone, or if
// the two passes would need two sources.
func (p *pitches) findShapes() error {
	for f, row := range p.rows {
		for _, one := range ymxs.Operations(row) {
			i := effectOf(one.Timer)
			change, is := one.Operation.(ymxs.Change)
			if !is || change.ShapePart == nil || p.waiting(0, f, i) != none ||
				p.waiting(1, f, i) != none {
				continue
			}
			var sources [2]int
			var changes [2]bool
			for pass := range p.runs {
				if on := p.plays(pass, f, i); on != nil && on.buzzer {
					sources[pass] = on.source
					changes[pass] = !slices.Equal(
						p.shapesOf(on.source, p.before(pass, f, one.Timer)),
						p.shapesOf(on.source, p.after(pass, f, one.Timer)))
				}
			}
			first, loop := sources[0], sources[1]
			if !changes[0] && !changes[1] {
				continue
			}
			if first != loop && changes[0] && changes[1] {
				return fmt.Errorf("row %d: Timer %s changes the shape part of the source %s in"+
					" the first pass and of %s in the loop, and a row of the file starts one"+
					" source", p.frames[f], one.Timer, p.tune.Sources[first-1].Name,
					p.tune.Sources[loop-1].Name)
			}
			if first != loop {
				return p.inOnePass(f, one.Timer, "shape part")
			}
			p.shaped[[2]int{f, i}] = first
		}
	}
	if len(p.shaped) > 0 {
		if err := p.findStarts(); err != nil {
			return err
		}
		p.walk()
	}
	p.mark()
	return nil
}

// walk finds the effects that run at each row, with their cuts, the start
// before each start, and the starts that can still wait for their switch.
func (p *pitches) walk() {
	now := [4]int{none, none, none, none}
	last := now
	var cuts [4]ymxs.Cut
	p.lasts[0], p.runs[0] = make([][4]int, len(p.rows)), make([][4]int, len(p.rows))
	p.cuts[0] = make([][4]ymxs.Cut, len(p.rows))
	for pass := range p.runs {
		from := 0
		if pass == 1 {
			from = p.repeat
			p.lasts[1], p.runs[1] = slices.Clone(p.lasts[0]), slices.Clone(p.runs[0])
			p.cuts[1] = slices.Clone(p.cuts[0])
		}
		for f := from; f < len(p.rows); f++ {
			for _, one := range ymxs.Operations(p.rows[f]) {
				i := effectOf(one.Timer)
				if n, starts := p.at[[2]int{f, i}]; starts {
					start := &p.starts[n]
					for both := pass; both < 2; both++ {
						start.before[both], start.under[both] = last[i], now[i]
					}
					if now[i] != none {
						under := &p.starts[now[i]]
						under.ends = append(under.ends,
							values{under.pair, p.before(pass, f, one.Timer), cuts[i]})
					}
					now[i], last[i] = n, n
				}
				switch o := one.Operation.(type) {
				case ymxs.Stop:
					now[i] = none
				case ymxs.Change:
					if o.Cut != nil {
						cuts[i] = *o.Cut
					}
				case ymxs.Start:
					cuts[i] = ymxs.StartCut(p.tune, o)
				}
			}
			p.lasts[pass][f], p.runs[pass][f], p.cuts[pass][f] = last, now, cuts
			for i, timer := range timers {
				if p.rows[f].Restores[timer] {
					now[i] = none
				}
			}
		}
	}
	for i := range p.waits {
		if p.pitched(i) {
			p.waits[i] = ymxr.WaitsOf(len(p.rows), p.repeat, p.tune.Rate,
				func(pass, f int) ymxr.TimerRow { return p.timerRow(pass, f, i) })
		}
	}
}

// mark finds the starts that wait for their switch in both passes, and the
// flags of the pairs for them (SPEC.md 3.7).
func (p *pitches) mark() {
	for n := range p.starts {
		start := &p.starts[n]
		if !start.start.Deferred {
			continue
		}
		start.waits = true
		if start.pair != nil {
			start.pair.cuts = true
		}
		for _, under := range start.under {
			if under == none {
				start.waits = false
				continue
			}
			start.waits = start.waits && ymxs.RepeatsOf(p.tune, p.starts[under].start.Source)
			if pair := p.starts[under].pair; pair != nil {
				pair.cuts, pair.waits = true, true
			}
		}
	}
	for n := range p.starts {
		if start := &p.starts[n]; start.start.Deferred && start.pair != nil {
			for pass, under := range start.under {
				before := p.earlier(pass, start.row, start.pair.effect, false)
				if under != none {
					before = append(before, under)
				}
				if slices.ContainsFunc(before, func(one int) bool {
					return p.starts[one].pair == start.pair
				}) {
					start.pair.again = true
				}
			}
		}
	}
}

// pitched reports whether effect i has a start on a pitch target.
func (p *pitches) pitched(i int) bool {
	return slices.ContainsFunc(p.pairs, func(one *pair) bool { return one.effect == i })
}

// timerRow returns what row f does to the timer of effect i. A source of one row
// on a pitch target has two in the file.
func (p *pitches) timerRow(pass, f, i int) ymxr.TimerRow {
	timer := timers[i]
	out := ymxr.TimerRow{Select: -1, Count: -1, Rows: -1, Restores: p.rows[f].Restores[timer]}
	switch o := p.rows[f].Operations[timer].(type) {
	case ymxs.Stop:
		out.Stops = true
	case ymxs.Start:
		kept := p.after(pass, f, timer)
		out.Starts, out.Deferred = true, o.Deferred
		out.Repeats = ymxs.RepeatsOf(p.tune, o.Source)
		out.Select, out.Count = selectOf(*kept.Prescaler), *kept.Count
		out.Rows = ymxs.CutSize(ymxs.StartCut(p.tune, o))
		if p.starts[p.at[[2]int{f, i}]].pair != nil && ymxs.SizeOf(p.tune, o.Source) == 1 {
			out.Rows = 2
		}
		out.Timer, out.Place = o.Change.TimerReset, o.Change.PlaceReset
	case ymxs.Change:
		if o.Prescaler != nil {
			out.Select = selectOf(*o.Prescaler)
		}
		if o.Count != nil {
			out.Count = *o.Count
		}
		_, starts := p.shaped[[2]int{f, i}]
		if o.Cut != nil || starts {
			out.Rows = max(2, ymxs.CutSize(p.cuts[pass][f][i]))
		}
		out.Starts, out.Repeats = starts, starts
		out.Timer, out.Place = o.TimerReset, o.PlaceReset
	}
	return out
}

// earlier returns the starts on effect i that can still run at row f, because
// a later one waits for its switch. If operates is false, that is before the
// operation of the row.
func (p *pitches) earlier(pass, f, i int, operates bool) []int {
	if operates {
		return p.startsOf(p.waits[i].After[pass], f, i)
	}
	return p.startsOf(p.waits[i].Before[pass], f, i)
}

// startsOf returns the starts of effect i in a list of the waits for row f.
func (p *pitches) startsOf(rows [][]int, f, i int) []int {
	if rows == nil {
		return nil // the effect does not have a pair
	}
	var out []int
	for _, row := range rows[f] {
		out = append(out, p.at[[2]int{row, i}])
	}
	return out
}

// waiting returns the start that can wait for its switch at row f, if this start
// or one that can still run is on a pitch target, or none.
func (p *pitches) waiting(pass, f, i int) int {
	last, earlier := p.runs[pass][f][i], p.earlier(pass, f, i, true)
	if len(earlier) > 0 && slices.ContainsFunc(append(earlier, last), func(n int) bool {
		return p.starts[n].pair != nil
	}) {
		return last
	}
	return none
}

// running returns the values of each source that can run on effect i before the
// change in row f.
func (p *pitches) running(pass, f, i int) []values {
	var out []values
	for _, n := range p.earlier(pass, f, i, true) {
		out = append(out, p.starts[n].ends...)
	}
	if last := p.runs[pass][f][i]; last != none {
		out = append(out, values{p.starts[last].pair, p.before(pass, f, timers[i]),
			p.cutBefore(pass, f, i)})
	}
	return out
}

// plays returns the pair that runs on effect i when row f writes its
// registers, or nil.
func (p *pitches) plays(pass, f, i int) *pair {
	if n := p.runs[pass][f][i]; n != none {
		return p.starts[n].pair
	}
	return nil
}

// after returns the values that timer keeps after row f in this pass.
func (p *pitches) after(pass, f int, timer ymxs.Timer) ymxs.Kept {
	if pass == 0 {
		return p.passes.first[f][timer]
	}
	return p.passes.loop[f][timer]
}

// before returns the values that timer keeps before row f in this pass.
func (p *pitches) before(pass, f int, timer ymxs.Timer) ymxs.Kept {
	if pass, f = p.previous(pass, f); f < 0 {
		return ymxs.KeptNone
	}
	return p.after(pass, f, timer)
}

// previous returns the row that is played before row f of this pass, with its
// pass. It is -1 for row 0 of the first pass.
func (p *pitches) previous(pass, f int) (int, int) {
	if pass == 1 && f == p.repeat {
		return 0, len(p.rows) - 1
	}
	return pass, f - 1
}

// places reports an error for a start without a place reset for which the
// player does not have the place of the tune. The player has the place of a
// source on a pitch target in the vector of the timer, and that of another
// source in the tick handler. A deferred start that waits for its switch begins
// at the row after the last one of the source before it, which the player has
// for every two sources.
//
// If a stop, a restore or another start comes while a deferred start can wait,
// it is not known which source ran last, so the place must be right after each
// of them.
//
// A source of one row has two in the file, and its place in the tune is always
// 0. A start after it therefore resets the place in the file. That is an error
// if the start can also come after another source, or if a deferred start after
// it begins at another row than the first one of its cut.
func (p *pitches) places() error {
	for n := range p.starts {
		now := &p.starts[n]
		if now.start.Change.PlaceReset || now.shapes {
			continue
		}
		at, rows := p.frames[now.row], ymxs.SizeOf(p.tune, now.start.Source)
		cut := ymxs.StartCut(p.tune, now.start)
		// goes reports whether the start has the right place without a reset, and
		// resets whether it has it with one. single is the number of a source of
		// one row, or 0, and open reports whether the start comes after it or
		// after another source in the same pass, or waits for its switch.
		goes, resets, single, open := true, true, 0, false
		for pass := range p.runs {
			immediate, later := p.earliest(pass, n)
			open = open || len(immediate) > 1
			for _, before := range immediate {
				last := p.starts[before].pair
				if (last == nil) != (now.pair == nil) {
					return fmt.Errorf("row %d: Timer %s starts on %s without placeReset after a"+
						" source on %s, and a start between a pitch target and another one needs"+
						" placeReset", at, now.timer, ymxs.TargetName(p.targetOf(pass, n)),
						ymxs.TargetName(p.targetOf(pass, before)))
				}
				if last != nil && ymxs.SizeOf(p.tune, last.source) == 1 {
					goes, single = goes && rows == 1, last.source
				} else {
					resets = false
				}
			}
			for _, before := range later {
				last := p.starts[before]
				one := last.pair != nil && ymxs.SizeOf(p.tune, last.pair.source) == 1
				if one {
					single, open = last.pair.source, true
				} else if last.pair == nil && before != now.under[pass] {
					resets = false // a change can have set another cut after the next start
				}
				for _, ends := range last.ends {
					begins := ends.cut.Last + 1
					goes = goes && (!one ||
						place(begins, rows, cut) == place(begins+1, rows, cut))
					resets = resets && place(begins, rows, cut) == cut.First
				}
			}
		}
		if goes {
			continue
		}
		name := p.tune.Sources[single-1].Name
		if !resets && open {
			return fmt.Errorf("row %d: Timer %s starts on %s without placeReset after the source"+
				" %s of one row, and a source of one row has two in the file", at, now.timer,
				ymxs.TargetName(p.targetOf(0, n)), name)
		}
		if !resets {
			return fmt.Errorf("row %d: Timer %s starts on %s without placeReset, in one pass"+
				" after the source %s of one row and in the other after a longer one, and a"+
				" source of one row has two in the file", at, now.timer,
				ymxs.TargetName(now.pair.target), name)
		}
		now.resets = true
	}
	return nil
}

// earliest returns the starts whose source can be the last one that ran before
// start n: those after which it is performed at its row, and those after which it
// waits for its switch.
func (p *pitches) earliest(pass, n int) (immediate, later []int) {
	now := p.starts[n]
	i := effectOf(now.timer)
	earlier := p.startsOf(p.waits[i].Places[pass], now.row, i)
	under := now.under[pass]
	if now.start.Deferred && under != none {
		later = append(earlier, under)
		if ymxs.RepeatsOf(p.tune, p.starts[under].start.Source) {
			return nil, later
		}
		earlier = nil
	}
	if now.before[pass] != none {
		earlier = append(earlier, now.before[pass])
	}
	return earlier, later
}

// place returns the row at which a source of this many rows begins under a cut,
// if a source before it ends before this row (YMXS, SPEC.md 3.5.3).
func place(row, rows int, cut ymxs.Cut) int {
	if row %= rows; row < cut.First || row > cut.Last {
		return cut.First
	}
	return row
}

// targetOf returns the target of a start in this pass.
func (p *pitches) targetOf(pass, n int) ymxs.Target {
	return p.after(pass, p.starts[n].row, p.starts[n].timer).Target
}

// findNotes finds the rows that set a note and a detune: each start on a pitch
// target, and each change that sets another note, detune, level part or cut
// for one that runs. The player has a tick handler for each row that a source
// plays, and for another cut it makes them again, as for another note (SPEC.md
// 1.11.1).
func (p *pitches) findNotes() error {
	for f, row := range p.rows {
		for _, one := range ymxs.Operations(row) {
			i := effectOf(one.Timer)
			change, changes := one.Operation.(ymxs.Change)
			_, starts := p.at[[2]int{f, i}]
			recuts := false
			if changes {
				var err error
				if recuts, err = p.adapt(f, i, one.Timer, change); err != nil {
					return err
				}
			}
			ons := [2]*pair{p.plays(0, f, i), p.plays(1, f, i)}
			for pass, on := range ons {
				if on != nil && (recuts || starts && p.cuts[pass][f][i] != p.wholeOf(on)) {
					on.cuts = true
				}
			}
			on := ons[0]
			if on == nil {
				on = ons[1]
			}
			if on == nil {
				continue
			}
			if starts {
				if err := p.note(f, i, one.Timer, ons, true); err != nil {
					return err
				}
				continue
			}
			moves, what := recuts, "note or the detune"
			for pass, on := range ons {
				if on != nil {
					value := p.moves(on, p.before(pass, f, one.Timer), p.after(pass, f, one.Timer))
					if value == "level part" {
						what = value
					}
					moves = moves || value != ""
				}
			}
			if !moves {
				continue
			}
			if ons[0] == nil || ons[1] == nil {
				return fmt.Errorf("row %d: Timer %s changes the %s of a source on %s that runs in"+
					" one pass alone, and a row of the file does so in both or in neither",
					p.frames[f], one.Timer, what, ymxs.TargetName(on.target))
			}
			if err := p.note(f, i, one.Timer, ons, change.PlaceReset || recuts); err != nil {
				return err
			}
		}
	}
	return nil
}

// adapt leaves out the mapping of a change on an effect that has a source on a
// pitch target, because such a source does not use it. It also leaves out the
// cut, except where the source then plays other rows than before. The first
// result reports whether that is so. On an idle timer a change only sets the
// values for the next start (YMXS, SPEC.md 4.3), which writes these columns.
//
// A row has one mapping column and one cut column for both passes. If one pass
// needs a column for an effect on another target, and the last source in the
// other pass is on a pitch target, that is an error. It is also one if a source
// on a pitch target gets another cut and runs in one pass alone, because the row
// also sets the note.
func (p *pitches) adapt(f, i int, timer ymxs.Timer, change ymxs.Change) (bool, error) {
	if !p.pitched(i) {
		return false, nil
	}
	for pass := range p.runs {
		if start := p.waiting(pass, f, i); start != none {
			return false, p.meanwhile(f, i, timer, change, start)
		}
	}
	pitch, others, needs := false, false, ""
	plays, recuts := 0, false
	for pass := range p.runs {
		last := p.lasts[pass][f][i]
		runs := p.runs[pass][f][i] != none
		if last != none && p.starts[last].pair != nil {
			pitch = true
			if runs {
				plays++
				recuts = recuts || change.Cut != nil && *change.Cut != p.cutBefore(pass, f, i)
			}
		} else if runs {
			others = true
			was := p.before(pass, f, timer)
			if change.Cut != nil {
				needs = "cut"
			} else if slices.ContainsFunc(ymxs.MappingOf(change),
				func(part ymxs.RegisterValue) bool {
					return was.Part(part.Register) != part.Value
				}) {
				needs = "mapping"
			}
		}
	}
	if others && !pitch {
		return false, nil
	}
	if recuts && plays < len(p.runs) {
		needs = "cut"
	}
	if needs != "" {
		return false, p.inOnePass(f, timer, needs)
	}
	if !recuts {
		change.Cut = nil
	}
	change.Mapping = nil
	p.operate(f, timer, change)
	return recuts, nil
}

// meanwhile is adapt for a change in a row where this start can wait for its
// switch. The player makes the tick handlers of the new source in its row, and
// those of the source before it can still be in use, so there is no space for
// others. Such a change therefore leaves the note, the detune, the parts and
// the cut of each source that can run as they are, and is an error otherwise.
//
// The mapping of the change is for a source on another target. The row also sets
// it if a source on a pitch target runs already, which does not use it.
func (p *pitches) meanwhile(f, i int, timer ymxs.Timer, change ymxs.Change, start int) error {
	maps, alone := false, false
	for pass := range p.runs {
		last := p.lasts[pass][f][i]
		pitch, others := last != none && p.starts[last].pair != nil, false
		for _, one := range p.running(pass, f, i) {
			if what := p.changes(one, change); what != "" {
				return fmt.Errorf("row %d: Timer %s changes the %s while the start of row %d can"+
					" still wait, and a row changes the note, the detune, a part or the cut of a"+
					" source on a pitch target before such a start or after its switch",
					p.frames[f], timer, what, p.frames[p.starts[start].row])
			}
			others = others || one.pair == nil
		}
		maps = maps || others && len(change.Mapping) > 0
		alone = alone || pitch && !others
	}
	if maps && alone {
		return p.inOnePass(f, timer, "mapping")
	}
	if !maps {
		change.Mapping = nil
	}
	change.Cut = nil
	p.operate(f, timer, change)
	return nil
}

// changes returns which value of a source a change sets to another one: one of
// moves, its shape part or its cut, or an empty text. A shape part with the
// same shapes for every row of the source is the same.
func (p *pitches) changes(one values, change ymxs.Change) string {
	if one.pair != nil {
		is := one.kept.After(change)
		if value := p.moves(one.pair, one.kept, is); value != "" {
			return value
		}
		if one.pair.buzzer && !slices.Equal(p.shapesOf(one.pair.source, one.kept),
			p.shapesOf(one.pair.source, is)) {
			return "shape part"
		}
	}
	if change.Cut != nil && *change.Cut != one.cut {
		return "cut"
	}
	return ""
}

// moves returns which value for the periods of a pair is another one after a
// row than before it: the note, the detune or the level part, or an empty
// text. A level part that maps every level of the source to the same one is
// the same.
func (p *pitches) moves(on *pair, was, is ymxs.Kept) string {
	switch {
	case *was.Note != *is.Note:
		return "note"
	case *was.Detune != *is.Detune:
		return "detune"
	case slices.ContainsFunc(on.levels, func(level int) bool {
		return p.level(ymxs.PartOf(was.LevelPart), level) !=
			p.level(ymxs.PartOf(is.LevelPart), level)
	}):
		return "level part"
	}
	return ""
}

// inOnePass returns the error for a change that needs a column of the file in
// one pass, while a source on a pitch target runs in the other one.
func (p *pitches) inOnePass(f int, timer ymxs.Timer, what string) error {
	return fmt.Errorf("row %d: Timer %s changes the %s of an effect that is on a pitch target"+
		" in one pass alone, and a row of the file does so in both or in neither",
		p.frames[f], timer, what)
}

// cutBefore returns the cut under which effect i runs before row f in this
// pass.
func (p *pitches) cutBefore(pass, f, i int) ymxs.Cut {
	if pass, f = p.previous(pass, f); f < 0 {
		return ymxs.Cut{}
	}
	return p.cuts[pass][f][i]
}

// wholeOf returns the cut with every row of the source of a pair.
func (p *pitches) wholeOf(on *pair) ymxs.Cut {
	return ymxs.Cut{First: 0, Last: ymxs.SizeOf(p.tune, on.source) - 1}
}

// operate replaces the operation of a timer in row f of the new tune.
func (p *pitches) operate(f int, timer ymxs.Timer, operation ymxs.Operation) {
	p.out[f].Operations = maps.Clone(p.out[f].Operations)
	p.out[f].Operations[timer] = operation
}

// note adds a row that sets the note and the detune that the timer keeps after
// it, the detune through the level part. The coarse bit is 1 if the row starts
// a source, resets the place or sets another cut, and otherwise if the high
// byte of a period changes in one of the passes (SPEC.md 1.14).
//
// A row has one number of a detune for both passes. If both play one source,
// and the timer keeps two level parts, both parts must therefore have the same
// entries for the levels of the source.
func (p *pitches) note(f, i int, timer ymxs.Timer, ons [2]*pair, coarse bool) error {
	once, again := p.after(0, f, timer), p.after(1, f, timer)
	for _, one := range []struct {
		name        string
		first, loop int
	}{{"note", *once.Note, *again.Note}, {"detune", *once.Detune, *again.Detune}} {
		if one.first != one.loop {
			return p.keeps(f, timer, "at the "+one.name, one.first, one.loop,
				"the note and the detune")
		}
	}
	note, detunes := *once.Note, [2]mapped{p.mappedOf(ons[0], once), p.mappedOf(ons[1], again)}
	if ons[0] == ons[1] && slices.ContainsFunc(ons[0].levels, func(level int) bool {
		return p.entry(detunes[0], level) != p.entry(detunes[1], level)
	}) {
		return p.keeps(f, timer, "through the level part", ymxs.PartOf(once.LevelPart),
			ymxs.PartOf(again.LevelPart), "the level part")
	}
	for pass, on := range ons {
		detune := detunes[pass]
		if !slices.Contains(on.detunes, detune) {
			on.detunes = append(on.detunes, detune)
		}
		scale := 0
		if on.buzzer {
			scale = 1
		}
		if p.periods[scale] == nil {
			p.periods[scale] = ymxs.Periods(*ymxs.ScaleOf(p.tune, on.target), ymxs.LastNote+1)
		}
		for _, level := range on.levels {
			entry := note + p.entry(detune, level)
			p.highest[scale] = max(p.highest[scale], entry)
			if !coarse {
				was := p.before(pass, f, timer)
				before := *was.Note + p.entry(p.mappedOf(on, was), level)
				coarse = p.periods[scale][entry]>>8 != p.periods[scale][before]>>8
			}
		}
	}
	p.notes = append(p.notes, noteRow{row: f, effect: i, note: note, detunes: detunes, ons: ons,
		cuts: [2]ymxs.Cut{p.cuts[0][f][i], p.cuts[1][f][i]}, coarse: coarse})
	return nil
}

// keeps returns the error for a row in which the timer keeps another value in
// the loop than in the first pass.
func (p *pitches) keeps(f int, timer ymxs.Timer, plays string, first, loop int,
	sets string) error {
	return fmt.Errorf("row %d: Timer %s plays %s the timer keeps, %d in the first pass and %d"+
		" in the loop, and a row has one for both: set %s in this row", p.frames[f], timer,
		plays, first, loop, sets)
}

// mappedOf returns the detune of a pair with these values.
func (p *pitches) mappedOf(on *pair, kept ymxs.Kept) mapped {
	out := mapped{part: ymxs.PartOf(kept.LevelPart), detune: *kept.Detune}
	if !slices.ContainsFunc(on.levels, func(level int) bool {
		return p.level(out.part, level) != level
	}) {
		out.part = ymxs.Identity
	}
	return out
}

// level returns the level to which a level part maps one.
func (p *pitches) level(part, level int) int {
	if part == ymxs.Identity {
		return level
	}
	return p.tune.Transformations[part-1].Entries[level]
}

// entry returns the distance of a level from the note in a detune.
func (p *pitches) entry(one mapped, level int) int {
	return p.tune.Detunes[one.detune-1].Entries[p.level(one.part, level)]
}

// overlaps reports an error if another effect writes a register of the period
// of a source on a pitch target while both run. A tick of that source leaves
// out a byte that is the same as in the row before (SPEC.md 5.1.4), so the
// value of the other effect would remain.
//
// The error is only about effects that are known to run. A source that plays
// once can end before the source on the pitch target starts, and a deferred
// start can come after that source. For both YMXS has a warning (YMXS rule 2).
func (p *pitches) overlaps() error {
	for pass := range p.runs {
		for f := pass * p.repeat; f < len(p.rows); f++ {
			for _, timer := range ymxs.Timers {
				n := p.known(pass, f, timer)
				if n == none || p.starts[n].pair == nil || p.rows[f].Restores[timer] {
					continue
				}
				on := p.starts[n].pair
				for _, second := range ymxs.Timers {
					other := p.known(pass, f, second)
					if second == timer || other == none || p.rows[f].Restores[second] {
						continue
					}
					target := p.targetOf(pass, other)
					for _, register := range ymxs.TargetRegisters(target) {
						if n := ymxs.Number(register); n == on.register || n == on.register+1 {
							return fmt.Errorf("row %d: Timer %s plays on %s while Timer %s runs"+
								" on %s, and both write %s, which this version leaves to a later"+
								" one (SPEC.md section 8)", p.frames[f], timer,
								ymxs.TargetName(on.target), second, ymxs.TargetName(target),
								register)
						}
					}
				}
			}
		}
	}
	return nil
}

// known returns the start whose source a timer has after row f, or none if that
// is not known. In the row of a deferred start it is the source before it. A
// source on a pitch target runs after such a start once the switch is certain.
// For another source this is left open.
func (p *pitches) known(pass, f int, timer ymxs.Timer) int {
	i := effectOf(timer)
	n := p.runs[pass][f][i]
	if n == none {
		return none
	}
	switched := func(n int, operates bool) bool {
		return !p.starts[n].start.Deferred || p.starts[n].pair != nil &&
			len(p.earlier(pass, f, i, operates)) == 0
	}
	if now := p.starts[n]; now.start.Deferred && now.row == f && !switched(n, true) {
		if n = now.under[pass]; n == none || !switched(n, false) {
			return none
		}
	} else if !switched(n, true) {
		return none
	}
	if now := p.starts[n]; now.row != f && !ymxs.RepeatsOf(p.tune, now.start.Source) {
		return none
	}
	return n
}

// registers leaves out each register that a row sets while a source on a pitch
// target writes it. The frame writes the registers after the effects, and a
// tick writes the high byte of a period only if it changes, so the register
// could keep the value of the row. There is a warning for it, except in the
// row that starts the source, where the start writes the period. A row that
// restores the timer sets the value for after the source, and keeps it.
//
// It also leaves out the sync of a voice whose period such a source writes
// (YMXS, SPEC.md 3.9.3). A register or a sync that is left out in one pass
// alone is an error.
//
// A deferred start counts as performed from the row after it on. The source
// before it can still run then, and a register of that one stays, with a
// warning.
func (p *pitches) registers() error {
	alone := func(f, n int, what string) error {
		return fmt.Errorf("row %d: the row %s while Timer %s plays on %s in one pass alone,"+
			" and a row of the file does so in both or in neither", p.frames[f], what,
			p.starts[n].timer, ymxs.TargetName(p.starts[n].pair.target))
	}
	// begins reports whether start n writes the period in row f, and does not
	// wait for its switch then. For a change of the shape part the source runs
	// already.
	begins := func(pass, f, n int) bool {
		return p.starts[n].row == f && !p.starts[n].shapes &&
			len(p.earlier(pass, f, effectOf(p.starts[n].timer), true)) == 0
	}
	for f, row := range p.rows {
		for _, one := range ymxs.Registered(row) {
			n := ymxs.Number(one.Register)
			first, loop := p.writer(0, f, n, true), p.writer(1, f, n, true)
			if first == none && loop == none {
				p.meets(f, one.Register)
				continue
			}
			if first == none || loop == none {
				return alone(f, max(first, loop), "sets "+one.Register.String())
			}
			p.out[f].Registers = maps.Clone(p.out[f].Registers)
			delete(p.out[f].Registers, one.Register)
			if !begins(0, f, first) || !begins(1, f, loop) {
				p.warn(f, first, one.Register, none)
			}
		}
		for v, voice := range ymxs.Voices {
			first, loop := p.writer(0, f, 2*v, false), p.writer(1, f, 2*v, false)
			if !row.Syncs[v] || first == none && loop == none {
				continue
			}
			if first == none || loop == none {
				return alone(f, max(first, loop), "syncs voice "+voice.String())
			}
			p.out[f].Syncs[v] = false
		}
	}
	return nil
}

// writer returns the start whose source on a pitch target writes its periods to
// register n when row f writes its registers, or none. That is the one on the
// first timer. If stays is true, a timer that the row restores does not count.
//
// In the row of a deferred start that waits for its switch, it is the source
// before the start. If the start waits in one pass alone, the row leaves out the
// registers of both sources: the new one writes its period after the switch.
func (p *pitches) writer(pass, f, n int, stays bool) int {
	writes := func(start int) bool {
		if start == none || p.starts[start].pair == nil {
			return false
		}
		register := p.starts[start].pair.register
		return register == n || register+1 == n
	}
	for _, timer := range ymxs.Timers {
		last := p.runs[pass][f][effectOf(timer)]
		if last == none || stays && p.rows[f].Restores[timer] {
			continue
		}
		now := p.starts[last]
		if now.row == f && now.start.Deferred && writes(now.under[pass]) {
			return now.under[pass]
		}
		if writes(last) && !(now.row == f && now.waits) {
			return last
		}
	}
	return none
}

// meets adds a row for the warning about a register that the file has, although
// a source on a pitch target can still write it, because the start after this
// source waits for its switch.
func (p *pitches) meets(f int, register ymxs.Register) {
	n := ymxs.Number(register)
	for pass := range p.runs {
		for i, timer := range timers {
			for _, one := range p.earlier(pass, f, i, true) {
				pair := p.starts[one].pair
				if pair != nil && (pair.register == n || pair.register+1 == n) &&
					!p.rows[f].Restores[timer] {
					p.warn(f, one, register, p.runs[pass][f][i])
				}
			}
		}
	}
}

// warn adds a row for the warning about this register under the source of start
// n. before is the deferred start that ends this source, or none.
func (p *pitches) warn(f, n int, register ymxs.Register, before int) {
	timer, target := p.starts[n].timer, p.starts[n].pair.target
	at := slices.IndexFunc(p.conflicts, func(one conflict) bool {
		return one.timer == timer && one.target == target && one.register == register &&
			(one.start == none) == (before == none)
	})
	if at < 0 {
		at = len(p.conflicts)
		p.conflicts = append(p.conflicts, conflict{timer: timer, target: target,
			register: register, start: before})
	}
	if row := p.frames[f]; !slices.Contains(p.conflicts[at].rows, row) {
		p.conflicts[at].rows = append(p.conflicts[at].rows, row)
	}
}

// warnings returns one warning for each timer, target and register that rows
// set under a source, and one for each that rows set while such a source can
// still run.
func (p *pitches) warnings() []string {
	var out []string
	for _, one := range p.conflicts {
		more, target := "", ymxs.TargetName(one.target)
		if rows := len(one.rows) - 1; rows > 0 {
			more = fmt.Sprintf(", as in %d more", rows)
		}
		if one.start == none {
			out = append(out, fmt.Sprintf("row %d: the row sets %s while Timer %s plays on %s,"+
				" and the file leaves the register out%s", one.rows[0], one.register, one.timer,
				target, more))
		} else {
			out = append(out, fmt.Sprintf("row %d: the row sets %s while the start of row %d can"+
				" still wait, and Timer %s plays on %s until its switch%s", one.rows[0],
				one.register, p.frames[p.starts[one.start].row], one.timer, target, more))
		}
	}
	return out
}

// values sets a register again in a row that reads its frame value, if the
// file has left out the last row that set it. A frame sync reads it, and so
// does copy from frame (YMXS, SPEC.md 3.8.1, 3.9.3). In such a row the frame
// does not write the register itself. It is an error if the value differs
// between the two passes, or if one of them does not read it in this row.
func (p *pitches) values() error {
	type state struct {
		value [14]int
		stale [14]bool
	}
	row := func(s *state, f int) {
		for _, one := range ymxs.Registered(p.rows[f]) {
			n := ymxs.Number(one.Register)
			_, kept := p.out[f].Registers[one.Register]
			s.value[n], s.stale[n] = one.Value, !kept
		}
	}
	var first, loop, end state
	for f := range p.rows {
		row(&end, f)
	}
	for f := range p.rows {
		if f == p.repeat {
			loop = end
		}
		row(&first, f)
		row(&loop, f)
		for _, register := range ymxs.Registers {
			n := ymxs.Number(register)
			if !first.stale[n] && !loop.stale[n] {
				continue
			}
			once, exact := p.reads(0, f, register)
			again, also := p.reads(1, f, register)
			if !(once && first.stale[n]) && !(again && loop.stale[n]) {
				continue
			}
			if !exact || !also || first.value[n] != loop.value[n] {
				if p.deferredCopy(f, register) {
					return fmt.Errorf("row %d: copy from frame starts deferred and reads %s, whose"+
						" value the file leaves out because a source on a pitch target runs on it"+
						" until the switch", p.frames[f], register)
				}
				return fmt.Errorf("row %d: copy from frame or a sync reads %s, whose value the"+
					" file leaves out because a source on a pitch target ran on it: set %s in"+
					" this row", p.frames[f], register, register)
			}
			p.out[f].Registers = maps.Clone(p.out[f].Registers)
			if p.out[f].Registers == nil {
				p.out[f].Registers = map[ymxs.Register]int{}
			}
			p.out[f].Registers[register] = first.value[n]
			first.stale[n], loop.stale[n] = false, false
		}
	}
	return nil
}

// deferredCopy reports whether row f starts copy from frame on this register
// deferred, while a source on a pitch target runs on it.
func (p *pitches) deferredCopy(f int, register ymxs.Register) bool {
	return slices.ContainsFunc(p.starts, func(now timerStart) bool {
		return now.row == f && now.start.Deferred && now.start.Source == ymxs.Frame &&
			slices.ContainsFunc(now.under[:], func(under int) bool {
				return under != none && p.starts[under].pair != nil && slices.Contains(
					ymxs.TargetRegisters(p.starts[under].pair.target), register)
			})
	})
}

// reads reports whether row f, or a tick after it, reads the frame value of
// the register. The second result reports whether the row can set the
// register for that alone: no other effect runs on it, no source on a pitch
// target can still run on it until a switch, and copy from frame does not start
// later.
func (p *pitches) reads(pass, f int, register ymxs.Register) (bool, bool) {
	copies, alone, switched := false, true, true
	for _, timer := range ymxs.Timers {
		i := effectOf(timer)
		n := p.runs[pass][f][i]
		for _, before := range p.earlier(pass, f, i, true) {
			if pair := p.starts[before].pair; pair != nil {
				switched = switched &&
					!slices.Contains(ymxs.TargetRegisters(pair.target), register)
			}
		}
		if n == none || !slices.Contains(ymxs.TargetRegisters(p.after(pass, f, timer).Target),
			register) {
			continue
		}
		now := p.starts[n]
		if now.pair != nil && now.row == f && now.waits {
			continue // it writes its periods from the switch on
		}
		if now.start.Source != ymxs.Frame {
			alone = false
			continue
		}
		copies = true
		switched = switched && !(now.row == f && now.start.Deferred)
	}
	n := ymxs.Number(register)
	syncs := n < 6 && p.out[f].Syncs[n/2] && alone && !copies
	return copies || syncs, (copies || syncs) && alone && switched
}

// share makes the sources of the file. Pairs of one source on different
// effects share one if they have the same shapes, and if the order of the
// levels is the same in the detunes of all of them. A timer that starts a
// source on two targets or with two lists of shapes has two pairs, and so the
// file has the source twice.
func (p *pitches) share() error {
	for _, one := range p.pairs {
		ranks, clash := p.ranks(one, one.detunes)
		source, name := p.tune.Sources[one.source-1], ymxs.TargetName(one.target)
		if clash != nil {
			return fmt.Errorf("the source %s runs on %s with %s, where level %d is below level"+
				" %d, and with %s, where it is above it, and the player has one order for the"+
				" levels of a source", source.Name, name, p.nameOf(clash.rises), clash.low,
				clash.high, p.nameOf(clash.falls))
		}
		if one.buzzer && len(ranks) > ymxr.PitchLevels/2 {
			return fmt.Errorf("the source %s runs on %s with %d levels, and a source there has"+
				" %d levels at most", source.Name, name, len(ranks), ymxr.PitchLevels/2)
		}
		for _, file := range p.sources {
			if one.file == nil && file.source == one.source && p.joins(file, one) {
				one.file = file
			}
		}
		if one.file == nil {
			one.file = &fileSource{source: one.source}
			p.sources = append(p.sources, one.file)
		}
		one.file.pairs = append(one.file.pairs, one)
		one.file.detunes = union(one.file.detunes, one.detunes)
		one.file.ranks, _ = p.ranks(one, one.file.detunes)
	}
	return nil
}

// nameOf returns a detune by number and name, with the transformation of its
// level part, if there is one.
func (p *pitches) nameOf(one mapped) string {
	out := fmt.Sprintf("detune %d, %s", one.detune, p.tune.Detunes[one.detune-1].Name)
	if one.part != ymxs.Identity {
		out += fmt.Sprintf(", through transformation %d, %s", one.part,
			p.tune.Transformations[one.part-1].Name)
	}
	return out
}

// joins reports whether the pair can use this source of the file.
func (p *pitches) joins(file *fileSource, one *pair) bool {
	for _, other := range file.pairs {
		if other.effect == one.effect || !slices.Equal(other.shapes, one.shapes) {
			return false
		}
	}
	detunes := union(file.detunes, one.detunes)
	ranks, clash := p.ranks(one, detunes)
	return clash == nil && len(detunes) <= ymxr.PitchDetunes &&
		!(one.buzzer && len(ranks) > ymxr.PitchLevels/2)
}

// clash is two levels in another order in two detunes: low is below high in
// the detune rises, and above it in the detune falls.
type clash struct {
	low, high    int
	rises, falls mapped
}

// ranks returns the levels of a pair in the order of their entries in these
// detunes. Levels with the same entry in each of them are one rank. The
// player writes the two halves of a tone in an order that depends on which of
// two levels has the higher pitch, so this order must be the same in every
// detune (SPEC.md 3.7). For the buzzer there is no such order, and the levels
// are in that of their numbers.
func (p *pitches) ranks(one *pair, detunes []mapped) ([][]int, *clash) {
	levels, sums := slices.Clone(one.levels), map[int]int{}
	for x, low := range one.levels {
		for _, detune := range detunes {
			sums[low] += p.entry(detune, low)
		}
		for _, high := range one.levels[x+1:] {
			found := clash{low: low, high: high}
			for _, detune := range detunes {
				rise := p.entry(detune, high) - p.entry(detune, low)
				if rise > 0 && found.rises.detune == 0 {
					found.rises = detune
				}
				if rise < 0 && found.falls.detune == 0 {
					found.falls = detune
				}
			}
			if found.rises.detune != 0 && found.falls.detune != 0 && !one.buzzer {
				return nil, &found
			}
		}
	}
	if !one.buzzer {
		slices.SortStableFunc(levels, func(a, b int) int { return sums[a] - sums[b] })
	}
	var out [][]int
	for _, level := range levels {
		at := slices.IndexFunc(out, func(rank []int) bool {
			return !slices.ContainsFunc(detunes, func(detune mapped) bool {
				return p.entry(detune, rank[0]) != p.entry(detune, level)
			})
		})
		if at < 0 {
			at = len(out)
			out = append(out, nil)
		}
		out[at] = append(out[at], level)
	}
	return out, nil
}

// entriesOf returns a detune as the entries for the levels of the file. The
// player needs two levels, so a source with one has its entry twice.
func (p *pitches) entriesOf(file *fileSource, detune mapped) []int {
	var out []int
	for _, rank := range file.ranks {
		out = append(out, p.entry(detune, rank[0]))
	}
	if len(out) == 1 {
		out = append(out, out[0])
	}
	return out
}

// lists numbers the detunes. A row has one number for both passes. If another
// source runs in the loop, the detune is therefore at the same place in the
// lists of both.
//
// A new note is in the registers after the frame, or after the first tick
// whose row has another level than the row before it, each through the level
// part (YMXS, SPEC.md 3.10.6). A row that sets a note has the coarse bit, so
// that the frame writes the period, if a tick can leave that one out (hides).
func (p *pitches) lists() error {
	for n := range p.notes {
		one := &p.notes[n]
		var in []*fileSource
		var entries [][]int
		for pass, on := range one.ons {
			if !slices.Contains(in, on.file) {
				in = append(in, on.file)
				entries = append(entries, p.entriesOf(on.file, one.detunes[pass]))
			}
			one.coarse = one.coarse || p.hides(on, one.cuts[pass], one.detunes[pass].part)
		}
		one.number = placeOf(in, entries, false)
		if one.number == none {
			one.number = placeOf(in, entries, true)
		}
		if one.number >= ymxr.PitchDetunes {
			on := one.ons[0]
			if len(one.ons[1].file.list) > len(on.file.list) {
				on = one.ons[1]
			}
			return fmt.Errorf("the source %s runs on %s with more than %d detunes, and the"+
				" number of a detune is one byte", p.tune.Sources[on.source-1].Name,
				ymxs.TargetName(on.target), ymxr.PitchDetunes)
		}
		for i, file := range in {
			for len(file.list) <= one.number {
				file.list = append(file.list, nil)
			}
			file.list[one.number] = entries[i]
		}
	}
	// A number that is still free is not selected, and has the first detune.
	for _, one := range p.sources {
		used := slices.IndexFunc(one.list, func(entries []int) bool { return entries != nil })
		for k := range one.list {
			if one.list[k] == nil {
				one.list[k] = one.list[used]
			}
		}
	}
	return nil
}

// hides reports whether the ticks of a pair can leave out a new note under
// this cut and level part. The rows of the cut can have one level alone, or
// the file can have one level for two.
func (p *pitches) hides(on *pair, cut ymxs.Cut, part int) bool {
	rows := p.tune.Sources[on.source-1].Table.Rows[cut.First : cut.Last+1]
	return !slices.ContainsFunc(rows, func(row []int) bool {
		return p.level(part, row[0]) != p.level(part, rows[0][0])
	}) || slices.ContainsFunc(on.file.ranks, func(rank []int) bool {
		return slices.ContainsFunc(rank, func(level int) bool {
			return p.level(part, level) != p.level(part, rank[0])
		})
	})
}

// level returns the level in the file for a level of the tune.
func (one *fileSource) level(level int) int {
	return slices.IndexFunc(one.ranks, func(rank []int) bool {
		return slices.Contains(rank, level)
	})
}

// placeOf returns the first number at which each of the lists has the entries
// for it, or none. If free is true, the number can also be free in a list.
func placeOf(in []*fileSource, entries [][]int, free bool) int {
	for number := 0; ; number++ {
		fits, ended := true, true
		for i, one := range in {
			if number < len(one.list) {
				ended = false
				fits = fits && (slices.Equal(one.list[number], entries[i]) ||
					free && one.list[number] == nil)
			} else {
				fits = fits && free
			}
		}
		if fits {
			return number
		}
		if ended {
			return none
		}
	}
}

// tuned returns the new tune. The sources of the file for pitch targets come
// after those of the tune, and have the same rows. Only a source of one row has
// it twice there.
func (p *pitches) tuned() ymxs.Tune {
	out := p.tune
	out.Sources = slices.Clone(out.Sources)
	for _, one := range p.sources {
		out.Sources = append(out.Sources, p.sourceOf(one))
		one.number = len(out.Sources)
	}
	for _, now := range p.starts {
		if now.shapes {
			p.begins[[2]int{now.row, effectOf(now.timer)}] = now.pair.file.number
			continue
		}
		if now.pair == nil && !now.resets {
			continue
		}
		start := now.start
		if now.pair != nil {
			start.Source = now.pair.file.number
			if whole(p.tune, now.start) {
				start.Change.Cut = nil
			}
		}
		start.Change.PlaceReset = start.Change.PlaceReset || now.resets
		p.operate(now.row, now.timer, start)
	}
	if p.repeat < len(p.rows) {
		out.Table = ymxs.Repeating(p.out, p.repeat)
	} else {
		out.Table = ymxs.Once(p.out)
	}
	return out
}

// sourceOf returns a source as the file has it. A row for the buzzer has the
// level in bits 6 to 4 and the shape below it, through the shape part. The
// player needs two rows, so a source of one row has it twice (SPEC.md 3.7).
func (p *pitches) sourceOf(one *fileSource) ymxs.Source {
	source := p.tune.Sources[one.source-1]
	var rows [][]int
	for r, row := range source.Table.Rows {
		value := one.level(row[0])
		if on := one.pairs[0]; on.buzzer {
			value = value<<4 | on.shapes[r]
		}
		rows = append(rows, []int{value})
	}
	if len(rows) == 1 {
		rows = append(rows, rows[0])
	}
	return ymxs.Source{Name: source.Name, Table: ymxs.Repeating(rows, 0)}
}

// write writes the pitch columns into a table with all groups (SPEC.md 1.14),
// and the source of each start that is a change of the shape part in the tune.
// started has the numbers of the sources of the new tune in the order of the
// file.
//
// The target and the cut that the player keeps are those of the source that
// runs, so the row leaves their columns as they are for a change. Its rate
// columns are also those of a change.
func (p *pitches) write(column [][]byte, started []int) {
	for at, source := range p.begins {
		column[ymxr.Effect+4*at[1]+1][at[0]] = byte(0x80 | slices.Index(started, source) + 1)
	}
	for _, one := range p.notes {
		high := ymxr.NoteSet | one.note>>8
		if one.coarse {
			high |= ymxr.NoteCoarse
		}
		at := ymxr.PitchColumn + one.effect
		column[at][one.row] = byte(one.number)
		column[at+4][one.row] = byte(high)
		column[at+8][one.row] = byte(one.note)
	}
}

// block returns the pitch block. started has the numbers of the sources of
// the new tune in the order of the file.
func (p *pitches) block(started []int) (ymxr.Pitch, error) {
	var out ymxr.Pitch
	for i, scale := range []*ymxs.Scale{p.tune.ToneScale, p.tune.BuzzerScale} {
		if p.highest[i] != none {
			out.Scales[i] = ymxr.Scale{Period: scale.Period, Entries: p.highest[i] + 1,
				Octave: scale.Octave}
		}
	}
	lists, detunes := map[string]int{}, map[string]int{}
	for n, number := range started {
		at := slices.IndexFunc(p.sources, func(one *fileSource) bool {
			return one.number == number
		})
		if at < 0 {
			continue
		}
		one := p.sources[at]
		var list []int
		for _, entries := range one.list {
			key := fmt.Sprint(entries)
			if _, known := detunes[key]; !known {
				detunes[key] = len(out.Detunes)
				out.Detunes = append(out.Detunes, entries)
			}
			list = append(list, detunes[key])
		}
		key := fmt.Sprint(list)
		if _, known := lists[key]; !known {
			lists[key] = len(out.Lists)
			out.Lists = append(out.Lists, list)
		}
		for _, pair := range one.pairs {
			out.Pairs = append(out.Pairs, ymxr.PitchPair{Effect: pair.effect, Source: n + 1,
				Target: ymxs.TargetNumber(pair.target), Levels: max(2, len(one.ranks)),
				List: lists[key], Cuts: pair.cuts, Waits: pair.waits, Again: pair.again})
		}
	}
	return out, out.Fits()
}

// verify reads the columns as a player does, in the first pass and in the
// loop. After each row, each effect must play the same rows as in the tune: a
// row is the entry of the scale for its level, and for the buzzer also its
// shape. A deferred start counts as performed at its row, and while it can wait
// no other row sets the note or the cut. An error here is a fault of this
// package and not of the tune.
func (p *pitches) verify(columns ymxr.Columns, sources []ymxr.Source) error {
	at := ymxr.PitchColumnOf(columns.Effects)
	var target, source, note, detune, kept, cut [4]int
	for pass := range 2 {
		from := 0
		if pass == 1 {
			from = p.repeat
		}
		for f := from; f < len(p.rows); f++ {
			for i, timer := range timers {
				if set := int(columns.Column[ymxr.Effect+4*i][f]); set >= 0x80 {
					target[i] = set & 0x7F
				}
				starts, recuts := false, false
				if set := int(columns.Column[ymxr.Effect+4*i+1][f]); set >= 0x80 {
					source[i], starts = set&0x7F, true
				}
				if c := ymxr.CutColumnOf(columns.Effects, i); c >= 0 && columns.Column[c][f] >= 0x80 {
					kept[i], recuts = int(columns.Column[c][f])&0x7F, source[i] != 0
				}
				if starts || recuts {
					cut[i] = kept[i]
				}
				if high := int(columns.Column[at+4+i][f]); high&ymxr.NoteSet != 0 {
					note[i] = (high&ymxr.NoteHigh)<<8 | int(columns.Column[at+8+i][f])
					detune[i] = int(columns.Column[at+i][f])
					recuts = recuts || !starts
				}
				if recuts && !starts && p.waiting(pass, f, i) != none {
					return fmt.Errorf("row %d: the columns of Timer %s change a source while a"+
						" deferred start can wait", p.frames[f], timer)
				}
				var player [][2]int
				if source[i] != 0 && ymxr.IsPitch(target[i]) {
					player = playerRows(columns, i, source[i], target[i], note[i], detune[i],
						cut[i], sources)
				}
				if !slices.Equal(player, p.tuneRows(pass, f, i, player)) {
					return fmt.Errorf("row %d: the columns of Timer %s play other periods than"+
						" the tune on a pitch target", p.frames[f], timer)
				}
				if p.rows[f].Restores[timer] {
					source[i] = 0
				}
			}
		}
	}
	return nil
}

// playerRows returns the rows that an effect plays with these values, or nil if
// the file does not have them. First come the numbers of the first and the last
// row, and then the entry and the shape of each row between them.
func playerRows(columns ymxr.Columns, effect, source, target, note, detune, cut int,
	sources []ymxr.Source) [][2]int {
	block := columns.Pitch
	pair := block.PairOf(effect, source)
	if pair == nil || pair.Target != target {
		return nil
	}
	entries, values := block.DetuneOf(*pair, detune), sources[source-1].Columns[0]
	rows := ymxr.Cut{First: 0, Last: len(values) - 1}
	if cut > len(columns.Cuts) {
		return nil
	} else if cut > 0 {
		rows = columns.Cuts[cut-1]
	}
	if rows.Last >= len(values) {
		return nil
	}
	out := [][2]int{{rows.First, rows.Last}}
	for _, value := range values[rows.First : rows.Last+1] {
		level, shape := int(value)&^ymxr.Mark, 0
		if target == ymxr.PitchBuzzer {
			level, shape = level>>4, level&0x0F
		}
		if level >= len(entries) {
			return nil
		}
		out = append(out, [2]int{note + entries[level], shape})
	}
	return out
}

// tuneRows returns the same for the tune after row f, or nil if the effect is
// not on a pitch target. player has the rows of the player. The file has a
// source of one row twice, so each cut of it plays the same.
func (p *pitches) tuneRows(pass, f, i int, player [][2]int) [][2]int {
	on := p.plays(pass, f, i)
	if on == nil {
		return nil
	}
	kept, cut := p.after(pass, f, timers[i]), p.cuts[pass][f][i]
	rows := p.tune.Sources[on.source-1].Table.Rows
	out := [][2]int{{cut.First, cut.Last}}
	for _, row := range rows[cut.First : cut.Last+1] {
		shape := 0
		if on.buzzer {
			shape = ymxs.ShapeOf(p.tune, kept, row)
		}
		level := ymxs.LevelOf(p.tune, kept, row)
		out = append(out, [2]int{*kept.Note + p.tune.Detunes[*kept.Detune-1].Entries[level],
			shape})
	}
	if len(rows) == 1 && len(player) > 0 {
		out[0] = player[0]
		for len(out) < len(player) {
			out = append(out, out[1])
		}
	}
	return out
}
