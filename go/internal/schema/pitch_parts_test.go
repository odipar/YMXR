package schema_test

import (
	"testing"

	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests are about the level part and the shape part of a mapping (YMXS,
// SPEC.md 3.10.4). The file has neither of them: a level part makes another
// detune, and a shape part another source.

var (
	// saw has the levels of wave for the buzzer, and three shapes. teeth has
	// two levels and two shapes.
	saw = ymxs.Source{Name: "saw",
		Table: ymxs.Repeating([][]int{{0, 8}, {1, 10}, {2, 12}}, 0)}
	teeth = ymxs.Source{Name: "teeth", Table: ymxs.Repeating([][]int{{2, 8}, {0, 10}}, 0)}

	// same leaves each value as it is. turn has levels 0 and 2 in the other
	// order, and leaves shape 10 as it is.
	same = ymxs.Transformation{Name: "same",
		Entries: []int{0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}}
	turn = ymxs.Transformation{Name: "turn",
		Entries: []int{2, 1, 0, 3, 4, 5, 6, 7, 14, 9, 10, 11, 8, 13, 12, 15}}
)

// parted returns waved with the sources saw and teeth, 3 and 4, and the
// transformations same and turn, 3 and 4, after half and third.
func parted(repeat int, rows ...ymxs.Row) ymxs.Tune {
	out := waved(repeat, rows...)
	out.Sources = append(out.Sources, saw, teeth)
	out.Transformations = append(out.Transformations, same, turn)
	return out
}

// leveled returns a change of the level part.
func leveled(part int) ymxs.Change {
	return ymxs.Change{LevelPart: &part}
}

// shaped returns a change of the shape part.
func shaped(part int) ymxs.Change {
	return ymxs.Change{ShapePart: &part}
}

// through returns the start with these two parts.
func through(start ymxs.Start, levels, shapes int) ymxs.Start {
	start.Change.LevelPart, start.Change.ShapePart = &levels, &shapes
	return start
}

// A detune through a level part is a detune of the file, with the entry of the
// mapped level for each level. A change of the level part sets both columns,
// as a change of the detune does. If every level is mapped to the same one as
// before, the columns stay unset.
func TestALevelPartMakesADetuneOfTheFile(t *testing.T) {
	first := detuned(1)
	first.LevelPart = leveled(0).LevelPart
	made := madeOf(t, parted(0,
		alone(ymxs.TimerA, tuned(1, toneA, 30, 1)),
		alone(ymxs.TimerA, leveled(1)),
		alone(ymxs.TimerA, detuned(2)),
		alone(ymxs.TimerA, leveled(3)),
		alone(ymxs.TimerA, leveled(0)),
		alone(ymxs.TimerA, leveled(2)),
		alone(ymxs.TimerA, first)))
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{-10, 0, 12},
		{-10, -10, 0}, {-20, -20, 0}, {-20, 0, 24}, {-20, -20, -20}})
	expectSame(t, "the lists", made.Columns.Pitch.Lists, [][]int{{0, 1, 2, 3, 4}})
	for row, number := range []int{0, 1, 2, 3, -1, 4, 0} {
		if number < 0 {
			expectUnset(t, made, 0, row)
			continue
		}
		// Through third, transformation 2, the source has one level.
		expectCells(t, made, 0, row, number, 30, row == 0 || number == 4)
	}
	expectSame(t, "the number of sources", made.Sources.Count(), 1)
	// The two transformations are for the pitch target alone.
	expectSame(t, "the number of transformations", len(made.Columns.Transformations), 0)
}

// A part that leaves each level and each shape of the source as it is makes
// the file of a tune without a part. So do the parts under an effect that does
// not use them.
func TestAnIdentityPartMakesTheSameFile(t *testing.T) {
	tone, envelope := tuned(1, toneA, 1000, 1), tuned(3, buzzer, 700, 1)
	volume := strike(2, by4, 100)
	for _, one := range [][2][]ymxs.Operation{
		{{tone, noted(1001), nil}, {through(tone, 3, 1), noted(1001), leveled(0)}},
		{{envelope, nil, nil}, {through(envelope, 3, 3), shaped(0), leveled(0)}},
		{{volume, nil, nil}, {through(volume, 4, 4), shaped(1), leveled(1)}},
	} {
		with := func(operations []ymxs.Operation) []byte {
			rows := ymxs.Rows(onRows(append(operations, through(envelope, 0, 0))...))
			return converted(t, parted(len(rows), rows...))
		}
		expect(t, "the file", with(one[1]), with(one[0]))
	}
}

// A new note is in the registers after the frame if the rows of the cut have
// one level through the part, or if two levels that the part maps to different
// ones are one level in the file (YMXS, SPEC.md 3.10.6). Levels 0 and 2 have
// one entry in the detune flat.
func TestTheCoarseBitWithALevelPart(t *testing.T) {
	flat := ymxs.Detune{Name: "flat", Entries: []int{0, 5, 0, 9}}
	steep := ymxs.Detune{Name: "steep", Entries: []int{0, 5, 7, 9}}
	for _, one := range []struct {
		rows        []int
		first, last int
		detune      ymxs.Detune
		part        int
		coarse      bool
	}{
		{[]int{0, 1, 2, 3}, 0, 1, steep, 0, false},
		{[]int{0, 1, 2, 3}, 0, 1, steep, 1, true},
		{[]int{0, 1, 2, 3}, 1, 2, steep, 1, false}, // levels 0 and 1 are one level in both
		{[]int{0, 1, 2, 3}, 0, 3, steep, 1, false},
		{[]int{0, 1, 2, 3}, 0, 2, steep, 2, true},
		{[]int{0, 1, 2, 3}, 0, 3, flat, 3, true},
		{[]int{0, 1, 3}, 0, 2, flat, 1, false},
	} {
		start := through(tuned(1, toneA, 1000, 1), one.part, 0)
		start.Change.Cut = &ymxs.Cut{First: one.first, Last: one.last}
		tune := parted(0, alone(ymxs.TimerA, start), alone(ymxs.TimerA, noted(1001)))
		tune.Sources[0], tune.Detunes[0] = levels("steps", one.rows...), one.detune
		expectCells(t, madeOf(t, tune), 0, 1, 0, 1001, one.coarse)
	}
}

// Each of these tunes is an error of the converter.
func TestTheErrorsOfALevelPartAndAShapePart(t *testing.T) {
	tone, envelope := tuned(1, toneA, 1000, 1), tuned(3, buzzer, 700, 1)
	const both = ", and a row of the file does so in both or in neither"
	const kept = " in the loop, and a row has one for both: set the "
	for _, one := range []struct {
		line       string
		repeat     int
		operations []ymxs.Operation
	}{
		{"the source wave runs on pitchToneA with detune 1, up, where level 0 is below level 1," +
			" and with detune 1, up, through transformation 4, turn, where it is above it, and" +
			" the player has one order for the levels of a source", 0,
			[]ymxs.Operation{through(tone, 0, 0), leveled(4)}},
		{"", 0, []ymxs.Operation{through(envelope, 0, 0), leveled(4)}},
		{"row 1: Timer A plays through the level part the timer keeps, 0 in the first pass and 1" +
			kept + "level part in this row", 1,
			[]ymxs.Operation{tone, noted(900), leveled(1), noted(1000)}},
		{"", 1, []ymxs.Operation{tone, noted(900), leveled(3), noted(1000)}},
		{"row 1: Timer A changes the level part of a source on pitchToneA that runs in one pass" +
			" alone" + both, 1, []ymxs.Operation{tone, leveled(1), ymxs.Stop{}}},
		{"row 1: Timer A plays through the shape part the timer keeps, 0 in the first pass and 4" +
			kept + "shape part in this row", 1,
			[]ymxs.Operation{envelope, envelope, shaped(4)}},
		{"", 1, []ymxs.Operation{envelope, envelope, shaped(3)}},
		{"row 1: Timer A changes the shape part of an effect that is on a pitch target in one" +
			" pass alone" + both, 1, []ymxs.Operation{envelope, shaped(4), ymxs.Stop{}}},
		{"row 1: Timer A changes the shape part of an effect that is on a pitch target in one" +
			" pass alone" + both, 1, []ymxs.Operation{envelope, shaped(4), tone}},
		{"row 1: Timer A changes the shape part of the source saw in the first pass and of teeth" +
			" in the loop, and a row of the file starts one source", 1,
			[]ymxs.Operation{envelope, shaped(4), through(tuned(4, buzzer, 700, 1), 0, 0)}},
	} {
		var rows []ymxs.Row
		for _, operation := range one.operations {
			rows = append(rows, alone(ymxs.TimerA, operation))
		}
		expectSame(t, "the error", errorOf(parted(one.repeat, rows...)), one.line)
	}
}

// If another source runs in the loop than in the first pass, each has the
// detune through the level part of its pass at the number of the row.
func TestTheLevelPartsOfTheTwoPassesOfDifferentSources(t *testing.T) {
	tune := parted(1, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, noted(1001)),
		alone(ymxs.TimerA, through(tuned(5, toneA, 1001, 1), 1, 0)))
	tune.Sources = append(tune.Sources, levels("other", 0, 1, 2))
	made := madeOf(t, tune)
	expectCells(t, made, 0, 1, 0, 1001, false)
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{-10, 0, 12}, {-10, 0}})
	expect(t, "the source of the loop", made.Sources.At(2).Columns[0], []byte{0, 0, 0x81})
}

// A change to other shapes is a start of a source with these shapes. The
// target, the cut and the rate stay unset, or are those of the change, and so
// are the two resets. The row has the note columns of a start. A change to the
// same shapes or on an idle timer is left out.
func TestAChangeOfTheShapePartStartsAnotherSource(t *testing.T) {
	back, last := shaped(3), shaped(4)
	count, note := 90, 701
	back.Count, back.TimerReset = &count, true
	last.Note, last.PlaceReset = &note, true
	made := madeOf(t, parted(0,
		alone(ymxs.TimerA, through(tuned(3, buzzer, 700, 1), 0, 0)),
		alone(ymxs.TimerA, shaped(4)),
		alone(ymxs.TimerA, back),
		alone(ymxs.TimerA, shaped(0)),
		alone(ymxs.TimerA, last),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, shaped(0))))
	column := made.Columns.Column
	expect(t, "the target column", column[ymxr.Effect], []byte{0x80 | 34, 0, 0, 0, 0, 0, 0})
	expect(t, "the source column", column[ymxr.Effect+1],
		[]byte{0x81, 0x82, 0x81, 0, 0x82, 0x80, 0})
	timer, place := byte(ymxr.TimerReset), byte(ymxr.PlaceReset)
	by := 0x80 | selectOf(by10)
	expect(t, "the control column", column[ymxr.Effect+2],
		[]byte{by | timer | place, 0, by | timer, 0, by | place, 0, 0})
	expect(t, "the count column", column[ymxr.Effect+3], []byte{100, 0, 90, 0, 0, 0, 0})
	for row, note := range []int{700, 700, 700, 0, 701, 0, 0} {
		if note == 0 {
			expectUnset(t, made, 0, row)
		} else {
			expectCells(t, made, 0, row, 0, note, true)
		}
	}
	expect(t, "source 1", made.Sources.At(1).Columns[0], []byte{0x08, 0x1A, 0x80 | 0x2C})
	expect(t, "source 2", made.Sources.At(2).Columns[0], []byte{0x0E, 0x1A, 0x80 | 0x28})
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 34, Levels: 3},
		{Effect: 0, Source: 2, Target: 34, Levels: 3}})
	read, err := ymxr.Read(file(t, made))
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the version", read.Version, ymxr.VersionPitch)
}

// A timer keeps the shape part under another target and while it is idle. A
// start on pitchBuzzer then has the source with these shapes. Two timers share
// a source if they have the same shapes.
func TestAStartHasTheShapesOfTheKeptPart(t *testing.T) {
	envelope, stop := tuned(3, buzzer, 700, 1), alone(ymxs.TimerA, ymxs.Stop{})
	for part, sources := range map[int]int{3: 1, 4: 2} {
		made := madeOf(t, parted(5, alone(ymxs.TimerA, envelope), stop,
			alone(ymxs.TimerB, shaped(part)), alone(ymxs.TimerB, envelope), ymxs.Row{}))
		expectSame(t, "the number of sources", made.Sources.Count(), sources)
	}
	made := madeOf(t, parted(4, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, shaped(4)), alone(ymxs.TimerA, envelope), ymxs.Row{}))
	expect(t, "the source", made.Sources.At(2).Columns[0], []byte{0x0E, 0x1A, 0x80 | 0x28})
}

// Under a cut, the source with the other shapes has the cut that runs, so the
// cut column stays unset. A new cut in the same row sets it. Both pairs have
// the flag of a cut.
func TestAChangeOfTheShapePartUnderACut(t *testing.T) {
	first := through(tuned(3, buzzer, 700, 1), 0, 0)
	first.Change.Cut = &ymxs.Cut{First: 1, Last: 2}
	recut := shaped(0)
	recut.Cut = &ymxs.Cut{First: 0, Last: 1}
	made := madeOf(t, parted(0, alone(ymxs.TimerA, first), alone(ymxs.TimerA, shaped(4)),
		alone(ymxs.TimerA, recut)))
	expect(t, "the cut column", cutCells(made, 0), []byte{0x81, 0, 0x82})
	expect(t, "the source column", made.Columns.Column[ymxr.Effect+1], []byte{0x81, 0x82, 0x81})
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 34, Levels: 3, Cuts: true},
		{Effect: 0, Source: 2, Target: 34, Levels: 3, Cuts: true}})
}

// The source before a change of the shape part runs on as another one, so a
// register of the target that the row sets has a warning, as in every other
// row of the source.
func TestARegisterInARowThatChangesTheShapePart(t *testing.T) {
	made := madeOf(t, parted(2, alone(ymxs.TimerA, tuned(3, buzzer, 700, 1)),
		onTimerA(shaped(4), map[ymxs.Register]int{ymxs.R11: 5})))
	expect(t, "R11", made.Columns.Column[11], []byte{0, 0})
	expectSame(t, "the warnings", made.Warnings, []string{"row 1: the row sets R11 while Timer" +
		" A plays on pitchBuzzer, and the file leaves the register out"})
}

// A deferred start has the parts that its timer keeps after its row, and the
// flags of the pairs are those of the sources with these shapes. As long as it
// can wait, no row can change a level or a shape of a source that can run. The
// start of row 0 has the parts of the first pass in the loop.
func TestThePartsWhileADeferredStartWaits(t *testing.T) {
	first := through(slow(3, buzzer, 700, 1), 0, 0)
	second := deferred(slow(3, buzzer, 710, 1))
	turned := deferred(through(slow(3, buzzer, 710, 1), 0, 4))
	tune := func(operations ...ymxs.Operation) ymxs.Tune {
		out := onRows(operations...)
		return parted(0, ymxs.Rows(out)...)
	}
	made := madeOf(t, tune(first, turned, nil, nil))
	expect(t, "the source column", made.Columns.Column[ymxr.Effect+1], []byte{0x81, 0x82, 0, 0})
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 34, Levels: 3, Cuts: true, Waits: true},
		{Effect: 0, Source: 2, Target: 34, Levels: 3, Cuts: true}})
	// The same source before and after the start has one flag more.
	made = madeOf(t, tune(first, second, shaped(3), leveled(3)))
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 34, Levels: 3, Cuts: true, Waits: true, Again: true}})
	const rest = " while the start of row 1 can still wait, and a row changes the note, the" +
		" detune, a part or the cut of a source on a pitch target before such a start or after" +
		" its switch"
	for _, one := range []struct {
		line string
		tune ymxs.Tune
	}{
		{"row 2: Timer A changes the level part" + rest, tune(first, second, leveled(1), nil)},
		{"row 2: Timer A changes the shape part" + rest, tune(first, second, shaped(4), nil)},
		// the shapes of one of the two sources alone
		{"row 2: Timer A changes the shape part" + rest, tune(first, turned, shaped(4), nil)},
		{"row 2: Timer A changes the shape part" + rest, tune(first, turned, shaped(0), nil)},
		{"", tune(first, second, nil, nil, shaped(4))},
		{"", tune(first, second, nil, nil, leveled(1))},
		// the source before the start is on another target
		{"", tune(slow(1, toneA, 1000, 1), deferred(slow(1, toneA, 1000, 1)), shaped(4))},
		{"row 2: Timer A changes the shape part" + rest,
			tune(through(slow(1, toneA, 700, 1), 0, 0), second, shaped(4), nil)},
	} {
		expectSame(t, "the error", errorOf(one.tune), one.line)
	}
	// A deferred start after a change of the shape part waits for the source
	// with the new shapes.
	made = madeOf(t, tune(first, shaped(4), deferred(slow(1, toneA, 1000, 1)), nil, nil))
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 34, Levels: 3},
		{Effect: 0, Source: 2, Target: 34, Levels: 3, Cuts: true, Waits: true},
		{Effect: 0, Source: 3, Target: 31, Levels: 3, Cuts: true}})
}
