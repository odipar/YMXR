package schema_test

import (
	"fmt"
	"slices"
	"testing"

	"github.com/odipar/ymxr/go/flags"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/ymxs"
)

// Tunes of version 13 whose starts and changes leave values to the timer
// (YMXS, SPEC.md 1.7). Each converts to a tune file whose player keeps, at
// every start of the first pass and of the loop, the target, the select,
// the count and the mapping YMXS keeps there, or is an error of the writer
// where the columns have no room for them (doc/ymxs.md).

var (
	by4  = prescaler(4)
	by10 = prescaler(10)

	// twelve and ten are the two sources of a tune of keptOf, and half and
	// third its two transformations.
	twelve = ymxs.RepeatingSource("square 12", []int{12, 0}, 0)
	ten    = ymxs.RepeatingSource("square 10", []int{10, 0}, 0)
	half   = ymxs.Transformation{Name: "half",
		Entries: []int{0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7}}
	third = ymxs.Transformation{Name: "third",
		Entries: []int{0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5}}
)

// prescaler is the prescaler that divides by by.
func prescaler(by int) ymxs.Prescaler {
	out, err := ymxs.PrescalerBy(by)
	if err != nil {
		panic(err)
	}
	return out
}

// listing is a tune of the sources, the transformations and the rows at
// 50 Hz, repeating to repeat, and playing once where repeat is the row
// count.
func listing(sources []ymxs.Source, transformations []ymxs.Transformation,
	rows []ymxs.Row, repeat int) ymxs.Tune {
	table := ymxs.Once(rows)
	if repeat < len(rows) {
		table = ymxs.Repeating(rows, repeat)
	}
	return ymxs.Tune{Title: "kept", Writer: "KeptTest", Rate: 50, Sources: sources,
		Transformations: transformations, Table: table}
}

// keptOf is a tune of the rows over twelve and ten, through half and third.
func keptOf(rows []ymxs.Row, repeat int) ymxs.Tune {
	return listing([]ymxs.Source{twelve, ten}, []ymxs.Transformation{half, third}, rows,
		repeat)
}

// alone is a row of one operation on the timer.
func alone(timer ymxs.Timer, operation ymxs.Operation) ymxs.Row {
	return ymxs.Row{Operations: map[ymxs.Timer]ymxs.Operation{timer: operation}}
}

// strike is a start of source number source on setR8 at the rate, both
// resets set.
func strike(source int, prescaler ymxs.Prescaler, count int) ymxs.Start {
	return ymxs.Starting(source, ymxs.Setting(ymxs.R8), prescaler, count, true, true, false,
		nil, ymxs.Whole(twelve))
}

// leaving is a start of source number source that leaves every value to
// the timer, both resets clear: a change of no field, under the whole
// table.
func leaving(source int) ymxs.Start {
	return ymxs.Start{Source: source}
}

// bend is a change of the count alone.
func bend(count int) ymxs.Change {
	return ymxs.Change{Count: &count}
}

// madeOf is the tune as columns.
func madeOf(t *testing.T, tune ymxs.Tune) schema.Made {
	t.Helper()
	out, err := schema.Of(tune)
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// lineOf is the line the writer reports for the tune.
func lineOf(t *testing.T, tune ymxs.Tune) string {
	t.Helper()
	_, err := schema.Of(tune)
	if err == nil {
		t.Fatal("the tune is mapped onto the columns, and it is an error of the writer")
	}
	return err.Error()
}

// cell is the column of effect 0, Timer A, at offset at from its target
// column, at row: 0 target, 1 source, 2 control, 3 count.
func cell(column [][]byte, at, row int) byte {
	return column[ymxr.Effect+at][row]
}

// selectOf is the select of the control column that divides by the
// prescaler's divisor.
func selectOf(prescaler ymxs.Prescaler) byte {
	return byte(slices.Index(ymxr.Prescaler[:], ymxs.Divides(prescaler)))
}

// converted is the file of the tune as a converter writes it: padded to
// the unit and packed.
func converted(t *testing.T, tune ymxs.Tune) []byte {
	t.Helper()
	padded, frames := ymxr.PadToUnit(tune, flags.Unit, report.Quiet())
	one, err := schema.Padded(padded, frames)
	if err != nil {
		t.Fatal(err)
	}
	out, err := ymxr.Pack(one.Columns, one.Sources, one.Rate, flags.Unit, ymxr.Choose,
		ymxr.Plain(), report.Quiet(), tune.Title)
	if err != nil {
		t.Fatal(err)
	}
	return out.File
}

// playsAsKept plays the tune file of the tune through its first pass and
// its loop, and verifies that at each start the player's kept target,
// select, count and mapping are the values YMXS keeps after its row in that
// pass (SPEC.md 1.8.3; YMXS, SPEC.md 1.7), and that a start without a cut
// runs under the whole table.
func playsAsKept(t *testing.T, tune ymxs.Tune) {
	t.Helper()
	if faults := check.Multi(ymxs.NewMulti(tune)); len(faults) > 0 {
		t.Fatalf("the structure is one YMXS plays, and the check reports %v", faults)
	}
	read, err := ymxr.Read(file(t, madeOf(t, tune)))
	if err != nil {
		t.Fatal(err)
	}
	model := trace.Of(read.Table, read.Effects)
	rows := ymxs.Rows(tune)
	size := len(rows)
	repeat := size
	if at, repeats := tune.Table.Repeat(); repeats {
		repeat = at
	}
	var used []int
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			for _, part := range ymxs.MappingOf(one.Operation) {
				if part.Value != ymxs.Identity && !slices.Contains(used, part.Value) {
					used = append(used, part.Value)
				}
			}
		}
	}
	slices.Sort(used)
	kept := map[ymxs.Timer]ymxs.Kept{}
	for pass := 0; pass < 2 && (pass == 0 || repeat < size); pass++ {
		from, named := 0, "first pass"
		if pass == 1 {
			from, named = repeat, "loop"
		}
		for f := from; f < size; f++ {
			if model.Row() != f {
				t.Fatalf("the player reads row %d, and the tune is at row %d", model.Row(), f)
			}
			model.Step()
			for _, one := range ymxs.Operations(rows[f]) {
				kept[one.Timer] = kept[one.Timer].After(one.Operation)
			}
			for _, one := range ymxs.Operations(rows[f]) {
				start, starts := one.Operation.(ymxs.Start)
				if !starts {
					continue
				}
				at := fmt.Sprintf("row %d, %s, Timer %s: ", f, named, one.Timer)
				effect := model.Effect[effectOf(one.Timer)]
				timer := kept[one.Timer]
				on := timer.Target
				if ymxs.TargetNumber(on) != effect.Target {
					t.Fatalf("%sthe target %d, and YMXS keeps %d", at, effect.Target,
						ymxs.TargetNumber(on))
				}
				if int(selectOf(*timer.Prescaler)) != effect.Select {
					t.Fatalf("%sthe select %d, and YMXS keeps %d", at, effect.Select,
						selectOf(*timer.Prescaler))
				}
				if *timer.Count != effect.Count {
					t.Fatalf("%sthe count %d, and YMXS keeps %d", at, effect.Count,
						*timer.Count)
				}
				part := timer.Part(ymxs.TargetRegisters(on)[ymxs.TargetColumns(on)-1])
				mapping := 0
				if part != ymxs.Identity {
					mapping = slices.Index(used, part) + 1
				}
				if mapping != effect.Mapping {
					t.Fatalf("%sthe mapping %d, and YMXS keeps %d", at, effect.Mapping, mapping)
				}
				if start.Change.Cut == nil && effect.Cut != 0 {
					t.Fatalf("%sthe cut %d, and a start without a cut runs under the whole"+
						" table", at, effect.Cut)
				}
			}
		}
	}
}

// effectOf is the effect the timer runs.
func effectOf(timer ymxs.Timer) int {
	for i := 0; i < 4; i++ {
		if schema.Timer(i) == timer {
			return i
		}
	}
	panic(fmt.Sprintf("no effect runs on Timer %s", timer))
}

// expectByte fails where the byte read differs from the byte the rules
// write.
func expectByte(t *testing.T, what string, got, want byte) {
	t.Helper()
	if got != want {
		t.Fatalf("%s reads %#x in place of %#x", what, got, want)
	}
}

// A start that leaves its target, its prescaler and its count runs on the
// target and at the rate the timer keeps: on a timer counting at that rate
// the row sets the source column alone, and on a stopped timer it sets the
// control and the count columns to the kept rate.
func TestAStartThatLeavesItsTargetAndItsRateRunsOnTheValuesTheTimerKeeps(t *testing.T) {
	toNine := ymxs.Starting(1, ymxs.Setting(ymxs.R9), by4, 100, false, false, false, nil,
		ymxs.Whole(twelve))
	rows := []ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, leaving(2)),
		alone(ymxs.TimerA, toNine),
		alone(ymxs.TimerA, leaving(2)),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, leaving(1)),
	}
	tune := keptOf(rows, len(rows))
	playsAsKept(t, tune)
	column := madeOf(t, tune).Columns.Column
	expectByte(t, "row 1's target column", cell(column, 0, 1), 0)
	expectByte(t, "row 1's source column, source 2", cell(column, 1, 1), 0x82)
	expectByte(t, "row 1's control column", cell(column, 2, 1), 0)
	expectByte(t, "row 1's count column", cell(column, 3, 1), 0)
	expectByte(t, "row 2's target column, setR9", cell(column, 0, 2), 0x80|9)
	expectByte(t, "row 3's target column", cell(column, 0, 3), 0)
	expectByte(t, "row 5's control column, the kept select on the stopped timer",
		cell(column, 2, 5), 0x80|selectOf(by4))
	expectByte(t, "row 5's count column, the kept count", cell(column, 3, 5), 100)
}

// A change of the prescaler, the count, the mapping and the cut in one row
// sets the control, the count, the mapping and the cut columns with the
// source column unset, and a later start that leaves them runs at the rate
// and through the mapping, under the whole table.
func TestAChangeOfTheRateTheMappingAndTheCutInOneRowSetsTheirColumns(t *testing.T) {
	count := 90
	change := ymxs.Change{Prescaler: &by10, Count: &count,
		Mapping: map[ymxs.Register]int{ymxs.R8: 1}, Cut: &ymxs.Cut{First: 0, Last: 0}}
	tune := keptOf([]ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, change),
		alone(ymxs.TimerA, leaving(2)),
	}, 0)
	playsAsKept(t, tune)
	columns := madeOf(t, tune).Columns
	column := columns.Column
	cut := ymxr.CutColumnOf(columns.Effects, 0)
	expectByte(t, "the change's source column", cell(column, 1, 1), 0)
	expectByte(t, "the select", cell(column, 2, 1), 0x80|selectOf(by10))
	expectByte(t, "the count", cell(column, 3, 1), 90)
	expectByte(t, "transformation 1", column[ymxr.MappingColumn][1], 0x81)
	expectByte(t, "cut 1", column[cut][1], 0x81)
	expect(t, "the start's four columns, the source column alone",
		[]byte{cell(column, 0, 2), cell(column, 1, 2), cell(column, 2, 2), cell(column, 3, 2)},
		[]byte{0, 0x82, 0, 0})
	expectByte(t, "the start's mapping column, the kept mapping",
		column[ymxr.MappingColumn][2], 0)
	expectByte(t, "the start's cut column, the whole table", column[cut][2], 0x80)
}

// A part of a register of the target other than its last, which a start
// keeps from a change before it, is an error, since a mapping column maps
// the last value alone (SPEC.md 1.10.1); a part of a register outside the
// target leaves the effect's mapping as it is.
func TestAPartOfAnotherRegisterThanTheLastIsAnError(t *testing.T) {
	outside := []ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, ymxs.Remap(map[ymxs.Register]int{ymxs.R9: 1})),
	}
	if got := len(madeOf(t, keptOf(outside, 0)).Columns.Column); got != ymxr.C {
		t.Fatalf("a part of R9 leaves the mapping of an effect on setR8, and the tune is"+
			" %d columns", got)
	}
	low := ymxs.RepeatingSource("low", []int{3, 5}, 0)
	tone := ymxs.Source{Name: "tone", Table: ymxs.Repeating([][]int{{3, 3}}, 0)}
	rows := []ymxs.Row{
		alone(ymxs.TimerA, ymxs.Starting(1, ymxs.Setting(ymxs.R0), by4, 100, true, true,
			false, nil, ymxs.Whole(low))),
		alone(ymxs.TimerA, ymxs.Remap(map[ymxs.Register]int{ymxs.R0: 1})),
		alone(ymxs.TimerA, ymxs.Start{Source: 2,
			Target: ymxs.SetTone{Voice: ymxs.VoiceA}}),
	}
	said := lineOf(t, listing([]ymxs.Source{low, tone}, []ymxs.Transformation{half}, rows, 0))
	want := "row 2: the mapping maps value 0 of setToneA, and a mapping column maps its" +
		" value 1 alone"
	if said != want {
		t.Fatalf("the start reports %q, and the line is %q", said, want)
	}
}

// later is a deferred start of source number source on setR8 at the rate,
// both resets set.
func later(source int, prescaler ymxs.Prescaler, count int) ymxs.Start {
	return ymxs.Starting(source, ymxs.Setting(ymxs.R8), prescaler, count, true, true, true,
		nil, ymxs.Whole(twelve))
}

// retuned is a change of the prescaler and the count.
func retuned(prescaler ymxs.Prescaler, count int) ymxs.Change {
	return ymxs.Change{Prescaler: &prescaler, Count: &count}
}

// onA is the rows of the operations, all on Timer A.
func onA(operations ...ymxs.Operation) []ymxs.Row {
	var out []ymxs.Row
	for _, one := range operations {
		out = append(out, alone(ymxs.TimerA, one))
	}
	return out
}

// expectRates verifies the control and the count column of Timer A in each
// row.
func expectRates(t *testing.T, what string, rows []ymxs.Row, want [][2]byte) {
	t.Helper()
	column := madeOf(t, keptOf(rows, len(rows))).Columns.Column
	for row := range rows {
		expectByte(t, fmt.Sprintf("%s, row %d, the control column", what, row),
			cell(column, 2, row), want[row][0])
		expectByte(t, fmt.Sprintf("%s, row %d, the count column", what, row),
			cell(column, 3, row), want[row][1])
	}
}

// A change while a start can be pending sets the running timer, and the
// tick of the switch then sets the rate of the start (SPEC.md 4.8), so a
// change to the same rate after it is written again, the field that equals
// the start's left out. A start at its frame ends that.
func TestAChangeToTheRateOfAChangeBeforeTheSwitchIsWritten(t *testing.T) {
	four, ten := selectOf(by4), selectOf(by10)
	expectRates(t, "the count", onA(strike(1, by4, 100), later(2, by4, 200),
		retuned(by4, 60), retuned(by4, 60), bend(60), strike(1, by4, 60), retuned(by4, 60)),
		[][2]byte{{0xE0 | four, 100}, {0xE8 | four, 200}, {0x80 | four, 60}, {0, 60},
			{0, 60}, {0xE0 | four, 60}, {0, 0}})
	expectRates(t, "the prescaler", onA(strike(1, by4, 100), later(2, by10, 100),
		retuned(by4, 100), retuned(by4, 100), retuned(by10, 100), retuned(by10, 100)),
		[][2]byte{{0xE0 | four, 100}, {0xE8 | ten, 100}, {0x80 | four, 100}, {0x80 | four, 0},
			{0x80 | ten, 0}, {0, 0}})
}

// A change that leaves its prescaler and sets the timer's reset after a
// change of another prescaler than the pending start's is an error: the
// select depends on the tick of the switch. After a deferred start on a
// stopped timer, which starts at its frame, it is the start's.
func TestAResetAtAPrescalerTheSwitchCanSetIsAnError(t *testing.T) {
	reset := bend(50)
	reset.TimerReset = true
	rows := onA(strike(1, by4, 100), later(2, by10, 100), retuned(by4, 100), reset)
	want := "row 3: Timer A changes the effect at the prescaler it counts at, which the rows" +
		" leave open, and the control column of a row has one select"
	if got := lineOf(t, keptOf(rows, len(rows))); got != want {
		t.Errorf("the line is %q, not %q", got, want)
	}
	expectRates(t, "a first start", onA(later(2, by10, 100), retuned(by4, 100), reset),
		[][2]byte{{0xE8 | selectOf(by10), 100}, {0x80 | selectOf(by4), 100},
			{0xC0 | selectOf(by4), 50}})
}

// A change on an idle timer sets the values YMXS keeps and leaves the timer
// idle, so the row leaves the rate columns unset, since a select written
// there starts the timer (SPEC.md 4.3 step 5); the start after it writes
// the rate it keeps. The change's mapping column sets the kept mapping for
// that start (1.10.2).
func TestAChangeOnAnIdleTimerKeepsItsValuesForTheStartAfterIt(t *testing.T) {
	seventy, fifty := 70, 50
	rows := []ymxs.Row{
		alone(ymxs.TimerA, ymxs.Change{Prescaler: &by4, Count: &seventy}),
		alone(ymxs.TimerA, ymxs.Start{Source: 1, Target: ymxs.Setting(ymxs.R8)}),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, ymxs.Change{Prescaler: &by10, Count: &fifty,
			Mapping: map[ymxs.Register]int{ymxs.R8: 1}, TimerReset: true}),
		alone(ymxs.TimerA, leaving(2)),
	}
	tune := keptOf(rows, len(rows))
	playsAsKept(t, tune)
	column := madeOf(t, tune).Columns.Column
	for _, r := range []int{0, 3} {
		expectByte(t, fmt.Sprintf("row %d's control column", r), cell(column, 2, r), 0)
		expectByte(t, fmt.Sprintf("row %d's count column", r), cell(column, 3, r), 0)
	}
	expectByte(t, "row 1's select", cell(column, 2, 1), 0x80|selectOf(by4))
	expectByte(t, "row 1's count", cell(column, 3, 1), 70)
	expectByte(t, "the change's mapping", column[ymxr.MappingColumn][3], 0x81)
	expectByte(t, "row 4's select", cell(column, 2, 4), 0x80|selectOf(by10))
	expectByte(t, "row 4's count", cell(column, 3, 4), 50)
	expectByte(t, "row 4's mapping column, the kept mapping", column[ymxr.MappingColumn][4],
		0)
}

// A start without a cut runs under the whole table of its source, so it
// writes cut 0 where the kept cut is another (SPEC.md 1.11.2).
func TestAStartWithoutACutAfterACutRunsUnderTheWholeTable(t *testing.T) {
	wave := ymxs.RepeatingSource("wave", []int{0, 2, 4, 6, 8, 10, 12, 14}, 0)
	cut := ymxs.Starting(1, ymxs.Setting(ymxs.R8), by4, 100, true, true, false, nil,
		ymxs.Cut{First: 2, Last: 5})
	tune := listing([]ymxs.Source{wave}, nil, []ymxs.Row{
		alone(ymxs.TimerA, cut),
		alone(ymxs.TimerA, leaving(1)),
		alone(ymxs.TimerA, cut),
	}, 0)
	playsAsKept(t, tune)
	columns := madeOf(t, tune).Columns
	expect(t, "the cut column", columns.Column[ymxr.MappingColumn], []byte{0x81, 0x80, 0x81})
	if want := []ymxr.Cut{{First: 2, Last: 5}}; !slices.Equal(columns.Cuts, want) {
		t.Fatalf("the cut index is %v, and the cuts are %v", columns.Cuts, want)
	}
}

// A source no row starts and a transformation no part selects are left
// out: the tune file is the file of the tune without them.
func TestAnUnstartedSourceAndAnUnusedTransformationAreLeftOut(t *testing.T) {
	through := ymxs.Starting(2, ymxs.Setting(ymxs.R8), by4, 100, true, true, false,
		map[ymxs.Register]int{ymxs.R8: 2}, ymxs.Whole(ten))
	listed := listing([]ymxs.Source{twelve, ten}, []ymxs.Transformation{half, third},
		[]ymxs.Row{alone(ymxs.TimerA, through)}, 1)
	single := ymxs.Starting(1, ymxs.Setting(ymxs.R8), by4, 100, true, true, false,
		map[ymxs.Register]int{ymxs.R8: 1}, ymxs.Whole(ten))
	used := listing([]ymxs.Source{ten}, []ymxs.Transformation{third},
		[]ymxs.Row{alone(ymxs.TimerA, single)}, 1)
	one := madeOf(t, listed)
	if one.Sources.Count() != 1 || len(one.Columns.Transformations) != 1 {
		t.Fatalf("the index has %d sources and %d transformations", one.Sources.Count(),
			len(one.Columns.Transformations))
	}
	expectByte(t, "the mapping column, third as transformation 1",
		one.Columns.Column[ymxr.MappingColumn][0], 0x81)
	expect(t, "the file of the tune without them", converted(t, listed), converted(t, used))
}

// A voice keeps its sync length until a row sets another (YMXS, SPEC.md
// 1.6), and every row's sync length column has the length the voice keeps
// there.
func TestAVoiceKeepsItsSyncLengthOverTheRows(t *testing.T) {
	rows := []ymxs.Row{
		{Registers: map[ymxs.Register]int{ymxs.R0: 30},
			SyncSteps: map[ymxs.Voice]int{ymxs.VoiceA: 3}},
		{Syncs: [3]bool{true, false, false}},
		{SyncSteps: map[ymxs.Voice]int{ymxs.VoiceB: 2}},
		{Syncs: [3]bool{true, false, false}, SyncSteps: map[ymxs.Voice]int{ymxs.VoiceA: 1}},
	}
	columns := madeOf(t, keptOf(rows, len(rows))).Columns
	expect(t, "voice A", columns.Column[ymxr.LengthColumnOf(columns.Effects, 0)],
		[]byte{2, 2, 2, 0})
	expect(t, "voice B", columns.Column[ymxr.LengthColumnOf(columns.Effects, 1)],
		[]byte{0, 0, 1, 1})
}

// A sync length a voice keeps at a row that differs between the first pass
// and the loop is an error where the voice syncs, since a row has one sync
// length column a voice, and is written as the first pass has it where the
// voice does not sync.
func TestASyncLengthThatDiffersInTheLoopIsAnErrorWhereTheVoiceSyncs(t *testing.T) {
	rows := []ymxs.Row{
		{SyncSteps: map[ymxs.Voice]int{ymxs.VoiceA: 3, ymxs.VoiceB: 3}},
		{Syncs: [3]bool{true, false, false}},
		{SyncSteps: map[ymxs.Voice]int{ymxs.VoiceA: 2, ymxs.VoiceB: 2}},
	}
	said := lineOf(t, keptOf(rows, 1))
	want := "row 1: voice A has a sync length of 3 in the first pass and of 2 in the loop," +
		" and a row has one sync length column a voice"
	if said != want {
		t.Fatalf("the tune reports %q, and the line is %q", said, want)
	}
	quiet := []ymxs.Row{rows[0], {}, rows[2]}
	columns := madeOf(t, keptOf(quiet, 1)).Columns
	expect(t, "voice B, which no row syncs",
		columns.Column[ymxr.LengthColumnOf(columns.Effects, 1)], []byte{2, 2, 1})
}

// Targets 28 to 30, a voice through a sync, have no routine in the player:
// a start on one, set or kept, is an error of the writer.
func TestATargetOfTwentyEightToThirtyIsAnError(t *testing.T) {
	chord := ymxs.Source{Name: "chord", Table: ymxs.Repeating([][]int{{51, 3, 12}}, 0)}
	voice := ymxs.Starting(1, ymxs.SetVoice{Voice: ymxs.VoiceB, Sync: true}, by4, 100, true,
		true, false, nil, ymxs.Whole(chord))
	want := "row 0: Timer A starts on syncVoiceB, and the player has no routine for" +
		" targets 28 to 30"
	for _, rows := range [][]ymxs.Row{
		{alone(ymxs.TimerA, voice)},
		{alone(ymxs.TimerA, voice), alone(ymxs.TimerA, ymxs.Stop{}),
			alone(ymxs.TimerA, leaving(1))},
	} {
		if said := lineOf(t, listing([]ymxs.Source{chord}, nil, rows, len(rows))); said != want {
			t.Fatalf("the start reports %q, and the line is %q", said, want)
		}
	}
}

// A start that leaves its count, where the count the timer keeps is the
// first start's in the first pass and a bend's in the loop: the row leaves
// the count column unset, and the player keeps the count YMXS keeps in each
// pass.
func TestACountThatDiffersInTheLoopIsTheOneThePlayerKeeps(t *testing.T) {
	tune := keptOf([]ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, bend(80)),
		alone(ymxs.TimerA, leaving(2)),
		alone(ymxs.TimerA, bend(50)),
	}, 2)
	playsAsKept(t, tune)
	column := madeOf(t, tune).Columns.Column
	expectByte(t, "row 2's control column", cell(column, 2, 2), 0)
	expectByte(t, "row 2's count column", cell(column, 3, 2), 0)
}

// A start that leaves its transformation, where the part the timer keeps
// is the first start's in the first pass and a change's in the loop: the
// row leaves the mapping column unset.
func TestAMappingThatDiffersInTheLoopIsTheOneThePlayerKeeps(t *testing.T) {
	through := ymxs.Starting(1, ymxs.Setting(ymxs.R8), by4, 100, true, true, false,
		map[ymxs.Register]int{ymxs.R8: 1}, ymxs.Whole(twelve))
	tune := keptOf([]ymxs.Row{
		alone(ymxs.TimerA, through),
		alone(ymxs.TimerA, leaving(2)),
		alone(ymxs.TimerA, ymxs.Remap(map[ymxs.Register]int{ymxs.R8: 2})),
	}, 1)
	playsAsKept(t, tune)
	expectByte(t, "row 1's mapping column",
		madeOf(t, tune).Columns.Column[ymxr.MappingColumn][1], 0)
}

// A start that leaves a value that differs between the first pass and the
// loop is an error where the row sets the column, or where the player keeps
// another value: the control column of a start on a stopped timer has one
// select, so a prescaler of 4 in the first pass and of 10 in the loop is an
// error; and a change of the count on an idle timer leaves the count column
// unset, so the player keeps the count of the start before it.
func TestAValueThatDiffersInTheLoopIsAnErrorWhereThePlayerKeepsAnother(t *testing.T) {
	selects := []ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, leaving(1)),
		alone(ymxs.TimerA, strike(1, by10, 100)),
	}
	want := "row 2: Timer A starts at the prescaler the timer keeps, divisor 4 in the first" +
		" pass and 10 in the loop, and the control column of a row has one select"
	if said := lineOf(t, keptOf(selects, 1)); said != want {
		t.Fatalf("the start reports %q, and the line is %q", said, want)
	}
	counts := []ymxs.Row{
		alone(ymxs.TimerA, strike(1, by4, 100)),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, leaving(1)),
		alone(ymxs.TimerA, ymxs.Stop{}),
		alone(ymxs.TimerA, bend(50)),
	}
	want = "row 2: Timer A starts with the count the timer keeps, 100 in the first pass and" +
		" 50 in the loop, and the player keeps another where the row leaves its column unset"
	if said := lineOf(t, keptOf(counts, 1)); said != want {
		t.Fatalf("the start reports %q, and the line is %q", said, want)
	}
}

// A start that sets every field converts as a start of version 12: the
// file is the file of the tune of version 12 that reads as this tune.
func TestAStartThatSetsEveryFieldIsTheStartOfVersion12(t *testing.T) {
	rows := []ymxs.Row{alone(ymxs.TimerA, strike(1, by4, 100)), alone(ymxs.TimerA, ymxs.Stop{})}
	square := RepeatingSource("square 12", []int{12, 0}, 0)
	start, err := Starting(ymxs.Setting(ymxs.R8), square,
		Timing{Prescaler: by4, Count: 100, TimerReset: true, PlaceReset: true}, false,
		Mapping{}, Whole(square))
	if err != nil {
		t.Fatal(err)
	}
	old := Tune{Title: "kept", Writer: "KeptTest", Rate: 50, Table: ymxs.Repeating([]Row{
		{Effects: map[ymxs.Timer]Effect{ymxs.TimerA: start}},
		{Effects: map[ymxs.Timer]Effect{ymxs.TimerA: Stop{}}},
	}, 0)}
	expect(t, "the file of the tune of version 12", converted(t, Read(old)),
		converted(t, listing([]ymxs.Source{twelve}, nil, rows, 0)))
}
