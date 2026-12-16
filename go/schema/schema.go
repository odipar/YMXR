// Package schema encodes YMXS tune data as YMXR columns (doc/ymxs.md).
// Every converter uses this stage after constructing a YMXS tune.
// Register writes follow the row; effect columns are omitted when the
// player can reuse kept values.
//
// Transformation lookups are optional. Identity-only tunes use version
// 9. Version 10 permits a lookup on the target's last value alone.
// Kept, running and pending mappings are tracked separately because a
// deferred start can change the running mapping between frames (SPEC.md
// 6, rule 2(g)). Version 11 adds the cut columns and the cut index, whose
// kept, running and pending cuts follow the same rules (rule 2(i)).
//
// A start runs with the target, the prescaler, the count and the parts
// its timer keeps after its row (YMXS, SPEC.md 1.7), and in a tune that
// repeats, a value a start leaves may differ between the first pass and
// the loop. The select, the count and the mapping of one value in every
// pass are written as a start that sets them; a start leaves the column of
// a field of two values unset, and the target column wherever it leaves
// the target, and the columns are read back in both passes to verify that
// the player keeps the value YMXS keeps there.
package schema

import (
	"fmt"
	"maps"
	"slices"
	"strconv"
	"strings"

	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// timers is the effect each timer runs, SPEC.md 2.3: A, D, B, C.
var timers = [4]ymxs.Timer{ymxs.TimerA, ymxs.TimerD, ymxs.TimerB, ymxs.TimerC}

// Timer is the timer effect i runs (SPEC.md 2.3).
func Timer(i int) ymxs.Timer {
	return timers[i]
}

// Made contains encoded columns, sources in first-start order and frame
// rate. Columns also includes optional transformation tables (SPEC.md
// 3.1, 3.4).
type Made struct {
	Columns ymxr.Columns
	Sources *ymxr.Sources
	Rate    int
}

// Of is the tune as columns and sources, the line of an error numbering a
// row of the tune.
func Of(tune ymxs.Tune) (Made, error) {
	frames := make([]int, len(ymxs.Rows(tune)))
	for i := range frames {
		frames[i] = i
	}
	return Padded(tune, frames)
}

// Padded encodes a padded tune as columns and sources. frames maps each
// output row to its original structure row, or -1 for an added row;
// diagnostics use original row numbers (SPEC.md 6.5).
//
// A row selecting a transformation produces version 10. Identity-only
// rows produce version 9, without mapping columns or tables.
//
// An error reports an unencodable structure: excess sources or
// transformations, count outside byte range, lookup before the last
// target value, unsupported target, incompatible shared-source markers
// or setR7 use, a source value or lookup key outside the encoded range,
// or a value a start leaves to its timer that differs between the first
// pass and the loop where the player keeps another.
func Padded(tune ymxs.Tune, frames []int) (Made, error) {
	rows := ymxs.Rows(tune)
	size := len(rows)
	repeat := size
	if at, repeats := tune.Table.Repeat(); repeats {
		repeat = at
	}
	passes := passesOf(rows, repeat)
	if err := targets(rows, passes, frames); err != nil {
		return Made{}, err
	}
	// Sources are numbered in first-start order, and copy from frame is
	// source S, after the tables (SPEC.md 3.1.5, 3.1.7).
	started := startedOf(rows)
	sources := make([]ymxs.Source, len(started))
	for n, number := range started {
		sources[n] = tune.Sources[number-1]
	}
	count := len(sources)
	if copiesFrom(rows) {
		count++
	}
	if count > ymxr.Most {
		return Made{}, fmt.Errorf("the tune runs %d sources, and a source column numbers"+
			" %d", count, ymxr.Most)
	}
	// The transformations a part selects, in the order of the tune's list.
	// Version 10 includes them; version 9 omits them (SPEC.md 3.4.1).
	used := usedOf(rows)
	list := make([]ymxs.Transformation, len(used))
	for n, number := range used {
		list[n] = tune.Transformations[number-1]
	}
	claimed := map[ymxs.Timer]bool{}
	for _, timer := range ymxs.TimersOf(tune) {
		claimed[timer] = true
	}
	// Cuts are numbered in first-use order, row order then timer order A to
	// D; a start under the whole table of its source selects cut 0 (SPEC.md
	// 3.5.1).
	cuts := cutsOf(tune, rows, claimed)
	if err := syncCuts(tune, rows, passes, frames); err != nil {
		return Made{}, err
	}
	if len(cuts) > ymxr.MostCuts {
		return Made{}, fmt.Errorf("the tune cuts through %d cuts, and a cut column numbers"+
			" %d", len(cuts), ymxr.MostCuts)
	}
	// The counted handler counts a cut's rows in a word (SPEC.md section 8).
	for _, cut := range cuts {
		if length := cut.Last - cut.First + 1; length > ymxr.MostCountedRows {
			return Made{}, fmt.Errorf("the tune cuts rows %d to %d, %d rows, and a cut is %d"+
				" rows at most", cut.First, cut.Last, length, ymxr.MostCountedRows)
		}
	}
	kept := keptOf(tune, rows, passes, used, claimed, cuts)
	// Ignore remaps on timers outside the tune. The transformation-count
	// limit applies only when an encoded start or remap uses a lookup
	// (SPEC.md 6, rule 2(a)).
	if kept.transforms() && len(list) > ymxr.MostTransformations {
		return Made{}, fmt.Errorf("the tune maps through %d transformations, and a mapping"+
			" column numbers %d", len(list), ymxr.MostTransformations)
	}
	synced := syncedOf(rows, passes)
	column := make([][]byte, ymxr.Whole)
	for c := range column {
		column[c] = make([]byte, size)
	}
	effects := 0
	for f := 0; f < size; f++ {
		// The wrap preserves player state. Write targets again after the
		// repeat row, restore mappings for effects using lookups, and restore
		// rate values that differ from the end of the tune (SPEC.md 6, rules
		// 2(g), 4(e)).
		if f == repeat {
			kept.wrap()
		}
		out := make([]byte, ymxr.Whole)
		registers(rows[f], out)
		syncs(rows[f], out)
		if err := lengths(passes, f, synced, out, frames[f]); err != nil {
			return Made{}, err
		}
		for _, one := range ymxs.Operations(rows[f]) {
			bits, err := kept.encode(out, effectOf(one.Timer), one.Timer, one.Operation, f,
				frames[f], started, len(sources))
			if err != nil {
				return Made{}, err
			}
			effects |= bits
		}
		for c := 0; c < ymxr.Whole; c++ {
			column[c][f] = out[c]
		}
	}
	if err := verify(column, repeat, kept.relies); err != nil {
		return Made{}, err
	}
	// The claim list: the claims and the restores of the explicit timers,
	// and each effect it names among the effects used (SPEC.md 3.3, 3.6).
	claims, err := claimsOf(rows, repeat)
	if err != nil {
		return Made{}, err
	}
	effects |= claims.Effects()
	// A table has a group of four columns where the tune uses it: the
	// mapping columns where a row selects a transformation, and the cut
	// columns where a row selects a cut 1 to 127, after the mapping columns;
	// and the three sync length columns after both where a row has a sync
	// length above 1 (SPEC.md 1.12.2, 3.3.5).
	long := lengthy(column)
	if anyOf(synced) || long {
		effects |= ymxr.Syncs
	}
	columns := ymxr.Columns{Column: append([][]byte(nil), column[:ymxr.C]...),
		Repeat: repeat}
	if selects(column, ymxr.MappingColumn) {
		columns.Column = append(columns.Column, column[ymxr.MappingColumn:ymxr.CutColumn]...)
		effects |= ymxr.Maps
		columns.Transformations = tables(list)
	}
	if selects(column, ymxr.CutColumn) {
		columns.Column = append(columns.Column, column[ymxr.CutColumn:ymxr.All]...)
		effects |= ymxr.Cuts
		for _, one := range cuts {
			columns.Cuts = append(columns.Cuts, ymxr.Cut{First: one.First, Last: one.Last})
		}
	}
	if long {
		columns.Column = append(columns.Column, column[ymxr.LengthColumn:ymxr.Whole]...)
		effects |= ymxr.Lengths
	}
	if !claims.Empty() {
		effects |= ymxr.ClaimList
		columns.Claims = claims
	}
	columns.Effects = effects
	marks, err := markers(rows, passes, started, sources)
	if err != nil {
		return Made{}, err
	}
	built, err := sourceTables(sources, marks)
	if err != nil {
		return Made{}, err
	}
	return Made{Columns: columns, Sources: ymxr.Passed(built), Rate: tune.Rate}, nil
}

// claimsOf is the claim list of a structure's rows, repeat the repeat row
// or the row count for a tune that plays once (doc/claims.md 4.1): a claim
// at row 0 is a claim at init; a claim at row N, N 1 or more, an entry at
// the end of call N - 1; a claim at the repeat row also an entry at the end
// of the last row's call; and a restore at row N an entry at the end of
// call N.
func claimsOf(rows []ymxs.Row, repeat int) (ymxr.Claims, error) {
	size := len(rows)
	var list ymxr.Claims
	for i := 0; i < 4 && size > 0; i++ {
		if rows[0].Claims[timers[i]] {
			list.Init |= 1 << i
		}
	}
	for f := 0; f < size; f++ {
		for i := 0; i < 4; i++ {
			if rows[f].Restores[timers[i]] {
				list.Entries = append(list.Entries, ymxr.ClaimEntry{Row: f, Effect: i,
					Restore: true})
			}
		}
		next := -1
		if f+1 < size {
			next = f + 1
		} else if repeat < size {
			next = repeat
		}
		for i := 0; next >= 0 && i < 4; i++ {
			if rows[next].Claims[timers[i]] {
				list.Entries = append(list.Entries, ymxr.ClaimEntry{Row: f, Effect: i})
			}
		}
	}
	if len(list.Entries) > ymxr.MostClaims {
		return ymxr.Claims{}, fmt.Errorf("the tune claims and restores a timer %d times,"+
			" and a claim list has %d entries", len(list.Entries), ymxr.MostClaims)
	}
	return list, nil
}

// passes is the values each timer keeps after each row, and the sync length
// of each voice after each row, in the first pass and in the loop (YMXS,
// SPEC.md 1.6, 1.7). The loop's values at a row before the repeat row are
// the first pass's; from the repeat row on, they begin at the values after
// the last row of the first pass. A third pass begins at the values after
// the last row of the loop, which are those after the last row of the first
// pass, so it has the loop's values. A timer absent from an entry keeps
// ymxs.KeptNone.
type passes struct {
	first, loop          []map[ymxs.Timer]ymxs.Kept
	lengths, loopLengths [][3]int
}

// passesOf is the passes of the rows, repeating to repeat, or playing once
// where repeat is their count.
func passesOf(rows []ymxs.Row, repeat int) passes {
	size := len(rows)
	first := ymxs.KeptAfter(rows)
	loop := append([]map[ymxs.Timer]ymxs.Kept(nil), first...)
	lengths := make([][3]int, size)
	now := [3]int{ymxs.FirstSteps, ymxs.FirstSteps, ymxs.FirstSteps}
	for f, row := range rows {
		now = steps(row, now)
		lengths[f] = now
	}
	loopLengths := append([][3]int(nil), lengths...)
	if repeat < size {
		kept := maps.Clone(first[size-1])
		now = lengths[size-1]
		for f := repeat; f < size; f++ {
			for _, one := range ymxs.Operations(rows[f]) {
				kept[one.Timer] = kept[one.Timer].After(one.Operation)
			}
			loop[f] = maps.Clone(kept)
			now = steps(rows[f], now)
			loopLengths[f] = now
		}
	}
	return passes{first: first, loop: loop, lengths: lengths, loopLengths: loopLengths}
}

// steps is the sync length of each voice after row, before the lengths
// before it.
func steps(row ymxs.Row, before [3]int) [3]int {
	var out [3]int
	for v, voice := range ymxs.Voices {
		out[v] = ymxs.Steps(row, voice, before[v])
	}
	return out
}

// after is the values timer keeps after row f, the first pass's and then
// the loop's where the two differ.
func (p passes) after(f int, timer ymxs.Timer) []ymxs.Kept {
	once, again := p.first[f][timer], p.loop[f][timer]
	if keptEqual(once, again) {
		return []ymxs.Kept{once}
	}
	return []ymxs.Kept{once, again}
}

// afterOf is the values of field after row f on timer, the first pass's
// and then the loop's where the two differ.
func afterOf[T comparable](p passes, f int, timer ymxs.Timer, field func(ymxs.Kept) T) []T {
	once, again := field(p.first[f][timer]), field(p.loop[f][timer])
	if once == again {
		return []T{once}
	}
	return []T{once, again}
}

// targets is the targets a start at row f on timer runs on, the first
// pass's and then the loop's where the two differ. A start where the timer
// keeps no target is an error of the structure (YMXS, SPEC.md 1.11), which
// the tools report before this reads it.
func (p passes) targets(f int, timer ymxs.Timer) []ymxs.Target {
	return afterOf(p, f, timer, func(kept ymxs.Kept) ymxs.Target { return kept.Target })
}

// keptEqual is whether two values a timer keeps are the same values.
func keptEqual(a, b ymxs.Kept) bool {
	return a.Target == b.Target && pointedEqual(a.Prescaler, b.Prescaler) &&
		pointedEqual(a.Count, b.Count) && maps.Equal(a.Parts, b.Parts)
}

// pointedEqual is whether two fields are both absent, or both present and
// the same value.
func pointedEqual[T comparable](a, b *T) bool {
	if a == nil || b == nil {
		return a == b
	}
	return *a == *b
}

// startedOf is the source numbers the rows start, 1 upward, in the order a
// row first starts each: row order, then timer order A to D (SPEC.md
// 3.1.5).
func startedOf(rows []ymxs.Row) []int {
	var out []int
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			if start, ok := one.Operation.(ymxs.Start); ok && start.Source != ymxs.Frame &&
				!slices.Contains(out, start.Source) {
				out = append(out, start.Source)
			}
		}
	}
	return out
}

// usedOf is the transformation numbers a part of a start or a change
// selects, 1 upward, in the order of the tune's list.
func usedOf(rows []ymxs.Row) []int {
	var out []int
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			for _, part := range ymxs.MappingOf(one.Operation) {
				if part.Value != ymxs.Identity && !slices.Contains(out, part.Value) {
					out = append(out, part.Value)
				}
			}
		}
	}
	slices.Sort(out)
	return out
}

// copiesFrom reports whether a row starts copy from frame (SPEC.md 3.1.7).
func copiesFrom(rows []ymxs.Row) bool {
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			if start, ok := one.Operation.(ymxs.Start); ok && start.Source == ymxs.Frame {
				return true
			}
		}
	}
	return false
}

// isSync reports whether a target is a target of a sync this version plays,
// 25 to 27 (SPEC.md 2.1).
func isSync(target ymxs.Target) bool {
	tone, ok := target.(ymxs.SetTone)
	return ok && tone.Sync
}

// targets reports a start on targets 28 to 30, the voice targets of a sync,
// in either pass: a later version of the player plays them (SPEC.md
// section 8), and a start on one is an error of the writer.
func targets(rows []ymxs.Row, passes passes, frames []int) error {
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			if _, starts := one.Operation.(ymxs.Start); !starts {
				continue
			}
			for _, on := range passes.targets(f, one.Timer) {
				if ymxs.TargetNumber(on) >= len(ymxr.Marker) {
					return fmt.Errorf("row %d: Timer %s starts on %s, and the player has no"+
						" routine for targets %d to %d", frames[f], one.Timer,
						ymxs.TargetName(on), len(ymxr.Marker), ymxs.LastTarget)
				}
			}
		}
	}
	return nil
}

// syncCuts reports a target of a sync under a cut or deferred, which is a
// later version's (SPEC.md rule 2(k), section 8): a start on one under a cut
// other than the whole table of its source, a change of the cut of a timer
// whose last start is on one, and a deferred start on one.
func syncCuts(tune ymxs.Tune, rows []ymxs.Row, passes passes, frames []int) error {
	runs := map[ymxs.Timer][]ymxs.Target{}
	for f, row := range rows {
		at := frames[f]
		for _, one := range ymxs.Operations(row) {
			start, starts := one.Operation.(ymxs.Start)
			change, changes := one.Operation.(ymxs.Change)
			on := runs[one.Timer]
			if starts {
				on = passes.targets(f, one.Timer)
			}
			for _, target := range on {
				if !isSync(target) {
					continue
				}
				if starts && !whole(tune, start) || changes && change.Cut != nil {
					return fmt.Errorf("row %d: %s runs under a cut, which this version leaves"+
						" to a later one (SPEC.md section 8)", at, ymxs.TargetName(target))
				}
				if starts && start.Deferred {
					return fmt.Errorf("row %d: %s starts deferred, which this version leaves"+
						" to a later one (SPEC.md section 8)", at, ymxs.TargetName(target))
				}
			}
			if starts {
				runs[one.Timer] = on
			}
		}
	}
	return nil
}

// whole reports whether a start runs under the whole table of its source:
// it has no cut, or its cut is rows 0 to R - 1 (YMXS, SPEC.md 3.7.1).
func whole(tune ymxs.Tune, start ymxs.Start) bool {
	return ymxs.StartCut(tune, start) ==
		ymxs.Cut{First: 0, Last: ymxs.SizeOf(tune, start.Source) - 1}
}

// anyOf reports whether any value of values is true.
func anyOf(values [3]bool) bool {
	return slices.Contains(values[:], true)
}

// syncedOf is the voices a row syncs at its frame or a start on a target of
// a sync syncs, in voice order: the voices whose sync length a frame or a
// tick reads (SPEC.md 1.12, 3.3.5).
func syncedOf(rows []ymxs.Row, passes passes) [3]bool {
	var out [3]bool
	for f, row := range rows {
		for v := range ymxs.Voices {
			out[v] = out[v] || row.Syncs[v]
		}
		for _, one := range ymxs.Operations(row) {
			if _, starts := one.Operation.(ymxs.Start); !starts {
				continue
			}
			for _, on := range passes.targets(f, one.Timer) {
				if tone, ok := on.(ymxs.SetTone); ok && tone.Sync {
					out[tone.Voice] = true
				}
			}
		}
	}
	return out
}

// selects reports whether any row sets one of the four columns from first
// to a number 1 to 127, a transformation or a cut (SPEC.md 3.3.5).
func selects(column [][]byte, first int) bool {
	for c := first; c < first+4; c++ {
		for _, value := range column[c] {
			if value&0x80 != 0 && value&0x7F != 0 {
				return true
			}
		}
	}
	return false
}

// cutsOf is the cuts the rows select, in first-use order: row order, then
// timer order A to D. A start under a cut other than the whole table of its
// source selects one, and so does a change of the cut on a timer of the
// tune; two cuts of the same rows are one (SPEC.md 3.5.1).
func cutsOf(tune ymxs.Tune, rows []ymxs.Row, claimed map[ymxs.Timer]bool) []ymxs.Cut {
	var out []ymxs.Cut
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			var cut *ymxs.Cut
			switch o := one.Operation.(type) {
			case ymxs.Start:
				if !whole(tune, o) {
					started := ymxs.StartCut(tune, o)
					cut = &started
				}
			case ymxs.Change:
				if claimed[one.Timer] {
					cut = o.Cut
				}
			}
			if cut != nil && !slices.Contains(out, *cut) {
				out = append(out, *cut)
			}
		}
	}
	return out
}

// tables is the lookup tables in transformation-number order, with key k at
// entry k (SPEC.md 3.4.1).
func tables(list []ymxs.Transformation) [][]byte {
	var out [][]byte
	for _, one := range list {
		entries := make([]byte, len(one.Entries))
		for k, entry := range one.Entries {
			entries[k] = byte(entry)
		}
		out = append(out, entries)
	}
	return out
}

// none marks a timer with no deferred start pending, and open a value the
// writer leaves open: the player may keep one of several.
const (
	none = -2
	open = -1
)

// idle is a timer idle in every pass: before its first start, or after a
// stop (YMXS, SPEC.md 6.2 c). running is a timer a start has started in
// every pass, and no stop has stopped since: it runs, or its source that
// plays once has run out. mixed is a timer idle in one pass and started in
// the other.
const (
	idle = iota
	running
	mixed
)

// rates is the rate the rows leave each effect (SPEC.md 6, rule 4(e)): the
// kept select and count, each open where the rows leave it open, after a
// deferred start or at the repeat row, the rate a deferred start can still
// set, whether the timer is known to be counting, and whether it is idle.
type rates struct {
	selects, count [4]int

	// pendingSelect and pendingCount are the rate of the last deferred start,
	// which the tick of its switch sets (4.8), none after a start at its
	// frame and open where the passes differ. The rows leave that tick
	// open, so both remain to the next start.
	pendingSelect, pendingCount [4]int

	// counting is whether the timer is known to be counting: a start sets
	// it where the source it runs repeats, and a stop clears it.
	counting [4]bool

	// idle is idle, running or mixed.
	idle [4]int
}

// start is a start on effect i at the select now and the count rate, either
// open where the passes differ. A start sets the select and the count, and
// sets the flag where its source repeats. Until the tick that performs a
// deferred start the timer counts at the rate of the effect before it,
// apart from the rate a row keeps, so a deferred start opens the select and
// the count and clears the flag: the next row that sets a rate sets both
// columns (4.8). pends is whether the start can be pending after its row: a
// deferred start on an idle timer is performed at its frame.
func (r *rates) start(i int, deferred, pends bool, now, rate int, repeats bool) {
	r.selects[i], r.count[i], r.counting[i] = now, rate, repeats
	if deferred {
		r.selects[i], r.count[i], r.counting[i] = open, open, false
	}
	r.pendingSelect[i], r.pendingCount[i] = none, none
	if pends {
		r.pendingSelect[i], r.pendingCount[i] = now, rate
	}
	r.idle[i] = running
}

// change is a change on effect i: on a timer that runs, the select and the
// count it has, each open where a deferred start can still set another: the
// timer counts at the change's until the switch and at the start's from it.
// A change on an idle timer sets the values YMXS keeps and leaves the timer
// idle, and the row leaves the rate columns unset (YMXS, SPEC.md 4.3).
func (r *rates) change(i int, change ymxs.Change) {
	if r.idle[i] == idle {
		return
	}
	if change.Prescaler != nil {
		r.selects[i] = known(selectOf(*change.Prescaler), r.pendingSelect[i])
	}
	if change.Count != nil {
		r.count[i] = known(*change.Count, r.pendingCount[i])
	}
}

// known is the value of a change, or open where a deferred start can still
// set another, pending.
func known(value, pending int) int {
	if pending == none || pending == value {
		return value
	}
	return open
}

// stop is a stop on effect i: the timer is idle.
func (r *rates) stop(i int) {
	r.counting[i] = false
	r.idle[i] = idle
}

// wrap is the repeat row: the select and the count, each open where its
// value before the repeat row differs from its value after the last row,
// last, the flag cleared where it differs from the flag there, and the
// timer mixed where it is idle before the repeat row and started after the
// last row, or the other way. A value equal to it keeps its value: the
// second pass starts from that value, as the first does. The rate of a
// deferred start before the repeat row or after it remains, open where the
// two differ.
func (r *rates) wrap(last rates) {
	for i := range r.selects {
		if r.selects[i] != last.selects[i] {
			r.selects[i] = open
		}
		if r.count[i] != last.count[i] {
			r.count[i] = open
		}
		r.pendingSelect[i] = either(r.pendingSelect[i], last.pendingSelect[i])
		r.pendingCount[i] = either(r.pendingCount[i], last.pendingCount[i])
		if r.counting[i] != last.counting[i] {
			r.counting[i] = false
		}
		if r.idle[i] != last.idle[i] {
			r.idle[i] = mixed
		}
	}
}

// either is the rate of the deferred start before the repeat row or after
// it, open where the two differ.
func either(one, other int) int {
	switch {
	case one == none || one == other:
		return other
	case other == none:
		return one
	}
	return open
}

// field is a column a start leaves unset where its value differs between
// the first pass and the loop: the player then reads the value it keeps,
// which verify reads back.
type field int

const (
	targetField field = iota
	selectField
	countField
	mappingField
)

// rely is a start at row f on effect i that leaves the column of field
// unset, the value YMXS keeps there in the first pass and in the loop, what
// the line of an error calls the value, and the row at of that line.
type rely struct {
	f, i        int
	timer       ymxs.Timer
	field       field
	first, loop int
	name        string
	at          int
}

// kept tracks kept target, select, count and mapping per effect, plus
// information needed to omit redundant writes. open marks a value not
// determined by the rows. Running and pending mappings differ from the
// kept mapping after deferred operations (SPEC.md 6, rule 2(g)).
type kept struct {
	target [4]int

	// rate is the kept select, count, counting flag and idle state, as the
	// rows read so far leave them, and last the same after the last row of
	// the first pass, which the repeat row reads (rule 4(e)).
	rate, last rates

	// mapping is the mapping reused by later starts, initially 0 for
	// identity (SPEC.md 1.10.3); running the mapping used by current ticks,
	// or open when a deferred start may have installed a different mapping
	// between frames; and pending the captured mapping of a possibly
	// pending start, none when absent, or open after the wrap.
	mapping, running, pending [4]int

	// maps marks effects with an encoded start or remap through a
	// transformation, and claimed the effects whose timer is a timer of the
	// tune, which a row starts a source on (YMXS, SPEC.md 1.10).
	maps, claimed [4]bool

	// runs is the targets the effect may run on: those of the latest start,
	// and also those of the start before it while a deferred start may be
	// pending; before the first start, those of the first start. A change
	// of the mapping is read against them.
	runs [4][]ymxs.Target

	tune   ymxs.Tune
	passes passes

	// used is the transformation numbers of the tune a part selects,
	// mapping number n at n - 1 (SPEC.md 3.4.1), and cuts the cut index, cut
	// n at n - 1 (SPEC.md 3.5.1).
	used []int
	cuts []ymxs.Cut

	// cut is the cut reused by later starts, cutRunning the cut current
	// ticks read under, and cutPending a pending start's captured cut, as
	// the mappings above (rule 2(i)).
	cut, cutRunning, cutPending [4]int

	// cutting marks the effects a start or a change of the cut runs under a
	// cut 1 to 127, whose three cuts the repeat row opens.
	cutting [4]bool

	// relies is the columns starts leave unset that verify reads back.
	relies []rely
}

// keptOf is the kept values before row 0, and the rate after the last row
// of the first pass.
func keptOf(tune ymxs.Tune, rows []ymxs.Row, passes passes, used []int,
	claimed map[ymxs.Timer]bool, cuts []ymxs.Cut) *kept {
	out := &kept{tune: tune, passes: passes, used: used, cuts: cuts}
	for i := range out.target {
		out.target[i] = open
		out.pending[i] = none
		out.cutPending[i] = none
		out.rate.pendingSelect[i], out.rate.pendingCount[i] = none, none
		out.last.pendingSelect[i], out.last.pendingCount[i] = none, none
		out.claimed[i] = claimed[timers[i]]
	}
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			i := effectOf(one.Timer)
			first := passes.first[f][one.Timer]
			switch o := one.Operation.(type) {
			case ymxs.Start:
				// Idle in the first pass, the timer can run in the loop.
				out.last.start(i, o.Deferred, o.Deferred, selectOf(*first.Prescaler), *first.Count,
					ymxs.RepeatsOf(tune, o.Source))
				for _, after := range passes.after(f, one.Timer) {
					out.maps[i] = out.maps[i] || !isIdentity(after.PartsOf(after.Target))
				}
				if len(out.runs[i]) == 0 {
					out.runs[i] = passes.targets(f, one.Timer)
				}
			case ymxs.Change:
				out.last.change(i, o)
				if out.claimed[i] {
					out.maps[i] = out.maps[i] || !isIdentity(slices.Collect(maps.Values(o.Mapping)))
				}
			case ymxs.Stop:
				out.last.stop(i)
			}
			out.cutting[i] = out.cutting[i] || out.value(i, one.Operation) > 0
		}
	}
	return out
}

// isIdentity reports whether every part is the identity.
func isIdentity(parts []int) bool {
	for _, part := range parts {
		if part != ymxs.Identity {
			return false
		}
	}
	return true
}

// transforms reports whether an encoded start or remap uses a
// transformation. Its first selection requires version 10 (SPEC.md
// 3.3.5).
func (k *kept) transforms() bool {
	return slices.Contains(k.maps[:], true)
}

// wrap restores required writes at the repeat row. Open targets and all
// three mapping values for effects using lookups; identity-only effects
// retain mapping 0. Open rate values only when the end state differs from
// the state before the repeat row (SPEC.md 6, rules 2(g), 4(e)).
func (k *kept) wrap() {
	for i := range k.target {
		k.target[i] = open
	}
	k.rate.wrap(k.last)
	for i := range k.maps {
		if k.maps[i] {
			k.mapping[i], k.running[i], k.pending[i] = open, open, open
		}
		if k.cutting[i] {
			k.cut[i], k.cutRunning[i], k.cutPending[i] = open, open, open
		}
	}
}

// value is the cut number a start or a change of the cut on effect i
// selects: 0 for a start under the whole table of its source, the number of
// its cut otherwise, and -1 for every other operation and a change on a
// timer outside the tune (rule 2(i)).
func (k *kept) value(i int, operation ymxs.Operation) int {
	switch o := operation.(type) {
	case ymxs.Start:
		if whole(k.tune, o) {
			return 0
		}
		return slices.Index(k.cuts, ymxs.StartCut(k.tune, o)) + 1
	case ymxs.Change:
		if o.Cut != nil && k.claimed[i] {
			if at := slices.Index(k.cuts, *o.Cut); at >= 0 {
				return at + 1
			}
		}
	}
	return -1
}

// encode encodes one operation into effect i's four columns and its mapping
// and cut columns, returning the bits of the effects used it sets. f is the
// row of the padded tune, at the original structure row for diagnostics,
// started the source numbers in first-start order and tables their count.
func (k *kept) encode(out []byte, i int, timer ymxs.Timer, operation ymxs.Operation,
	f, at int, started []int, tables int) (int, error) {
	switch o := operation.(type) {
	case ymxs.Stop:
		// A stop sets source 0 and leaves rate and mapping columns unset. It
		// cancels a pending start but preserves the kept mapping for later
		// starts (SPEC.md 6, rule 3(c)).
		out[ymxr.Effect+4*i+1] = 0x80
		k.rate.stop(i)
		k.pending[i] = none
		k.running[i] = k.mapping[i]
		k.cutPending[i] = none
		k.cutRunning[i] = k.cut[i]
		return 0, nil
	case ymxs.Change:
		// A change on a timer outside the tune leaves every column unset
		// (SPEC.md 6, rule 2(a)): the tune starts no source on that timer.
		if k.claimed[i] {
			if err := k.remap(out, i, timer, o, at); err != nil {
				return 0, err
			}
			k.recut(out, i, o)
			if err := k.retune(out, i, timer, o, at); err != nil {
				return 0, err
			}
		}
		return 0, nil
	case ymxs.Start:
		return k.start(out, i, timer, o, f, at, started, tables)
	}
	panic(fmt.Sprintf("no operation %T", operation))
}

// remap writes the mapping column of a change on a timer of the tune: the
// number of the part of the last register of the target the effect runs
// on, where the change sets that part, written with the source column unset
// where it differs from the running mapping, even if it equals the kept
// mapping, since a deferred start may have changed current ticks (SPEC.md
// 6, rule 2(g)). A part of another register of that target other than the
// identity is an error, and so is a change that maps the effect through two
// numbers where it may run on two targets.
func (k *kept) remap(out []byte, i int, timer ymxs.Timer, change ymxs.Change, at int) error {
	if len(change.Mapping) == 0 {
		return nil
	}
	var numbers []int
	leaves := false
	for _, on := range k.runs[i] {
		registers := ymxs.TargetRegisters(on)
		last := len(registers) - 1
		for v := 0; v < last; v++ {
			if part, ok := change.Mapping[registers[v]]; ok && part != ymxs.Identity {
				return fmt.Errorf("row %d: the mapping maps value %d of %s, and a mapping"+
					" column maps its value %d alone", at, v, ymxs.TargetName(on), last)
			}
		}
		part, ok := change.Mapping[registers[last]]
		if !ok {
			leaves = true
			continue
		}
		number, err := k.number(part, on, at)
		if err != nil {
			return err
		}
		if !slices.Contains(numbers, number) {
			numbers = append(numbers, number)
		}
	}
	if len(numbers) == 0 {
		return nil
	}
	if len(numbers) > 1 || leaves {
		return fmt.Errorf("row %d: Timer %s changes the parts of an effect on %s to other"+
			" parts for their last values, and a mapping column is one number a row", at,
			timer, names(k.runs[i]))
	}
	m := numbers[0]
	if k.running[i] == m {
		return nil
	}
	out[ymxr.MappingColumn+i] = byte(0x80 | m)
	k.mapping[i] = m
	k.running[i] = open
	if k.pending[i] == none || k.pending[i] == m {
		k.running[i] = m
	}
	return nil
}

// recut writes the cut column of a change of the cut on a timer of the
// tune, where its cut differs from the running cut (rule 2(i)).
func (k *kept) recut(out []byte, i int, change ymxs.Change) {
	v := k.value(i, change)
	if v < 0 || v == k.cutRunning[i] {
		return
	}
	out[ymxr.CutColumn+i] = byte(0x80 | v)
	k.cut[i] = v
	k.cutRunning[i] = open
	if k.cutPending[i] == none || k.cutPending[i] == v {
		k.cutRunning[i] = v
	}
}

// retune writes the rate columns of a change on a timer of the tune. On an
// idle timer YMXS keeps the values and leaves the timer idle, and a select
// written there starts it (SPEC.md 4.3 step 5), so the row leaves both
// columns unset (rule 4); the next start on the timer writes both. On a
// timer that runs, the row writes the count column where the count differs
// from the kept count, and the control column where the change sets a
// reset, a select other than the kept select, or a count of 0: the change's
// select, and the select the effect counts at where the change has none.
func (k *kept) retune(out []byte, i int, timer ymxs.Timer, change ymxs.Change, at int) error {
	t := ymxr.Effect + 4*i
	selects, count := k.rate.selects, k.rate.count
	if k.rate.idle[i] != idle {
		sets := change.Prescaler != nil
		now := selects[i]
		if sets {
			now = selectOf(*change.Prescaler)
		}
		reset := resets(change.TimerReset, change.PlaceReset)
		counts := change.Count != nil
		value := count[i]
		if counts {
			written, err := counted(*change.Count, at)
			if err != nil {
				return err
			}
			value = written
		}
		// A count of 0 is the value the MFP counts 256 for, and the count
		// column reserves 0 for the row that does not set it, so bit 4 of the
		// control column marks it (SPEC.md 1.9). The row then sets the control
		// column whether the select moved or not.
		mark := 0
		if counts && value != count[i] {
			mark = marked(value)
		}
		if sets && now != selects[i] || reset != 0 || mark != 0 {
			if k.rate.idle[i] == mixed {
				return fmt.Errorf("row %d: Timer %s changes the rate of an effect that runs"+
					" in one pass and is idle in the other, and a select written to an idle"+
					" timer starts it", at, timer)
			}
			if now == open {
				return fmt.Errorf("row %d: Timer %s changes the effect at the prescaler it"+
					" counts at, which the rows leave open, and the control column of a row"+
					" has one select", at, timer)
			}
			if !counts && change.TimerReset && count[i] == open {
				return fmt.Errorf("row %d: Timer %s changes the effect with timerReset at the"+
					" count it counts at, which the rows leave open, and bit 6 of the control"+
					" column writes the kept count", at, timer)
			}
			out[t+2] = byte(0x80 | reset | mark | now)
		}
		if counts && value != count[i] {
			out[t+3] = byte(value)
		}
	}
	k.rate.change(i, change)
	return nil
}

// start writes the columns of a start: its cut, its mapping, its target, its
// source, and its rate. Each value is the one the timer keeps after the row
// (YMXS, SPEC.md 1.7). A start that sets its target writes the target column
// where it differs from the kept target; a start that leaves it leaves the
// column unset, the kept target of the player being the target YMXS keeps.
// The select, the count and the mapping are written as a start that sets
// them where they are one value in every pass, and left unset where the
// first pass and the loop differ.
func (k *kept) start(out []byte, i int, timer ymxs.Timer, start ymxs.Start, f, at int,
	started []int, tables int) (int, error) {
	t := ymxr.Effect + 4*i
	ons := k.passes.targets(f, timer)
	// The start's cut column, where its cut differs from the kept cut; a
	// deferred start captures it (rule 2(i)).
	v := k.value(i, start)
	if v != k.cut[i] {
		out[ymxr.CutColumn+i] = byte(0x80 | v)
		k.cut[i] = v
	}
	if start.Deferred {
		if k.cutRunning[i] != v {
			k.cutRunning[i] = open
		}
		k.cutPending[i] = v
	} else {
		k.cutRunning[i] = v
		k.cutPending[i] = none
	}
	// An unset mapping column reuses the kept value. A deferred start
	// captures it now for installation at the boundary (SPEC.md 1.10.3).
	var ms []int
	for _, one := range k.passes.after(f, timer) {
		number, err := k.mapped(one, one.Target, at)
		if err != nil {
			return 0, err
		}
		if !slices.Contains(ms, number) {
			ms = append(ms, number)
		}
	}
	m := open
	if len(ms) == 1 {
		m = ms[0]
	}
	if m == open {
		on := ons[0]
		register := ymxs.TargetRegisters(on)[ymxs.TargetColumns(on)-1]
		k.relies = append(k.relies, rely{f: f, i: i, timer: timer, field: mappingField,
			first: ms[0], loop: ms[1],
			name: "the transformation the timer keeps for " + register.String(), at: at})
		k.mapping[i] = open
	} else if m != k.mapping[i] {
		out[ymxr.MappingColumn+i] = byte(0x80 | m)
		k.mapping[i] = m
	}
	if start.Target != nil {
		reaches := ymxs.TargetNumber(start.Target)
		if reaches != k.target[i] {
			out[t] = byte(0x80 | reaches)
			k.target[i] = reaches
		}
	} else {
		once := ymxs.TargetNumber(ons[0])
		again := ymxs.TargetNumber(ons[len(ons)-1])
		k.relies = append(k.relies, rely{f: f, i: i, timer: timer, field: targetField,
			first: once, loop: again, name: "the target the timer keeps", at: at})
		k.target[i] = open
		if once == again {
			k.target[i] = once
		}
	}
	copies := start.Source == ymxs.Frame
	// Copy from frame is source S, after the tables (3.1.7).
	number := slices.Index(started, start.Source) + 1
	if copies {
		number = tables + 1
	}
	out[t+1] = byte(0x80 | number)
	prescalers := afterOf(k.passes, f, timer,
		func(kept ymxs.Kept) ymxs.Prescaler { return *kept.Prescaler })
	counts := afterOf(k.passes, f, timer, func(kept ymxs.Kept) int { return *kept.Count })
	now := open
	if len(prescalers) == 1 {
		now = selectOf(prescalers[0])
	}
	value := open
	if len(counts) == 1 {
		written, err := counted(counts[0], at)
		if err != nil {
			return 0, err
		}
		value = written
	}
	reset := resets(start.Change.TimerReset, start.Change.PlaceReset)
	deferred := start.Deferred
	selects, count := k.rate.selects, k.rate.count
	// A start on a timer already counting, at the rate it counts, sets no
	// rate column: step 2 resolves the source and the ticks read it from
	// here on, at the rate the control register already has (SPEC.md 4).
	// The timer is known to be counting only where the source it runs
	// repeats, since a source that plays once stops it at its marker
	// (section 5) and no row says when. A deferred start sets the control
	// column, whose bit 3 marks it (1.9).
	if reset != 0 || now != open && now != selects[i] ||
		value != open && value != count[i] || !k.rate.counting[i] || deferred {
		if now == open {
			return 0, fmt.Errorf("row %d: Timer %s starts at the prescaler the timer keeps,"+
				" divisor %d in the first pass and %d in the loop, and the control column of"+
				" a row has one select", at, timer, ymxs.Divides(prescalers[0]),
				ymxs.Divides(prescalers[1]))
		}
		control := 0x80 | reset | now
		if deferred {
			control |= ymxr.Deferred
		}
		written := 0
		if value != open {
			control |= marked(value)
			written = value
		}
		out[t+2] = byte(control)
		out[t+3] = byte(written)
	} else if now == open {
		k.relies = append(k.relies, rely{f: f, i: i, timer: timer, field: selectField,
			first: selectOf(prescalers[0]), loop: selectOf(prescalers[1]),
			name: "the prescaler the timer keeps", at: at})
	}
	if value == open {
		k.relies = append(k.relies, rely{f: f, i: i, timer: timer, field: countField,
			first: counts[0], loop: counts[1], name: "the count the timer keeps", at: at})
	}
	k.rate.start(i, deferred, deferred && k.rate.idle[i] != idle, now, value,
		ymxs.RepeatsOf(k.tune, start.Source))
	if deferred {
		// A deferred start preserves current ticks until the boundary; frame
		// rows alone do not determine when it is installed.
		if k.running[i] != m {
			k.running[i] = open
		}
		k.pending[i] = m
		either := append([]ymxs.Target(nil), k.runs[i]...)
		for _, on := range ons {
			if !slices.Contains(either, on) {
				either = append(either, on)
			}
		}
		k.runs[i] = either
	} else {
		k.running[i] = m
		k.pending[i] = none
		k.runs[i] = ons
	}
	bits := 1 << i
	if deferred {
		bits |= ymxr.Defers
	}
	if copies {
		bits |= ymxr.Copies
	}
	return bits, nil
}

// mapped is the mapping number of the last register of target through the
// parts kept has: 0 for the identity, otherwise its number among the
// transformations a part selects. The parts of the other registers of the
// target are the identity (SPEC.md 1.10.1). The last value is volume for
// voice/noise targets, shape for buzzer, the coarse nibble for tone,
// envelope high byte for envelope, or the sole register value. An earlier
// register's part through a transformation is an error with structure row
// at.
func (k *kept) mapped(kept ymxs.Kept, target ymxs.Target, at int) (int, error) {
	parts := kept.PartsOf(target)
	last := len(parts) - 1
	for v := 0; v < last; v++ {
		if parts[v] != ymxs.Identity {
			return 0, fmt.Errorf("row %d: the mapping maps value %d of %s, and a mapping"+
				" column maps its value %d alone", at, v, ymxs.TargetName(target), last)
		}
	}
	return k.number(parts[last], target, at)
}

// number is the mapping number of part on target: 0 for the identity, and
// the number of the transformation among those a part selects. A lookup on
// a target of a sync is a later version's (SPEC.md section 8).
func (k *kept) number(part int, target ymxs.Target, at int) (int, error) {
	number := 0
	if part != ymxs.Identity {
		number = slices.Index(k.used, part) + 1
	}
	if number != 0 && isSync(target) {
		return 0, fmt.Errorf("row %d: the mapping maps %s through a transformation, which"+
			" this version leaves to a later one (SPEC.md section 8)", at,
			ymxs.TargetName(target))
	}
	return number, nil
}

// names is the names of targets, joined with "or".
func names(targets []ymxs.Target) string {
	var out []string
	for _, one := range targets {
		out = append(out, ymxs.TargetName(one))
	}
	return strings.Join(out, " or ")
}

// verify reads the columns back in the first pass and in the loop, and
// verifies each column a start leaves unset: the player's kept target,
// select, count or mapping at that row is the value YMXS keeps there in
// that pass (SPEC.md 4.3). A select or a count the timer counts at rather
// than one a row writes is the kept one where no deferred start may have
// written the timer since the last row that wrote it (4.8). The error is
// the line of the first start whose kept value differs.
func verify(column [][]byte, repeat int, relies []rely) error {
	if len(relies) == 0 {
		return nil
	}
	size := len(column[0])
	at := make([][]rely, size)
	for _, one := range relies {
		at[one.f] = append(at[one.f], one)
	}
	var read reader
	for pass := 0; pass < 2 && (pass == 0 || repeat < size); pass++ {
		from := 0
		if pass == 1 {
			from = repeat
		}
		for f := from; f < size; f++ {
			for _, one := range at[f] {
				wanted := one.first
				if pass == 1 {
					wanted = one.loop
				}
				if read.at(column, f, one.i, one.field) != wanted {
					return fmt.Errorf("row %d: Timer %s starts with %s, %s in the first pass"+
						" and %s in the loop, and the player keeps another where the row"+
						" leaves its column unset", one.at, one.timer, one.name,
						shown(one.field, one.first), shown(one.field, one.loop))
				}
			}
			read.row(column, f)
		}
	}
	return nil
}

// shown is a value of a field as a line names it.
func shown(field field, value int) string {
	switch field {
	case targetField:
		target, err := ymxs.TargetAt(value)
		if err != nil {
			panic(err)
		}
		return ymxs.TargetName(target)
	case selectField:
		return fmt.Sprintf("divisor %d", ymxr.Prescaler[value])
	}
	return strconv.Itoa(value)
}

// reader is the values a player keeps for each effect as it reads the
// columns in frame order (SPEC.md 4.3), and whether a deferred start may
// have written the timer's registers since a row wrote them (4.8).
type reader struct {
	target, selects, count, mapping [4]int

	// pending is whether a deferred start may be pending.
	pending [4]bool

	// selectStale and countStale are whether the timer's control register,
	// or its data register, may have a select or a count a pending start
	// wrote at a tick.
	selectStale, countStale [4]bool
}

// at is the value of field of effect i that a start at row f reads where
// it leaves its column unset, or open where the timer may count at
// another.
func (r *reader) at(column [][]byte, f, i int, field field) int {
	control := int(column[ymxr.Effect+4*i+2][f])
	// bit 6 of the control column writes the kept count to the timer; a row
	// that leaves it leaves the count the timer has
	writes := control&0x80 != 0 && control&ymxr.TimerReset != 0
	switch field {
	case targetField:
		return r.target[i]
	case mappingField:
		return r.mapping[i]
	case selectField:
		if r.selectStale[i] {
			return open
		}
		return r.selects[i]
	}
	if writes || !r.countStale[i] {
		return r.count[i]
	}
	return open
}

// row is the player's values after row f.
func (r *reader) row(column [][]byte, f int) {
	for i := 0; i < 4; i++ {
		t := ymxr.Effect + 4*i
		target := int(column[t][f])
		source := int(column[t+1][f])
		control := int(column[t+2][f])
		count := int(column[t+3][f])
		mapping := int(column[ymxr.MappingColumn+i][f])
		set := control&0x80 != 0
		stops := source == 0x80
		starts := source&0x80 != 0 && !stops
		defers := starts && set && control&ymxr.Deferred != 0
		counts := count != 0 || set && control&ymxr.CountValue != 0
		if target&0x80 != 0 {
			r.target[i] = target & 0x7F
		}
		if mapping&0x80 != 0 && !stops {
			r.mapping[i] = mapping & 0x7F
		}
		if counts {
			r.count[i] = count
		}
		if set {
			r.selects[i] = control & 0x07
		}
		if stops || starts && !defers {
			r.pending[i] = false
		}
		if defers {
			r.pending[i] = true
			r.selectStale[i] = true
			r.countStale[i] = true
		} else if !r.pending[i] {
			r.selectStale[i] = r.selectStale[i] && !set
			r.countStale[i] = r.countStale[i] &&
				!(counts || set && control&ymxr.TimerReset != 0)
		}
	}
}

// registers writes the registers the row sets, each in its column: the set
// bit where the column has one, and the bit beside it where a column that
// fills its byte is 0 (SPEC.md 1.1).
func registers(row ymxs.Row, out []byte) {
	for _, one := range ymxs.Registered(row) {
		c := ymxs.Number(one.Register)
		value := one.Value
		if c < len(ymxr.BesideColumn) && ymxr.BesideColumn[c] >= 0 {
			out[c] = byte(value)
			if value == 0 {
				out[ymxr.BesideColumn[c]] |= byte(ymxr.BesideBit[c])
			}
		} else {
			out[c] |= byte(0x80 | value)
		}
	}
}

// syncs writes bit 5 of the coarse column of each voice the row syncs,
// which the row sets or leaves unset as the structure has it (SPEC.md
// 1.2.2, 1.12).
func syncs(row ymxs.Row, out []byte) {
	for v, voice := range ymxs.Voices {
		if row.Syncs[v] {
			out[ymxs.Number(ymxs.Coarse(voice))] |= ymxr.Sync
		}
	}
}

// lengths writes the sync length less 1 of each voice after row f, in the
// sync length columns of the layout of 41 (SPEC.md 1.12.2): the length the
// row sets, and where it leaves the voice, the length the voice keeps
// (YMXS, SPEC.md 1.6). A column has one length a row, so a length that
// differs between the first pass and the loop is an error where a frame or
// a tick syncs the voice, synced, and is written as the first pass has it
// where neither does.
func lengths(passes passes, f int, synced [3]bool, out []byte, at int) error {
	for v, voice := range ymxs.Voices {
		length := passes.lengths[f][v]
		loop := passes.loopLengths[f][v]
		if length != loop && synced[v] {
			return fmt.Errorf("row %d: voice %s has a sync length of %d in the first pass and"+
				" of %d in the loop, and a row has one sync length column a voice", at, voice,
				length, loop)
		}
		out[ymxr.LengthColumn+v] = byte(length - 1)
	}
	return nil
}

// lengthy reports whether a row has a sync length above 1, a sync length
// column other than 0 (SPEC.md 1.12.2, 3.3.5).
func lengthy(column [][]byte) bool {
	for c := ymxr.LengthColumn; c < ymxr.Whole; c++ {
		for _, value := range column[c] {
			if value != 0 {
				return true
			}
		}
	}
	return false
}

// unstarted marks a source no row starts, which no target names a marker
// column for.
const unstarted = -1 << 30

// marks records source encoding attributes: marker column (-1 for
// counted full-byte targets), target number, whether every start uses a
// lookup, and whether a setR7 start uses one. These select counted
// encoding for high keys and preserve mixer port bits (SPEC.md 3.1.6;
// rule 2(f)).
type marks struct {
	column, target []int
	keyed, mixer   []bool
}

// markers is the column of each source's row the marker is in, off the
// targets the tune starts that source on in either pass (SPEC.md 2.1,
// 3.2.1). sources are the sources in first-start order, the numbers of the
// tune's list in started.
//
// The error names two targets of one source that name different columns
// (rule 2(d)), or a source on setR7 and on another target (rule 2(f)).
func markers(rows []ymxs.Row, passes passes, started []int,
	sources []ymxs.Source) (marks, error) {
	out := marks{column: make([]int, len(sources)), target: make([]int, len(sources)),
		keyed: make([]bool, len(sources)), mixer: make([]bool, len(sources))}
	identity := make([]bool, len(sources))
	// last is the target of the last start of each source, for the line of
	// rule 2(f).
	last := make([]ymxs.Target, len(sources))
	// unstarted: no row starts the source, so no target names a column and
	// the marker is in column 0, as every version before this one
	// wrote every source.
	for i := range out.column {
		out.column[i] = unstarted
		out.target[i] = unstarted
	}
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			start, is := one.Operation.(ymxs.Start)
			// copy from frame has no table, and its marker is the player's
			// (SPEC.md 3.1.7)
			if !is || start.Source == ymxs.Frame {
				continue
			}
			n := slices.Index(started, start.Source)
			name := sources[n].Name
			for _, kept := range passes.after(f, one.Timer) {
				on := kept.Target
				number := ymxs.TargetNumber(on)
				through := !isIdentity(kept.PartsOf(on))
				identity[n] = identity[n] || !through
				out.mixer[n] = out.mixer[n] || through && number == ymxr.MixerTarget
				// -1: the target's register fills its byte, so the rows carry
				// no marker and a player counts them (SPEC.md 3.1).
				at := ymxr.Marker[number]
				if out.column[n] != unstarted && out.column[n] != at {
					return marks{}, fmt.Errorf("the source %s runs on targets that mark"+
						" column %d and column %d, and a source has one marker column"+
						" (SPEC.md rule 2(d))", name, out.column[n], at)
				}
				// Every row of a source on setR7 has the two port directions,
				// and a tick on another target writes the row whole to its
				// register (rule 2(f)).
				if out.target[n] != unstarted && out.target[n] != number &&
					(out.target[n] == ymxr.MixerTarget || number == ymxr.MixerTarget) {
					other := on
					if number == ymxr.MixerTarget {
						other = last[n]
					}
					return marks{}, fmt.Errorf("the source %s runs on setR7 and on %s, and"+
						" every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule"+
						" 2(f))", name, ymxs.TargetName(other))
				}
				out.column[n] = at
				out.target[n] = number
				last[n] = on
			}
		}
	}
	for n := range out.keyed {
		out.keyed[n] = out.column[n] != unstarted && !identity[n]
	}
	return out, nil
}

// sourceTables encodes DTX1 sources with one byte column per target
// value. Marked sources set bit 7 of the marker column on the last row
// alone; counted sources preserve all byte bits. Full-byte targets
// require counting. A one-column source used only through lookups also
// requires counting when a key reaches 128 (SPEC.md 3.1.6, 3.2).
func sourceTables(sources []ymxs.Source, marks marks) ([]ymxr.Source, error) {
	var out []ymxr.Source
	for n, source := range sources {
		values := source.Table.Rows
		marker := marks.column[n]
		if marker == 0 && ymxs.SourceColumns(source) == 1 && marks.keyed[n] &&
			pastMarker(values) {
			marker = -1
		}
		counted := marker == -1
		// A player keeps the stride of the columns, align(R), in a word
		// (SPEC.md 3.1.3, section 8).
		if columns := ymxs.SourceColumns(source); columns > 1 &&
			len(values) > ymxr.MostWideRows {
			return nil, fmt.Errorf("the source %s has %d columns and %d rows, and such a"+
				" source is %d rows at most", source.Name, columns, len(values),
				ymxr.MostWideRows)
		}
		// The counted handler counts the rows in a word (SPEC.md section 8).
		if counted && len(values) > ymxr.MostCountedRows {
			return nil, fmt.Errorf("the source %s fills its byte and has %d rows, and such a"+
				" source is %d rows at most", source.Name, len(values),
				ymxr.MostCountedRows)
		}
		// A tick of a counted source on setR7 writes the row whole, so the
		// two port directions are in the source rather than in the
		// player (SPEC.md rule 2(f)).
		ports := 0
		if counted && marks.target[n] == ymxr.MixerTarget {
			ports = ymxr.Ports
		}
		at := marker
		if counted || at == unstarted {
			at = 0
		}
		columns := make([][]byte, ymxs.SourceColumns(source))
		for c := range columns {
			columns[c] = make([]byte, len(values))
		}
		for r, row := range values {
			for c := range columns {
				value := row[c]
				// Store setR7 key k as k + 192, preserving both port directions
				// (SPEC.md 6, rule 2(f)).
				if marks.mixer[n] && value > ymxr.MostMixerKey {
					return nil, fmt.Errorf("the source %s has the key %d in row %d on"+
						" setR7, and a key on setR7 is 0 to %d", source.Name, value, r,
						ymxr.MostMixerKey)
				}
				most := 0xFF
				if !counted && c == at {
					most = ymxr.Mark - 1
				}
				if value < 0 || value > most {
					said := "a column is one byte"
					if !counted && c == at {
						said = "bit 7 of the marker's column is the marker"
					}
					return nil, fmt.Errorf("the source %s has the value %d in row %d of"+
						" column %d, and %s", source.Name, value, r, c, said)
				}
				columns[c][r] = byte(value | ports)
			}
		}
		if !counted {
			columns[at][len(values)-1] |= byte(ymxr.Mark)
		}
		repeat := len(values)
		if to, repeats := source.Table.Repeat(); repeats {
			repeat = to
		}
		out = append(out, ymxr.Source{Kind: kind(source), Columns: columns,
			Repeat: repeat, Counted: counted})
	}
	return out, nil
}

// pastMarker is whether a row of a source of one column is 128 or more,
// where bit 7 of a marked source is the marker (3.2.1).
func pastMarker(values [][]int) bool {
	for _, row := range values {
		if row[0] >= ymxr.Mark {
			return true
		}
	}
	return false
}

// counted is the count column, which is the timer's data register
// (SPEC.md 1.9). Every value of that register is a count, 0 among them.
func counted(count, at int) (int, error) {
	if count < 0 || count > ymxs.MostCount {
		return 0, fmt.Errorf("row %d: a count of %d, and the count column reaches 0 to %d",
			at, count, ymxs.MostCount)
	}
	return count, nil
}

// marked is bit 4 of the control column, which marks the count column's 0
// as the value the MFP counts 256 for (SPEC.md 1.1, 1.9).
func marked(count int) int {
	if count == 0 {
		return ymxr.CountValue
	}
	return 0
}

func resets(timer, place bool) int {
	out := 0
	if timer {
		out |= ymxr.TimerReset
	}
	if place {
		out |= ymxr.PlaceReset
	}
	return out
}

// selectOf is the prescaler select the control register reads (SPEC.md
// 1.9). Every prescaler has one.
func selectOf(prescaler ymxs.Prescaler) int {
	by := ymxs.Divides(prescaler)
	for i := 1; i < len(ymxr.Prescaler); i++ {
		if ymxr.Prescaler[i] == by {
			return i
		}
	}
	panic(fmt.Sprintf("no select divides by %d", by))
}

// effectOf is the effect a timer runs (SPEC.md 2.3). Every timer runs one.
func effectOf(timer ymxs.Timer) int {
	for i, one := range timers {
		if one == timer {
			return i
		}
	}
	panic(fmt.Sprintf("no effect runs on Timer %s", timer))
}

// kind names what a source of this shape sounds, for a report: the format
// names no kind, and a tune's use of the shape settles it (SPEC.md 2.2).
func kind(source ymxs.Source) int {
	_, repeats := source.Table.Repeat()
	if !repeats {
		return ymxr.Drum
	}
	if len(source.Table.Rows) == 1 {
		return ymxr.Buzzer
	}
	return ymxr.SID
}
