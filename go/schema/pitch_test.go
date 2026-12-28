package schema_test

import (
	"bytes"
	"fmt"
	"hash/crc32"
	"reflect"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests are about the pitch targets, 31 to 34 (SPEC.md 1.14, 3.7). Each
// of the first ones is about a rule or an error of the converter. The last
// ones play random tunes.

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
// lowest first. Two levels with one entry in each detune become one.
func TestTheLevelsOfAToneAreInTheOrderOfTheirEntries(t *testing.T) {
	source := levels("wave", 0, 1, 2, 3, 4)
	made := madeOf(t, pitched([]ymxs.Source{source}, []ymxs.Detune{
		{Name: "one", Entries: []int{9, 4, 4, -3, 9}},
		{Name: "two", Entries: []int{8, 5, 5, 5, 8}},
	}, 0, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), alone(ymxs.TimerA, detuned(2))))
	expect(t, "the source", made.Sources.At(1).Columns[0], []byte{2, 1, 1, 0, 0x82})
	expectSame(t, "the detunes", made.Columns.Pitch.Detunes, [][]int{{-3, 4, 9}, {5, 5, 8}})
	expectSame(t, "the number of levels", made.Columns.Pitch.Pairs[0].Levels, 3)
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
// a second level in its detunes, with the same entry. No tick of such a source
// writes a period, so each row that sets a note has the coarse bit.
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
	tune.Table = ymxs.Repeating([]ymxs.Row{{}, alone(ymxs.TimerA, tuned(1, toneA, 1000, 1)), {},
		alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: 0, Last: 0}))}, 1)
	padded, frames = ymxr.PadToUnit(tune, 2, report.Quiet())
	_, err = schema.Padded(padded, frames)
	expectSame(t, "the error", fmt.Sprint(err), "row 3: pitchToneA runs under a cut, which this"+
		" version leaves to a later one (SPEC.md section 8)")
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
	column := madeOf(t, tune).Columns.Column
	for row, place := range []int{0, 0, ymxr.PlaceReset, 0} {
		expectSame(t, fmt.Sprintf("bit 5 of row %d", row),
			int(cell(column, 2, row))&ymxr.PlaceReset, place)
	}
	tune.Table = ymxs.Repeating([]ymxs.Row{alone(ymxs.TimerA, keeps),
		alone(ymxs.TimerA, keeps), alone(ymxs.TimerA, one)}, 1)
	expectSame(t, "the error", lineOf(t, tune), "row 1: Timer A starts on pitchToneA without"+
		" placeReset, in one pass after the source one of one row and in the other after a"+
		" longer one, and a source of one row has two in the file")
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
	const later = ", which this version leaves to a later one (SPEC.md section 8)"
	part := tuned(1, toneA, 1000, 1)
	part.Change.Cut = &ymxs.Cut{First: 0, Last: 1}
	deferred := tuned(1, toneA, 1000, 1)
	deferred.Deferred = true
	waits := strike(2, by4, 100)
	waits.Deferred = true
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
		{"row 1: pitchToneA runs under a cut" + later, 0,
			[]ymxs.Row{{}, alone(ymxs.TimerA, part)}},
		{"row 1: pitchToneA runs under a cut" + later, 0,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, ymxs.Recut(ymxs.Cut{First: 1, Last: 2}))}},
		{"row 0: pitchToneA starts deferred" + later, 0,
			[]ymxs.Row{alone(ymxs.TimerA, deferred)}},
		{"row 1: Timer A defers a start while a source on pitchToneA runs" + later, 0,
			[]ymxs.Row{pitch, alone(ymxs.TimerA, waits)}},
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
		{"row 2: copy from frame or a sync reads R0, whose value the file leaves out because a" +
			" source on a pitch target ran on it: set R0 in this row", 2,
			[]ymxs.Row{registers(pitch, r0), stop, copies,
				{Registers: map[ymxs.Register]int{ymxs.R0: 9}}}},
	} {
		tune := pitched(sources, []ymxs.Detune{up, wide, down, steps}, one.repeat, one.rows...)
		expectSame(t, "the error", lineOf(t, tune), one.line)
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
	expectSame(t, "the error of 257 detunes", lineOf(t, many(1, 257)),
		"the source source 1 runs on pitchToneA with more than 256 detunes, and the number of a"+
			" detune is one byte")
	expectSame(t, "the error of the lists", lineOf(t, many(4, 256)),
		"the pitch block of the tune has a detune 32768 bytes after the start of its list, and"+
			" a list reaches 32767 bytes")
	expectSame(t, "the error of the block", lineOf(t, many(8, 256)),
		"the pitch block of the tune is 69716 bytes, and a pitch block is 65535 bytes at most")
}

// dice returns the numbers of a sequence that depends on its first value, the
// same as in the Java test.
type dice struct {
	state uint32
}

// below returns the next number, from 0 to most - 1.
func (d *dice) below(most int) int {
	d.state = d.state*1664525 + 1013904223
	return int(d.state>>16) % most
}

// one reports whether a throw with this number of faces is 0.
func (d *dice) one(faces int) bool {
	return d.below(faces) == 0
}

// randomTune returns a tune in which the timers start sources on pitch targets
// and on volumes, and copy from frame on the tones, and change them.
func randomTune(d *dice) ymxs.Tune {
	tune := ymxs.Tune{Title: "random", Writer: "PitchTest", Rate: 50,
		Transformations: []ymxs.Transformation{half, third}}
	tune.ToneScale = &ymxs.Scale{Period: (1000+d.below(3000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	tune.BuzzerScale = &ymxs.Scale{Period: (100+d.below(60000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	randomDetunes(d, &tune)
	tones, buzzers, volumes := randomSources(d, &tune)
	// The targets of the timers A to D. A timer has two in the second and the
	// third set.
	targets := [][4][]ymxs.Target{
		{{toneA}, {toneB}, {ymxs.PitchTone{Voice: ymxs.VoiceC}}, {buzzer}},
		{{toneA, toneB}, {ymxs.PitchTone{Voice: ymxs.VoiceC}}, {buzzer}, nil},
		{{toneA, buzzer}, {toneB}, nil, {ymxs.PitchTone{Voice: ymxs.VoiceC}}},
	}[d.below(3)]
	size := 1 + d.below(24)
	repeat := size
	if !d.one(4) {
		repeat = d.below(size)
	}
	// Timer A can be one that the tune claims in row 0 and restores in the last
	// row.
	claims := (repeat == size || repeat == 0) && d.one(4)
	rows := make([]ymxs.Row, size)
	kept := [4]ymxs.Kept{}
	for f := range rows {
		row := &rows[f]
		row.Operations = map[ymxs.Timer]ymxs.Operation{}
		row.Registers = map[ymxs.Register]int{}
		for _, timer := range ymxs.Timers {
			if d.one(3) {
				operation := randomOperation(d, &tune, kept[timer], targets[timer], timer, tones,
					buzzers, volumes)
				row.Operations[timer] = operation
				kept[timer] = kept[timer].After(operation)
			}
		}
		for d.one(3) {
			register := ymxs.Registers[d.below(14)]
			if n := ymxs.Number(register); n < 6 || n >= 11 {
				row.Registers[register] = d.below(ymxs.Most(register) + 1)
			}
		}
		if d.one(12) {
			row.Syncs[d.below(3)] = true
		}
		row.Claims[ymxs.TimerA] = claims && f == 0
		row.Restores[ymxs.TimerA] = claims && f == size-1
	}
	if repeat < size {
		tune.Table = ymxs.Repeating(rows, repeat)
	} else {
		tune.Table = ymxs.Once(rows)
	}
	return tune
}

// randomDetunes adds 1 to 6 detunes of 16 levels. Most of them have the levels
// in one order.
func randomDetunes(d *dice, tune *ymxs.Tune) {
	order := make([]int, 16)
	for level := range order {
		order[level] = level
	}
	if d.one(2) {
		for left := 15; left > 0; left-- {
			at := d.below(left + 1)
			order[left], order[at] = order[at], order[left]
		}
	}
	for number := range 1 + d.below(6) {
		entries, here, step := make([]int, 16), -d.below(1500), 1+d.below(100)
		for _, level := range order {
			entries[level] = here
			if !d.one(4) {
				here += d.below(step)
			}
		}
		if d.one(20) {
			entries[0], entries[1] = entries[1], entries[0]
		}
		tune.Detunes = append(tune.Detunes, ymxs.Detune{Name: fmt.Sprintf("detune %d", number+1),
			Entries: entries})
	}
}

// randomSources adds sources and returns the numbers of those for a tone, for
// the buzzer and for a volume.
func randomSources(d *dice, tune *ymxs.Tune) (tones, buzzers, volumes []int) {
	add := func(rows [][]int, once bool) int {
		table := ymxs.Repeating(rows, 0)
		if once {
			table = ymxs.Once(rows)
		}
		tune.Sources = append(tune.Sources, ymxs.Source{
			Name: fmt.Sprintf("source %d", len(tune.Sources)+1), Table: table})
		return len(tune.Sources)
	}
	size := func() int {
		if d.one(5) {
			return 1
		}
		return 1 + d.below([]int{4, 12, 64}[d.below(3)])
	}
	for range 1 + d.below(3) {
		rows, most := make([][]int, size()), 1+d.below(16)
		for r := range rows {
			rows[r] = []int{d.below(most)}
		}
		tones = append(tones, add(rows, false))
	}
	for range 1 + d.below(2) {
		rows, most := make([][]int, size()), 1+d.below(8)
		for r := range rows {
			rows[r] = []int{d.below(most), 8 + d.below(8)}
		}
		buzzers = append(buzzers, add(rows, false))
	}
	for once := range 2 {
		rows := make([][]int, 2+d.below(6))
		for r := range rows {
			rows[r] = []int{d.below(16)}
		}
		volumes = append(volumes, add(rows, once == 1))
	}
	return tones, buzzers, volumes
}

// randomOperation returns an operation for a timer that keeps these values. A
// start has a value that the timer does not keep yet, and leaves out some of
// the others.
func randomOperation(d *dice, tune *ymxs.Tune, kept ymxs.Kept, targets []ymxs.Target,
	timer ymxs.Timer, tones, buzzers, volumes []int) ymxs.Operation {
	note, detune := 1500+d.below(8000), 1+d.below(len(tune.Detunes))
	if kept.Note != nil && !d.one(3) {
		note = min(9500, max(1500, *kept.Note+d.below(41)-20))
	}
	count := 50 + d.below(100)
	var change ymxs.Change
	throw := d.below(10)
	if throw < 5 {
		start := ymxs.Start{Target: ymxs.Setting(ymxs.Registers[8+int(timer)%3]),
			Source: volumes[d.below(2)]}
		if throw < 4 && len(targets) > 0 {
			start.Target = targets[d.below(len(targets))]
			start.Source = tones[d.below(len(tones))]
			if start.Target == ymxs.Target(buzzer) {
				start.Source = buzzers[d.below(len(buzzers))]
			}
			if kept.Note == nil || !d.one(5) {
				change.Note = &note
			}
			if kept.Detune == nil || !d.one(5) {
				change.Detune = &detune
			}
		} else if voice, tone := voiceOf(targets); tone && d.one(3) {
			start.Source, start.Target = ymxs.Frame, ymxs.SetTone{Voice: voice}
			change.Mapping = map[ymxs.Register]int{ymxs.Coarse(voice): ymxs.Identity}
		} else {
			start.Deferred = d.one(6)
			if d.one(4) {
				change.Mapping = map[ymxs.Register]int{ymxs.Registers[8+int(timer)%3]: d.below(3)}
			}
			if d.one(4) {
				change.Cut = &ymxs.Cut{First: 0, Last: d.below(2)}
			}
		}
		if kept.Prescaler == nil || !d.one(3) {
			change.Prescaler, change.Count = &by10, &count
		}
		change.TimerReset, change.PlaceReset = d.one(2), !d.one(4)
		start.Change = change
		if kept.Target != nil && kept.Target == start.Target && d.one(2) {
			start.Target = nil
		}
		return start
	}
	switch throw {
	case 5, 6:
		change.Note = &note
	case 7:
		change.Detune = &detune
	case 8:
		change.Note, change.Detune = &note, &detune
		change.PlaceReset = d.one(3)
	default:
		if d.one(3) {
			return ymxs.Stop{}
		}
		change.Count, change.PlaceReset = &count, d.one(3)
		if d.one(4) {
			change.Mapping = map[ymxs.Register]int{ymxs.R1: 1}
		}
		if d.one(6) {
			change.Cut = &ymxs.Cut{First: 0, Last: 0}
		}
	}
	return change
}

// voiceOf returns the voice of the first of these targets, and whether it is a
// tone.
func voiceOf(targets []ymxs.Target) (ymxs.Voice, bool) {
	if len(targets) == 0 {
		return ymxs.VoiceA, false
	}
	tone, is := targets[0].(ymxs.PitchTone)
	return tone.Voice, is
}

// tunePlayer has the effects of a tune on the pitch targets as YMXS defines
// them (YMXS, SPEC.md 3.10): for each timer the source that runs, or nil, its
// place, and the kept values. copies has the first register of a tone that
// copy from frame writes, or -1.
type tunePlayer struct {
	tune    ymxs.Tune
	rows    []ymxs.Row
	at      int
	kept    [4]ymxs.Kept
	source  [4]*ymxs.Source
	place   [4]int
	copies  [4]int
	periods map[ymxs.Target][]int
}

func playerOf(tune ymxs.Tune) *tunePlayer {
	out := &tunePlayer{tune: tune, rows: ymxs.Rows(tune), copies: [4]int{-1, -1, -1, -1},
		periods: map[ymxs.Target][]int{}}
	for _, target := range []ymxs.Target{toneA, toneB, ymxs.PitchTone{Voice: ymxs.VoiceC},
		buzzer} {
		out.periods[target] = ymxs.Periods(*ymxs.ScaleOf(tune, target), ymxs.LastNote+1)
	}
	return out
}

// row plays the operations of the next row, and returns it. If the row starts a
// pitch source or resets its place, the effect writes a period at the frame.
func (p *tunePlayer) row() (row ymxs.Row, writes [4]bool) {
	row = p.rows[p.at]
	for _, one := range ymxs.Operations(row) {
		x := one.Timer
		p.kept[x] = p.kept[x].After(one.Operation)
		switch o := one.Operation.(type) {
		case ymxs.Stop:
			p.source[x], p.copies[x] = nil, -1
		case ymxs.Start:
			p.source[x], p.copies[x] = nil, -1
			if o.Source == ymxs.Frame {
				p.copies[x] = ymxs.Number(ymxs.TargetRegisters(p.kept[x].Target)[0])
			}
			if ymxs.IsPitch(p.kept[x].Target) {
				source := p.tune.Sources[o.Source-1]
				p.source[x], writes[x] = &source, true
				p.place[x] %= ymxs.SourceSize(source)
			}
			if o.Change.PlaceReset {
				p.place[x] = 0
			}
		case ymxs.Change:
			if o.PlaceReset && p.source[x] != nil {
				p.place[x], writes[x] = 0, true
			}
		}
	}
	if p.at++; p.at == len(p.rows) {
		if repeat, repeats := p.tune.Table.Repeat(); repeats {
			p.at = repeat
		}
	}
	return row, writes
}

// period returns the period and the shape for the row that is back rows before
// the place of the timer.
func (p *tunePlayer) period(x ymxs.Timer, back int) (int, int) {
	rows := p.source[x].Table.Rows
	row := rows[(p.place[x]+len(rows)-back)%len(rows)]
	entry := *p.kept[x].Note + p.tune.Detunes[*p.kept[x].Detune-1].Entries[row[0]]
	return p.periods[p.kept[x].Target][entry], row[len(row)-1]
}

// filePlayer reads a tune file as the player does (SPEC.md 1.14, 3.7, 4.3). It
// reads the pitch block from the bytes of the file. For each effect it has the
// target, the source, or 0, the place and the periods of the levels, whose high
// bytes stay as they are in a row without the coarse bit.
type filePlayer struct {
	t         *testing.T
	file      []byte
	read      ymxr.File
	pitch     int
	at        int
	target    [4]int
	source    [4]int
	place     [4]int
	pair      [4]int
	low, high [4][]int

	// registers has the registers of the chip, and frame the values that the
	// rows last set (SPEC.md 3.1.7).
	registers, frame [14]int
}

func readerOf(t *testing.T, file []byte) *filePlayer {
	t.Helper()
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	return &filePlayer{t: t, file: file, read: read, pitch: ymxr.GetLong(file, 28)}
}

// column returns the value of a column in the row that is next.
func (p *filePlayer) column(c int) int {
	return int(p.read.Table.Column(c)[p.at])
}

// sets reports whether the table has this column and the row sets it.
func (p *filePlayer) sets(c int) bool {
	return c >= 0 && p.column(c) >= 0x80
}

// copies reports whether effect i is copy from frame on register n of a tone.
func (p *filePlayer) copies(i, n int) bool {
	return p.read.Effects&ymxr.Copies != 0 && p.source[i] == len(p.read.Sources)+1 && n < 6 &&
		p.target[i] == ymxs.TargetNumber(ymxs.SetTone{Voice: ymxs.Voice(n / 2)})
}

// level returns the level and the shape of the row that is back rows before the
// place of effect i.
func (p *filePlayer) level(i, back int) (int, int) {
	values := p.read.Sources[p.source[i]-1].Column(0)
	value := int(values[(p.place[i]+len(values)-back)%len(values)]) & 0x7F
	if p.target[i] == 34 {
		return value >> 4, value & 15
	}
	return value, 0
}

// write writes the period of the row that is back rows before the place. If
// all is false, it is a tick: it leaves out a level equal to the one before it,
// and a high byte equal to that of the level before it.
func (p *filePlayer) write(i, back int, all bool) {
	level, shape := p.level(i, back)
	last, _ := p.level(i, back+1)
	register := [4]int{0, 2, 4, 11}[p.target[i]-31]
	if all || level != last || p.target[i] == 34 {
		p.registers[register] = p.low[i][level]
	}
	if all || p.high[i][level] != p.high[i][last] {
		p.registers[register+1] = p.high[i][level]
	}
	if !all && p.target[i] == 34 {
		p.registers[13] = shape
	}
}

// fill reads the note and the detune of the row, and sets the periods of the
// levels.
func (p *filePlayer) fill(i, number, note int, coarse bool) {
	pair := p.pair[i]
	scale := p.pitch
	if p.target[i] == 34 {
		scale += 8
	}
	periods := ymxs.Periods(ymxs.Scale{Period: ymxr.GetLong(p.file, scale),
		Octave: ymxr.GetWord(p.file, scale+6)}, ymxr.GetWord(p.file, scale+4))
	list := p.pitch + ymxr.GetWord(p.file, pair+4)
	if number >= ymxr.GetWord(p.file, pair+6) {
		p.t.Fatalf("row %d selects detune %d of effect %d, and its list has %d", p.at, number,
			i, ymxr.GetWord(p.file, pair+6))
	}
	here, detune := 2*note, list+ymxr.GetWord(p.file, list+2*number)
	levels := int(p.file[pair+3])
	low, high := make([]int, levels), make([]int, levels)
	for level := levels - 1; level >= 0; level-- {
		here = (here + ymxr.GetWord(p.file, detune)) & 0xFFFF
		detune += 2
		period := periods[here/2]
		low[level], high[level] = period&0xFF, period>>8
		if !coarse && p.high[i][level] != period>>8 {
			p.t.Fatalf("row %d changes the high byte of level %d on effect %d without the"+
				" coarse bit", p.at, level, i)
		}
	}
	p.low[i], p.high[i] = low, high
}

// row plays the next row of the file: the effects, the registers and the
// restores of the claim list. It reports the effects that write a period.
func (p *filePlayer) row() (writes [4]bool) {
	effects := p.read.Effects
	pitches := ymxr.PitchColumnOf(effects)
	for i := range 4 {
		target, source := p.column(14+4*i), p.column(15+4*i)
		control := p.column(16 + 4*i)
		if target >= 0x80 {
			p.target[i] = target & 0x7F
		}
		if source == 0x80 {
			p.source[i] = 0
		}
		starts := source > 0x80
		high := p.column(pitches + 4 + i)
		if starts {
			p.source[i], p.pair[i] = source&0x7F, 0
		} else if p.target[i] >= 31 && (p.sets(ymxr.MappingColumnOf(effects, i)) ||
			p.sets(ymxr.CutColumnOf(effects, i))) {
			p.t.Fatalf("row %d sets the mapping or the cut of effect %d, whose last source is on"+
				" a pitch target", p.at, i)
		}
		runs := p.source[i] != 0 && p.target[i] >= 31
		if set := high >= 0x80; set && !runs || !set && starts && runs {
			p.t.Fatalf("row %d: the set bit of effect %d is %v", p.at, i, set)
		}
		if !runs {
			continue
		}
		if starts {
			for n := range ymxr.GetWord(p.file, p.pitch+16) {
				pair := p.pitch + 20 + 8*n
				if int(p.file[pair]) == i && int(p.file[pair+1]) == p.source[i] &&
					int(p.file[pair+2]) == p.target[i]-31 {
					p.pair[i] = pair
				}
			}
			if p.pair[i] == 0 {
				p.t.Fatalf("row %d starts source %d on target %d, which is no pair of effect %d",
					p.at, p.source[i], p.target[i], i)
			}
			p.place[i] %= len(p.read.Sources[p.source[i]-1].Column(0))
		}
		if control >= 0x80 && control&ymxr.PlaceReset != 0 {
			p.place[i], writes[i] = 0, true
		}
		if high >= 0x80 {
			coarse := high&0x40 != 0
			if starts && !coarse {
				p.t.Fatalf("row %d starts a source on effect %d without the coarse bit", p.at, i)
			}
			p.fill(i, p.column(pitches+i), high&0x3F<<8|p.column(pitches+8+i), coarse)
			writes[i] = writes[i] || coarse
		}
		if writes[i] {
			p.write(i, 1, true)
		}
	}
	p.rowRegisters()
	for _, one := range p.read.Claims.Entries {
		if one.Row == p.at && one.Restore {
			p.source[one.Effect] = 0
		}
	}
	if p.at++; p.at == p.read.Table.Rows() {
		p.at = p.read.Table.Repeat()
	}
	return writes
}

// rowRegisters writes the registers that the row sets, and the periods of the
// voices that it syncs (SPEC.md 1.12).
func (p *filePlayer) rowRegisters() {
	for c := range 14 {
		value, sets := p.column(c), false
		if c < 13 && ymxr.BesideColumn[c] >= 0 {
			sets = value != 0 || p.column(ymxr.BesideColumn[c])&ymxr.BesideBit[c] != 0
		} else {
			value, sets = value&ymxs.Most(ymxs.Registers[c]), value >= 0x80
		}
		if !sets {
			continue
		}
		p.frame[c] = value
		if !p.copies(0, c) && !p.copies(1, c) && !p.copies(2, c) && !p.copies(3, c) {
			p.registers[c] = value
		}
	}
	for v := range 3 {
		syncs := p.column(1+2*v)&ymxr.Sync != 0
		for i := range 4 {
			if syncs && p.source[i] != 0 && p.target[i] == 31+v {
				p.t.Fatalf("row %d syncs voice %d, whose period effect %d writes", p.at, v, i)
			}
			syncs = syncs && !p.copies(i, 2*v)
		}
		if syncs {
			copy(p.registers[2*v:], p.frame[2*v:2*v+2])
		}
	}
}

// tick plays a tick of effect i.
func (p *filePlayer) tick(i int) {
	for n := 0; n < 6; n += 2 {
		if p.copies(i, n) {
			copy(p.registers[n:], p.frame[n:n+2])
			return
		}
	}
	p.write(i, 0, false)
	p.place[i] = (p.place[i] + 1) % len(p.read.Sources[p.source[i]-1].Column(0))
}

// playsThePitches plays the tune and its file in the first pass and in two
// more, with a random number of ticks after each row. After each tick the
// registers have the period of the tune. After a change without the coarse bit
// that can be one tick later: the first one with another period than the tick
// before it (YMXS, SPEC.md 3.10).
//
// A register that no source writes has the value of the last row or tick. That
// is not compared after a row that sets it while a source runs, because the
// file leaves the register out.
func playsThePitches(t *testing.T, d *dice, tune ymxs.Tune, file []byte) {
	t.Helper()
	want, got := playerOf(tune), readerOf(t, file)
	size := len(want.rows)
	frames := size
	if repeat, repeats := tune.Table.Repeat(); repeats {
		frames += 2 * (size - repeat)
	}
	var registers, last [14]int
	var known, late [14]bool
	for frame := range frames {
		row, writes := want.row()
		fills := got.row()
		for _, x := range ymxs.Timers {
			i := effectOf(x)
			if (want.source[x] != nil) != (got.source[i] != 0 && got.target[i] >= 31) &&
				!row.Restores[x] {
				t.Fatalf("frame %d: the pitch source of Timer %s runs in one of the two", frame,
					x)
			}
			if want.source[x] == nil {
				continue
			}
			n := ymxs.Number(ymxs.TargetRegisters(want.kept[x].Target)[0])
			period, _ := want.period(x, 1)
			if writes[x] || fills[i] {
				registers[n], registers[n+1] = period&0xFF, period>>8
				known[n], known[n+1], late[n] = true, true, false
			} else if registers[n] != period&0xFF {
				late[n], known[n], known[n+1] = true, false, false
			}
		}
		for _, one := range ymxs.Registered(row) {
			n := ymxs.Number(one.Register)
			last[n] = one.Value
			if n < 6 && slices.Contains(want.copies[:], n&^1) {
				continue
			}
			registers[n], known[n] = one.Value, true
			for _, x := range ymxs.Timers {
				if want.source[x] != nil && !row.Restores[x] && slices.Contains(
					ymxs.TargetRegisters(want.kept[x].Target), one.Register) {
					known[n] = n == 13
				}
			}
		}
		for v, voice := range ymxs.Voices {
			if row.Syncs[v] && !slices.ContainsFunc(ymxs.Timers[:], func(x ymxs.Timer) bool {
				return want.copies[x] == 2*v || want.source[x] != nil &&
					want.kept[x].Target == ymxs.Target(ymxs.PitchTone{Voice: voice})
			}) {
				copy(registers[2*v:], last[2*v:2*v+2])
				known[2*v], known[2*v+1] = true, true
			}
		}
		for n, value := range registers {
			if known[n] && got.registers[n] != value {
				t.Fatalf("frame %d: R%d is %d, and it is %d in the tune", frame, n,
					got.registers[n], value)
			}
		}
		for _, x := range ymxs.Timers {
			if row.Restores[x] {
				want.source[x], want.copies[x] = nil, -1
			}
		}
		for range d.below(4) * d.below(20) {
			x := ymxs.Timers[d.below(4)]
			if n := want.copies[x]; n >= 0 {
				got.tick(effectOf(x))
				copy(registers[n:], last[n:n+2])
				known[n], known[n+1] = true, true
				if got.registers[n] != last[n] || got.registers[n+1] != last[n+1] {
					t.Fatalf("frame %d: copy from frame writes %d and %d, and it is %d and %d",
						frame, got.registers[n], got.registers[n+1], last[n], last[n+1])
				}
			}
			if want.source[x] == nil {
				continue
			}
			period, shape := want.period(x, 0)
			before, _ := want.period(x, 1)
			got.tick(effectOf(x))
			want.place[x] = (want.place[x] + 1) % ymxs.SourceSize(*want.source[x])
			n := ymxs.Number(ymxs.TargetRegisters(want.kept[x].Target)[0])
			registers[n], registers[n+1] = period&0xFF, period>>8
			known[n], known[n+1] = true, true
			if now := got.registers[n] | got.registers[n+1]<<8; now != period {
				if !late[n] || period != before {
					t.Fatalf("frame %d: a tick of Timer %s writes the period %d, and it is %d",
						frame, x, now, period)
				}
				known[n], known[n+1] = false, false
			} else {
				late[n] = false
			}
			if n == 11 {
				registers[13], known[13] = shape, true
				if got.registers[13] != shape {
					t.Fatalf("frame %d: a tick writes the shape %d, and it is %d", frame,
						got.registers[13], shape)
				}
			}
		}
	}
}

// madeBytes returns what the converter makes of a tune: its error, or the
// columns, the sources, the pitch block and the warnings.
func madeBytes(made schema.Made, err error) []byte {
	if err != nil {
		return []byte(err.Error())
	}
	out := bytes.Join(made.Columns.Column, nil)
	for _, source := range made.Sources.All() {
		out = append(out, source.Columns[0]...)
	}
	if made.Columns.Effects&ymxr.Pitches != 0 {
		out = append(out, made.Columns.Pitch.Bytes()...)
	}
	return append(out, strings.Join(made.Warnings, "\n")...)
}

// randomSum is the sum of madeBytes for the random tunes 0 to 2,999. The Java
// test has the same one, so both converters make the same file of each tune.
const randomSum = 0xad701537

// The files of random tunes play the periods of the tunes.
func TestTheFileOfARandomTuneHasItsPeriods(t *testing.T) {
	sum, plays := crc32.NewIEEE(), 0
	for seed := range 3000 {
		d := &dice{state: uint32(seed)}
		tune := randomTune(d)
		made, err := schema.Of(tune)
		sum.Write(madeBytes(made, err))
		if err != nil {
			if strings.Contains(err.Error(), "play other periods") {
				t.Fatalf("tune %d: %v", seed, err)
			}
			continue
		}
		if made.Columns.Effects&ymxr.Pitches != 0 {
			plays++
			playsThePitches(t, d, tune, file(t, made))
		}
	}
	if plays < 1000 {
		t.Fatalf("%d of the tunes have a pitch source, and the test is for 1000 or more", plays)
	}
	if got := sum.Sum32(); got != randomSum {
		t.Fatalf("the sum of the tunes is %#x, and it is %#x in Java", got, uint32(randomSum))
	}
}

// The columns of a tune with pitch targets go through the packers of the tools,
// with the rows that DTX3 needs, and come back.
func TestAFileOfEachFormatHasThePitches(t *testing.T) {
	plays := 0
	for seed := range 60 {
		d := &dice{state: uint32(seed)}
		tune := randomTune(d)
		for _, format := range []string{"-dtx3", "-dtx7"} {
			variant, err := ymxr.VariantOf([]string{format})
			if err != nil {
				t.Fatal(err)
			}
			padded, frames := ymxr.PadToUnit(tune, variant.Unit(), report.Quiet())
			made, err := schema.Padded(padded, frames)
			if err != nil || made.Columns.Effects&ymxr.Pitches == 0 {
				continue
			}
			written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate,
				variant.Unit(), 1, ymxr.Choose, ymxr.PackersOf(variant, false, 0),
				report.Quiet(), tune.Title)
			if err != nil {
				t.Fatal(err)
			}
			read, err := ymxr.Read(written.File)
			if err != nil {
				t.Fatal(err)
			}
			expectSame(t, "the version", read.Version, ymxr.VersionPitch)
			expectSame(t, "the block", read.Pitch, made.Columns.Pitch)
			playsThePitches(t, d, padded, written.File)
			plays++
		}
	}
	if plays < 30 {
		t.Fatalf("%d files, and the test is for 30 or more", plays)
	}
}
