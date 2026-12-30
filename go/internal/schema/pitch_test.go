package schema_test

import (
	"fmt"
	"reflect"
	"slices"
	"testing"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests are about the pitch targets, 31 to 34 (SPEC.md 1.14, 3.7). Each
// one is about a rule or an error of the converter. Those that play a tune and
// its file are in pitch_tunes_test.go.

var (
	toneA  = ymxs.PitchTone{Voice: ymxs.VoiceA}
	toneB  = ymxs.PitchTone{Voice: ymxs.VoiceB}
	buzzer = ymxs.PitchBuzzer{}

	// wave has three levels, and up and down two detunes for them: the levels
	// are in the order of their numbers in up, and in the other one in down.
	wave = levels("wave", 0, 1, 2, 1)
	up   = ymxs.Detune{Name: "up", Entries: []int{-10, 0, 12}}
	down = ymxs.Detune{Name: "down", Entries: []int{9, 0, -7}}
	wide = ymxs.Detune{Name: "wide", Entries: []int{-20, 0, 24}}
)

// levels returns a source with these levels, which repeats from row 0.
func levels(name string, values ...int) ymxs.Source {
	return ymxs.RepeatingSource(name, values, 0)
}

// pitched returns a tune at 50 Hz with both scales, in which entry 0 has the
// periods 4,000 and 1,200, and an octave 1,024 and 512 entries.
func pitched(sources []ymxs.Source, detunes []ymxs.Detune, repeat int,
	rows ...ymxs.Row) ymxs.Tune {
	out := listing(sources, []ymxs.Transformation{half, third}, rows, repeat)
	out.ToneScale = &ymxs.Scale{Period: 4000 << 16, Octave: 1024}
	out.BuzzerScale = &ymxs.Scale{Period: 1200 << 16, Octave: 512}
	out.Detunes = detunes
	return out
}

// waved returns pitched with the source wave and the detunes up, wide and down.
func waved(repeat int, rows ...ymxs.Row) ymxs.Tune {
	return pitched([]ymxs.Source{wave, twelve}, []ymxs.Detune{up, wide, down}, repeat, rows...)
}

// tuned returns a start with this note and detune, at divisor 10 and count 100,
// with both resets.
func tuned(source int, target ymxs.Target, note, detune int) ymxs.Start {
	count := 100
	return ymxs.Start{Source: source, Target: target, Change: ymxs.Change{Prescaler: &by10,
		Count: &count, Note: &note, Detune: &detune, TimerReset: true, PlaceReset: true}}
}

// noted returns a change of the note.
func noted(note int) ymxs.Change {
	return ymxs.Change{Note: &note}
}

// detuned returns a change of the detune.
func detuned(detune int) ymxs.Change {
	return ymxs.Change{Detune: &detune}
}

// onTimerA returns a row with this operation on Timer A and these registers.
func onTimerA(operation ymxs.Operation, registers map[ymxs.Register]int) ymxs.Row {
	out := alone(ymxs.TimerA, operation)
	out.Registers = registers
	return out
}

// pitchCells returns the three pitch columns of an effect in this row: the
// detune, and the high and the low byte of the note.
func pitchCells(made schema.Made, effect, row int) [3]byte {
	at := ymxr.PitchColumnOf(made.Columns.Effects) + effect
	column := made.Columns.Column
	return [3]byte{column[at][row], column[at+4][row], column[at+8][row]}
}

// cutCells returns the cut column of an effect.
func cutCells(made schema.Made, effect int) []byte {
	return made.Columns.Column[ymxr.CutColumnOf(made.Columns.Effects, effect)]
}

// expectCells fails if the pitch columns of the row are not those for this
// detune, note and coarse bit.
func expectCells(t *testing.T, made schema.Made, effect, row, detune, note int, coarse bool) {
	t.Helper()
	high := ymxr.NoteSet | note>>8
	if coarse {
		high |= ymxr.NoteCoarse
	}
	want := [3]byte{byte(detune), byte(high), byte(note)}
	if got := pitchCells(made, effect, row); got != want {
		t.Fatalf("the pitch columns of effect %d in row %d are %#x, and they are %#x", effect,
			row, got, want)
	}
}

// expectUnset fails if the row sets a pitch column of the effect.
func expectUnset(t *testing.T, made schema.Made, effect, row int) {
	t.Helper()
	if got := pitchCells(made, effect, row); got != [3]byte{} {
		t.Fatalf("the pitch columns of effect %d in row %d are %#x, and they are unset", effect,
			row, got)
	}
}

// expectSame fails if the two values differ.
func expectSame(t *testing.T, what string, got, want any) {
	t.Helper()
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("%s: %v, and it is %v", what, got, want)
	}
}

// A start on a pitch target must write its target, a source of one column with
// the numbers of the levels, the note and the detune, and the block with the
// pair, its list and the scale up to the highest entry. The file is version 17.
func TestAStartOnAPitchTargetWritesTheNoteTheDetuneAndTheBlock(t *testing.T) {
	made := madeOf(t, pitched([]ymxs.Source{levels("wave", 3, 7, 3, 1)},
		[]ymxs.Detune{{Name: "one", Entries: []int{0, -10, 0, 0, 0, 0, 0, 12}}}, 0,
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), ymxs.Row{}))
	expectByte(t, "the target column", cell(made.Columns.Column, 0, 0), 0x80|31)
	expectByte(t, "the source column", cell(made.Columns.Column, 1, 0), 0x81)
	expectCells(t, made, 0, 0, 0, 1000, true)
	expectUnset(t, made, 0, 1)
	expect(t, "the source", made.Sources.At(1).Columns[0], []byte{1, 2, 1, 0x80})
	expectSame(t, "the block", made.Columns.Pitch, ymxr.Pitch{
		Scales:  [2]ymxr.Scale{{Period: 4000 << 16, Entries: 1013, Octave: 1024}, {}},
		Pairs:   []ymxr.PitchPair{{Effect: 0, Source: 1, Target: 31, Levels: 3, List: 0}},
		Lists:   [][]int{{0}},
		Detunes: [][]int{{-10, 0, 12}}})
	read, err := ymxr.Read(file(t, made))
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the version", read.Version, ymxr.VersionPitch)
	expectSame(t, "the block of the file", read.Pitch, made.Columns.Pitch)
}

// The levels of a tone source are numbered in the order of their entries, the
// lowest first. Two levels with one entry in each detune become one. A tick
// from one of them to the other leaves out the period in the file, so each row
// that sets a note has the coarse bit.
func TestTheLevelsOfAToneAreInTheOrderOfTheirEntries(t *testing.T) {
	source := levels("wave", 0, 1, 2, 3, 4)
	made := madeOf(t, pitched([]ymxs.Source{source}, []ymxs.Detune{
		{Name: "one", Entries: []int{9, 4, 4, -3, 9}},
		{Name: "two", Entries: []int{8, 5, 5, 5, 8}},
	}, 0, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), alone(ymxs.TimerA, detuned(2)),
		alone(ymxs.TimerA, noted(1001))))
	expect(t, "the source", made.Sources.At(1).Columns[0], []byte{2, 1, 1, 0, 0x82})
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{-3, 4, 9}, {5, 5, 8}})
	expectSame(t, "the number of levels", made.Columns.Pitch.Pairs[0].Levels, 3)
	expectCells(t, made, 0, 1, 1, 1000, true)
	expectCells(t, made, 0, 2, 1, 1001, true)
}

// The order of the levels is the same in each detune of a source for a tone.
// Two levels in another order in two detunes are an error, which names both.
func TestTwoOrdersOfTheLevelsOfAToneAreAnError(t *testing.T) {
	rows := []ymxs.Row{alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, detuned(3))}
	want := "the source wave runs on pitchToneA with detune 1, up, where level 0 is below" +
		" level 1, and with detune 3, down, where it is above it, and the player has one" +
		" order for the levels of a source"
	expectSame(t, "the error", lineOf(t, waved(0, rows...)), want)
	// The source of another timer is a different one, so its detune can have
	// the other order.
	rows[1] = alone(ymxs.TimerD, tuned(1, toneB, 1000, 3))
	made := madeOf(t, waved(0, rows...))
	expectSame(t, "the number of sources", made.Sources.Count(), 2)
	expect(t, "the source of Timer A", made.Sources.At(1).Columns[0], []byte{0, 1, 2, 0x81})
	expect(t, "the source of Timer D", made.Sources.At(2).Columns[0], []byte{2, 1, 0, 0x81})
}

// The levels of a source for the buzzer are in the order of their numbers, and
// two detunes can have them in another order. A row has the level above the
// shape.
func TestTheLevelsOfTheBuzzerAreInTheOrderOfTheirNumbers(t *testing.T) {
	source := ymxs.Source{Name: "saw", Table: ymxs.Repeating([][]int{{5, 8}, {2, 12}, {9, 10}}, 0)}
	up := make([]int, 10)
	up[2], up[9] = -4, 6
	down := make([]int, 10)
	down[2], down[9] = 7, -3
	made := madeOf(t, pitched([]ymxs.Source{source}, []ymxs.Detune{{Name: "up", Entries: up},
		{Name: "down", Entries: down}}, 0,
		alone(ymxs.TimerB, tuned(1, buzzer, 700, 1)), alone(ymxs.TimerB, detuned(2))))
	expectByte(t, "the target column", made.Columns.Column[ymxr.Effect+8][0], 0x80|34)
	expect(t, "the source", made.Sources.At(1).Columns[0], []byte{0x18, 0x0C, 0x80 | 0x2A})
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{-4, 0, 6}, {7, 0, -3}})
	expectSame(t, "the scales", made.Columns.Pitch.Scales,
		[2]ymxr.Scale{{}, {Period: 1200 << 16, Entries: 708, Octave: 512}})
}

// A source of one row has it twice in the file, and one with a single level has
// a second level in its detunes, with the same entry. YMXS requires a new period
// of such a source at the frame, so each row that sets a note has the coarse bit
// (YMXS, SPEC.md 3.10.6).
func TestASourceOfOneRowHasTwoRowsAndTwoLevels(t *testing.T) {
	made := madeOf(t, pitched([]ymxs.Source{levels("flat", 1)}, []ymxs.Detune{up}, 0,
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), alone(ymxs.TimerA, noted(1001))))
	expect(t, "the source", made.Sources.At(1).Columns[0], []byte{0, 0x80})
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{0, 0}})
	expectSame(t, "the number of levels", made.Columns.Pitch.Pairs[0].Levels, 2)
	expectCells(t, made, 0, 1, 0, 1001, true)
}

// A list has the detunes of a source in the order of their first use, each
// once. Sources with the same list share it, and lists share a detune. A source
// that only one detune uses has a list of one.
func TestTheListsHaveTheDetunesInTheOrderOfTheirFirstUse(t *testing.T) {
	same := ymxs.Detune{Name: "same", Entries: up.Entries}
	other := levels("other", 0, 2, 1)
	made := madeOf(t, pitched([]ymxs.Source{wave, other, wave}, []ymxs.Detune{up, wide, same}, 0,
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 2)),
		alone(ymxs.TimerA, detuned(1)),
		alone(ymxs.TimerA, detuned(3)),
		alone(ymxs.TimerA, detuned(2)),
		alone(ymxs.TimerA, tuned(2, toneA, 1000, 2)),
		alone(ymxs.TimerA, detuned(3)),
		alone(ymxs.TimerA, tuned(3, toneA, 1000, 1)),
	))
	for row, number := range []int{0, 1, 1, 0, 0, 1, 0} {
		if row == 2 {
			// The detune has another number and the same entries.
			expectCells(t, made, 0, row, number, 1000, false)
			continue
		}
		expectByte(t, fmt.Sprintf("the detune of row %d", row), pitchCells(made, 0, row)[0],
			byte(number))
	}
	block := made.Columns.Pitch
	expectSame(t, "the lists", block.Lists, [][]int{{0, 1}, {1}})
	expectSame(t, "the detunes", block.Detunes, [][]int{wide.Entries, up.Entries})
	expectSame(t, "the list of each pair",
		[]int{block.Pairs[0].List, block.Pairs[1].List, block.Pairs[2].List}, []int{0, 0, 1})
}

// The player has one pair for an effect and a source, so the file has a source
// twice if one timer starts it on two targets. Two timers share a source.
func TestASourceOnTwoTargetsOfATimerIsInTheFileTwice(t *testing.T) {
	made := madeOf(t, waved(0, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, tuned(1, toneB, 1000, 1))))
	expectSame(t, "the number of sources", made.Sources.Count(), 2)
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 31, Levels: 3}, {Effect: 0, Source: 2, Target: 32, Levels: 3}})
	made = madeOf(t, waved(0, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerB, tuned(1, toneB, 1000, 2))))
	expectSame(t, "the number of sources", made.Sources.Count(), 1)
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 31, Levels: 3}, {Effect: 2, Source: 1, Target: 32, Levels: 3}})
	expectCells(t, made, 2, 1, 1, 1000, true)
	// A source on a pitch target and on another one is in the file for each.
	made = madeOf(t, waved(0, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerB, ymxs.Starting(1, ymxs.Setting(ymxs.R9), by4, 100, true, true, false,
			nil, ymxs.Whole(wave)))))
	expectSame(t, "the number of sources", made.Sources.Count(), 2)
}

// A change sets both columns if one of the two values is another one than
// before. A change to the same values leaves them unset, and a start sets them
// in every case.
func TestAChangeOfTheNoteOrTheDetuneSetsBoth(t *testing.T) {
	again := ymxs.Start{Source: 1}
	made := madeOf(t, waved(8,
		alone(ymxs.TimerA, tuned(1, toneA, 30, 1)),
		alone(ymxs.TimerA, noted(31)),
		alone(ymxs.TimerA, detuned(2)),
		alone(ymxs.TimerA, noted(31)),
		alone(ymxs.TimerA, ymxs.Bend(by10, 90)),
		alone(ymxs.TimerA, again),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, noted(33)),
	))
	expectCells(t, made, 0, 0, 0, 30, true)
	expectCells(t, made, 0, 1, 0, 31, false)
	expectCells(t, made, 0, 2, 1, 31, false)
	expectUnset(t, made, 0, 3)
	expectUnset(t, made, 0, 4)
	expectCells(t, made, 0, 5, 1, 31, true)
	expectUnset(t, made, 0, 6)
	expectUnset(t, made, 0, 7)
}

// A change on an idle timer, or under an effect on another target, leaves the
// columns unset. A later start has these values.
func TestAStartHasTheNoteOfAnEarlierChange(t *testing.T) {
	start := tuned(1, toneA, 0, 0)
	start.Change.Note, start.Change.Detune = nil, nil
	both := noted(1000)
	both.Detune = detuned(2).Detune
	made := madeOf(t, waved(5,
		alone(ymxs.TimerA, both),
		alone(ymxs.TimerA, strike(2, by4, 100)),
		alone(ymxs.TimerA, noted(1100)),
		alone(ymxs.TimerA, start),
		ymxs.Row{}))
	for _, row := range []int{0, 1, 2, 4} {
		expectUnset(t, made, 0, row)
	}
	expectCells(t, made, 0, 3, 0, 1100, true)
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{wide.Entries})
}

// The coarse bit is 1 if the high byte of a period changes for one level, and
// in a row that resets the place.
func TestTheCoarseBitIsSetIfTheHighByteOfAPeriodChanges(t *testing.T) {
	periods := ymxs.Periods(ymxs.Scale{Period: 4000 << 16, Octave: 1024}, 2000)
	edge := slices.IndexFunc(periods, func(period int) bool { return period < 15<<8 })
	reset := noted(33)
	reset.PlaceReset = true
	made := madeOf(t, waved(5,
		alone(ymxs.TimerA, tuned(1, toneA, 30, 1)),
		alone(ymxs.TimerA, noted(edge-12-1)), // the highest level is 12 above the note
		alone(ymxs.TimerA, noted(edge-12)),
		alone(ymxs.TimerA, noted(32)),
		alone(ymxs.TimerA, reset)))
	expectCells(t, made, 0, 1, 0, edge-13, false)
	expectCells(t, made, 0, 2, 0, edge-12, true)
	expectCells(t, made, 0, 3, 0, 32, true)
	expectCells(t, made, 0, 4, 0, 33, true)
	// The note of row 1 is a small step in the first pass, and a large one in
	// the loop.
	made = madeOf(t, waved(1,
		alone(ymxs.TimerA, tuned(1, toneA, 30, 1)),
		alone(ymxs.TimerA, noted(31)),
		alone(ymxs.TimerA, noted(1000))))
	expectCells(t, made, 0, 1, 0, 31, true)
	// In a loop without a change, a change to the same note is left out.
	made = madeOf(t, waved(1,
		alone(ymxs.TimerA, tuned(1, toneA, 30, 1)),
		alone(ymxs.TimerA, noted(30))))
	expectUnset(t, made, 0, 1)
}

// In a row after the repeat row, another source can run in the loop. The detune
// then has the same number in the lists of both.
func TestTheNumberOfADetuneIsForBothPasses(t *testing.T) {
	flat := ymxs.Detune{Name: "flat", Entries: []int{0, 0, 1}}
	tune := pitched([]ymxs.Source{wave, levels("other", 0, 2, 1)},
		[]ymxs.Detune{up, wide, flat}, 2,
		alone(ymxs.TimerA, tuned(1, toneA, 1100, 1)),
		alone(ymxs.TimerA, detuned(3)),
		alone(ymxs.TimerA, detuned(2)),
		alone(ymxs.TimerA, tuned(2, toneA, 1100, 3)))
	made := madeOf(t, tune)
	// The list of the first source has up and flat before wide, and that of
	// the second one has flat at the first free number.
	expectCells(t, made, 0, 2, 2, 1100, false)
	expectCells(t, made, 0, 3, 0, 1100, true)
	block := made.Columns.Pitch
	expectSame(t, "the detunes", block.Detunes, [][]int{up.Entries, flat.Entries, wide.Entries})
	expectSame(t, "the lists", block.Lists, [][]int{{0, 1, 2}, {1, 1, 2}})
}

// The player writes the registers of a row after its effects, and a tick writes
// the high byte of a period only if it changes. A register of the target that a
// row sets while the source runs is therefore left out, with a warning. The
// start writes the period itself, so its row has no warning.
func TestARegisterOfTheTargetIsLeftOut(t *testing.T) {
	sets := map[ymxs.Register]int{ymxs.R0: 5, ymxs.R1: 1, ymxs.R2: 7}
	made := madeOf(t, waved(5,
		onTimerA(tuned(1, toneA, 1000, 1), sets),
		ymxs.Row{Registers: sets},
		ymxs.Row{Registers: map[ymxs.Register]int{ymxs.R1: 2}},
		onTimerA(ymxs.Stop{}, sets),
		ymxs.Row{Registers: sets}))
	column := made.Columns.Column
	expect(t, "R0", column[0], []byte{0, 0, 0, 5, 5})
	expect(t, "R1", column[1], []byte{0, 0, 0, 0x81, 0x81})
	expect(t, "R2", column[2], []byte{7, 7, 0, 7, 7})
	expectSame(t, "the warnings", made.Warnings, []string{
		"row 1: the row sets R0 while Timer A plays on pitchToneA, and the file leaves the" +
			" register out",
		"row 1: the row sets R1 while Timer A plays on pitchToneA, and the file leaves the" +
			" register out, as in 1 more"})
	// R13 restarts the envelope, and stays for the buzzer.
	saw := ymxs.Source{Name: "saw", Table: ymxs.Repeating([][]int{{0, 8}, {1, 8}}, 0)}
	sets = map[ymxs.Register]int{ymxs.R11: 5, ymxs.R12: 1, ymxs.R13: 8}
	made = madeOf(t, pitched([]ymxs.Source{saw}, []ymxs.Detune{up}, 2,
		alone(ymxs.TimerC, tuned(1, buzzer, 700, 1)), ymxs.Row{Registers: sets}))
	column = made.Columns.Column
	expect(t, "R11", column[11], []byte{0, 0})
	expect(t, "R12", column[12], []byte{0, 0})
	expect(t, "R13", column[13], []byte{0, 0x88})
}

// If the loop is written twice for the unit of the packer, a warning counts each
// row of the tune once, and an error has the row of the tune.
func TestAWarningCountsTheRowsOfTheTune(t *testing.T) {
	sets := ymxs.Row{Registers: map[ymxs.Register]int{ymxs.R0: 5}}
	tune := waved(1, ymxs.Row{}, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), sets, sets)
	padded, frames := ymxr.PadToUnit(tune, 2, report.Quiet())
	expectSame(t, "the rows", frames, []int{0, -1, 1, 2, 3, 1, 2, 3})
	made, err := schema.Padded(padded, frames)
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the warnings", made.Warnings, []string{"row 2: the row sets R0 while Timer A" +
		" plays on pitchToneA, and the file leaves the register out, as in 1 more"})
	square := strike(2, by4, 100)
	square.Change.PlaceReset = false
	tune.Table = ymxs.Repeating([]ymxs.Row{{}, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), {},
		alone(ymxs.TimerA, square)}, 1)
	padded, frames = ymxr.PadToUnit(tune, 2, report.Quiet())
	_, err = schema.Padded(padded, frames)
	expectSame(t, "the error", fmt.Sprint(err), "row 3: Timer A starts on setR8 without"+
		" placeReset after a source on pitchToneA, and a start between a pitch target and"+
		" another one needs placeReset")
}

// A row that restores the timer sets the value of the register for after the
// source, and keeps it.
func TestARowThatRestoresTheTimerKeepsItsRegisters(t *testing.T) {
	sets := map[ymxs.Register]int{ymxs.R0: 5}
	first := alone(ymxs.TimerA, tuned(1, toneA, 1000, 1))
	first.Claims[ymxs.TimerA] = true
	last := ymxs.Row{Registers: sets}
	last.Restores[ymxs.TimerA] = true
	made := madeOf(t, waved(3, first, ymxs.Row{Registers: sets}, last))
	expect(t, "R0", made.Columns.Column[0], []byte{0, 0, 5})
	expectSame(t, "the number of warnings", len(made.Warnings), 1)
}

// A frame leaves the sync of a voice to an effect on its period (YMXS, SPEC.md
// 3.9.3), so the file leaves it out.
func TestTheSyncOfAVoiceWithAPitchSourceIsLeftOut(t *testing.T) {
	sync := ymxs.Row{Syncs: [3]bool{true, true, false}}
	made := madeOf(t, waved(3, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), sync,
		alone(ymxs.TimerA, ymxs.Stop{})))
	expect(t, "the coarse column of voice A", made.Columns.Column[1], []byte{0, 0, 0})
	expect(t, "that of voice B", made.Columns.Column[3], []byte{0, ymxr.Sync, 0})
}

// Copy from frame and a sync read the value that a row last set. If the file
// leaves that register out, the row that reads it sets it again.
func TestARowThatReadsAFrameValueSetsItAgain(t *testing.T) {
	sets := map[ymxs.Register]int{ymxs.R0: 5, ymxs.R1: 1}
	count := 100
	copies := ymxs.Start{Source: ymxs.Frame, Target: ymxs.SetTone{Voice: ymxs.VoiceA},
		Change: ymxs.Change{Prescaler: &by10, Count: &count, PlaceReset: true}}
	made := madeOf(t, waved(4, onTimerA(tuned(1, toneA, 1000, 1), sets),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, copies),
		ymxs.Row{}))
	expect(t, "R0", made.Columns.Column[0], []byte{0, 0, 5, 0})
	expect(t, "R1", made.Columns.Column[1], []byte{0, 0, 0x81, 0})
	sync := ymxs.Row{Syncs: [3]bool{true, false, false}}
	made = madeOf(t, waved(4, onTimerA(tuned(1, toneA, 1000, 1), sets),
		alone(ymxs.TimerA, ymxs.Stop{}), sync, sync))
	expect(t, "R0", made.Columns.Column[0], []byte{0, 0, 5, 0})
	expect(t, "R1", made.Columns.Column[1], []byte{0, 0, 0x81 | ymxr.Sync, ymxr.Sync})
}

// A pitch target does not use the mapping of its timer, and a change of the
// mapping while the source runs is for the next start on another target.
func TestAPitchTargetDoesNotUseTheMapping(t *testing.T) {
	parts := func(part int) ymxs.Change {
		return ymxs.Remap(map[ymxs.Register]int{ymxs.R1: part, ymxs.R8: part})
	}
	made := madeOf(t, waved(5,
		alone(ymxs.TimerA, parts(1)),
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)),
		alone(ymxs.TimerA, parts(2)),
		alone(ymxs.TimerA, strike(2, by4, 100)),
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1))))
	expect(t, "the mapping column", mapping(made, 0), []byte{0, 0, 0, 0x82, 0x80})
}

// A change can have the cut that is the whole source, which plays already. The
// cut column stays unset, also on the idle timer after the source.
func TestTheWholeSourceIsNoCut(t *testing.T) {
	all := ymxs.Whole(wave)
	start := tuned(1, toneA, 1000, 1)
	start.Change.Cut = &all
	made := madeOf(t, waved(4, alone(ymxs.TimerA, start),
		alone(ymxs.TimerA, ymxs.Recut(all)),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: 0, Last: 0}))))
	expectSame(t, "the cuts of the tune", made.Columns.Effects&ymxr.Cuts, 0)
}

// A start can have a part of its source, and a change another part. The row of
// such a change also sets the note, with the coarse bit. A change to the cut that
// runs is left out, and so is one on the idle timer after the source. A start
// with the whole source has cut 0 after another one. The file is version 18, and
// the pair has its flag.
func TestACutOfAPitchSource(t *testing.T) {
	part := tuned(1, toneA, 1000, 1)
	part.Change.Cut = &ymxs.Cut{First: 1, Last: 2}
	recut := func(first, last int) ymxs.Row {
		return alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: first, Last: last}))
	}
	made := madeOf(t, waved(8,
		alone(ymxs.TimerA, part),
		recut(1, 2),
		recut(2, 3),
		alone(ymxs.TimerA, noted(1001)),
		recut(0, 3),
		alone(ymxs.TimerA, ymxs.Stop{}),
		recut(1, 2),
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1))))
	expect(t, "the cut column", cutCells(made, 0), []byte{0x81, 0, 0x82, 0, 0x83, 0, 0, 0x80})
	expectSame(t, "the cuts", made.Columns.Cuts,
		[]ymxr.Cut{{First: 1, Last: 2}, {First: 2, Last: 3}, {First: 0, Last: 3}})
	expectCells(t, made, 0, 0, 0, 1000, true)
	expectCells(t, made, 0, 2, 0, 1000, true)
	expectCells(t, made, 0, 3, 0, 1001, false)
	expectCells(t, made, 0, 4, 0, 1001, true)
	for _, row := range []int{1, 5, 6} {
		expectUnset(t, made, 0, row)
	}
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 31, Levels: 3, Cuts: true}})
	read, err := ymxr.Read(file(t, made))
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the version", read.Version, ymxr.VersionPitchCut)
	expectSame(t, "the block of the file", read.Pitch, made.Columns.Pitch)
	// Timer B plays the same source without a cut, so its pair has no flag.
	made = madeOf(t, waved(0, alone(ymxs.TimerA, part),
		alone(ymxs.TimerB, tuned(1, toneB, 1000, 1))))
	expectSame(t, "the pairs", made.Columns.Pitch.Pairs, []ymxr.PitchPair{
		{Effect: 0, Source: 1, Target: 31, Levels: 3, Cuts: true},
		{Effect: 2, Source: 1, Target: 32, Levels: 3}})
}

// If the rows of a cut have one level in the file, a new note is in the
// registers after the frame (YMXS, SPEC.md 3.10.6). Each row that sets a note
// under such a cut in one of the passes has the coarse bit. Levels 0 and 2 have
// one entry in the detune flat, and are one level in the file.
func TestANoteUnderACutWithOneLevelHasTheCoarseBit(t *testing.T) {
	flat := ymxs.Detune{Name: "flat", Entries: []int{0, 5, 0, 9}}
	start := func(first, last int) ymxs.Row {
		out := tuned(1, toneA, 1000, 1)
		out.Change.Cut = &ymxs.Cut{First: first, Last: last}
		return alone(ymxs.TimerA, out)
	}
	for _, one := range []struct {
		rows   []int
		repeat int
		first  ymxs.Row
		last   ymxs.Row
		coarse bool
	}{
		{[]int{0, 0, 1, 3}, 0, start(0, 1), start(0, 1), true},
		{[]int{0, 0, 1, 3}, 0, start(1, 2), start(1, 2), false},
		{[]int{0, 0, 1, 3}, 0, start(2, 2), start(2, 2), true},
		{[]int{0, 0, 1, 3}, 1, start(1, 2), start(1, 2), false},
		{[]int{0, 0, 1, 3}, 1, start(1, 2), start(0, 1), true},
		{[]int{0, 0, 1, 3}, 1, start(2, 2), start(2, 3), true},
		{[]int{0, 2, 1, 3}, 0, start(0, 1), start(0, 1), true},
	} {
		made := madeOf(t, pitched([]ymxs.Source{levels("steps", one.rows...)},
			[]ymxs.Detune{flat}, one.repeat, one.first, alone(ymxs.TimerA, noted(1001)), one.last))
		expectCells(t, made, 0, 1, 0, 1001, one.coarse)
	}
}

// A cut of a source of one row is the whole source, which has two rows in the
// file. The tune is version 17.
func TestACutOfASourceOfOneRowIsTheWholeSource(t *testing.T) {
	first := ymxs.Cut{First: 0, Last: 0}
	start := tuned(1, toneA, 1000, 1)
	start.Change.Cut = &first
	made := madeOf(t, pitched([]ymxs.Source{levels("flat", 1)}, []ymxs.Detune{up}, 0,
		alone(ymxs.TimerA, start), alone(ymxs.TimerA, ymxs.Recut(first))))
	expectSame(t, "the cuts of the tune", made.Columns.Effects&(ymxr.Cuts|ymxr.PitchCuts), 0)
	expectSame(t, "the flag of the pair", made.Columns.Pitch.Pairs[0].Cuts, false)
	expectUnset(t, made, 0, 1)
}

// The place in a source of one row is 0, and the file has two rows for it. A
// start after it without placeReset therefore has the bit in the file.
func TestAStartAfterASourceOfOneRowResetsThePlace(t *testing.T) {
	keeps := tuned(1, toneA, 1000, 1)
	keeps.Change.PlaceReset = false
	one := tuned(2, toneA, 1000, 1)
	one.Change.PlaceReset = false
	tune := pitched([]ymxs.Source{wave, levels("one", 1)}, []ymxs.Detune{up}, 4,
		alone(ymxs.TimerA, keeps), // the first start of the timer, at place 0
		alone(ymxs.TimerA, one),
		alone(ymxs.TimerA, keeps),
		alone(ymxs.TimerA, keeps))
	for _, name := range []string{"one", ""} {
		tune.Sources[1].Name = name
		column := madeOf(t, tune).Columns.Column
		for row, place := range []int{0, 0, ymxr.PlaceReset, 0} {
			expectSame(t, fmt.Sprintf("bit 5 of row %d", row),
				int(cell(column, 2, row))&ymxr.PlaceReset, place)
		}
	}
	tune.Sources[1].Name = "one"
	tune.Table = ymxs.Repeating([]ymxs.Row{alone(ymxs.TimerA, keeps),
		alone(ymxs.TimerA, keeps), alone(ymxs.TimerA, one)}, 1)
	expectSame(t, "the error", lineOf(t, tune), "row 1: Timer A starts on pitchToneA without"+
		" placeReset, in one pass after the source one of one row and in the other after a"+
		" longer one, and a source of one row has two in the file")
}

// A tune in which a sample uses the source of another one has the pitch
// columns and the block of the tune before that. The start of the sample sets
// the level part for the next start on its timer.
func TestATuneWithASharedSampleHasTheSamePitches(t *testing.T) {
	row := func(first, second ymxs.Operation) ymxs.Row {
		return ymxs.Row{Operations: map[ymxs.Timer]ymxs.Operation{ymxs.TimerA: first,
			ymxs.TimerB: second}}
	}
	change := noted(1001)
	change.Detune = detuned(2).Detune
	tune := pitched([]ymxs.Source{wave, sampleOf(schema.ShareLeast, 0),
		sampleOf(schema.ShareLeast, 2)}, []ymxs.Detune{up, wide}, 1,
		row(tuned(1, toneA, 1000, 2), play(2, ymxs.R9, 0)),
		row(change, through(play(3, ymxs.R9, 0), 1, 0)),
		row(tuned(1, toneA, 900, 1), tuned(1, toneB, 1000, 1)))
	shared, replaced := schema.Share(tune)
	expectSame(t, "the number of samples", replaced, 1)
	made, other := madeOf(t, shared), madeOf(t, tune)
	expectSame(t, "the block", made.Columns.Pitch, other.Columns.Pitch)
	for row, detune := range []int{0, 0, 1} {
		expectSame(t, fmt.Sprintf("the pitch columns of row %d", row), pitchCells(made, 0, row),
			pitchCells(other, 0, row))
		expectByte(t, fmt.Sprintf("the detune of row %d", row), pitchCells(made, 0, row)[0],
			byte(detune))
	}
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes,
		[][]int{wide.Entries, up.Entries, {-10, -10, 0}})
}

// A tune with scales, detunes and notes, but without a start on a pitch target,
// has the file of the tune without them.
func TestATuneWithoutAStartOnAPitchTargetHasTheSameFile(t *testing.T) {
	start := strike(2, by4, 100)
	plain := waved(1, alone(ymxs.TimerA, start), alone(ymxs.TimerA, bend(90)))
	plain.ToneScale, plain.BuzzerScale, plain.Detunes = nil, nil, nil
	start.Change.Note, start.Change.Detune = noted(7).Note, detuned(1).Detune
	change := bend(90)
	change.Note = noted(8).Note
	with := waved(1, alone(ymxs.TimerA, start), alone(ymxs.TimerA, change))
	expect(t, "the file", converted(t, with), converted(t, plain))
}

// Each of these tunes is an error of the converter.
func TestTheErrorsOfAPitchTarget(t *testing.T) {
	keeps := tuned(1, toneA, 1000, 1)
	keeps.Change.PlaceReset = false
	square := strike(2, by4, 100)
	square.Change.PlaceReset = false
	untargeted := tuned(1, nil, 1000, 1)
	unnoted := tuned(1, toneA, 1000, 1)
	unnoted.Change.Note = nil
	low := make([]int, 65)
	nine := ymxs.Source{Name: "saw"}
	var rows [][]int
	for level := range 9 {
		rows = append(rows, []int{level, 8})
	}
	nine.Table = ymxs.Repeating(rows, 0)
	steps := ymxs.Detune{Name: "steps", Entries: []int{0, 1, 2, 3, 4, 5, 6, 7, 8}}
	sources := []ymxs.Source{wave, twelve, ymxs.OnceSource("hit", []int{0, 1}),
		ymxs.RepeatingSource("late", []int{0, 1, 2}, 1), levels("long", low...), nine}
	pitch := alone(ymxs.TimerA, tuned(1, toneA, 1000, 1))
	stop := alone(ymxs.TimerA, ymxs.Stop{})
	volume := alone(ymxs.TimerA, strike(2, by4, 100))
	registers := func(out ymxs.Row, values map[ymxs.Register]int) ymxs.Row {
		out.Registers = values
		return out
	}
	sync := ymxs.Row{Syncs: [3]bool{true, false, false}}
	r0 := map[ymxs.Register]int{ymxs.R0: 5}
	count := 100
	copies := alone(ymxs.TimerA, ymxs.Start{Source: ymxs.Frame,
		Target: ymxs.Setting(ymxs.R0), Change: ymxs.Change{Prescaler: &by10, Count: &count,
			PlaceReset: true}})
	for _, one := range []struct {
		line   string
		repeat int
		rows   []ymxs.Row
	}{
		{"the source hit runs on pitchToneA and plays once, and a source there repeats from" +
			" row 0", 0, []ymxs.Row{alone(ymxs.TimerA, tuned(3, toneA, 1000, 1))}},
		{"the source late runs on pitchToneB and repeats from row 1, and a source there" +
			" repeats from row 0", 0, []ymxs.Row{alone(ymxs.TimerA, tuned(4, toneB, 1000, 1))}},
		{"the source long runs on pitchToneA and has 65 rows, and a source there is 64 rows" +
			" at most", 0, []ymxs.Row{alone(ymxs.TimerA, tuned(5, toneA, 1000, 1))}},
		{"the source saw runs on pitchBuzzer with 9 levels, and a source there has 8 levels" +
			" at most", 0, []ymxs.Row{alone(ymxs.TimerA, tuned(6, buzzer, 1000, 4))}},
		{"row 2: Timer A starts on setR8 without placeReset after a source on pitchToneA, and" +
			" a start between a pitch target and another one needs placeReset", 0,
			[]ymxs.Row{pitch, stop, alone(ymxs.TimerA, square)}},
		{"row 0: Timer A starts on pitchToneA without placeReset after a source on setR8, and" +
			" a start between a pitch target and another one needs placeReset", 0,
			[]ymxs.Row{alone(ymxs.TimerA, keeps), volume}},
		{"row 1: Timer A starts on the target the timer keeps, pitchToneA in the first pass" +
			" and setR8 in the loop, and a start on a pitch target has one target", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, untargeted), volume}},
		{"row 1: Timer A plays at the note the timer keeps, 1000 in the first pass and 900 in" +
			" the loop, and a row has one for both: set the note and the detune in this row", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, detuned(2)), alone(ymxs.TimerA, noted(900))}},
		{"row 1: Timer A plays at the detune the timer keeps, 1 in the first pass and 2 in the" +
			" loop, and a row has one for both: set the note and the detune in this row", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, noted(900)), alone(ymxs.TimerA, detuned(2))}},
		{"row 1: Timer A plays at the note the timer keeps, 1000 in the first pass and 900 in" +
			" the loop, and a row has one for both: set the note and the detune in this row", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, unnoted), alone(ymxs.TimerA, noted(900))}},
		{"row 1: Timer A changes the note or the detune of a source on pitchToneA that runs in" +
			" one pass alone, and a row of the file does so in both or in neither", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, noted(900)), stop}},
		{"row 1: the row sets R0 while Timer A plays on pitchToneA in one pass alone, and a" +
			" row of the file does so in both or in neither", 1,
			[]ymxs.Row{pitch, registers(ymxs.Row{}, r0), stop}},
		{"row 1: the row syncs voice A while Timer A plays on pitchToneA in one pass alone," +
			" and a row of the file does so in both or in neither", 1,
			[]ymxs.Row{volume, sync, pitch}},
		{"row 1: Timer A changes the mapping of an effect that is on a pitch target in one" +
			" pass alone, and a row of the file does so in both or in neither", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, ymxs.Remap(map[ymxs.Register]int{ymxs.R8: 1})),
				alone(ymxs.TimerA, ymxs.Start{Source: 2, Target: ymxs.Setting(ymxs.R8),
					Change: ymxs.Change{PlaceReset: true,
						Mapping: map[ymxs.Register]int{ymxs.R8: 2}}})}},
		{"row 1: Timer A changes the cut of an effect that is on a pitch target in one pass" +
			" alone, and a row of the file does so in both or in neither", 1,
			[]ymxs.Row{volume, alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: 0, Last: 0})),
				pitch, stop}},
		{"row 1: Timer A changes the cut of an effect that is on a pitch target in one pass" +
			" alone, and a row of the file does so in both or in neither", 1,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: 1, Last: 2})),
				stop}},
		{"row 2: copy from frame or a sync reads R0, whose value the file leaves out because a" +
			" source on a pitch target ran on it: set R0 in this row", 2,
			[]ymxs.Row{registers(pitch, r0), stop, copies,
				{Registers: map[ymxs.Register]int{ymxs.R0: 9}}}},
	} {
		tune := pitched(sources, []ymxs.Detune{up, wide, down, steps}, one.repeat, one.rows...)
		expectSame(t, "the error", lineOf(t, tune), one.line)
	}
}

// It is an error if two timers write a register of the period of a pitch
// target, and both are known to run. A source that plays once can end earlier,
// and a deferred start can come later. The shape of the buzzer is in every tick,
// so another timer can write R13.
func TestTwoTimersOnThePeriodOfAPitchTarget(t *testing.T) {
	const a, b, d = ymxs.TimerA, ymxs.TimerB, ymxs.TimerD
	type row = map[ymxs.Timer]ymxs.Operation
	plays := func(source int, target ymxs.Target) ymxs.Start {
		start := tuned(source, target, 1000, 1)
		start.Change.Note, start.Change.Detune = nil, nil
		return start
	}
	defers := func(source int, target ymxs.Target) ymxs.Start {
		start := plays(source, target)
		start.Deferred = true
		return start
	}
	pitch, stop := tuned(1, toneA, 1000, 1), ymxs.Stop{}
	waits := deferred(pitch)
	r0, r1, r8 := ymxs.Setting(ymxs.R0), ymxs.Setting(ymxs.R1), ymxs.Setting(ymxs.R8)
	tune := func(repeat int, rows ...row) ymxs.Tune {
		var out []ymxs.Row
		for _, one := range rows {
			out = append(out, ymxs.Row{Operations: one})
		}
		saw := ymxs.Source{Name: "saw", Table: ymxs.Repeating([][]int{{0, 8}, {2, 10}}, 0)}
		return pitched([]ymxs.Source{wave, twelve, ymxs.OnceSource("hit", []int{0, 1}), saw},
			[]ymxs.Detune{up}, repeat, out...)
	}
	for _, one := range []struct {
		line string
		tune ymxs.Tune
	}{
		{"row 0: Timer A plays on pitchToneA while Timer B runs on pitchToneA, and both write R0",
			tune(0, row{a: pitch, b: pitch})},
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR1, and both write R1",
			tune(0, row{a: pitch}, row{b: plays(2, r1)})},
		{"row 1: Timer D plays on pitchBuzzer while Timer B runs on setR12, and both write R12",
			tune(0, row{b: plays(2, ymxs.Setting(ymxs.R12))}, row{d: tuned(4, buzzer, 1000, 1)})},
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR0, and both write R0",
			tune(0, row{a: pitch}, row{b: plays(3, r0)})},
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR0, and both write R0",
			tune(0, row{b: plays(ymxs.Frame, r0)}, row{a: pitch})},
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR0, and both write R0",
			tune(0, row{b: plays(2, r0)}, row{a: pitch, b: defers(2, r8)})},
		// The source before a deferred start runs in the row of that start, and a
		// deferred start on a pitch target has come one row later.
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR0, and both write R0",
			tune(0, row{a: pitch}, row{a: defers(2, r8), b: plays(2, r0)}, row{b: stop})},
		{"row 2: Timer A plays on pitchToneA while Timer B runs on setR0, and both write R0",
			tune(0, row{a: plays(2, r8)}, row{a: waits, b: plays(2, r0)}, row{}, row{b: stop})},
		// only in the loop
		{"row 1: Timer A plays on pitchToneA while Timer B runs on setR1, and both write R1",
			tune(0, row{}, row{a: pitch}, row{a: stop, b: plays(2, r1)})},
	} {
		expectSame(t, "the error", lineOf(t, one.tune),
			one.line+", which this version leaves to a later one (SPEC.md section 8)")
	}
	restored := tune(3, row{b: plays(2, r0)}, row{a: pitch}, row{})
	rows := ymxs.Rows(restored)
	rows[0].Claims[b], rows[1].Restores[b] = true, true
	for _, one := range []ymxs.Tune{
		tune(1, row{b: plays(3, r0)}, row{a: pitch}),
		tune(0, row{b: plays(2, ymxs.Setting(ymxs.R13)), d: tuned(4, buzzer, 1000, 1)}),
		tune(0, row{b: plays(2, r0)}, row{a: pitch, b: stop}, row{a: stop}),
		tune(0, row{b: plays(2, r8)}, row{b: defers(2, r0)}, row{a: pitch}, row{a: stop, b: stop}),
		tune(0, row{a: plays(2, r8)}, row{a: waits, b: plays(2, r0)}, row{b: stop}),
		tune(0, row{a: pitch}, row{a: defers(2, r8)}, row{b: plays(2, r0)}, row{b: stop}),
		restored,
	} {
		madeOf(t, one)
	}
}

// many returns a tune in which each source plays with this number of detunes of
// 16 levels, which are all different.
func many(sources, detunes int) ymxs.Tune {
	all := make([]int, 16)
	for level := range all {
		all[level] = level
	}
	var list []ymxs.Source
	var steps []ymxs.Detune
	var rows []ymxs.Row
	for source := range sources {
		list = append(list, levels(fmt.Sprintf("source %d", source+1), all...))
		for detune := range detunes {
			entries := slices.Clone(all)
			entries[15] += detune
			entries[0] -= source
			steps = append(steps, ymxs.Detune{Name: fmt.Sprint(len(steps) + 1), Entries: entries})
			rows = append(rows, alone(ymxs.TimerA, detuned(len(steps))))
			if detune == 0 {
				rows[len(rows)-1] = alone(ymxs.TimerA, tuned(source+1, toneA, 1000, len(steps)))
			}
		}
	}
	return pitched(list, steps, len(rows), rows...)
}

// A list has at most 256 detunes, a pitch block is at most 65,535 bytes, and a
// detune begins at most 32,767 bytes after its list.
func TestTheLimitsOfThePitchBlock(t *testing.T) {
	made := madeOf(t, many(3, 256))
	expectSame(t, "the detunes of a list", len(made.Columns.Pitch.Lists[2]), 256)
	read, err := ymxr.Read(file(t, made))
	if err != nil {
		t.Fatal(err)
	}
	expectSame(t, "the block of the file", read.Pitch, made.Columns.Pitch)
	const full = "the source source 1 runs on pitchToneA with more than 256 detunes, and the" +
		" number of a detune is one byte"
	expectSame(t, "the error of 257 detunes", lineOf(t, many(1, 257)), full)
	// Source 1 also runs in the repeat row, but only in the loop.
	tune := many(1, 256)
	tune.Sources = append(tune.Sources, levels("other", 0, 15))
	tune.Detunes = append(tune.Detunes, ymxs.Detune{Name: "last", Entries: make([]int, 16)})
	tune.Table = ymxs.Repeating(append(ymxs.Rows(tune),
		alone(ymxs.TimerA, tuned(2, toneA, 1000, 1)), alone(ymxs.TimerA, detuned(257)),
		alone(ymxs.TimerA, tuned(1, toneA, 1000, 1))), 257)
	expectSame(t, "the error of 257 detunes in the loop", lineOf(t, tune), full)
	expectSame(t, "the error of the lists", lineOf(t, many(4, 256)),
		"the pitch block of the tune has a detune 32768 bytes after the start of its list, and"+
			" a list reaches 32767 bytes")
	expectSame(t, "the error of the block", lineOf(t, many(8, 256)),
		"the pitch block of the tune is 69720 bytes, and a pitch block is 65535 bytes at most")
}
