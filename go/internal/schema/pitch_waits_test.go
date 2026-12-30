package schema_test

import (
	"fmt"
	"testing"

	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests are about a deferred start on a pitch target, or after a source on
// one (SPEC.md 4.8). The source before it has 4 rows, at divisor 200 and count
// 122. That is a little less than half a frame a row, so a start waits for up to
// 2.5 frames.

// slow returns a start on this target at that rate, with this note and detune
// and both resets.
func slow(source int, target ymxs.Target, note, detune int) ymxs.Start {
	out, by200, count := tuned(source, target, note, detune), prescaler(200), 122
	out.Change.Prescaler, out.Change.Count = &by200, &count
	return out
}

// deferred returns the start as a deferred one.
func deferred(start ymxs.Start) ymxs.Start {
	start.Deferred = true
	return start
}

// keeping returns the start without the reset of the place.
func keeping(start ymxs.Start) ymxs.Start {
	start.Change.PlaceReset = false
	return start
}

// under returns the start with this cut.
func under(start ymxs.Start, first, last int) ymxs.Start {
	start.Change.Cut = &ymxs.Cut{First: first, Last: last}
	return start
}

// onRows returns waved with one operation of Timer A in each row, or none for
// nil. The repeat row is the first one.
func onRows(operations ...ymxs.Operation) ymxs.Tune {
	var rows []ymxs.Row
	for _, one := range operations {
		if one == nil {
			rows = append(rows, ymxs.Row{})
		} else {
			rows = append(rows, alone(ymxs.TimerA, one))
		}
	}
	return waved(0, rows...)
}

// once returns the tune without its repeat.
func once(tune ymxs.Tune) ymxs.Tune {
	tune.Table = ymxs.Once(ymxs.Rows(tune))
	return tune
}

// errorOf returns the error of the converter for a tune, or an empty text.
func errorOf(tune ymxs.Tune) string {
	if _, err := schema.Of(tune); err != nil {
		return err.Error()
	}
	return ""
}

// A deferred start on a pitch target sets the note columns as another start
// does. Bit 15 is for the source that it starts, and bits 15 and 14 are for the
// one before it. The file is version 18.
func TestADeferredStartOnAPitchTargetIsInTheFile(t *testing.T) {
	volume := slow(2, ymxs.Setting(ymxs.R8), 1000, 1)
	tune := onRows(slow(1, toneA, 1000, 1), deferred(slow(1, toneB, 1100, 2)), nil, nil)
	made := madeOf(t, tune)
	column := made.Columns.Column
	expect(t, "the source column", column[ymxr.Effect+1], []byte{0x81, 0x82, 0, 0})
	expect(t, "the control column", column[ymxr.Effect+2], []byte{0xE7, 0xEF, 0, 0})
	expectCells(t, made, 0, 0, 0, 1000, true)
	expectCells(t, made, 0, 1, 0, 1100, true)
	expectUnset(t, made, 0, 2)
	read, err := ymxr.Read(file(t, made))
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the version", read.Version, ymxr.VersionPitchCut)
	expectSame(t, "the block of the file", read.Pitch, made.Columns.Pitch)
	expectSame(t, "the cuts of the tune", made.Columns.Effects&ymxr.Cuts, 0)
	pair := func(source, target int, cuts, waits bool) ymxr.PitchPair {
		return ymxr.PitchPair{Source: source, Target: target, Levels: 3, List: source - 1,
			Cuts: cuts, Waits: waits}
	}
	again := pair(1, 31, true, true)
	again.Again = true
	for _, one := range []struct {
		name  string
		tune  ymxs.Tune
		pairs []ymxr.PitchPair
	}{
		// The start of row 0 comes after this one in the loop, at once.
		{"two pitch sources", tune, []ymxr.PitchPair{pair(1, 31, true, true),
			pair(2, 32, true, false)}},
		{"a volume before it", onRows(volume, deferred(slow(1, toneA, 1000, 1))),
			[]ymxr.PitchPair{{Source: 2, Target: 31, Levels: 3, Cuts: true}}},
		{"a volume after it", onRows(slow(1, toneA, 1000, 1), deferred(volume)),
			[]ymxr.PitchPair{{Source: 1, Target: 31, Levels: 3, Cuts: true, Waits: true}}},
		{"an idle timer before it", onRows(deferred(slow(1, toneA, 1000, 1)), ymxs.Stop{}),
			[]ymxr.PitchPair{{Source: 1, Target: 31, Levels: 3, Cuts: true}}},
		{"the same source again", onRows(slow(1, toneA, 1000, 1),
			deferred(slow(1, toneA, 1100, 1))),
			[]ymxr.PitchPair{again}},
		// The source of row 0 can still run at row 2.
		{"the first source again while the second one waits", onRows(slow(1, toneA, 1000, 1),
			deferred(slow(1, toneB, 1100, 2)), deferred(slow(1, toneA, 1000, 1))),
			[]ymxr.PitchPair{again, pair(2, 32, true, true)}},
	} {
		expectSame(t, one.name, madeOf(t, one.tune).Columns.Pitch.Pairs, one.pairs)
	}
}

// No row can change the note, the detune or the cut from the row of a deferred
// start on, as long as it can wait. A change to the values that all sources have
// already is left out. The rate, the resets, a stop and another start are as for
// other sources.
func TestAChangeWhileADeferredStartWaits(t *testing.T) {
	first, second := slow(1, toneA, 1000, 1), deferred(slow(1, toneA, 1100, 2))
	volume := slow(2, ymxs.Setting(ymxs.R8), 1000, 1)
	recut := ymxs.Recut(ymxs.Cut{First: 0, Last: 1})
	// The kept rate is that of the start that waits, so a change sets all of it.
	reset, place, faster := first.Change, first.Change, first.Change
	quick := 60
	reset.Note, reset.Detune, reset.PlaceReset = nil, nil, false
	place.Note, place.Detune, place.TimerReset = nil, nil, false
	faster.Note, faster.Detune, faster.TimerReset, faster.PlaceReset = nil, nil, false, false
	faster.Count = &quick
	const rest = " can still wait, and a row changes the note, the detune, a part or the cut of" +
		" a source on a pitch target before such a start or after its switch"
	for _, one := range []struct {
		line string
		tune ymxs.Tune
	}{
		{"row 2: Timer A changes the note while the start of row 1",
			onRows(first, second, noted(900), nil)},
		{"row 3: Timer A changes the note while the start of row 1",
			onRows(first, second, nil, noted(900))},
		{"", onRows(first, second, nil, nil, noted(900))},
		{"row 2: Timer A changes the detune while the start of row 1",
			onRows(first, second, detuned(3), nil)},
		{"row 2: Timer A changes the cut while the start of row 1",
			onRows(first, second, recut, nil)},
		{"", onRows(first, second, nil, nil, recut)},
		// the note of one of the two sources alone
		{"row 2: Timer A changes the note while the start of row 1",
			onRows(first, second, noted(1000), nil)},
		{"row 2: Timer A changes the note while the start of row 1",
			onRows(first, second, noted(1100), nil)},
		// one of the two sources is on a volume
		{"row 2: Timer A changes the note while the start of row 1",
			onRows(volume, second, noted(900), nil)},
		{"row 2: Timer A changes the note while the start of row 1",
			onRows(first, deferred(volume), noted(900), nil)},
		{"row 2: Timer A changes the cut while the start of row 1",
			onRows(volume, second, recut, nil)},
		// a reset of the timer adds a tick, and one of the place starts the rows again
		{"", onRows(first, second, reset, nil, noted(900))},
		{"row 4: Timer A changes the note while the start of row 1",
			onRows(first, second, reset, reset, noted(900))},
		{"row 5: Timer A changes the note while the start of row 1",
			onRows(first, second, nil, place, nil, noted(900))},
		{"", onRows(first, second, nil, place, nil, nil, noted(900))},
		// the ticks that are left are faster
		{"", onRows(first, second, faster, noted(900))},
		// the end of the wait
		{"", onRows(first, second, ymxs.Stop{}, noted(900))},
		{"", onRows(first, second, first, noted(900))},
		// a second deferred start, which can come after the switch to the first
		{"row 4: Timer A changes the note while the start of row 2",
			onRows(first, second, deferred(slow(1, toneA, 1200, 1)), nil, noted(900))},
		{"", onRows(first, second, deferred(slow(1, toneA, 1200, 1)), nil, nil, noted(900))},
	} {
		if one.line != "" {
			one.line += rest
		}
		expectSame(t, "the error", errorOf(one.tune), one.line)
	}
	// in the loop alone
	tune := onRows(first, noted(900), nil, second)
	tune.Table = ymxs.Repeating(ymxs.Rows(tune), 1)
	expectSame(t, "the error", errorOf(tune),
		"row 1: Timer A changes the note while the start of row 3"+rest)
	// The two sources have the same note, detune and cut.
	made := madeOf(t, onRows(first, deferred(slow(1, toneA, 1000, 1)), noted(1000),
		ymxs.Recut(ymxs.Whole(wave))))
	expectUnset(t, made, 0, 2)
	expectUnset(t, made, 0, 3)
	expectSame(t, "the cuts of the tune", made.Columns.Effects&ymxr.Cuts, 0)
}

// The mapping of a change is for the source that is not on a pitch target. A
// start on such a target does not use it.
func TestAMappingWhileADeferredStartWaits(t *testing.T) {
	first, second := slow(1, toneA, 1000, 1), deferred(slow(1, toneA, 1100, 2))
	volume := slow(2, ymxs.Setting(ymxs.R8), 1000, 1)
	parts := ymxs.Remap(map[ymxs.Register]int{ymxs.R1: 1, ymxs.R8: 1})
	expect(t, "a volume before it",
		mapping(madeOf(t, once(onRows(volume, second, parts))), 0), []byte{0, 0, 0x81})
	expect(t, "a volume after it",
		mapping(madeOf(t, once(onRows(first, deferred(volume), parts))), 0), []byte{0, 0, 0x81})
	expectSame(t, "two pitch sources",
		madeOf(t, once(onRows(first, second, parts))).Columns.Effects&ymxr.Maps, 0)
	// In the first pass the volume can still run in row 2, and not in the loop.
	tune := onRows(volume, second, parts, nil, nil)
	tune.Table = ymxs.Repeating(ymxs.Rows(tune), 2)
	expectSame(t, "the error", errorOf(tune), "row 2: Timer A changes the mapping of an effect"+
		" that is on a pitch target in one pass alone, and a row of the file does so in both or"+
		" in neither")
}

// A deferred start without placeReset begins at the row after the last one of
// the source before it, on each target. A source of one row has two in the file.
// If the start then begins at another row, it resets the place, and is an error
// if it does not begin at the first row of its cut in the tune.
func TestThePlaceOfADeferredStart(t *testing.T) {
	one, two, start := levels("one", 1), levels("two", 0, 2), slow(1, toneA, 1000, 1)
	other := func(source int, target ymxs.Target) ymxs.Start {
		return deferred(keeping(slow(source, target, 1000, 1)))
	}
	r8 := ymxs.Setting(ymxs.R8)
	volume := slow(2, r8, 1000, 1)
	hit := slow(5, r8, 1000, 1)
	tune := func(rows ...ymxs.Operation) ymxs.Tune {
		out := onRows(append(rows, nil, ymxs.Stop{})...)
		out.Sources = []ymxs.Source{wave, twelve, one, two, ymxs.OnceSource("hit", []int{0, 1}),
			levels("three", 3, 2, 1)}
		return out
	}
	const place = "row 1: Timer A starts on "
	for _, test := range []struct {
		name  string
		tune  ymxs.Tune
		reset int
		line  string
	}{
		{"two pitch sources", tune(start, other(4, toneA)), 0, ""},
		{"a volume before it", tune(volume, other(1, toneA)), 0, ""},
		{"a volume after it", tune(start, other(2, r8)), 0, ""},
		{"a volume that plays once", tune(hit, other(1, toneA)), 0, place + "pitchToneA without" +
			" placeReset after a source on setR8, and a start between a pitch target and another" +
			" one needs placeReset"},
		{"one row before two", tune(slow(3, toneA, 1000, 1), other(4, toneA)), 0, place +
			"pitchToneA without placeReset after the source one of one row, and a source of one" +
			" row has two in the file"},
		{"one row before a volume", tune(slow(3, toneA, 1000, 1), other(2, r8)), 0, place +
			"setR8 without placeReset after the source one of one row, and a source of one row" +
			" has two in the file"},
		{"one row before the first row of a cut", tune(slow(3, toneA, 1000, 1),
			under(other(1, toneA), 3, 3)), 0, ""},
		{"one row before one row", tune(slow(3, toneA, 1000, 1), other(3, toneA)), 0, ""},
		{"one row before rows 1 to 3", tune(slow(3, toneA, 1000, 1),
			under(other(1, toneA), 1, 3)), ymxr.PlaceReset, ""},
		{"one row before rows 1 and 2 of a volume", tune(slow(3, toneA, 1000, 1),
			under(other(6, r8), 1, 2)), ymxr.PlaceReset, ""},
	} {
		if test.line != "" {
			expectSame(t, test.name, errorOf(test.tune), test.line)
			continue
		}
		column := madeOf(t, test.tune).Columns.Column
		expectSame(t, test.name, int(cell(column, 2, 1))&ymxr.PlaceReset, test.reset)
	}
}

// A stop, a restore and another start each end the wait of a deferred start. If
// one of them comes while that start can still wait, it is not known which source
// ran last. A start without placeReset after it must then have the right place
// after each of them.
func TestAStartAfterAStopThatEndsAWait(t *testing.T) {
	expectPlaces(t, func(next ymxs.Start) []ymxs.Row {
		return []ymxs.Row{alone(ymxs.TimerA, ymxs.Stop{}), alone(ymxs.TimerA, next)}
	})
}

func TestAStartAfterARestoreThatEndsAWait(t *testing.T) {
	expectPlaces(t, func(next ymxs.Start) []ymxs.Row {
		restores, starts := ymxs.Row{}, alone(ymxs.TimerA, next)
		restores.Restores[ymxs.TimerA], starts.Claims[ymxs.TimerA] = true, true
		return []ymxs.Row{restores, starts}
	})
}

func TestAStartThatEndsAWait(t *testing.T) {
	expectPlaces(t, func(next ymxs.Start) []ymxs.Row {
		return []ymxs.Row{alone(ymxs.TimerA, next)}
	})
}

// expectPlaces checks a start without placeReset after a deferred one. ends
// returns the rows that end the wait, and the last of them has this start.
func expectPlaces(t *testing.T, ends func(next ymxs.Start) []ymxs.Row) {
	t.Helper()
	pitch, volume := slow(1, toneA, 1000, 1), slow(2, ymxs.Setting(ymxs.R8), 1000, 1)
	single := slow(3, toneA, 1000, 1)
	const between = ", and a start between a pitch target and another one needs placeReset"
	for _, one := range []struct {
		name          string
		first, second ymxs.Start
		idle          int // the rows after the deferred start without an operation
		next          []ymxs.Start
		line          string
	}{
		{"a volume after a pitch source", pitch, volume, 0, []ymxs.Start{keeping(volume)},
			"setR8 without placeReset after a source on pitchToneA" + between},
		{"a pitch source after a volume", volume, pitch, 0, []ymxs.Start{keeping(pitch)},
			"pitchToneA without placeReset after a source on setR8" + between},
		{"a pitch source after one of one row", single, pitch, 0, []ymxs.Start{keeping(pitch)},
			"pitchToneA without placeReset after the source one of one row, and a source of one" +
				" row has two in the file"},
		{"pitch sources alone", pitch, pitch, 0, []ymxs.Start{keeping(pitch)}, ""},
		{"a start with placeReset", pitch, volume, 0, []ymxs.Start{volume}, ""},
		{"the second start", pitch, volume, 0, []ymxs.Start{volume, keeping(volume)}, ""},
		{"after the switch", pitch, volume, 2, []ymxs.Start{keeping(volume)}, ""},
	} {
		rows := []ymxs.Row{alone(ymxs.TimerA, one.first), alone(ymxs.TimerA, deferred(one.second))}
		rows = append(append(rows, make([]ymxs.Row, one.idle)...), ends(one.next[0])...)
		rows[0].Claims[ymxs.TimerA] = rows[len(rows)-1].Claims[ymxs.TimerA]
		if one.line != "" {
			one.line = fmt.Sprintf("row %d: Timer A starts on %s", len(rows)-1, one.line)
		}
		for _, start := range one.next[1:] {
			rows = append(rows, alone(ymxs.TimerA, start))
		}
		tune := once(waved(0, rows...))
		tune.Sources = append(tune.Sources, levels("one", 1))
		expectSame(t, one.name, errorOf(tune), one.line)
	}
}

// A row that sets a register of the source before a deferred start leaves it out
// in the row of the start alone. As long as the start can wait, the file has the
// register, with a warning. A register of the source that the start begins is
// left out from the next row on.
func TestARegisterWhileADeferredStartWaits(t *testing.T) {
	sets := map[ymxs.Register]int{ymxs.R0: 5, ymxs.R2: 7}
	rows := []ymxs.Row{onTimerA(slow(1, toneA, 1000, 1), sets),
		onTimerA(deferred(slow(1, toneB, 1100, 1)), sets), {Registers: sets}, {Registers: sets},
		{Registers: sets}}
	made := madeOf(t, waved(5, rows...))
	expect(t, "R0", made.Columns.Column[0], []byte{0, 0, 5, 5, 5})
	expect(t, "R2", made.Columns.Column[2], []byte{7, 7, 0, 0, 0})
	expectSame(t, "the warnings", made.Warnings, []string{
		"row 1: the row sets R0 while Timer A plays on pitchToneA, and the file leaves the" +
			" register out",
		"row 2: the row sets R0 while the start of row 1 can still wait, and Timer A plays on" +
			" pitchToneA until its switch, as in 1 more",
		"row 2: the row sets R2 while Timer A plays on pitchToneB, and the file leaves the" +
			" register out, as in 2 more"})
	// A sync of the voice is left out in the row of the start, and stays after it.
	rows[1].Syncs[0], rows[2].Syncs[0] = true, true
	made = madeOf(t, waved(5, rows...))
	expect(t, "the coarse column of voice A", made.Columns.Column[1],
		[]byte{0, 0, ymxr.Sync, 0, 0})
	// After a source that plays once, the start can write the period in its row,
	// and the register is left out.
	tune := waved(5, alone(ymxs.TimerA, slow(3, ymxs.Setting(ymxs.R8), 1000, 1)),
		onTimerA(deferred(slow(1, toneA, 1100, 1)), sets), ymxs.Row{})
	tune.Sources = append(tune.Sources, ymxs.OnceSource("hit", []int{0, 1, 2}))
	made = madeOf(t, tune)
	expect(t, "R0", made.Columns.Column[0], []byte{0, 0, 0})
	expectSame(t, "the warnings", made.Warnings, []string{"row 1: the row sets R0 while Timer A" +
		" plays on pitchToneA, and the file leaves the register out"})
}

// Copy from frame reads the value that a row last set. If its start is deferred,
// a source on a pitch target can run on the register up to the switch, and the
// row cannot set it again.
func TestADeferredCopyAfterAPitchSource(t *testing.T) {
	copies := slow(ymxs.Frame, ymxs.Setting(ymxs.R0), 1000, 1)
	sets := map[ymxs.Register]int{ymxs.R0: 5}
	tune := waved(4, onTimerA(slow(1, toneA, 1000, 1), sets),
		alone(ymxs.TimerA, deferred(copies)), ymxs.Row{}, ymxs.Row{})
	expectSame(t, "the error", errorOf(tune), "row 1: copy from frame starts deferred and"+
		" reads R0, whose value the file leaves out because a source on a pitch target runs on"+
		" it until the switch")
	// The value is that of a row before the source.
	tune = waved(5, ymxs.Row{Registers: sets}, alone(ymxs.TimerA, slow(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, deferred(copies)), ymxs.Row{}, ymxs.Row{})
	expect(t, "R0", madeOf(t, tune).Columns.Column[0], []byte{5, 0, 0, 0, 0})
}

// A sync while a start waits reads the frame value if the switch has come.
func TestASyncWhileADeferredStartWaits(t *testing.T) {
	sets := map[ymxs.Register]int{ymxs.R0: 5, ymxs.R1: 1}
	sync := ymxs.Row{Syncs: [3]bool{true, false, false}}
	for _, one := range []struct {
		first ymxs.Row
		line  string
	}{
		{ymxs.Row{Registers: sets}, ""},
		{ymxs.Row{}, "row 3: copy from frame or a sync reads R0, whose value the file leaves out" +
			" because a source on a pitch target ran on it: set R0 in this row"},
	} {
		start := onTimerA(slow(1, toneA, 1000, 1), nil)
		if one.line != "" {
			start.Registers = sets
		}
		tune := waved(4, one.first, start, alone(ymxs.TimerA, deferred(slow(1, toneB, 1000, 1))),
			sync)
		expectSame(t, fmt.Sprintf("the error for %v", one.first.Registers), errorOf(tune),
			one.line)
	}
}
