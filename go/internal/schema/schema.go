// Package schema encodes a YMXS tune as YMXR columns (doc/ymxs.md). Every
// converter makes a YMXS tune first, and then uses this package. A row that
// writes a register sets its column. The columns of an effect are left unset
// where the player already keeps the value.
//
// The version of the tune follows from what it uses. Without transformations
// it is version 9. Version 10 adds a transformation of the last value of a
// target, version 11 the cut columns and the cut index, version 12 copy from
// frame, which is source S, after the tables (SPEC.md 3.1.7), version 13 the
// syncs, version 15 sync lengths above 1, version 16 the claim list and the
// bar, version 17 the pitch columns and the pitch block, and version 18 a cut
// on a pitch target (SPEC.md 3.3.5).
//
// A mapping has three values for each effect: the one the player keeps for
// the next start, the one the running source uses, and the one of a pending
// start. They can differ, because a deferred start changes the running
// mapping at a tick, between two frames (SPEC.md 6, rule 2(g)). The same is
// true of a cut (rule 2(i)).
//
// A start can leave a value to its timer: the target, the prescaler, the
// count or a part of the mapping (YMXS, SPEC.md 1.7). In a tune that repeats,
// that value can be another in the loop than in the first pass. If it is the
// same in both, the select, the count and the mapping are encoded as if the
// start sets them. If it is not, the column stays unset, and so does the
// target column of every start that leaves the target. At the end the columns
// are read back, over both passes, to check that the player then keeps the
// same value as YMXS.
package schema

import (
	"fmt"
	"maps"
	"math"
	"slices"
	"strconv"
	"strings"

	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// timers is the timer of each effect, 0 to 3 (SPEC.md 2.3).
var timers = [4]ymxs.Timer{ymxs.TimerA, ymxs.TimerD, ymxs.TimerB, ymxs.TimerC}

// Timer returns the timer of effect i (SPEC.md 2.3).
func Timer(i int) ymxs.Timer {
	return timers[i]
}

// Made is an encoded tune: the columns, with the tables of the
// transformations if there are any, the sources in the order in which they
// first start, and the frame rate (SPEC.md 3.1, 3.4). The warnings are about
// changes on a timer whose source can have ended, and about registers that the
// file leaves out (doc/tools.md 7.2).
type Made struct {
	Columns  ymxr.Columns
	Sources  *ymxr.Sources
	Rate     int
	Warnings []string
}

// Of encodes a tune. A row number in an error is a row of this tune.
func Of(tune ymxs.Tune) (Made, error) {
	frames := make([]int, len(ymxs.Rows(tune)))
	for i := range frames {
		frames[i] = i
	}
	return Padded(tune, frames)
}

// Padded encodes a tune that was padded for the packer. frames has, for each
// row, its number in the original tune, or -1 for a row that was added.
// Errors use the original numbers (SPEC.md 6.5).
//
// An error reports a tune that cannot be encoded: it has too many sources or
// transformations, a count that is not a byte, a transformation of another
// value than the last of the target, a target this version does not play, a
// source whose targets need different markers, a source that is shared with
// setR7, a value or a key that is out of range, a start that leaves a value to
// its timer where the player would keep another one, or a use of a pitch target
// that the player does not have.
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
	// The transformations that a part selects, in the order of the tune's
	// list (SPEC.md 3.4.1).
	claimed := map[ymxs.Timer]bool{}
	for _, timer := range ymxs.TimersOf(tune) {
		claimed[timer] = true
	}
	used := usedOf(rows, claimed)
	list := make([]ymxs.Transformation, len(used))
	for n, number := range used {
		list[n] = tune.Transformations[number-1]
	}
	// A source on a pitch target becomes one of the file, with new numbers for
	// its levels (SPEC.md 3.7).
	tune, pitch, err := pitched(tune, repeat, passes, frames)
	if err != nil {
		return Made{}, err
	}
	rows = ymxs.Rows(tune)
	// Sources are numbered in the order in which they first start. Copy from
	// frame is source S, after the tables (SPEC.md 3.1.5, 3.1.7).
	var begins map[[2]int]int
	if pitch != nil {
		begins = pitch.begins
	}
	started := startedOf(rows, begins)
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
	// Cuts are numbered in the order in which they are first used, by row and
	// then by timer, A to D. A start with the whole table of its source has
	// cut 0 (SPEC.md 3.5.1).
	cuts := cutsOf(tune, rows, claimed)
	if err := syncCuts(tune, rows, repeat, passes, frames); err != nil {
		return Made{}, err
	}
	if len(cuts) > ymxr.MostCuts {
		return Made{}, fmt.Errorf("the tune cuts through %d cuts, and a cut column numbers"+
			" %d", len(cuts), ymxr.MostCuts)
	}
	// The counted handler counts the rows of a cut in a word (SPEC.md section
	// 8).
	for _, cut := range cuts {
		if length := cut.Last - cut.First + 1; length > ymxr.MostCountedRows {
			return Made{}, fmt.Errorf("the tune cuts rows %d to %d, %d rows, and a cut is %d"+
				" rows at most", cut.First, cut.Last, length, ymxr.MostCountedRows)
		}
	}
	kept := keptOf(tune, rows, repeat, passes, used, claimed, cuts)
	// A remap on a timer that the tune does not use is left out. The limit on
	// transformations is therefore only for a tune in which a start or a
	// remap uses one (SPEC.md 6, rule 2(a)).
	if kept.transforms() && len(list) > ymxr.MostTransformations {
		return Made{}, fmt.Errorf("the tune maps through %d transformations, and a mapping"+
			" column numbers %d", len(list), ymxr.MostTransformations)
	}
	ticked := tickedOf(rows, passes)
	synced := syncedOf(rows, ticked)
	quiet := silent(tune, rows, passes, used)
	column := make([][]byte, ymxr.Whole)
	for c := range column {
		column[c] = make([]byte, size)
	}
	effects := 0
	for f := 0; f < size; f++ {
		// At the repeat the player keeps its values from the last row. From
		// the repeat row on, a value that can differ from the first pass must
		// be written again: the targets, the mappings of effects with a
		// transformation, and a rate that is another one at the end of the
		// tune (SPEC.md 6, rules 2(g), 4(e)).
		if f == repeat {
			kept.wrap()
		}
		kept.rate.row()
		out := make([]byte, ymxr.Whole)
		registers(rows[f], quiet, out)
		syncs(rows[f], out)
		read := ticked
		for v := range read {
			read[v] = read[v] || rows[f].Syncs[v]
		}
		if err := lengths(passes, f, read, out, frames[f]); err != nil {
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
		// A restore comes after the operation of its row (SPEC.md 4.1.1).
		for i, timer := range timers {
			if rows[f].Restores[timer] {
				kept.stop(i)
			}
		}
		for c := 0; c < ymxr.Whole; c++ {
			column[c][f] = out[c]
		}
	}
	if err := verify(column, repeat, kept.relies); err != nil {
		return Made{}, err
	}
	if pitch != nil {
		pitch.write(column, started)
	}
	// The claim list has the claims and restores of explicit timers. Their
	// effects count as used, also without a start (SPEC.md 3.3, 3.6).
	claims, err := claimsOf(rows, repeat)
	if err != nil {
		return Made{}, err
	}
	effects |= claims.Effects()
	// A tune only has the optional columns that it uses: four mapping columns
	// if a row selects a transformation, then four cut columns if a row
	// selects a cut 1 to 127, then twelve pitch columns if a row starts a source
	// on a pitch target, then three sync length columns if a sync length is
	// above 1 (SPEC.md 1.12.2, 1.14, 3.3.5).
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
	if pitch != nil {
		columns.Column = append(columns.Column,
			column[ymxr.PitchColumn:ymxr.PitchColumn+ymxr.PitchColumns]...)
		effects |= ymxr.Pitches
		if pitch.parted() {
			effects |= ymxr.PitchCuts
		}
		if columns.Pitch, err = pitch.block(started); err != nil {
			return Made{}, err
		}
		kept.warnings = append(kept.warnings, pitch.warnings()...)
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
	if pitch != nil {
		if err := pitch.verify(columns, built); err != nil {
			return Made{}, err
		}
	}
	return Made{Columns: columns, Sources: ymxr.Passed(built), Rate: tune.Rate,
		Warnings: kept.warnings}, nil
}

// claimsOf returns the claim list of the rows (doc/claims.md 4.1). repeat is
// the repeat row, or the number of rows for a tune that plays once. A claim
// at row 0 is done at init. A claim at a later row N is an entry at the end
// of call N - 1, so that the timer is ready before its row. A claim at the
// repeat row is also an entry at the end of the last call. A restore at row N
// is an entry at the end of call N.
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

// passes has the values that each timer keeps after each row, and the sync
// length of each voice, for the first pass and for the loop (YMXS, SPEC.md
// 1.6, 1.7). The loop begins at the repeat row, with the values from the end
// of the first pass. Before that row its values are those of the first pass.
// Two passes are enough: the loop ends with the same values as the first
// pass, so every later pass is like the loop.
type passes struct {
	first, loop          []map[ymxs.Timer]ymxs.Kept
	lengths, loopLengths [][3]int
}

// passesOf returns the passes of the rows. repeat is the repeat row, or the
// number of rows for a tune that plays once.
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

// steps returns the sync length of each voice after row. before has those
// after the row before it.
func steps(row ymxs.Row, before [3]int) [3]int {
	var out [3]int
	for v, voice := range ymxs.Voices {
		out[v] = ymxs.Steps(row, voice, before[v])
	}
	return out
}

// after returns the values that timer keeps after row f: those of the first
// pass, and also those of the loop if they differ.
func (p passes) after(f int, timer ymxs.Timer) []ymxs.Kept {
	once, again := p.first[f][timer], p.loop[f][timer]
	if keptEqual(once, again) {
		return []ymxs.Kept{once}
	}
	return []ymxs.Kept{once, again}
}

// afterOf returns one field of the values that timer keeps after row f: that
// of the first pass, and also that of the loop if it differs.
func afterOf[T comparable](p passes, f int, timer ymxs.Timer, field func(ymxs.Kept) T) []T {
	once, again := field(p.first[f][timer]), field(p.loop[f][timer])
	if once == again {
		return []T{once}
	}
	return []T{once, again}
}

// targets returns the targets of a start at row f on timer: that of the first
// pass, and also that of the loop if it differs. There is always one. A start
// on a timer without a target is an error of the structure, which the tools
// report before this (YMXS, SPEC.md 1.11).
func (p passes) targets(f int, timer ymxs.Timer) []ymxs.Target {
	return afterOf(p, f, timer, func(kept ymxs.Kept) ymxs.Target { return kept.Target })
}

// keptEqual reports whether a timer keeps the same values in a and b.
func keptEqual(a, b ymxs.Kept) bool {
	return a.Target == b.Target && pointedEqual(a.Prescaler, b.Prescaler) &&
		pointedEqual(a.Count, b.Count) && maps.Equal(a.Parts, b.Parts)
}

// pointedEqual reports whether both pointers are nil, or both point to the
// same value.
func pointedEqual[T comparable](a, b *T) bool {
	if a == nil || b == nil {
		return a == b
	}
	return *a == *b
}

// startedOf returns the numbers of the sources, from 1, in the order in which
// they first start: by row, and then by timer, A to D (SPEC.md 3.1.5). begins
// has the source that a change starts in the file, by row and effect
// (pitches).
func startedOf(rows []ymxs.Row, begins map[[2]int]int) []int {
	var out []int
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			source := begins[[2]int{f, effectOf(one.Timer)}]
			if start, ok := one.Operation.(ymxs.Start); ok {
				source = start.Source
			}
			if source != ymxs.Frame && !slices.Contains(out, source) {
				out = append(out, source)
			}
		}
	}
	return out
}

// usedOf returns the numbers of the transformations, from 1, that a start or
// a change on a timer of the tune selects, in the order of the tune's list.
func usedOf(rows []ymxs.Row, claimed map[ymxs.Timer]bool) []int {
	var out []int
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			for _, part := range ymxs.MappingOf(one.Operation) {
				if claimed[one.Timer] && part.Value != ymxs.Identity &&
					!slices.Contains(out, part.Value) {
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

// isSync reports whether target is a sync that this version plays, 25 to 27
// (SPEC.md 2.1).
func isSync(target ymxs.Target) bool {
	tone, ok := target.(ymxs.SetTone)
	return ok && tone.Sync
}

// The targets 28 to 30 set a voice and sync it (SPEC.md section 8).
const (
	firstVoiceSync = 28
	lastVoiceSync  = 30
)

// targets reports an error for a start on targets 28 to 30, in either pass.
// These are the voice targets of a sync, for a later version of the player
// (SPEC.md section 8).
func targets(rows []ymxs.Row, passes passes, frames []int) error {
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			if _, starts := one.Operation.(ymxs.Start); !starts {
				continue
			}
			for _, on := range passes.targets(f, one.Timer) {
				if number := ymxs.TargetNumber(on); number >= firstVoiceSync &&
					number <= lastVoiceSync {
					return fmt.Errorf("row %d: Timer %s starts on %s, and the player has no"+
						" routine for targets %d to %d", frames[f], one.Timer,
						ymxs.TargetName(on), firstVoiceSync, lastVoiceSync)
				}
			}
		}
	}
	return nil
}

// syncCuts reports an error for a sync target with a cut or a deferred start,
// which are for a later version (SPEC.md rule 2(k), section 8). These are a
// start with a cut that is not the whole table, a deferred start, and a change
// of the cut where the effect can run on a sync target. The rows of the loop
// are read twice, the second time with the effects that run at the end.
func syncCuts(tune ymxs.Tune, rows []ymxs.Row, repeat int, passes passes,
	frames []int) error {
	runs := map[ymxs.Timer][]ymxs.Target{}
	for n := range 2*len(rows) - repeat {
		f := n
		if f >= len(rows) {
			f += repeat - len(rows)
		}
		for _, one := range ymxs.Operations(rows[f]) {
			if _, stops := one.Operation.(ymxs.Stop); stops {
				delete(runs, one.Timer)
				continue
			}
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
						" to a later one (SPEC.md section 8)", frames[f], ymxs.TargetName(target))
				}
				if starts && start.Deferred {
					return fmt.Errorf("row %d: %s starts deferred, which this version leaves"+
						" to a later one (SPEC.md section 8)", frames[f], ymxs.TargetName(target))
				}
			}
			if starts && start.Deferred {
				// The effect before it runs until the switch, and the rows do
				// not show when that is.
				runs[one.Timer] = union(runs[one.Timer], on)
			} else if starts {
				runs[one.Timer] = on
			}
		}
		// A restore comes after the operations of its row, and ends the effect.
		for _, timer := range ymxs.Timers {
			if rows[f].Restores[timer] {
				delete(runs, timer)
			}
		}
	}
	return nil
}

// whole reports whether a start uses the whole table of its source: it does
// not have a cut, or its cut is rows 0 to R - 1 (YMXS, SPEC.md 3.7.1).
func whole(tune ymxs.Tune, start ymxs.Start) bool {
	return ymxs.StartCut(tune, start) ==
		ymxs.Cut{First: 0, Last: ymxs.SizeOf(tune, start.Source) - 1}
}

// anyOf reports whether one of the values is true.
func anyOf(values [3]bool) bool {
	return slices.Contains(values[:], true)
}

// syncedOf returns, for each voice, whether the tune syncs it: at a frame, or
// by a start on a sync target. Only for these voices is the sync length read
// (SPEC.md 1.12, 3.3.5).
func syncedOf(rows []ymxs.Row, ticked [3]bool) [3]bool {
	out := ticked
	for _, row := range rows {
		for v := range ymxs.Voices {
			out[v] = out[v] || row.Syncs[v]
		}
	}
	return out
}

// tickedOf returns the voices that a start on a sync target syncs. Its ticks
// can read the sync length of any row.
func tickedOf(rows []ymxs.Row, passes passes) [3]bool {
	var out [3]bool
	for f, row := range rows {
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

// selects reports whether a row sets one of the four columns from first on to
// 1 to 127, which is a transformation or a cut (SPEC.md 3.3.5).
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

// cutsOf returns the cuts of the tune, in the order in which they are first
// used: by row, and then by timer, A to D. They are those of the starts,
// except for the whole table of a source, and those of the changes on a timer
// that the tune uses. Two cuts with the same rows are one (SPEC.md 3.5.1).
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

// tables returns the tables of the transformations, in the order of their
// numbers. The entry for key k is at k (SPEC.md 3.4.1).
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

// none marks a timer without a pending deferred start. open marks a value
// that the rows do not determine: the player can keep one of several.
const (
	none = -2
	open = -1
)

// These describe a timer over all passes. An idle timer has not been
// started in any pass, or was stopped or restored since, or its source has
// ended (YMXS, SPEC.md 5.2, 6.2 c). A running one was started in every pass
// and not stopped or restored since, though a source that plays once can
// have ended if life.least is 0. A mixed one is idle in one pass and running
// in the other.
const (
	idle = iota
	running
	mixed
)

// forever is the time of a source that repeats.
const forever = math.MaxInt64

// rates is the rate of each effect, as far as the rows determine it (SPEC.md
// 6, rule 4(e)). The kept select and count are open after a deferred start,
// and where the loop can have another value.
type rates struct {
	selects, count [4]int

	// pendingSelect and pendingCount are the rate of the last deferred start,
	// which is written at the tick that makes the switch (SPEC.md 4.8). The
	// rows do not determine when that is, so the rate remains here until the
	// next start. It is none after a start that is not deferred, and open if
	// the passes differ.
	pendingSelect, pendingCount [4]int

	// counting reports whether the timer certainly counts: it was started
	// with a source that repeats, and not stopped or restored since.
	counting [4]bool

	// idle is idle, running or mixed.
	idle [4]int

	// life is how long the source of each effect can still play.
	life [4]life
}

// life is the time that the source of an effect can still play. A frame is
// ymxs.Clock units.
type life struct {
	// least and most are 0 after the source has ended, and forever for one
	// that repeats.
	least, most int64

	// rows has the rows of the running cut, or of the longer one while a
	// start can be pending.
	rows int64

	// at is the rate, and first the most time that the period that runs can
	// still have.
	at    pace
	first int64
}

// pace is the rate of a timer in all passes: the shortest and the longest
// period, the largest divisor, in the units of life, and the largest count.
type pace struct {
	low, high, divisor, count int64
}

// or returns the two rates together.
func (p pace) or(q pace) pace {
	if p.low == 0 || q.low > 0 && q.low < p.low {
		p.low = q.low
	}
	return pace{p.low, max(p.high, q.high), max(p.divisor, q.divisor), max(p.count, q.count)}
}

// row is the beginning of the next row. After the most time that it can play,
// a source has ended and its timer is idle (YMXS, SPEC.md 5.2).
func (r *rates) row() {
	for i := range r.life {
		l := &r.life[i]
		l.first = max(l.at.high, l.first-ymxs.Clock)
		if l.least != forever {
			l.least = max(0, l.least-ymxs.Clock)
		}
		if l.most != forever && l.most > 0 {
			l.most = max(0, l.most-ymxs.Clock)
			if l.most == 0 {
				r.counting[i] = false
				r.idle[i] = idle
			}
		}
	}
}

// goes returns the most time of the period that runs, after a row that sets
// the rate to p and does not reset the timer. A new prescaler applies to the
// rest of the period (YMXS, SPEC.md 3.3.5).
func (l *life) goes(p pace) int64 {
	steps := l.at.count
	if l.at.divisor > 0 {
		steps = max(steps, up(l.first, l.at.divisor))
	}
	return max(l.first, p.high, steps*p.divisor)
}

// plays sets the time after a start of size rows, before the call of start.
// Without a reset of the timer the period that runs goes on, and without one
// of the place the source can begin at any row.
func (l *life) plays(runs, pends, repeats, timer, place bool, size int64, p pace) {
	few := size
	if !place {
		few = 1
	}
	if pends {
		if l.least == forever {
			l.least = 0
		}
		l.least += few * p.low
		l.most = min(l.most, l.first+l.rows*l.at.high) + size*p.high + ymxs.Clock/16
		l.rows, l.at = max(l.rows, size), l.at.or(p)
	} else {
		first := p.high
		if !timer && runs {
			first = l.goes(p)
			few--
		}
		*l = life{few * p.low, first + (size-1)*p.high + ymxs.Clock/16, size, p, first}
	}
	if repeats {
		l.least, l.most = forever, forever
	}
}

// lasts sets the time after a change on a timer that runs. size is the number
// of rows of a new cut, or 0.
func (l *life) lasts(pends, timer, place bool, size int64, p pace) {
	first := p.high
	if !timer {
		first = l.goes(p)
	}
	if size > 0 && (!pends || size > l.rows) {
		l.rows = size
	}
	if l.least != l.most && (pends || l.most == forever) {
		// The rows do not determine which source plays.
		l.least = 0
	}
	if pends {
		if l.most != forever {
			l.most += max(first, l.first) + l.rows*p.high
		}
		l.at, l.first = l.at.or(p), max(first, l.first)
		return
	}
	if l.most != forever {
		few, many := l.rows, l.rows
		if !place && size > 0 {
			few = 1
		} else if !place {
			few = 1 + up(max(0, l.least-l.first), l.at.high)
			many = min(many, up(l.most, l.at.low))
		}
		if !timer {
			few--
		}
		if l.least > 0 {
			l.least = few * p.low
		}
		l.most = first + (many-1)*p.high + ymxs.Clock/16
	}
	l.at, l.first = p, first
}

// up returns value divided by by, rounded up.
func up(value, by int64) int64 {
	return (value + by - 1) / by
}

// start is a start on effect i, with the select now and the count rate, each
// open if the passes differ. pends reports whether the start can be pending
// after its row, which a deferred start on an idle timer cannot: it is done
// at once. Until the switch of a deferred start, the timer counts at the old
// rate. The select and the count are therefore open after it, so the next row
// that sets a rate writes both columns (SPEC.md 4.8).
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

// change is a change on effect i. On a timer that runs, it sets the select
// and the count. Each is open if a pending start can still write another
// value at its switch. On an idle timer YMXS keeps the values and the timer
// stays idle, so the rate columns are left unset (YMXS, SPEC.md 4.3).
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

// known returns the value of a change, or open if a pending start can still
// write another one.
func known(value, pending int) int {
	if pending == none || pending == value {
		return value
	}
	return open
}

// stop is a stop or a restore on effect i: the timer is idle after it.
func (r *rates) stop(i int) {
	r.counting[i] = false
	r.idle[i] = idle
	r.life[i].least, r.life[i].most = 0, 0
}

// wrap makes the rates those at the repeat row, for the first pass and the
// loop together. last has the rates after the last row. A value that is the
// same in both stays. One that differs becomes open, a timer that counts in
// only one of them does not certainly count, and one that is idle in only one
// of them is mixed. The rate of a deferred start is treated in the same way.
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
		one, other := r.life[i], last.life[i]
		r.life[i] = life{min(one.least, other.least), max(one.most, other.most),
			max(one.rows, other.rows), one.at.or(other.at), max(one.first, other.first)}
	}
}

// either returns the rate of a deferred start before the repeat row or after
// it, or open if both have one and they differ.
func either(one, other int) int {
	switch {
	case one == none || one == other:
		return other
	case other == none:
		return one
	}
	return open
}

// field is a column that a start leaves unset because its value differs
// between the first pass and the loop. The player then uses the value that it
// keeps, which verify checks.
type field int

const (
	targetField field = iota
	selectField
	countField
	mappingField
)

// rely is a start at row f on effect i that leaves the column of field unset.
// first and loop are the values that YMXS keeps there in the two passes. An
// error has the name of the value and the row at.
type rely struct {
	f, i        int
	timer       ymxs.Timer
	field       field
	first, loop int
	name        string
	at          int
}

// kept has the values that the player keeps for each effect, as far as the
// rows determine them. A column is only written if its value differs from the
// kept one. A value that the rows do not determine is open.
type kept struct {
	target [4]int

	// rate has the rates after the rows so far. last has those after the last
	// row of the first pass, for the repeat row (rule 4(e)).
	rate, last rates

	// mapping is the one that the next start uses, at first 0, the identity
	// (SPEC.md 1.10.3). running is the one that the ticks use now. It is open
	// if a deferred start can have changed it between two frames. pending is
	// that of a start that can be pending, none without one, and open after
	// the repeat.
	mapping, running, pending [4]int

	// maps marks the effects with a start or a remap through a
	// transformation. claimed marks those whose timer the tune uses, which is
	// a timer with a start (YMXS, SPEC.md 1.10).
	maps, claimed [4]bool

	// runs has the targets that the effect can run on: that of the last
	// start, and that of the start before it while a deferred start can be
	// pending. Before the first start it has those of the first one. From the
	// repeat row it includes ends. A change of the mapping depends on them.
	runs [4][]ymxs.Target

	// ends has the targets that the effect can run on after the last row, so
	// in the loop at the repeat row. It is empty after a stop.
	ends [4][]ymxs.Target

	// late marks the effects whose last start is a deferred one, which can be
	// pending, after the rows so far. endsLate marks those after the last row.
	late, endsLate [4]bool

	tune   ymxs.Tune
	passes passes

	// repeat is the repeat row, or the number of rows without one.
	repeat int

	// used has the numbers of the transformations that are used, mapping n at
	// n - 1 (SPEC.md 3.4.1). cuts is the cut index, cut n at n - 1 (SPEC.md
	// 3.5.1).
	used []int
	cuts []ymxs.Cut

	// cut, cutRunning and cutPending are the cut of the next start, that of
	// the ticks now, and that of a pending start, as for the mappings (rule
	// 2(i)).
	cut, cutRunning, cutPending [4]int

	// cutting marks the effects with a cut 1 to 127. At the repeat row their
	// three cuts become open.
	cutting [4]bool

	// relies has the columns that starts leave unset, for verify.
	relies []rely

	// warnings are the changes on a timer whose source can have ended.
	warnings []string
}

// keptOf returns the values before row 0, with the rates after the last row
// of the first pass.
func keptOf(tune ymxs.Tune, rows []ymxs.Row, repeat int, passes passes, used []int,
	claimed map[ymxs.Timer]bool, cuts []ymxs.Cut) *kept {
	out := &kept{tune: tune, repeat: repeat, passes: passes, used: used, cuts: cuts}
	for i := range out.target {
		out.target[i] = open
		out.pending[i] = none
		out.cutPending[i] = none
		out.rate.pendingSelect[i], out.rate.pendingCount[i] = none, none
		out.last.pendingSelect[i], out.last.pendingCount[i] = none, none
		out.claimed[i] = claimed[timers[i]]
	}
	for f, row := range rows {
		out.last.row()
		for _, one := range ymxs.Operations(row) {
			i := effectOf(one.Timer)
			out.times(&out.last, i, f, one.Timer, one.Operation)
			first := passes.first[f][one.Timer]
			switch o := one.Operation.(type) {
			case ymxs.Start:
				// The timer is idle in the first pass, but it can run in the
				// loop.
				out.last.start(i, o.Deferred, o.Deferred, selectOf(*first.Prescaler), *first.Count,
					ymxs.RepeatsOf(tune, o.Source))
				for _, after := range passes.after(f, one.Timer) {
					out.maps[i] = out.maps[i] || !ymxs.IsPitch(after.Target) &&
						!isIdentity(after.PartsOf(after.Target))
				}
				ons := passes.targets(f, one.Timer)
				if len(out.runs[i]) == 0 {
					out.runs[i] = ons
				}
				if o.Deferred {
					ons = union(out.ends[i], ons)
				}
				out.ends[i], out.endsLate[i] = ons, o.Deferred
			case ymxs.Change:
				out.last.change(i, o)
				if out.claimed[i] {
					out.maps[i] = out.maps[i] || !isIdentity(slices.Collect(maps.Values(o.Mapping)))
				}
			case ymxs.Stop:
				out.ended(i)
			}
			out.cutting[i] = out.cutting[i] || out.value(i, one.Operation) > 0
		}
		for i, timer := range timers {
			if row.Restores[timer] {
				out.ended(i)
			}
		}
	}
	return out
}

// ended is a stop or a restore on effect i in the walk to the last row.
func (k *kept) ended(i int) {
	k.last.stop(i)
	k.ends[i], k.endsLate[i] = nil, false
}

// stop is a stop or a restore on effect i. It cancels a pending start, but the
// next start still uses the kept mapping and cut (SPEC.md 6, rules 2(g),
// 2(i)).
func (k *kept) stop(i int) {
	k.rate.stop(i)
	k.late[i] = false
	k.pending[i] = none
	k.running[i] = k.mapping[i]
	k.cutPending[i] = none
	k.cutRunning[i] = k.cut[i]
}

// union returns the values of both lists, each once.
func union[T comparable](one, other []T) []T {
	out := slices.Clone(one)
	for _, value := range other {
		if !slices.Contains(out, value) {
			out = append(out, value)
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

// transforms reports whether a start or a remap uses a transformation, so
// that the tune needs version 10 (SPEC.md 3.3.5).
func (k *kept) transforms() bool {
	return slices.Contains(k.maps[:], true)
}

// wrap opens, at the repeat row, the values that can differ in the loop, so
// that the rows after it write them again. These are the targets, the three
// mappings of an effect with a transformation, and a rate that differs at the
// end of the tune. An effect with only the identity keeps mapping 0 (SPEC.md
// 6, rules 2(g), 4(e)). The loop comes from the last row, so an effect can also
// run on the targets of that row. Those of the first pass are left out if the
// timer is idle in it.
func (k *kept) wrap() {
	for i := range k.target {
		k.target[i] = open
	}
	for i := range k.runs {
		if len(k.ends[i]) > 0 {
			if k.rate.idle[i] == idle {
				k.runs[i] = k.ends[i]
			} else {
				k.runs[i] = union(k.runs[i], k.ends[i])
			}
		}
		k.late[i] = k.late[i] || k.endsLate[i]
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

// times follows how long the source of effect i can still play.
func (k *kept) times(r *rates, i, f int, timer ymxs.Timer, operation ymxs.Operation) {
	if _, stops := operation.(ymxs.Stop); stops {
		return
	}
	var p pace
	for _, one := range k.passes.after(f, timer) {
		if one.Prescaler != nil && one.Count != nil {
			divisor := int64(ymxs.Divides(*one.Prescaler)) * int64(k.tune.Rate)
			count := int64(ymxs.Ticks(*one.Count))
			p = p.or(pace{divisor * count, divisor * count, divisor, count})
		}
	}
	runs, l := r.idle[i] != idle, &r.life[i]
	switch o := operation.(type) {
	case ymxs.Start:
		l.plays(runs, o.Deferred && runs, ymxs.RepeatsOf(k.tune, o.Source), o.Change.TimerReset,
			o.Change.PlaceReset, int64(ymxs.CutSize(ymxs.StartCut(k.tune, o))), p)
	case ymxs.Change:
		if !runs || o.Prescaler == nil && o.Count == nil && o.Cut == nil && !o.TimerReset &&
			!o.PlaceReset {
			return
		}
		size := 0
		if o.Cut != nil {
			size = ymxs.CutSize(*o.Cut)
		}
		l.lasts(r.pendingSelect[i] != none, o.TimerReset, o.PlaceReset, int64(size), p)
	}
}

// value returns the number of the cut that a start or a change on effect i
// selects. It is 0 for a start with the whole table, and -1 for another
// operation or a timer that the tune does not use (rule 2(i)).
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

// encode writes one operation into the four columns of effect i and its
// mapping and cut columns. It returns the bits for the effects used. f is the
// row in the padded tune, and at the row in the original one, for errors.
// started has the source numbers in the order of their first start, and
// tables is their count.
func (k *kept) encode(out []byte, i int, timer ymxs.Timer, operation ymxs.Operation,
	f, at int, started []int, tables int) (int, error) {
	k.times(&k.rate, i, f, timer, operation)
	switch o := operation.(type) {
	case ymxs.Stop:
		// A stop is source 0, with the rate and mapping columns unset
		// (SPEC.md 6, rule 3(c)).
		out[ymxr.Effect+4*i+1] = 0x80
		k.stop(i)
		return 0, nil
	case ymxs.Change:
		// A change on a timer without a start in the whole tune leaves every
		// column unset (SPEC.md 6, rule 2(a)).
		if k.claimed[i] {
			if err := k.remap(out, i, timer, o, f, at); err != nil {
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

// remap writes the mapping column of a change, with the source column unset.
// The mapping is the part for the last register of the target that the effect
// runs on. It is compared with the running mapping and not with the kept one,
// since a deferred start can have changed the running one (SPEC.md 6, rule
// 2(g)). It is an error if the part for another register is not the identity.
//
// The effect can run on two targets that need different numbers. The column is
// then unset if the timer is idle, since the next start writes its mapping, or
// if the change leaves the part of each target as it was. Otherwise it is an
// error. While a deferred start can be pending, a part for one of the targets
// needs the same part for the others.
func (k *kept) remap(out []byte, i int, timer ymxs.Timer, change ymxs.Change, f, at int) error {
	if len(change.Mapping) == 0 {
		return nil
	}
	var numbers []int
	var left []ymxs.Target
	// A pitch target does not use the mapping (SPEC.md 1.10.1).
	ons := slices.DeleteFunc(slices.Clone(k.runs[i]), ymxs.IsPitch)
	for _, on := range ons {
		if isSync(on) && k.rate.idle[i] == idle {
			continue // after a stop, the next start writes its mapping
		}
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
			left = append(left, on)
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
	if !k.late[i] {
		// A target without a part in the change has the number of the part
		// that applies to it already.
		for _, on := range left {
			for _, one := range k.passes.after(f, timer) {
				if one.Target != on {
					continue
				}
				number, err := k.mapped(one, on, at)
				if err != nil {
					return err
				}
				if !slices.Contains(numbers, number) {
					numbers = append(numbers, number)
				}
			}
		}
		differ := len(numbers) > 1
		if differ && k.rate.idle[i] == idle ||
			(differ || k.rate.idle[i] == mixed) && k.steady(f, i, timer) {
			return nil
		}
	}
	if len(numbers) > 1 || k.late[i] && len(left) > 0 {
		return fmt.Errorf("row %d: Timer %s changes the parts of an effect on %s to other"+
			" parts for their last values, and a mapping column is one number a row", at,
			timer, names(ons))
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

// steady reports whether the change at row f leaves the part for the last
// register of the running target as it was, in the first pass and in the loop.
// In the loop the row before the repeat row is the last row.
func (k *kept) steady(f, i int, timer ymxs.Timer) bool {
	first, loop := k.passes.first, k.passes.loop
	if f > 0 && !k.same(i, first[f-1][timer], first[f][timer]) {
		return false
	}
	if f == k.repeat {
		return k.same(i, first[len(first)-1][timer], loop[f][timer])
	}
	return f == 0 || k.same(i, loop[f-1][timer], loop[f][timer])
}

// same reports whether the part for the last register of the target after a
// row is the same as before it.
func (k *kept) same(i int, before, after ymxs.Kept) bool {
	if !slices.Contains(k.runs[i], after.Target) {
		return true
	}
	was, is := before.PartsOf(after.Target), after.PartsOf(after.Target)
	return was[len(was)-1] == is[len(is)-1]
}

// recut writes the cut column of a change, if its cut differs from the
// running one (rule 2(i)).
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

// retune writes the rate columns of a change. On an idle timer it leaves both
// unset (rule 4), because a select would start the timer (SPEC.md 4.3 step
// 5). The next start then writes both. On a timer that runs, the count column
// is written if the count differs from the kept one. The control column is
// written for a reset, for a new select and for a count of 0. It always has a
// select: that of the change, or otherwise the one at which the effect
// counts.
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
		// In the count column 0 means that the row does not set it. The MFP
		// however counts 256 for a count of 0, so bit 4 of the control column
		// marks that count (SPEC.md 1.9). The row must then set the control
		// column, also if the select is the same.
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
			if k.rate.life[i].least == 0 {
				k.warnings = append(k.warnings, fmt.Sprintf("row %d: Timer %s changes the rate"+
					" of a source that can have ended before this row, and a select written to"+
					" an idle timer starts it", at, timer))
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

// start writes the columns of a start: cut, mapping, target, source and rate,
// with the values that the timer keeps after the row (YMXS, SPEC.md 1.7). The
// target column is written if the start sets a target that differs from the
// kept one. If the start leaves the target, the column stays unset, since the
// player then keeps the same target as YMXS. The select, the count and the
// mapping are written as if the start sets them, unless the first pass and
// the loop differ. Then they stay unset.
func (k *kept) start(out []byte, i int, timer ymxs.Timer, start ymxs.Start, f, at int,
	started []int, tables int) (int, error) {
	t := ymxr.Effect + 4*i
	ons := k.passes.targets(f, timer)
	// The cut column is written if the cut differs from the kept one. A
	// deferred start captures the cut at this row (rule 2(i)).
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
	// With an unset mapping column the start uses the kept mapping. A
	// deferred start captures it at this row, and installs it at the switch
	// (SPEC.md 1.10.3).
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
	// Copy from frame is source S, after the tables (SPEC.md 3.1.7).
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
	// If the timer already counts at this rate, the start does not need to
	// set a rate column. The ticks go on at the same rate and read the new
	// source (SPEC.md 4). That is only certain if the running source repeats:
	// one that plays once stops the timer at its marker, and the rows do not
	// show when (SPEC.md section 5). A deferred start always sets the control
	// column, for its bit 3 (SPEC.md 1.9).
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
	k.late[i] = deferred
	if deferred {
		// The ticks go on with the old mapping until the switch, and the rows
		// do not show when that is.
		if k.running[i] != m {
			k.running[i] = open
		}
		k.pending[i] = m
		k.runs[i] = union(k.runs[i], ons)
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

// mapped returns the mapping number of target: 0 for the identity, or the
// number of the transformation for its last value. That is the volume for a
// voice and for noise, the shape for the buzzer, the coarse nibble for a
// tone, and the high byte for the envelope. The parts for its other registers
// must be the identity (SPEC.md 1.10.1), and otherwise there is an error for
// row at. A pitch target does not use the mapping, and always has the identity
// (SPEC.md 3.7).
func (k *kept) mapped(kept ymxs.Kept, target ymxs.Target, at int) (int, error) {
	if ymxs.IsPitch(target) {
		return 0, nil
	}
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

// number returns the mapping number of one part: 0 for the identity, or the
// number of its transformation among those that are used. A transformation on
// a sync target is for a later version (SPEC.md section 8).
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

// names returns the names of the targets, joined with "or".
func names(targets []ymxs.Target) string {
	var out []string
	for _, one := range targets {
		out = append(out, ymxs.TargetName(one))
	}
	return strings.Join(out, " or ")
}

// verify reads the columns as a player does, in the first pass and in the
// loop. For each column that a start leaves unset, it checks that the player
// then keeps the same target, select, count or mapping as YMXS (SPEC.md 4.3).
// A rate can only be relied on if a deferred start cannot have written the
// timer after the last row that did (SPEC.md 4.8). The error is that of the
// first start with another value.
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

// shown returns a value of a field as an error prints it.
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

// reader has the values that a player keeps for each effect while it reads
// the columns, row by row (SPEC.md 4.3).
type reader struct {
	target, selects, count, mapping [4]int

	// pending reports whether a deferred start can be pending.
	pending [4]bool

	// selectStale and countStale report whether a deferred start can have
	// written another select or count to the timer, at a tick, since a row
	// wrote it (SPEC.md 4.8).
	selectStale, countStale [4]bool
}

// at returns the value of field that a start on effect i uses if row f leaves
// its column unset, or open if the timer can have another one.
func (r *reader) at(column [][]byte, f, i int, field field) int {
	control := int(column[ymxr.Effect+4*i+2][f])
	// Bit 6 of the control column writes the kept count to the timer. Without
	// it the timer goes on with the count that it has.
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

// row reads row f.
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

// noiseOff has the bits of R7 that turn the noise of a voice off, and
// envelopeOn the bit of R8 to R10 that uses the envelope as the volume.
const (
	noiseOff   = 0x38
	envelopeOn = 0x10
)

// silent returns the registers through which the tune is never heard: R6 if
// the noise of every voice is off, and R11 to R13 if no voice uses the
// envelope. The first frame of a dump sets them in every case. Their columns
// stay unset, so that they are constant, and a player does not unpack them.
//
// The chip keeps R7 to R10 from before the tune, so row 0 must set them, or
// start an effect on them. An effect that writes R6 or R7 counts as noise,
// and one that writes R11 to R13 as the envelope. A transformation counts as
// the envelope if one of its entries has the bit that a volume needs for it.
func silent(tune ymxs.Tune, rows []ymxs.Row, passes passes, used []int) [14]bool {
	noise, envelope := false, false
	for _, number := range used {
		for _, entry := range tune.Transformations[number-1].Entries {
			envelope = envelope || entry&envelopeOn != 0
		}
	}
	var first [14]bool // what row 0 sets, or starts an effect on
	volumes := map[int]bool{}
	for f, row := range rows {
		for _, one := range ymxs.Registered(row) {
			n := ymxs.Number(one.Register)
			first[n] = first[n] || f == 0
			noise = noise || n == 7 && one.Value&noiseOff != noiseOff
			envelope = envelope || n >= 8 && n <= 10 && one.Value&envelopeOn != 0
		}
		for _, one := range ymxs.Operations(row) {
			start, is := one.Operation.(ymxs.Start)
			if !is {
				continue
			}
			for _, target := range passes.targets(f, one.Timer) {
				for _, register := range ymxs.TargetRegisters(target) {
					n := ymxs.Number(register)
					first[n] = first[n] || f == 0
					noise = noise || n == 6 || n == 7
					envelope = envelope || n >= 11
					if n >= 8 && n <= 10 && start.Source != ymxs.Frame {
						volumes[start.Source] = true
					}
				}
			}
		}
	}
	// the volume is the last value of every target that has one
	for number := range volumes {
		for _, values := range tune.Sources[number-1].Table.Rows {
			envelope = envelope || values[len(values)-1]&envelopeOn != 0
		}
	}
	var out [14]bool
	out[6] = !noise && first[7]
	for n := 11; n <= 13; n++ {
		out[n] = !envelope && first[8] && first[9] && first[10]
	}
	return out
}

// registers writes the registers that the row sets into their columns, with
// the bit that marks the column as set. For a register that needs all eight
// bits, that bit is in another column (SPEC.md 1.1). The registers in quiet
// stay unset.
func registers(row ymxs.Row, quiet [14]bool, out []byte) {
	for _, one := range ymxs.Registered(row) {
		c := ymxs.Number(one.Register)
		if quiet[c] {
			continue
		}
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

// syncs writes bit 5 of the coarse column for each voice that the row syncs
// (SPEC.md 1.2.2, 1.12). The row does not need to set that register.
func syncs(row ymxs.Row, out []byte) {
	for v, voice := range ymxs.Voices {
		if row.Syncs[v] {
			out[ymxs.Number(ymxs.Coarse(voice))] |= ymxr.Sync
		}
	}
}

// lengths writes the sync length of each voice, less 1, into the last three
// of 53 columns (SPEC.md 1.12.2). It is the length that the row sets, or
// otherwise the one that the voice keeps (YMXS, SPEC.md 1.6). A row has one
// length for both passes. If the first pass and the loop differ, that is an
// error for a voice in read, whose length this row or a tick reads. For
// another voice the length of the first pass is written.
func lengths(passes passes, f int, read [3]bool, out []byte, at int) error {
	for v, voice := range ymxs.Voices {
		length := passes.lengths[f][v]
		loop := passes.loopLengths[f][v]
		if length != loop && read[v] {
			return fmt.Errorf("row %d: voice %s has a sync length of %d in the first pass and"+
				" of %d in the loop, and a row has one sync length column a voice", at, voice,
				length, loop)
		}
		out[ymxr.LengthColumn+v] = byte(length - 1)
	}
	return nil
}

// lengthy reports whether a sync length is above 1, so that one of its
// columns is not 0 (SPEC.md 1.12.2, 3.3.5).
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

// unstarted marks a source that is never started, so that its marker column
// does not follow from a target.
const unstarted = -1 << 30

// marks has, for each source, the column of its marker, or -1 for a target
// that fills its byte, the number of its target, whether every start of it
// uses a transformation, and whether one on setR7 does. The last two select
// the counted form for high keys, and the bits for the ports of the mixer
// (SPEC.md 3.1.6; rule 2(f)).
type marks struct {
	column, target []int
	keyed, mixer   []bool
}

// markers returns the marks of the sources, which follow from the targets of
// their starts in both passes (SPEC.md 2.1, 3.2.1). sources has the sources
// in the order of their first start, and started their numbers in the tune.
//
// It is an error if two targets of a source of two or three columns need the
// marker in different columns (rule 2(d)), or if a source is used on setR7 and
// on another target (rule 2(f)).
func markers(rows []ymxs.Row, passes passes, started []int,
	sources []ymxs.Source) (marks, error) {
	out := marks{column: make([]int, len(sources)), target: make([]int, len(sources)),
		keyed: make([]bool, len(sources)), mixer: make([]bool, len(sources))}
	identity := make([]bool, len(sources))
	// last has the target of the last start of each source, for the error of
	// rule 2(f).
	last := make([]ymxs.Target, len(sources))
	// A source that is never started has its marker in column 0, as in all
	// earlier versions.
	for i := range out.column {
		out.column[i] = unstarted
		out.target[i] = unstarted
	}
	for f, row := range rows {
		for _, one := range ymxs.Operations(row) {
			start, is := one.Operation.(ymxs.Start)
			// Copy from frame does not have a table. Its marker is in the
			// player (SPEC.md 3.1.7).
			if !is || start.Source == ymxs.Frame {
				continue
			}
			n := slices.Index(started, start.Source)
			name := sources[n].Name
			for _, kept := range passes.after(f, one.Timer) {
				on := kept.Target
				number := ymxs.TargetNumber(on)
				through := !ymxs.IsPitch(on) && !isIdentity(kept.PartsOf(on))
				identity[n] = identity[n] || !through
				out.mixer[n] = out.mixer[n] || through && number == ymxr.MixerTarget
				// -1 is a target whose register needs all eight bits. Its
				// rows do not have room for a marker, so the player counts
				// them (SPEC.md 3.1). A source on a pitch target has one column
				// (SPEC.md 3.7).
				at := 0
				if !ymxs.IsPitch(on) {
					at = ymxr.Marker[number]
				}
				// The marker of a source of one column is in column 0 for
				// every other target. If one target needs eight bits, the rows
				// are counted for all of them (SPEC.md 3.1.6).
				if out.column[n] != unstarted && out.column[n] != at &&
					ymxs.SourceColumns(sources[n]) > 1 {
					return marks{}, fmt.Errorf("the source %s runs on targets that mark"+
						" column %d and column %d, and a source has one marker column"+
						" (SPEC.md rule 2(d))", name, out.column[n], at)
				}
				// On setR7 every row of the source has the direction bits of
				// the two ports. A tick on another target would write them to
				// its register too (rule 2(f)).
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
				if out.column[n] != -1 {
					out.column[n] = at
				}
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

// sourceTables encodes the sources as DTX1 tables, with a column of bytes for
// each value of the target. In a marked source, bit 7 of the marker column is
// only set in the last row. In a counted source every bit belongs to the
// value. A target that needs all eight bits must have a counted source. So
// must a source of one column that is only used through transformations, if
// one of its keys is 128 or more (SPEC.md 3.1.6, 3.2).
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
		// A player stores the stride of the columns, align(R), in a word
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
		// A tick of a counted source writes the whole byte. On setR7 the
		// direction bits of the two ports must therefore be in the source
		// (SPEC.md rule 2(f)).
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
				// On setR7 key k is stored as k + 192, which has the
				// direction bits of both ports (SPEC.md 6, rule 2(f)).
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

// pastMarker reports whether a source of one column has a value of 128 or
// more, for which bit 7 cannot be the marker (SPEC.md 3.2.1).
func pastMarker(values [][]int) bool {
	for _, row := range values {
		if row[0] >= ymxr.Mark {
			return true
		}
	}
	return false
}

// counted returns the value for the count column, which is the data register
// of the timer (SPEC.md 1.9). All 256 values are valid, also 0.
func counted(count, at int) (int, error) {
	if count < 0 || count > ymxs.MostCount {
		return 0, fmt.Errorf("row %d: a count of %d, and the count column reaches 0 to %d",
			at, count, ymxs.MostCount)
	}
	return count, nil
}

// marked returns bit 4 of the control column for a count of 0, which the MFP
// counts as 256 (SPEC.md 1.1, 1.9).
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

// selectOf returns the value of the control register for a prescaler (SPEC.md
// 1.9).
func selectOf(prescaler ymxs.Prescaler) int {
	by := ymxs.Divides(prescaler)
	for i := 1; i < len(ymxr.Prescaler); i++ {
		if ymxr.Prescaler[i] == by {
			return i
		}
	}
	panic(fmt.Sprintf("no select divides by %d", by))
}

// effectOf returns the effect of a timer (SPEC.md 2.3).
func effectOf(timer ymxs.Timer) int {
	for i, one := range timers {
		if one == timer {
			return i
		}
	}
	panic(fmt.Sprintf("no effect runs on Timer %s", timer))
}

// kind returns the kind of a source for a report, by its shape. The format
// itself does not have kinds: the use of a source determines what it is
// (SPEC.md 2.2).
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
