package schema_test

import (
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"regexp"
	"strconv"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/ymxs"
)

var square = RepeatingSource("square 12", []int{12, 0}, 0)

// other is a second source of one column, for tests that start another
// source.
var other = RepeatingSource("square 9", []int{9, 0}, 0)

// volumes returns the volume table Vn of YMXS, SPEC.md 3.6.5: entry k of the
// sixteen is k times n divided by 15.
func volumes(n int) Transformation {
	entries := make([]int, 16)
	for k := range entries {
		entries[k] = k * n / 15
	}
	return Transformation{Name: fmt.Sprintf("V%d", n), Entries: entries}
}

// whole is a table of 256 entries, with entry k = floor(k / 16).
var whole = func() Transformation {
	entries := make([]int, 256)
	for k := range entries {
		entries[k] = k / 16
	}
	return Transformation{Name: "8 bits to 4", Entries: entries}
}()

// timing returns a rate with divisor 4 and count 100, and both resets.
func timing(t *testing.T) Timing {
	t.Helper()
	prescaler, err := ymxs.PrescalerBy(4)
	if err != nil {
		t.Fatal(err)
	}
	return Timing{Prescaler: prescaler, Count: 100, TimerReset: true, PlaceReset: true}
}

// struck returns a start of the source on the register with the mapping and
// both resets.
func struck(t *testing.T, register ymxs.Register, source Single,
	mapping Mapping) Start {
	t.Helper()
	return started(t, ymxs.Setting(register), source, false, mapping)
}

// started returns a start of the source on the target with the mapping, which
// can be deferred.
func started(t *testing.T, target ymxs.Target, source Source, deferred bool,
	mapping Mapping) Start {
	t.Helper()
	start, err := Starting(target, source, timing(t), deferred, mapping,
		Whole(source))
	if err != nil {
		t.Fatal(err)
	}
	return start
}

// on returns a row with one operation on the timer.
func on(timer ymxs.Timer, effect Effect) Row {
	return Row{Effects: map[ymxs.Timer]Effect{timer: effect}}
}

// remap returns a remap to the mapping.
func remap(mapping Mapping) Remap {
	return Remap{Mapping: mapping}
}

// tune returns a tune with these rows at 50 Hz, which repeats to this row.
func tune(rows []Row, repeat int) Tune {
	return Tune{Rate: 50, Table: ymxs.Repeating(rows, repeat)}
}

// made converts the tune to version 13 and then to columns, after the check
// of YMXS has accepted it.
func made(t *testing.T, tune Tune) schema.Made {
	t.Helper()
	read := Read(tune)
	if faults := check.Tune(read); len(faults) > 0 {
		t.Fatalf("the structure is wrong: %v", faults)
	}
	out, err := schema.Of(read)
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// reported returns the message that the writer reports for the tune.
func reported(t *testing.T, tune Tune) string {
	t.Helper()
	_, err := schema.Of(Read(tune))
	if err == nil {
		t.Fatal("the tune is mapped onto the columns, and it is an error of the writer")
	}
	return err.Error()
}

// file returns the tune file with these columns.
func file(t *testing.T, one schema.Made) []byte {
	t.Helper()
	out, err := ymxr.Pack(one.Columns, one.Sources, one.Rate, 1, ymxr.Choose, ymxr.Plain(),
		report.Quiet(), "")
	if err != nil {
		t.Fatal(err)
	}
	return out.File
}

// mapping returns column 30 + i, the mapping column of effect i.
func mapping(one schema.Made, i int) []byte {
	return one.Columns.Column[ymxr.MappingColumn+i]
}

// expect fails if the bytes are not those that the rules require.
func expect(t *testing.T, what string, got, want []byte) {
	t.Helper()
	if !bytes.Equal(got, want) {
		t.Fatalf("%s reads %v in place of %v", what, got, want)
	}
}

// A mapping with only identity parts and an empty mapping must result in the
// same columns for a start.
func TestAStartThroughIdentityPartsWritesTheColumnsOfNoParts(t *testing.T) {
	parts := made(t, tune([]Row{on(ymxs.TimerA, struck(t, ymxs.R8, square,
		Mapped(Identity{})))}, 0))
	none := made(t, tune([]Row{on(ymxs.TimerA, struck(t, ymxs.R8, square,
		Mapping{}))}, 0))
	for c := range none.Columns.Column {
		expect(t, fmt.Sprintf("column %d through an identity part", c),
			parts.Columns.Column[c], none.Columns.Column[c])
	}
	if parts.Columns.Effects != none.Columns.Effects {
		t.Fatalf("the effects word reads %d through an identity part, and %d through"+
			" the mapping of no parts", parts.Columns.Effects, none.Columns.Effects)
	}
}

// A tune in which all rows and remaps use the identity must result in the
// same file of version 9 as without these remaps (SPEC.md 3.3.5; rule 2(g)).
func TestAnIdentityTuneWithIdentityRemapsWritesVersion9(t *testing.T) {
	identity := Mapped(Identity{})
	remapped := made(t, tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		on(ymxs.TimerA, remap(identity)),
		on(ymxs.TimerA, remap(Mapping{})),
		on(ymxs.TimerA, struck(t, ymxs.R8, other, identity)),
	}, 1))
	plain := made(t, tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		{},
		{},
		on(ymxs.TimerA, struck(t, ymxs.R8, other, Mapping{})),
	}, 1))
	if len(remapped.Columns.Column) != ymxr.C || remapped.Columns.Effects&ymxr.Maps != 0 ||
		remapped.Columns.Transformations != nil {
		t.Fatalf("the tune is %d columns, the effects used %b, and version 9 is %d"+
			" columns with bit 5 clear", len(remapped.Columns.Column),
			remapped.Columns.Effects, ymxr.C)
	}
	written := file(t, remapped)
	if ymxr.GetWord(written, 4) != ymxr.Unmapped {
		t.Fatalf("the tune file is version %d", ymxr.GetWord(written, 4))
	}
	expect(t, "the tune file", written, file(t, plain))
}

// A mapping that only a remap outside the tune uses does not need version 10
// (SPEC.md 6, rule 2(a)).
func TestARemapOutsideTheTuneWritesVersion9(t *testing.T) {
	one := made(t, tune([]Row{{Effects: map[ymxs.Timer]Effect{
		ymxs.TimerA: struck(t, ymxs.R8, square, Mapping{}),
		ymxs.TimerD: remap(Mapped(volumes(7))),
	}}}, 0))
	if len(one.Columns.Column) != ymxr.C || one.Columns.Effects != 1 {
		t.Fatalf("the tune is %d columns and the effects used %b", len(one.Columns.Column),
			one.Columns.Effects)
	}
}

// fade starts setVoiceA with the identity for both values of the tone and V15
// for the volume, and then remaps the volume through V10, V5 and V0. It
// repeats from row 0 (YMXS, SPEC.md 3.6.5).
func fade(t *testing.T) Tune {
	t.Helper()
	voice := Triple{Name: "voice", Table: ymxs.Repeating([]Three{
		{First: 0x60, Second: 1, Third: 15}, {First: 0x60, Second: 1, Third: 12}}, 0)}
	through := func(n int) Mapping {
		return Mapped(Identity{}, Identity{}, volumes(n))
	}
	return tune([]Row{
		on(ymxs.TimerA, started(t, ymxs.SetVoice{Voice: ymxs.VoiceA}, voice, false,
			through(15))),
		on(ymxs.TimerA, remap(through(10))),
		on(ymxs.TimerA, remap(through(5))),
		on(ymxs.TimerA, remap(through(0))),
	}, 0)
}

// The fade needs version 10: mapping columns, bit 5 of the effects, the
// offset of the transformation index at 16, the source index at 20, and the
// tables in the order of their first use in the YMXS tune (SPEC.md 1.10, 3.3,
// 3.4).
func TestTheFadeWritesVersion10(t *testing.T) {
	one := made(t, fade(t))
	if len(one.Columns.Column) != ymxr.Mapped {
		t.Fatalf("the fade is %d columns", len(one.Columns.Column))
	}
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0x82, 0x83, 0x84})
	for i := 1; i < 4; i++ {
		expect(t, fmt.Sprintf("column %d", ymxr.MappingColumn+i), mapping(one, i),
			[]byte{0, 0, 0, 0})
	}
	expect(t, "the source column", one.Columns.Column[ymxr.Effect+1], []byte{0x81, 0, 0, 0})
	if one.Columns.Effects != 1|ymxr.Maps {
		t.Fatalf("the effects used read %b", one.Columns.Effects)
	}
	written := file(t, one)
	if ymxr.GetWord(written, 4) != ymxr.Version {
		t.Fatalf("the tune file is version %d", ymxr.GetWord(written, 4))
	}
	index := ymxr.GetLong(written, ymxr.TransformationsAt)
	if ymxr.GetWord(written, index) != 4 {
		t.Fatalf("the transformation index at %d has %d transformations", index,
			ymxr.GetWord(written, index))
	}
	source := ymxr.GetLong(written, ymxr.IndexAt(ymxr.Version))
	if source&^ymxr.Counted <= index || ymxr.IndexAt(ymxr.Version) != 20 {
		t.Fatalf("the source index at %d has source 1 at %d, and the transformations at %d",
			ymxr.IndexAt(ymxr.Version), source, index)
	}
	read, err := ymxr.Read(written)
	if err != nil {
		t.Fatal(err)
	}
	if read.Effects != 1|ymxr.Maps || len(read.Transformations) != 4 {
		t.Fatalf("the file reads back the effects used %b and %d transformations",
			read.Effects, len(read.Transformations))
	}
	for n, volume := range []int{15, 10, 5, 0} {
		want := make([]byte, 16)
		for k, entry := range volumes(volume).Entries {
			want[k] = byte(entry)
		}
		expect(t, fmt.Sprintf("transformation %d", n+1), read.Transformations[n], want)
	}
}

// In the record, each remap of the fade has the number of the last part of
// its mapping, as in YMXS (SPEC.md 7.4).
func TestTheRecordOfARemapRowIsTheNumberOfItsLastPart(t *testing.T) {
	fade := fade(t)
	list := Transformations(fade)
	lines := strings.Split(string(trace.Record(file(t, made(t, fade)), -1)), "\n")
	kept := regexp.MustCompile(`"0":\{[^}]*"mapping":(\d+)\}`)
	read := 0
	for r, row := range fade.Table.Rows {
		remap, is := row.Effects[ymxs.TimerA].(Remap)
		if !is {
			continue
		}
		found := kept.FindStringSubmatch(lines[r+1])
		if found == nil {
			t.Fatalf("row %d records %s", r, lines[r+1])
		}
		parts := remap.Mapping.Parts
		number := Number(list, parts[len(parts)-1])
		if got, _ := strconv.Atoi(found[1]); got != number {
			t.Fatalf("row %d records the mapping %d, and its last part is %d", r, got,
				number)
		}
		read++
	}
	if read != 3 {
		t.Fatalf("the record has %d remaps of the fade's three", read)
	}
}

// The transformations have their numbers in the order of their first use in
// the YMXS tune: by row, and then by timer from A to D. The order of the
// effects in YMXR, A, D, B, C, does not matter.
func TestTheTransformationsAreNumberedInTimerOrder(t *testing.T) {
	one := made(t, tune([]Row{{Effects: map[ymxs.Timer]Effect{
		ymxs.TimerA: struck(t, ymxs.R8, square, Mapped(volumes(15))),
		ymxs.TimerB: struck(t, ymxs.R9, square, Mapped(volumes(10))),
		ymxs.TimerD: struck(t, ymxs.R10, square, Mapped(volumes(5))),
	}}}, 0))
	// effects 0, 1 and 2 are Timers A, D and B
	for i, number := range []byte{1, 3, 2} {
		expect(t, fmt.Sprintf("the mapping column of effect %d", i), mapping(one, i),
			[]byte{0x80 | number})
	}
}

// A start with the kept mapping leaves the mapping column unset. A remap
// writes it, and leaves the source column unset. A stop does not change the
// kept mapping, so a later remap to it is not written either (SPEC.md 1.10.2;
// rule 3(c)).
func TestAStartThroughTheKeptMappingLeavesTheColumnUnset(t *testing.T) {
	v10 := Mapped(volumes(10))
	v5 := Mapped(volumes(5))
	one := made(t, Tune{Rate: 50, Table: ymxs.Once([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v10)),
		on(ymxs.TimerA, struck(t, ymxs.R8, other, v10)),
		on(ymxs.TimerA, remap(v5)),
		on(ymxs.TimerA, Stop{}),
		on(ymxs.TimerA, remap(v5)),
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v5)),
	})})
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0, 0x82, 0, 0, 0})
	expect(t, "the source column", one.Columns.Column[ymxr.Effect+1],
		[]byte{0x81, 0x82, 0, 0x80, 0, 0x81})
}

// A remap on a stopped timer of the tune changes the kept mapping, so a later
// start with that mapping leaves the column unset (SPEC.md 1.10.2).
func TestARemapOnAnIdleTimerOfTheTuneIsWritten(t *testing.T) {
	one := made(t, Tune{Rate: 50, Table: ymxs.Once([]Row{
		on(ymxs.TimerC, remap(Mapped(volumes(5)))),
		on(ymxs.TimerC, struck(t, ymxs.R8, square, Mapped(volumes(5)))),
	})})
	expect(t, "column 33", mapping(one, 3), []byte{0x81, 0})
}

// After a deferred start with another mapping than the running ticks, a remap
// must be written even if it is the same as the kept mapping. After that, the
// running ticks and the waiting start have the same mapping, so a second
// remap to it can be left out (SPEC.md 6, rule 2(g)).
func TestARemapEqualToTheKeptMappingAfterADeferredStartIsWritten(t *testing.T) {
	v5 := Mapped(volumes(5))
	one := made(t, Tune{Rate: 50, Table: ymxs.Once([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapped(volumes(10)))),
		on(ymxs.TimerA, started(t, ymxs.Setting(ymxs.R8), other, true, v5)),
		on(ymxs.TimerA, remap(v5)),
		on(ymxs.TimerA, remap(v5)),
	})})
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0x82, 0x82, 0})
}

// After a deferred start with another mapping, the writer does not know in
// which frame it happens. A remap to the mapping that ran before must
// therefore be written, and written again if it is repeated, because the
// waiting start still has its first mapping (SPEC.md 1.10.3).
func TestARemapWhileAStartIsPendingThroughAnotherIsWritten(t *testing.T) {
	v10 := Mapped(volumes(10))
	one := made(t, Tune{Rate: 50, Table: ymxs.Once([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v10)),
		on(ymxs.TimerA, started(t, ymxs.Setting(ymxs.R8), other, true,
			Mapped(volumes(5)))),
		on(ymxs.TimerA, remap(v10)),
		on(ymxs.TimerA, remap(v10)),
	})})
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0x82, 0x81, 0x81})
}

// A remap is left out if the ticks already use the mapping and a waiting
// start cannot change it. After a deferred start with the same mapping, the
// current one is still known (SPEC.md 6, rule 2(g)).
func TestARemapToTheRunningMappingLeavesTheColumnUnset(t *testing.T) {
	v5 := Mapped(volumes(5))
	one := made(t, Tune{Rate: 50, Table: ymxs.Once([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v5)),
		on(ymxs.TimerA, remap(v5)),
		on(ymxs.TimerA, started(t, ymxs.Setting(ymxs.R8), other, true, v5)),
		on(ymxs.TimerA, remap(v5)),
	})})
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0, 0, 0})
}

// The mappings are still set when the tune repeats. The first start or remap
// of an effect after the repeat row must therefore write its mapping, if the
// effect uses tables (SPEC.md 6, rule 2(g)).
func TestTheRepeatRowWritesTheMappingColumn(t *testing.T) {
	v10 := Mapped(volumes(10))
	one := made(t, tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v10)),
		on(ymxs.TimerA, struck(t, ymxs.R8, other, v10)),
		on(ymxs.TimerA, remap(Mapped(volumes(5)))),
	}, 1))
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0x81, 0x82})
	again := made(t, tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, v10)),
		on(ymxs.TimerA, remap(v10)),
		on(ymxs.TimerA, remap(Mapped(volumes(5)))),
	}, 1))
	expect(t, "column 30 after a remap at the repeat row", mapping(again, 0),
		[]byte{0x81, 0x81, 0x82})
}

// An effect that only uses the identity has a mapping column with a constant
// 0, also if another effect uses tables and if it has starts and remaps after
// the repeat row (SPEC.md 1.10.3).
func TestAnIdentityEffectKeepsAConstantMappingColumn(t *testing.T) {
	identity := Mapped(Identity{})
	one := made(t, tune([]Row{
		{Effects: map[ymxs.Timer]Effect{
			ymxs.TimerA: struck(t, ymxs.R8, square, Mapped(volumes(10))),
			ymxs.TimerB: struck(t, ymxs.R9, square, Mapping{}),
		}},
		{Effects: map[ymxs.Timer]Effect{
			ymxs.TimerA: remap(Mapped(volumes(5))),
			ymxs.TimerB: remap(identity),
		}},
		on(ymxs.TimerB, struck(t, ymxs.R9, other, identity)),
		on(ymxs.TimerB, remap(Mapping{})),
		on(ymxs.TimerB, started(t, ymxs.Setting(ymxs.R9), square, true, Mapping{})),
		on(ymxs.TimerB, remap(identity)),
	}, 1))
	if one.Columns.Effects&ymxr.Maps == 0 {
		t.Fatal("the tune maps a value on Timer A, and bit 5 is clear")
	}
	// Timer B is effect 2
	expect(t, "column 32", mapping(one, 2), make([]byte, 6))
	expect(t, "column 30", mapping(one, 0), []byte{0x81, 0x82, 0, 0, 0, 0})
}

// remappedThrough returns a tune with a square that starts, and then a remap
// in each row, through each of count transformations.
func remappedThrough(t *testing.T, count int) Tune {
	t.Helper()
	rows := []Row{on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{}))}
	for n := 0; n < count; n++ {
		rows = append(rows, on(ymxs.TimerA, remap(Mapped(
			Transformation{Name: fmt.Sprint(n), Entries: make([]int, 16)}))))
	}
	return tune(rows, 0)
}

// The highest number of transformations in a mapping column must be accepted,
// and one more must be an error (SPEC.md 6.5).
func TestMoreThan127TransformationsIsALine(t *testing.T) {
	said := reported(t, remappedThrough(t, ymxr.MostTransformations+1))
	want := "the tune maps through 128 transformations, and a mapping column numbers 127"
	if said != want {
		t.Fatalf("the tune reports %q, and the line is %q", said, want)
	}
	one := made(t, remappedThrough(t, ymxr.MostTransformations))
	if len(one.Columns.Transformations) != ymxr.MostTransformations {
		t.Fatalf("127 transformations are %d tables", len(one.Columns.Transformations))
	}
}

// outsideThrough returns a tune with a square that starts, then a remap of
// Timer D, which is not in the tune, through each of count transformations,
// and at the end, if last is set, a remap of the square through one more.
func outsideThrough(t *testing.T, count int, last bool) Tune {
	t.Helper()
	rows := []Row{on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{}))}
	for n := 0; n < count; n++ {
		rows = append(rows, on(ymxs.TimerD, remap(Mapped(
			Transformation{Name: fmt.Sprint(n), Entries: make([]int, 16)}))))
	}
	if last {
		rows = append(rows, on(ymxs.TimerA, remap(Mapped(
			Transformation{Name: "last", Entries: make([]int, 16)}))))
	}
	return tune(rows, 0)
}

// A remap outside the tune is left out, and does not need version 10. In
// version 12, a remap of a timer that no row starts has no effect (YMXS,
// json.md 6.8), so its transformations are not used. Only the transformations
// that are used get a number (SPEC.md 3.3.5, 6.5; rule 2(a)).
func TestTransformationsOutsideTheTuneAreLeftOut(t *testing.T) {
	one := made(t, outsideThrough(t, ymxr.MostTransformations+1, false))
	if len(one.Columns.Column) != ymxr.C || one.Columns.Effects&ymxr.Maps != 0 ||
		len(one.Columns.Transformations) != 0 {
		t.Fatalf("the tune is %d columns, the effects used %b and %d tables",
			len(one.Columns.Column), one.Columns.Effects, len(one.Columns.Transformations))
	}
	written := file(t, one)
	if ymxr.GetWord(written, 4) != ymxr.Unmapped {
		t.Fatalf("the tune file is version %d", ymxr.GetWord(written, 4))
	}
	without := outsideThrough(t, 0, false).Table.Rows
	for n := 0; n <= ymxr.MostTransformations; n++ {
		without = append(without, Row{})
	}
	expect(t, "the file", written, file(t, made(t, tune(without, 0))))
	last := made(t, outsideThrough(t, ymxr.MostTransformations, true))
	if len(last.Columns.Transformations) != 1 {
		t.Fatalf("the remap on Timer A maps through %d transformations",
			len(last.Columns.Transformations))
	}
	if got := mapping(last, 0)[ymxr.MostTransformations+1]; got != 0x81 {
		t.Fatalf("the remap on Timer A writes %#x, and it selects transformation 1", got)
	}
}

// A mapping of a value before the last one of the target is an error, with
// the row of the original structure (SPEC.md 1.10.1, 6.5).
func TestAMappingOfAnotherValueIsALine(t *testing.T) {
	voice := Triple{Name: "voice", Table: ymxs.Repeating([]Three{
		{First: 0x60, Second: 1, Third: 15}}, 0)}
	said := reported(t, tune([]Row{on(ymxs.TimerA, started(t,
		ymxs.SetVoice{Voice: ymxs.VoiceA}, voice, false,
		Mapped(Identity{}, volumes(10), volumes(5))))}, 0))
	want := "row 0: the mapping maps value 1 of setVoiceA, and a mapping column maps its" +
		" value 2 alone"
	if said != want {
		t.Fatalf("the start reports %q, and the line is %q", said, want)
	}
}

// The tune of YMXS has a remap of all three values of setVoiceB. The error
// must be about the first one, the fine tone, and have the target of the last
// start.
func TestARemapOfThreeValuesOnSetVoiceBIsALine(t *testing.T) {
	chord := Triple{Name: "chord", Table: ymxs.Repeating([]Three{
		{First: 28, Second: 1, Third: 15}, {First: 214, Second: 0, Third: 12}}, 0)}
	half := Transformation{Name: "half", Entries: make([]int, 256)}
	for k := range half.Entries {
		half.Entries[k] = k / 2
	}
	said := reported(t, tune([]Row{
		{},
		on(ymxs.TimerB, started(t, ymxs.SetVoice{Voice: ymxs.VoiceB}, chord, false,
			Mapped(Identity{}, Identity{}, volumes(10)))),
		on(ymxs.TimerB, remap(Mapped(half, Transformation{Name: "half",
			Entries: volumes(8).Entries}, volumes(15)))),
	}, 1))
	want := "row 2: the mapping maps value 0 of setVoiceB, and a mapping column maps its" +
		" value 2 alone"
	if said != want {
		t.Fatalf("the remap reports %q, and the line is %q", said, want)
	}
}

// If padding is added before the repeat row, an error in a later mapping must
// still have the row of the original structure.
func TestTheRowOfAnErrorIsTheRowOfTheStructure(t *testing.T) {
	tone := Pair{Name: "tone", Table: ymxs.Repeating([]Two{
		{First: 0x60, Second: 1}}, 0)}
	rows := []Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		{},
		{},
		on(ymxs.TimerB, started(t, ymxs.SetTone{Voice: ymxs.VoiceB}, tone, false,
			Mapped(volumes(10), Identity{}))),
	}
	padded, frames := ymxr.PadToUnit(Read(tune(rows, 1)), 2, report.Quiet())
	if len(ymxs.Rows(padded)) == len(rows) {
		t.Fatal("the tune is padded to the unit")
	}
	_, err := schema.Padded(padded, frames)
	want := "row 3: the mapping maps value 0 of setToneB, and a mapping column maps its" +
		" value 1 alone"
	if err == nil || err.Error() != want {
		t.Fatalf("the start at row 3 reports %v", err)
	}
}

// A source of one column that only runs with mappings must be a counted
// source if it has keys of 128 or more. The key is then stored as a whole
// byte, and bit 31 of the source index is set (SPEC.md 3.1.6).
func TestAKeyOf128OnSetR10ThroughATransformationIsCounted(t *testing.T) {
	sample := RepeatingSource("sample", []int{128, 200, 255, 56, 0}, 0)
	one := made(t, tune([]Row{on(ymxs.TimerC, struck(t, ymxs.R10, sample,
		Mapped(whole)))}, 0))
	source := one.Sources.At(1)
	if !source.Counted {
		t.Fatal("the source of keys of 128 or more is marked")
	}
	expect(t, "the source's rows", source.Columns[0], []byte{128, 200, 255, 56, 0})
	file := file(t, one)
	if ymxr.GetLong(file, ymxr.IndexAt(ymxr.Version))&ymxr.Counted == 0 {
		t.Fatal("bit 31 of the source's index entry is clear")
	}
	// with keys below 128 the source keeps its marker
	low := made(t, tune([]Row{on(ymxs.TimerC, struck(t, ymxs.R10,
		RepeatingSource("low", []int{100, 50}, 0), Mapped(whole)))}, 0))
	if low.Sources.At(1).Counted {
		t.Fatal("the source of keys below 128 is counted")
	}
	expect(t, "the marked source's rows", low.Sources.At(1).Columns[0], []byte{100, 0x80 | 50})
}

// With the identity, a value for setR10 must fit in its register. The check
// of YMXS therefore rejects keys of a whole byte, also if the source has
// another start with a mapping.
func TestAKeyOf128ThroughTheIdentityIsAnErrorOfTheStructure(t *testing.T) {
	sample := RepeatingSource("sample", []int{128, 0}, 0)
	for _, rows := range [][]Row{
		{on(ymxs.TimerC, struck(t, ymxs.R10, sample, Mapping{}))},
		{
			on(ymxs.TimerC, struck(t, ymxs.R10, sample, Mapped(whole))),
			on(ymxs.TimerA, struck(t, ymxs.R8, sample, Mapping{})),
		},
	} {
		if faults := check.Tune(Read(tune(rows, 0))); len(faults) == 0 {
			t.Fatal("YMXS's check passes a value of 128 through the identity")
		}
	}
}

// On setToneX a key must be below 128, because the last column also has the
// marker. On setVoiceX the marker is in another column than the volume, so
// its keys can be whole bytes.
func TestAKeyOf128OnAWiderTarget(t *testing.T) {
	tone := Pair{Name: "tone", Table: ymxs.Repeating([]Two{
		{First: 0x60, Second: 200}}, 0)}
	said := reported(t, tune([]Row{on(ymxs.TimerA, started(t,
		ymxs.SetTone{Voice: ymxs.VoiceA}, tone, false,
		Mapped(Identity{}, whole)))}, 0))
	want := "the source tone has the value 200 in row 0 of column 1, and bit 7 of the" +
		" marker's column is the marker"
	if said != want {
		t.Fatalf("the source reports %q, and the line is %q", said, want)
	}
	voice := Triple{Name: "voice", Table: ymxs.Repeating([]Three{
		{First: 0x60, Second: 1, Third: 255}}, 0)}
	one := made(t, tune([]Row{on(ymxs.TimerA, started(t,
		ymxs.SetVoice{Voice: ymxs.VoiceA}, voice, false,
		Mapped(Identity{}, Identity{}, whole)))}, 0))
	if one.Sources.At(1).Counted {
		t.Fatal("the source on setVoiceA is counted")
	}
	expect(t, "the volume column", one.Sources.At(1).Columns[2], []byte{255})
}

// A key k on setR7 is stored as k + 192, so that both bits of the ports are
// set. A key above 63 is an error (SPEC.md 6, rule 2(f)).
func TestSetR7ThroughATransformation(t *testing.T) {
	ports := Transformation{Name: "ports", Entries: make([]int, 64)}
	for k := range ports.Entries {
		ports.Entries[k] = 63 - k
	}
	mixer := RepeatingSource("mixer", []int{0x38, 0, 63}, 0)
	one := made(t, tune([]Row{on(ymxs.TimerA, struck(t, ymxs.R7, mixer,
		Mapped(ports)))}, 0))
	source := one.Sources.At(1)
	if !source.Counted {
		t.Fatal("the source on setR7 is marked")
	}
	expect(t, "the source's rows", source.Columns[0], []byte{0xF8, 0xC0, 0xFF})
	expect(t, "column 30", mapping(one, 0), []byte{0x81})
	wide := Transformation{Name: "wide", Entries: make([]int, 256)}
	keys := RepeatingSource("keys", []int{0, 64}, 0)
	said := reported(t, tune([]Row{on(ymxs.TimerA, struck(t, ymxs.R7, keys,
		Mapped(wide)))}, 0))
	want := "the source keys has the key 64 in row 1 on setR7, and a key on setR7 is 0 to 63"
	if said != want {
		t.Fatalf("the source reports %q, and the line is %q", said, want)
	}
}

// A source cannot be used on both setR7 and setR0, because the bits of the
// ports would be part of the value on R0. This is an error with and without a
// mapping, and in either order of the starts (SPEC.md 6, rule 2(f)).
func TestASourceOnSetR7AndOnAnotherTargetIsALine(t *testing.T) {
	gate := RepeatingSource("gate", []int{56, 57}, 0)
	gated := Transformation{Name: "gated", Entries: make([]int, 64)}
	for k := range gated.Entries {
		gated.Entries[k] = k
	}
	want := "the source gate runs on setR7 and on setR0, and every row of a source on" +
		" setR7 has bits 7 and 6 set (SPEC.md rule 2(f))"
	for _, mapped := range []Mapping{Mapped(gated), {}} {
		mixer := struck(t, ymxs.R7, gate, mapped)
		tone := struck(t, ymxs.R0, gate, Mapping{})
		for _, rows := range [][]Row{
			{on(ymxs.TimerA, mixer), on(ymxs.TimerB, tone)},
			{on(ymxs.TimerA, tone), on(ymxs.TimerB, mixer)},
		} {
			one := tune(rows, 0)
			if faults := check.Tune(Read(one)); len(faults) > 0 {
				t.Fatalf("the structure is wrong: %v", faults)
			}
			if said := reported(t, one); said != want {
				t.Fatalf("the source reports %q, and the line is %q", said, want)
			}
		}
	}
}

// The marker of a source of one column is in column 0 for each target. If one
// of its targets needs all eight bits, the source is counted for all of them
// (SPEC.md 3.1.6, rule 2(d)). setR7 cannot be one of two targets (rule 2(f)).
func TestASourceOfOneColumnForTwoRegistersIsCounted(t *testing.T) {
	ramp := RepeatingSource("ramp", []int{0, 5, 10, 15}, 0)
	shared := func(first, second ymxs.Register) Tune {
		return tune([]Row{on(ymxs.TimerA, struck(t, first, ramp, Mapping{})),
			on(ymxs.TimerB, struck(t, second, ramp, Mapping{}))}, 0)
	}
	for _, one := range []struct {
		first, second ymxs.Register
		counted       bool
	}{
		{ymxs.R0, ymxs.R8, true}, {ymxs.R8, ymxs.R0, true}, {ymxs.R11, ymxs.R6, true},
		{ymxs.R2, ymxs.R13, true}, {ymxs.R8, ymxs.R6, false},
	} {
		source := made(t, shared(one.first, one.second)).Sources.At(1)
		if source.Counted != one.counted {
			t.Errorf("a source on R%d and R%d is counted %v, not %v", one.first, one.second,
				source.Counted, one.counted)
		}
	}
	want := "the source ramp runs on setR7 and on setR8, and every row of a source on" +
		" setR7 has bits 7 and 6 set (SPEC.md rule 2(f))"
	for _, one := range []Tune{shared(ymxs.R7, ymxs.R8), shared(ymxs.R8, ymxs.R7)} {
		if said := reported(t, one); said != want {
			t.Errorf("the source reports %q, and the line is %q", said, want)
		}
	}
}

// rate returns a rate with this divisor and count, without resets.
func rate(t *testing.T, by, count int) Timing {
	t.Helper()
	prescaler, err := ymxs.PrescalerBy(by)
	if err != nil {
		t.Fatal(err)
	}
	return Timing{Prescaler: prescaler, Count: count}
}

// startAt returns a start of the source on the register with this timing and
// the identity, which can be deferred.
func startAt(t *testing.T, register ymxs.Register, source Single, timing Timing,
	deferred bool) Start {
	t.Helper()
	start, err := Starting(ymxs.Setting(register), source, timing, deferred,
		Mapping{}, Whole(source))
	if err != nil {
		t.Fatal(err)
	}
	return start
}

// retunedAtTheRepeatRow returns three rows that repeat to row 1: a start with
// divisor 4 and count 100, a retune to the same rate, and a retune to by and
// count, which is the rate after the last row.
func retunedAtTheRepeatRow(t *testing.T, by, count int) Tune {
	return tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		on(ymxs.TimerA, Retune{Timing: rate(t, 4, 100)}),
		on(ymxs.TimerA, Retune{Timing: rate(t, by, count)}),
	}, 1)
}

// both returns a row with an operation on each of Timers A and D.
func both(a, d Effect) Row {
	return Row{Effects: map[ymxs.Timer]Effect{ymxs.TimerA: a, ymxs.TimerD: d}}
}

// ratesOfTheStructure compares the record of the tune, over the first pass
// and one pass of the loop (SPEC.md 7.4), with the rates in its rows, and its
// table with rules 4(b) and 4(d):
//
//   - In the frame of each start and retune, the kept select and count of the
//     effect are those of the operation (YMXS, SPEC.md 7.4).
//   - A start may only leave the control column unset if the start before it
//     has a source that repeats, does not have bit 3 set, and is not followed
//     by a stop.
//   - The first start or retune after a deferred start sets both columns of the
//     rate.
//
// It returns the number of starts and retunes in the repeat row when it is
// read for the second time.
func ratesOfTheStructure(t *testing.T, one Tune) int {
	t.Helper()
	tuneFile := file(t, made(t, one))
	read, err := ymxr.Read(tuneFile)
	if err != nil {
		t.Fatal(err)
	}
	lines := strings.Split(strings.TrimSuffix(string(trace.Record(tuneFile, -1)), "\n"),
		"\n")
	entry := regexp.MustCompile(`"(\d)":\{"target":\d+,"source":\d+,"select":(\d+),` +
		`"count":(\d+)`)
	rows := one.Table.Rows
	repeat, _ := one.Table.Repeat()
	sources := Sources(one)
	var selects, count [4]int
	var counting, deferred [4]bool
	again := 0
	for k := 0; k+1 < len(lines); k++ {
		r := k
		if k >= len(rows) {
			r = repeat + (k-len(rows))%(len(rows)-repeat)
		}
		for _, found := range entry.FindAllStringSubmatch(lines[k+1], -1) {
			i, _ := strconv.Atoi(found[1])
			selects[i], _ = strconv.Atoi(found[2])
			count[i], _ = strconv.Atoi(found[3])
		}
		for i := 0; i < 4; i++ {
			source := int(read.Table.Column(ymxr.Effect + 4*i + 1)[r])
			control := int(read.Table.Column(ymxr.Effect + 4*i + 2)[r])
			if source == 0x80 {
				counting[i] = false
			} else if source > 0x80 {
				repeats := Repeats(sources[source-0x81])
				if control&0x80 == 0 {
					if !counting[i] {
						t.Fatalf("frame %d: effect %d starts with the control column unset"+
							" on a stopped timer", k, i)
					}
					counting[i] = counting[i] && repeats
				} else {
					counting[i] = control&ymxr.Deferred == 0 && repeats
				}
			}
		}
		for _, op := range Effects(rows[r]) {
			var timing Timing
			starts := false
			switch e := op.Effect.(type) {
			case Start:
				timing = e.Timing
				starts = e.Deferred
			case Retune:
				timing = e.Timing
			default:
				continue
			}
			i := 0
			for schema.Timer(i) != op.Timer {
				i++
			}
			if deferred[i] {
				control := read.Table.Column(ymxr.Effect + 4*i + 2)[r]
				written := read.Table.Column(ymxr.Effect + 4*i + 3)[r]
				if control&0x80 == 0 || written == 0 && control&ymxr.CountValue == 0 {
					t.Fatalf("frame %d, row %d, effect %d: the first start or retune after a"+
						" deferred start sets the rate columns %#x and %#x", k, r, i, control,
						written)
				}
			}
			deferred[i] = starts
			if ymxr.Prescaler[selects[i]] != ymxs.Divides(timing.Prescaler) ||
				count[i] != timing.Count {
				t.Fatalf("frame %d, row %d, effect %d: the kept select %d and count %d, and"+
					" the structure's divisor %d and count %d", k, r, i, selects[i], count[i],
					ymxs.Divides(timing.Prescaler), timing.Count)
			}
			if k >= len(rows) && r == repeat {
				again++
			}
		}
	}
	return again
}

// rateColumns returns the control and count columns of effect i in row r.
func rateColumns(one schema.Made, i, r int) []byte {
	return []byte{one.Columns.Column[ymxr.Effect+4*i+2][r],
		one.Columns.Column[ymxr.Effect+4*i+3][r]}
}

// The retune in the repeat row has the count of the first pass, but the last
// row leaves another one. The repeat row must therefore write the count
// column, and the second pass must record the count of the structure. The
// select is the same, so the control column stays unset (SPEC.md rule 4(e)).
func TestTheRepeatRowWritesACountTheLastRowLeavesOtherwise(t *testing.T) {
	one := retunedAtTheRepeatRow(t, 4, 90)
	expect(t, "the rate columns of the repeat row", rateColumns(made(t, one), 0, 1),
		[]byte{0, 100})
	if again := ratesOfTheStructure(t, one); again != 1 {
		t.Fatalf("the repeat row read a second time has %d retunes", again)
	}
}

// The last row leaves another select than before the repeat row, and the same
// count. The repeat row must write only the control column (SPEC.md rule
// 4(e)).
func TestTheRepeatRowWritesASelectTheLastRowLeavesOtherwise(t *testing.T) {
	one := retunedAtTheRepeatRow(t, 10, 100)
	expect(t, "the rate columns of the repeat row", rateColumns(made(t, one), 0, 1),
		[]byte{0x81, 0})
	if again := ratesOfTheStructure(t, one); again != 1 {
		t.Fatalf("the repeat row read a second time has %d retunes", again)
	}
}

// The timer runs before the repeat row, and is stopped after the last row.
// The start in the repeat row must write both columns of the rate, so that
// its select starts the timer in the second pass (SPEC.md 4.3 step 5, rule
// 4(e)).
func TestTheRepeatRowStartsATimerTheLastRowStops(t *testing.T) {
	one := tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		on(ymxs.TimerA, startAt(t, ymxs.R8, other, rate(t, 4, 100), false)),
		on(ymxs.TimerA, Stop{}),
	}, 1)
	expect(t, "the rate columns of the repeat row", rateColumns(made(t, one), 0, 1),
		[]byte{0x81, 100})
	if again := ratesOfTheStructure(t, one); again != 1 {
		t.Fatalf("the repeat row read a second time has %d starts", again)
	}
}

// After a deferred start in the last row, the rate is not known when the tune
// repeats. The start in the repeat row must therefore write both columns of
// the rate (SPEC.md rule 4(d), 4(e)).
func TestAStartPendingAcrossTheWrapOpensTheRate(t *testing.T) {
	eight := RepeatingSource("eight", []int{9, 8, 7, 6, 5, 4, 3, 2}, 0)
	one := tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		on(ymxs.TimerA, startAt(t, ymxs.R8, eight, rate(t, 4, 100), false)),
		on(ymxs.TimerA, startAt(t, ymxs.R8, other, rate(t, 4, 90), true)),
	}, 1)
	expect(t, "the rate columns of the repeat row", rateColumns(made(t, one), 0, 1),
		[]byte{0x81, 100})
	if again := ratesOfTheStructure(t, one); again != 1 {
		t.Fatalf("the repeat row read a second time has %d starts", again)
	}
}

// After a deferred start in the last row, the rate is not known when the tune
// repeats. The retune in the repeat row must therefore set both columns of
// the rate (SPEC.md rule 4(d), 4(e)). The record cannot show this, because it
// has 100 in the repeat row in either case. Commit 9f66c42 left both columns
// unset, and the timer then ran with 90 in the second pass, until the tick in
// which the start happened.
func TestTheFirstRetuneAfterADeferredStartAcrossTheWrapSetsBothColumns(t *testing.T) {
	one := tune([]Row{
		on(ymxs.TimerA, struck(t, ymxs.R8, square, Mapping{})),
		on(ymxs.TimerA, Retune{Timing: rate(t, 4, 100)}),
		on(ymxs.TimerA, Retune{Timing: rate(t, 4, 90)}),
		on(ymxs.TimerA, startAt(t, ymxs.R8, other, rate(t, 4, 100), true)),
	}, 1)
	expect(t, "the rate columns of the repeat row", rateColumns(made(t, one), 0, 1),
		[]byte{0x81, 100})
	if again := ratesOfTheStructure(t, one); again != 1 {
		t.Fatalf("the repeat row read a second time has %d retunes", again)
	}
}

// If the last row leaves the select, the count and the state of each timer as
// they are before the repeat row, the repeat row does not write the columns
// of the rate. The file must be the same as that of commit 9f66c42, byte for
// byte.
func TestARateThatAgreesAcrossTheWrapIsLeftUnset(t *testing.T) {
	first, err := ymxs.PrescalerBy(4)
	if err != nil {
		t.Fatal(err)
	}
	one := tune([]Row{
		both(struck(t, ymxs.R8, square, Mapping{}), startAt(t, ymxs.R9, other,
			Timing{Prescaler: first, Count: 60, TimerReset: true, PlaceReset: true},
			false)),
		both(Retune{Timing: rate(t, 4, 100)}, startAt(t, ymxs.R9, square,
			rate(t, 4, 60), false)),
		both(Retune{Timing: rate(t, 10, 90)}, startAt(t, ymxs.R9, other,
			rate(t, 4, 100), false)),
		both(Retune{Timing: rate(t, 4, 100)}, startAt(t, ymxs.R9, square,
			rate(t, 4, 60), false)),
	}, 1)
	columns := made(t, one)
	for i := 0; i < 2; i++ {
		expect(t, fmt.Sprintf("the rate columns of effect %d at the repeat row", i),
			rateColumns(columns, i, 1), []byte{0, 0})
	}
	if again := ratesOfTheStructure(t, one); again != 2 {
		t.Fatalf("the repeat row read a second time has %d operations", again)
	}
	sum := sha256.Sum256(file(t, columns))
	if got := hex.EncodeToString(sum[:]); got !=
		"229eebd5b3a0e8040525fc4d79cef42044ed9fc0993eae5375d19ef6548fb197" {
		t.Fatalf("the tune file has the sha256 %s", got)
	}
}

// triangleUnder returns a start on setR8 of a triangle of 32 rows, with this
// cut.
func triangleUnder(t *testing.T, cut ymxs.Cut) Start {
	t.Helper()
	values := make([]int, 32)
	for n := range values {
		values[n] = n
		if n >= 16 {
			values[n] = 31 - n
		}
	}
	triangle := RepeatingSource("triangle", values, 0)
	start, err := Starting(ymxs.Setting(ymxs.R8), triangle, timing(t), false,
		Mapping{}, cut)
	if err != nil {
		t.Fatal(err)
	}
	return start
}

// Rule 2(i): a start writes the cut column if its value differs from the kept
// cut, with 0 for all rows. A recut writes it if its cut differs from the
// current one, also if the timer is stopped. A stop does not write the
// column, and the current cut becomes the kept cut. In a tune without
// mappings, the cut columns are 30 to 33 (SPEC.md 3.3.5).
func TestTheCutColumnIsWrittenWhereItDiffersFromWhatThePlayerKeeps(t *testing.T) {
	low := ymxs.Cut{First: 0, Last: 15}
	high := ymxs.Cut{First: 16, Last: 31}
	whole := ymxs.Cut{First: 0, Last: 31}
	one := made(t, tune([]Row{
		on(ymxs.TimerA, triangleUnder(t, low)),
		on(ymxs.TimerA, Recut{Cut: low}),
		on(ymxs.TimerA, Recut{Cut: high}),
		on(ymxs.TimerA, triangleUnder(t, high)),
		on(ymxs.TimerA, triangleUnder(t, whole)),
		on(ymxs.TimerA, Stop{}),
		on(ymxs.TimerA, Recut{Cut: whole}),
		on(ymxs.TimerA, Recut{Cut: high}),
	}, 7))
	if one.Columns.Effects != ymxr.Cuts|1 || len(one.Columns.Column) != ymxr.Mapped {
		t.Fatalf("effects %#x and %d columns, where bit 6 and 34 columns are",
			one.Columns.Effects, len(one.Columns.Column))
	}
	want := []ymxr.Cut{{First: 0, Last: 15}, {First: 16, Last: 31}, {First: 0, Last: 31}}
	if fmt.Sprint(one.Columns.Cuts) != fmt.Sprint(want) {
		t.Fatalf("the cuts are %v, where first-use order is %v", one.Columns.Cuts, want)
	}
	expect(t, "the cut column", one.Columns.Column[ymxr.MappingColumn],
		[]byte{0x81, 0x00, 0x82, 0x00, 0x80, 0x00, 0x83, 0x82})
}

// A recut on a timer outside the tune does not write a column, as for a
// remap, also if a start in the tune uses the same cut (SPEC.md 6, rule
// 2(a)).
func TestARecutOutsideTheTuneIsLeftOut(t *testing.T) {
	low := ymxs.Cut{First: 0, Last: 15}
	with := made(t, tune([]Row{on(ymxs.TimerA, triangleUnder(t, low)),
		on(ymxs.TimerD, Recut{Cut: low})}, 0))
	without := made(t, tune([]Row{on(ymxs.TimerA, triangleUnder(t, low)), {}}, 0))
	expect(t, "the tune file", file(t, with), file(t, without))
}

// pulse returns a tune as YMXS text, in which Timer A plays a source of two
// columns, with a start in each row where targets has a target and with parts
// as its other columns.
func pulse(repeat string, divisor int, targets []int, parts string) string {
	timer := ""
	for _, one := range []struct {
		name  string
		value int
	}{{"source", 1}, {"prescaler", divisor}, {"count", 250}, {"timerReset", 1},
		{"placeReset", 1}} {
		column := make([]string, len(targets))
		for f, on := range targets {
			column[f] = "-1"
			if on >= 0 {
				column[f] = fmt.Sprint(one.value)
			}
		}
		timer += fmt.Sprintf(`"%s":[%s],`, one.name, strings.Join(column, ","))
	}
	target := strings.Join(strings.Fields(strings.Trim(fmt.Sprint(targets), "[]")), ",")
	return fmt.Sprintf(`{"format":"ymxs","version":15,"tunes":[{"title":"t","composer":"",`+
		`"writer":"","rate":50,"rows":%d,"repeat":%s,"sources":[{"name":"s","repeat":0,`+
		`"values":[[200,1],[100,1],[150,2],[80,1]]}],"transformations":[{"name":"half",`+
		`"entries":[0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}],"registers":{"r7":[62,%d],`+
		`"r8":[15,%d]},"timerA":{%s"target":[%s],%s}}]}`, len(targets), repeat,
		1-len(targets), 1-len(targets), timer, target, parts)
}

// A new cut is an error where the effect can run on a sync target. In "wrap"
// the sync runs over the wrap to the cut, and in "defer" it can run until the
// switch of the deferred start before the cut. In the others a stop or a
// restore has ended the sync, and the cut and the mapping are for the next
// start.
func TestACutAfterASyncIsAnErrorUntilTheSyncHasEnded(t *testing.T) {
	cut := `"first":[-1,-1,1,-1],"last":[-1,-1,2,-1]`
	const wrong = "row 2: syncToneA runs under a cut, which this version leaves to a later one" +
		" (SPEC.md section 8)"
	for _, one := range []struct {
		name, structure, fault string
		cuts, transformations  int
	}{
		{"wrap", pulse("2", 64, []int{14, -1, -1, -1, 25, -1},
			`"first":[-1,-1,1,-3],"last":[-1,-1,2,-3]`), wrong, 0, 0},
		{"defer", pulse("null", 200, []int{25, 14, -1, -1},
			`"deferred":[-1,1,-1,-1],`+cut), wrong, 0, 0},
		{"stopped", pulse("null", 64, []int{25, -1, -1, 14},
			`"stop":[-1,1,-1,-1],`+cut), "", 1, 0},
		{"mapped", pulse("null", 64, []int{25, -1, -1, 14},
			`"stop":[-1,1,-1,-1],"mapping":{"r1":[-1,-1,1,-1]}`), "", 0, 1},
		{"restored", pulse("null", 64, []int{25, -1, -1, 14},
			`"claimRestore":[1,2,1,-1],"mapping":{"r1":[-1,-1,1,-1]},`+cut), "", 1, 1},
	} {
		multi, err := text.Read(one.structure)
		if err != nil {
			t.Fatal(err)
		}
		for unit := 1; unit <= 2; unit++ {
			padded, frames := ymxr.PadToUnit(multi.Tunes[0], unit, report.Of(false))
			made, err := schema.Padded(padded, frames)
			fault := ""
			if err != nil {
				fault = err.Error()
			}
			if fault != one.fault || len(made.Columns.Cuts) != one.cuts ||
				len(made.Columns.Transformations) != one.transformations {
				t.Errorf("%s at unit %d: %d cuts, %d transformations and the error %q",
					one.name, unit, len(made.Columns.Cuts),
					len(made.Columns.Transformations), fault)
			}
		}
	}
}

// moving returns a tune of four rows as YMXS text, in which Timer A starts
// source 1 and later source 2, in the rows where targets has a target. second
// has the values of source 2, and parts the other columns of the timer.
func moving(repeat int, targets [4]int, second, parts string) string {
	column := func(value func(started int) int) string {
		var out [4]string
		started := 0
		for f, on := range targets {
			out[f] = "-1"
			if on >= 0 {
				started++
				out[f] = fmt.Sprint(value(started))
			}
		}
		return "[" + strings.Join(out[:], ",") + "]"
	}
	always := func(value int) string {
		return column(func(int) int { return value })
	}
	target := fmt.Sprintf("[%d,%d,%d,%d]", targets[0], targets[1], targets[2], targets[3])
	return fmt.Sprintf(`{"format":"ymxs","version":15,"tunes":[{"title":"t","composer":"",`+
		`"writer":"","rate":50,"rows":4,"repeat":%d,"sources":[{"name":"a","repeat":0,`+
		`"values":[15,13,11,9]},{"name":"b","repeat":0,"values":%s}],"transformations":[`+
		`{"name":"half","entries":[0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}],`+
		`"registers":{"r7":[56,-3]},"timerA":{"source":%s,"target":%s,"prescaler":%s,`+
		`"count":%s,"timerReset":%s,"placeReset":%s,%s}}]}`, repeat, second,
		column(func(started int) int { return started }), target, always(50), always(200),
		always(1), always(1), parts)
}

// At the repeat row the timer comes from the last row, on the target of its
// last start. A change of the mapping in the loop has one number for both
// passes (SPEC.md 6, rule 2(g)). While a deferred start can be pending, also
// over the wrap, it needs the same part for each target.
func TestARemapInTheLoopIsForTheTargetsOfBothPasses(t *testing.T) {
	const second = "[14,12,10,8]"
	up := [4]int{8, -1, 9, -1}
	const deferred = `"deferred":[-1,-1,1,-1],"mapping":{"r8":[1,0,-1,-1]`
	for _, one := range []struct {
		structure string
		wrong     string // the targets in the error
		want      []byte // the mapping column without an error
	}{
		{moving(1, up, second, `"mapping":{"r8":[0,1,-1,-1]}`), "setR8 or setR9", nil},
		{moving(1, up, second, `"mapping":{"r9":[-1,1,0,-1]}`), "setR8 or setR9", nil},
		{moving(1, [4]int{8, -1, 25, -1}, "[[200,0],[201,0],[202,0],[203,0]]",
			`"mapping":{"r8":[0,1,-1,-1]}`), "setR8 or syncToneA", nil},
		// Both targets have the identity after row 1.
		{moving(1, up, second, `"mapping":{"r8":[1,0,-1,-1]}`), "", []byte{0x81, 0x80, 0, 0}},
		// The first pass runs on R9, and R8 has its part already in the loop.
		{moving(1, [4]int{9, -1, 8, -1}, second, `"mapping":{"r8":[-1,1,-1,-1]}`), "",
			[]byte{0, 0, 0x81, 0}},
		// The timer is idle in row 0 of the first pass. A number there is also
		// for the start in row 1, which needs the identity in that pass.
		{moving(0, [4]int{-1, 9, 8, -1}, second,
			`"mapping":{"r8":[1,-1,-1,-1],"r9":[-1,-1,1,-1]}`), "", []byte{0, 0, 0x81, 0}},
		{moving(1, up, second, deferred+"}"), "setR8 or setR9", nil},
		{moving(1, up, second, deferred+`,"r9":[-1,0,-1,-1]}`), "", []byte{0x81, 0x80, 0, 0}},
	} {
		multi, err := text.Read(one.structure)
		if err != nil {
			t.Fatal(err)
		}
		made, err := schema.Of(multi.Tunes[0])
		if one.wrong != "" {
			want := "row 1: Timer A changes the parts of an effect on " + one.wrong + " to other" +
				" parts for their last values, and a mapping column is one number a row"
			if err == nil || err.Error() != want {
				t.Errorf("%s: the error is %v, not %q", one.structure, err, want)
			}
			continue
		}
		if err != nil {
			t.Errorf("%s: %v", one.structure, err)
			continue
		}
		expect(t, one.structure, mapping(made, 0), one.want)
	}
}
