package schema_test

import (
	"fmt"
	"slices"
	"testing"

	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests are about tunes of version 13 in which a start or a change
// leaves out some values, so that those of the timer stay in use (YMXS,
// SPEC.md 1.7). At every start, in the first pass and in the loop, the player
// of the converted tune file must have the same target, select, count and
// mapping as YMXS. If the columns cannot express this, the writer must report
// an error (doc/ymxs.md).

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

// prescaler returns the prescaler with divisor by.
func prescaler(by int) ymxs.Prescaler {
	out, err := ymxs.PrescalerBy(by)
	if err != nil {
		panic(err)
	}
	return out
}

// listing returns a tune with these sources, transformations and rows at 50
// Hz, which repeats to repeat. If repeat is the number of rows, it plays
// once.
func listing(sources []ymxs.Source, transformations []ymxs.Transformation,
	rows []ymxs.Row, repeat int) ymxs.Tune {
	table := ymxs.Once(rows)
	if repeat < len(rows) {
		table = ymxs.Repeating(rows, repeat)
	}
	return ymxs.Tune{Metadata: ymxs.Metadata{Title: "kept", Writer: "KeptTest"}, Rate: 50,
		Sources: sources, Transformations: transformations, Table: table}
}

// keptOf returns a tune with these rows, the sources twelve and ten, and the
// transformations half and third.
func keptOf(rows []ymxs.Row, repeat int) ymxs.Tune {
	return listing([]ymxs.Source{twelve, ten}, []ymxs.Transformation{half, third}, rows,
		repeat)
}

// alone returns a row with one operation on the timer.
func alone(timer ymxs.Timer, operation ymxs.Operation) ymxs.Row {
	return ymxs.Row{Operations: map[ymxs.Timer]ymxs.Operation{timer: operation}}
}

// strike returns a start of this source on setR8 with this rate and both
// resets.
func strike(source int, prescaler ymxs.Prescaler, count int) ymxs.Start {
	return ymxs.Starting(source, ymxs.Setting(ymxs.R8), prescaler, count, true, true, false,
		nil, ymxs.Whole(twelve))
}

// leaving returns a start of this source that leaves out every value, without
// resets, which uses all rows of the source.
func leaving(source int) ymxs.Start {
	return ymxs.Start{Source: source}
}

// bend returns a change of only the count.
func bend(count int) ymxs.Change {
	return ymxs.Change{Count: &count}
}

// madeOf returns the columns of the tune.
func madeOf(t *testing.T, tune ymxs.Tune) schema.Made {
	t.Helper()
	out, err := schema.Of(tune)
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// lineOf returns the message that the writer reports for the tune.
func lineOf(t *testing.T, tune ymxs.Tune) string {
	t.Helper()
	_, err := schema.Of(tune)
	if err == nil {
		t.Fatal("the tune is mapped onto the columns, and it is an error of the writer")
	}
	return err.Error()
}

// cell returns the value of a column of effect 0, on Timer A, in this row:
// with at 0 the target, 1 the source, 2 the control and 3 the count.
func cell(column [][]byte, at, row int) byte {
	return column[ymxr.Effect+at][row]
}

// selectOf returns the select in the control column for this prescaler.
func selectOf(prescaler ymxs.Prescaler) byte {
	return byte(slices.Index(ymxr.Prescaler[:], ymxs.Divides(prescaler)))
}

// converted returns the tune file as a converter writes it, with padding for
// the unit and packed.
func converted(t *testing.T, tune ymxs.Tune) []byte {
	t.Helper()
	padded, frames := ymxr.PadToUnit(tune, flags.Unit, report.Quiet())
	one, err := schema.Padded(padded, frames)
	if err != nil {
		t.Fatal(err)
	}
	out, err := ymxr.Pack(one.Columns, one.Sources, one.Rate, flags.Unit, ymxr.Choose,
		ymxr.Plain(), report.Quiet(), tune.Metadata.Title)
	if err != nil {
		t.Fatal(err)
	}
	return out.File
}

// playsAsKept plays the tune file of the tune through its first pass and its
// loop. At each start, the kept target, select, count and mapping of the
// player must be the values that YMXS has after that row in the same pass
// (SPEC.md 1.8.3; YMXS, SPEC.md 1.7). A start without a cut must use all
// rows.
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

// effectOf returns the effect that uses the timer.
func effectOf(timer ymxs.Timer) int {
	for i := 0; i < 4; i++ {
		if schema.Timer(i) == timer {
			return i
		}
	}
	panic(fmt.Sprintf("no effect runs on Timer %s", timer))
}

// expectByte fails if the byte is not the one that the rules require.
func expectByte(t *testing.T, what string, got, want byte) {
	t.Helper()
	if got != want {
		t.Fatalf("%s reads %#x in place of %#x", what, got, want)
	}
}

// A start without target, prescaler and count uses those of the timer. If the
// timer runs at that rate, the row only sets the source column. If it is
// stopped, the row also sets the control and count columns, with the kept
// rate.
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
// sets their four columns, and leaves the source column unset. A later start
// without these fields uses the kept rate and mapping, but all rows of its
// source.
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

// A mapping for a register of the target before the last one must be an error
// if a start keeps it from an earlier change, because a mapping column only
// maps the last value (SPEC.md 1.10.1). A mapping for a register that the
// target does not have must not change the mapping of the effect.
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

// later returns a deferred start of this source on setR8 with this rate and
// both resets.
func later(source int, prescaler ymxs.Prescaler, count int) ymxs.Start {
	return ymxs.Starting(source, ymxs.Setting(ymxs.R8), prescaler, count, true, true, true,
		nil, ymxs.Whole(twelve))
}

// retuned returns a change of the prescaler and the count.
func retuned(prescaler ymxs.Prescaler, count int) ymxs.Change {
	return ymxs.Change{Prescaler: &prescaler, Count: &count}
}

// onA returns a row for each operation, all on Timer A.
func onA(operations ...ymxs.Operation) []ymxs.Row {
	var out []ymxs.Row
	for _, one := range operations {
		out = append(out, alone(ymxs.TimerA, one))
	}
	return out
}

// expectRates checks the control and count columns of Timer A in each row.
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

// A change while a deferred start may still be waiting sets the running
// timer, and the tick of the switch then sets the rate of the start (SPEC.md
// 4.8). A second change to the same rate must therefore be written again,
// except for a field that is equal to that of the start. After a normal start
// this is not needed any more.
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

// A change without prescaler but with a reset of the timer must be an error
// if an earlier change had another prescaler than the waiting start, because
// the select then depends on the time of the switch. A deferred start on a
// stopped timer starts in its frame, so after it the select is that of the
// start.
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

// A change on a stopped timer sets the values that YMXS keeps, but does not
// start the timer. The row must therefore leave the columns of the rate
// unset, because writing a select would start it (SPEC.md 4.3 step 5). The
// next start writes the kept rate. The change does write its mapping column,
// which sets the kept mapping for that start (1.10.2).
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

// ended returns a tune with a start of a source of this many values that
// plays once, in row 0, and the operations of later, by row.
func ended(values, by, count, size, repeat int, later map[int]ymxs.Operation) ymxs.Tune {
	fall := ymxs.OnceSource("fall", []int{9, 6, 3, 1}[:values])
	rows := make([]ymxs.Row, size)
	rows[0] = alone(ymxs.TimerA, ymxs.Starting(1, ymxs.Setting(ymxs.R8), prescaler(by), count,
		true, true, false, nil, ymxs.Whole(fall)))
	for f, one := range later {
		rows[f] = alone(ymxs.TimerA, one)
	}
	return listing([]ymxs.Source{fall}, nil, rows, repeat)
}

// rated returns a change of the rate, with these resets.
func rated(by, count int, timer, place bool) ymxs.Change {
	change := retuned(prescaler(by), count)
	change.TimerReset, change.PlaceReset = timer, place
	return change
}

// A timer is idle after the last row of a source that plays once (YMXS,
// SPEC.md 5.2), so a change after it leaves the rate columns unset. The end
// depends on each change of the rate before it, and comes later after a
// deferred start.
func TestAChangeAfterTheEndOfASourceLeavesTheRateColumnsUnset(t *testing.T) {
	for n, change := range []ymxs.Change{rated(100, 50, false, false),
		rated(100, 50, false, true), {TimerReset: true}, bend(50)} {
		for _, repeat := range []int{0, 4, 8} {
			f, later := 5, map[int]ymxs.Operation{5: change}
			if repeat == 4 {
				f, later = 6, map[int]ymxs.Operation{4: strike(1, prescaler(50), 100), 6: change}
			}
			made := madeOf(t, ended(3, 50, 100, 8, repeat, later))
			named := fmt.Sprintf("change %d, repeat %d", n, repeat)
			expectByte(t, named+": the control", cell(made.Columns.Column, 2, f), 0)
			expectByte(t, named+": the count", cell(made.Columns.Column, 3, f), 0)
			if len(made.Warnings) > 0 {
				t.Errorf("%s: %q", named, made.Warnings)
			}
		}
	}
	faster := madeOf(t, ended(3, 200, 250, 8, 0, map[int]ymxs.Operation{
		1: rated(4, 100, false, false), 3: rated(100, 50, false, false)})).Columns.Column
	expectByte(t, "the end after the change in row 1", cell(faster, 2, 3), 0)
	deferred := madeOf(t, ended(3, 50, 100, 8, 0, map[int]ymxs.Operation{
		1: later(1, prescaler(200), 250), 2: bend(100),
		6: rated(100, 50, false, false)})).Columns.Column
	expectByte(t, "the deferred source runs in row 2", cell(deferred, 3, 2), 100)
	expectByte(t, "and has ended before row 6", cell(deferred, 2, 6), 0)
}

// Between the least and the most time of a source the converter writes the
// change, with a warning. If the source has ended in one pass and not in the
// other, the change is an error.
func TestAChangeAroundTheEndOfASourceHasAWarningOrIsAnError(t *testing.T) {
	change := map[int]ymxs.Operation{1: rated(100, 50, false, false)}
	made := madeOf(t, ended(3, 64, 250, 8, 0, change))
	expectByte(t, "the control", cell(made.Columns.Column, 2, 1), 0x80|selectOf(prescaler(100)))
	want := "row 1: Timer A changes the rate of a source that can have ended before this row," +
		" and a select written to an idle timer starts it"
	if !slices.Equal(made.Warnings, []string{want}) {
		t.Errorf("the warnings are %q, not %q", made.Warnings, want)
	}
	want = "row 2: Timer A changes the rate of an effect that runs in one pass and is idle in" +
		" the other, and a select written to an idle timer starts it"
	if got := lineOf(t, ended(4, 200, 250, 8, 1, map[int]ymxs.Operation{
		2: rated(100, 50, false, false)})); got != want {
		t.Errorf("the line is %q, not %q", got, want)
	}
}

// A start without a cut uses all rows of its source, so it writes cut 0 if
// the kept cut is another one (SPEC.md 1.11.2).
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

// A source without a start and a transformation that is not used must be left
// out: the tune file is the same as without them.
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

// A voice keeps its sync length until a row sets another (YMXS, SPEC.md 1.6),
// and the sync length column of every row must have the current one.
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

// The sync length of a voice in a row can be different in the first pass and
// in the loop, while the row has only one column for it. This must be an
// error if the row syncs the voice. Otherwise the writer uses the length of
// the first pass.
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

// Row 0 has the length 1 in the first pass and 5 in the loop, and it does not
// sync the voice. Row 1 sets the length again before its sync, so the
// difference is not an error.
func TestASyncLengthThatDiffersInARowWithoutASyncIsThatOfTheFirstPass(t *testing.T) {
	synced := ymxs.Row{Syncs: [3]bool{true, false, false},
		SyncSteps: map[ymxs.Voice]int{ymxs.VoiceA: 5}}
	columns := madeOf(t, keptOf([]ymxs.Row{{}, synced, {}, {}}, 0)).Columns
	expect(t, "voice A", columns.Column[ymxr.LengthColumnOf(columns.Effects, 0)],
		[]byte{0, 4, 4, 4})
	first := ymxs.Row{Syncs: [3]bool{true, false, false}}
	said := lineOf(t, keptOf([]ymxs.Row{first, synced, {}, {}}, 0))
	want := "row 0: voice A has a sync length of 1 in the first pass and of 5 in the loop," +
		" and a row has one sync length column a voice"
	if said != want {
		t.Fatalf("the tune reports %q, and the line is %q", said, want)
	}
}

// The player does not have a routine for targets 28 to 30, a voice with a
// sync. A start on one of them must be an error, both if the start sets it
// and if it is the kept one.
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

// A start without a count, where the kept count is that of the first start in
// the first pass, and that of a later change in the loop. The row leaves the
// count column unset, and the player must have the count of YMXS in each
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

// A start without a mapping, where the kept mapping is that of the first
// start in the first pass, and that of a change in the loop. The row must
// leave the mapping column unset.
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

// A start that leaves out a value which is different in the first pass and in
// the loop. This must be an error if the row has to set the column, or if the
// player would have another value. In the first case, a start on a stopped
// timer needs a select in its control column, but the kept prescaler is 4 in
// the first pass and 10 in the loop. In the second, a change of the count on
// a stopped timer does not write the count column, so the player still has
// the count of the start before it.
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

// A tune in which every start sets all fields must result in the same file as
// the corresponding tune of version 12.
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
