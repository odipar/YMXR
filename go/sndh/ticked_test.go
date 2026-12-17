package sndh_test

// The model of the ticks (ticked.go) against the 68000 rig's -ticked check
// (tools.md 17), as TickedTest in the Java tree: on each tune of the kit
// and of ym/ticked, the reads of a select it counts and those it answers
// otherwise are the rig's, over the rig's 3,000 frames at L0 of the tune's
// rate, on the core the tools build for the tune alone. The figures are
// those of the rig at the same 68000 source.

import (
	"bytes"
	"os"
	"path/filepath"
	"reflect"
	"slices"
	"sort"
	"strings"
	"testing"

	"github.com/odipar/ymxs/go/text"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// kitReads is the rig's reads of a select in each tune of the kit with
// any; the others have none.
var kitReads = map[string]int{
	"copy-from-frame.ymxr":   2250,
	"cut.ymxr":               2750,
	"cuts.ymxr":              3000,
	"deferred.ymxr":          314,
	"mapped.ymxr":            2429,
	"sync-copies.ymxr":       4950,
	"sync-even.ymxr":         2252,
	"sync-heads.ymxr":        3004,
	"sync-start-copies.ymxr": 7750,
	"sync-starts.ymxr":       625,
	"sync-targets.ymxr":      6750,
	"sync-volume.ymxr":       2250,
	"sync.ymxr":              4875,
}

// deferredReads is the rig's reads of a select in each case of a deferred
// start, in the order of deferred-starts.json.
var deferredReads = []int{125, 125, 250, 125, 250, 125, 125, 125, 125, 125, 125, 125, 125,
	250, 375, 875, 375, 500, 875, 750}

// probeReads is the rig's reads of a select in p1 to p14, a recut's read
// of a select other than 0 of a start the model has not read left out.
var probeReads = []int{250, 250, 250, 250, 500, 500, 500, 750, 500, 500, 500, 750, 1000,
	1000}

// warnedReads is the rig's reads of a select in w1, a remap after the halt
// of a start the model does not follow, and the first frame of those it
// answers otherwise, on Timer A, one every 12 frames after it.
const warnedReads, warnedFirst = 750, 3

// loopReads is the rig's reads of a select in s12 and s2, a remap and a select
// after the halt of a start without the place's reset, after a source that
// loops and after no source.
var loopReads = []int{750, 500}

// copyReads is the rig's reads of a select in c4, c4p, c4b and c5, copy
// from frame beside a deferred start.
var copyReads = []int{500, 500, 1000, 1126}

// columnReads is the rig's reads of a select in h1 to h6, sources of two
// columns on setNoiseA and copy from frame on syncToneC.
var columnReads = []int{0, 376, 376, 376, 751, 751}

// resolveReads is the rig's reads of a select in s15, a remap after the
// halt of a recut of a lookup kind.
const resolveReads = 751

// rowReads is the rig's reads of a select in q1 to q12, the rows of pass
// 3b.
var rowReads = []int{0, 0, 0, 0, 0, 750, 0, 0, 0, 0, 250, 0}

// gapReads is the rig's reads of a select in g1 to g7, the gap to a square
// or a source of one row.
var gapReads = []int{375, 375, 375, 375, 375, 187, 375}

// gapFirst is the first frame of g7 the rig answers otherwise, on Timer A,
// one every 16 frames after it.
const gapFirst = 11

// deferredRowReads is the rig's reads of a select in d1 to d17, a deferred
// start after a row of pass 3b or a recut, or after the halt of a switch,
// and a switch to a square under a cut.
var deferredRowReads = []int{563, 563, 563, 563, 751, 563, 751, 563, 563, 751, 563, 751,
	938, 564, 834, 750, 375}

// pendingRowReads is the rig's reads of a select in n1 to n5, rows that
// write the timer while a deferred start is pending.
var pendingRowReads = []int{1125, 1250, 1500, 1500, 1250}

// droppedReads is the rig's reads of a select in m1 to m5, rows that drop
// a deferred start before its switch.
var droppedReads = []int{1625, 2000, 1500, 1875, 1750}

// markerReads is the rig's reads of a select in e1 to e8, a marker before
// the last row of the fall.
var markerReads = []int{0, 0, 0, 0, 500, 500, 376, 751}

// marked is the row of the fall whose marker e1 to e8 set, before its last.
const marked = 5

// tickedFiles is the tune file of each structure of a file under
// ym/ticked, as ymxs-to-ymxr writes it.
func tickedFiles(t *testing.T, name string) [][]byte {
	t.Helper()
	read, err := os.ReadFile(filepath.Join("../../ym/ticked", name))
	if err != nil {
		t.Fatal(err)
	}
	multis, err := text.ReadAll(string(read))
	if err != nil {
		t.Fatal(err)
	}
	var out [][]byte
	for _, multi := range multis {
		for _, tune := range multi.Tunes {
			said := report.Of(false)
			padded, frames := ymxr.PadToUnit(tune, 2, said)
			made, err := schema.Padded(padded, frames)
			if err != nil {
				t.Fatal(err)
			}
			written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate, 2, 1,
				ymxr.Choose, ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX3}, false, 0), said,
				tune.Title)
			if err != nil {
				t.Fatal(err)
			}
			out = append(out, written.File)
		}
	}
	return out
}

func tickedTunes(t *testing.T, name string) []ymxr.File {
	t.Helper()
	var out []ymxr.File
	for _, file := range tickedFiles(t, name) {
		tune, err := ymxr.Read(file)
		if err != nil {
			t.Fatal(err)
		}
		out = append(out, tune)
	}
	return out
}

// tickedCore is the core the tools build for tune alone, as carried.
func tickedCore(tune ymxr.File) sndh.TickedCore {
	mapped := tune.Effects&(ymxr.Maps|ymxr.Cuts|ymxr.Copies) != 0
	return sndh.CarriedCore(mapped, tune.Effects&ymxr.Defers != 0)
}

func tickedRun(t *testing.T, tune ymxr.File) sndh.TickedRun {
	t.Helper()
	run, ok := sndh.Ticked(tune, sndh.LengthOf(tune.FrameRate), tickedCore(tune),
		sndh.TickedFrames)
	if !ok {
		t.Fatal("the model does not read the tune")
	}
	return run
}

// everyTwelfth is the reads of Timer A from first, one every 12 frames, to
// the rig's last frame.
func everyTwelfth(first int) []sndh.TickedRead {
	return every(first, 12)
}

// every is the reads of Timer A from first, one every rows frames, to the
// rig's last frame.
func every(first, rows int) []sndh.TickedRead {
	var out []sndh.TickedRead
	for f := first; f < sndh.TickedFrames; f += rows {
		out = append(out, sndh.TickedRead{Frame: f})
	}
	return out
}

func TestTheKitHasTheReadsOfTheRigAndAnswersEachAsTheTimer(t *testing.T) {
	names, err := filepath.Glob("../../doc/conformance/tunes/*.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	sort.Strings(names)
	// every tune but the one of a version past the readers'
	names = slices.DeleteFunc(names, func(name string) bool {
		return filepath.Base(name) == "wrong-version.ymxr"
	})
	if len(names) != 28 {
		t.Fatalf("the kit has %d tunes", len(names))
	}
	for _, name := range names {
		file, err := os.ReadFile(name)
		if err != nil {
			t.Fatal(err)
		}
		tune, err := ymxr.Read(file)
		if err != nil {
			t.Fatal(err)
		}
		base := filepath.Base(name)
		run := tickedRun(t, tune)
		if run.Reads != kitReads[base] || len(run.Otherwise) != 0 {
			t.Errorf("%s: %d reads, %v otherwise; the rig's %d, none otherwise", base,
				run.Reads, run.Otherwise, kitReads[base])
		}
		core := tickedCore(tune)
		linked := sndh.LinkedCore(core.Mapped, core.Defers, []ymxr.File{tune})
		if said := sndh.TickedWarnings([]ymxr.File{tune},
			[][]int64{{sndh.LengthOf(tune.FrameRate)}}, linked); len(said) != 0 {
			t.Errorf("%s: %v", base, said)
		}
	}
}

func TestTheRigsDeferredStartsHaveItsReadsAndAnswerEachAsTheTimer(t *testing.T) {
	tunes := tickedTunes(t, "deferred-starts.json")
	if len(tunes) != len(deferredReads) {
		t.Fatalf("%d cases", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != deferredReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("case %d: %d reads, %v otherwise; the rig's %d, none otherwise", i+1,
				run.Reads, run.Otherwise, deferredReads[i])
		}
	}
}

func TestTheProbesHaveTheReadsOfTheRigAndAnswerEachAsTheTimer(t *testing.T) {
	tunes := append(tickedTunes(t, "probes.json"), tickedTunes(t, "deferred-probes.json")...)
	if len(tunes) != len(probeReads) {
		t.Fatalf("%d probes", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if run.Reads != probeReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("p%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), probeReads[i])
		}
	}
}

// A recut's read of a select other than 0 of a start the model has not
// read is left out (buffer.S, ymxr_bxhead): p1 recuts its start under the
// cut (0, 2) after the halt, the select 4, and warns of no read.
func TestARecutOfAStartTheModelHasNotReadWarnsOfNoRead(t *testing.T) {
	tunes := tickedTunes(t, "probes.json")[:1]
	lengths := [][]int64{{sndh.LengthOf(50)}}
	if got := sndh.TickedWarnings(tunes, lengths, tickedCore(tunes[0])); len(got) != 0 {
		t.Errorf("%q", got)
	}
}

// A remap after the halt of a start of a source that plays once whose row
// leaves the place as it is, after a source that loops and a row that writes
// the count alone (w1): a row that writes the count alone ends the model's
// count, the model does not follow the start, and the frame code's read of the
// select remains in the warning.
func TestARemapAfterAStartTheModelDoesNotFollowWarns(t *testing.T) {
	tunes := tickedTunes(t, "warned.json")
	if len(tunes) != 1 {
		t.Fatalf("%d tunes", len(tunes))
	}
	run := tickedRun(t, tunes[0])
	if run.Reads != warnedReads || !reflect.DeepEqual(run.Otherwise, everyTwelfth(warnedFirst)) {
		t.Errorf("w1: %d reads, %d otherwise; the rig's %d, %d otherwise", run.Reads,
			len(run.Otherwise), warnedReads, len(everyTwelfth(warnedFirst)))
	}
}

// A start of a source that plays once whose row leaves the place as it is,
// after a start of a source that loops whose row resets the timer and the
// place (s12): the model counts the place of the loop from its start and
// follows the start (buffer.S, ymxr_mlstart); s2 has the same start after no
// source.
func TestAStartAfterASourceThatLoopsHasTheReadsOfTheRigAndAnswersEachAsTheTimer(
	t *testing.T) {
	tunes := tickedTunes(t, "loops.json")
	if len(tunes) != len(loopReads) {
		t.Fatalf("%d tunes of s12 and s2", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		named := []string{"s12", "s2"}[i]
		if run.Reads != loopReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("%s: %d reads, %d otherwise; the rig's %d, 0 otherwise", named,
				run.Reads, len(run.Otherwise), loopReads[i])
		}
	}
}

// Copy from frame beside a deferred start, on the core with the lookup and
// the deferred start: a read in the frame of a start the model has not
// read (c4), one deferred start and two after a rate change, which the
// model follows on copy from frame (c4p, c5), and an aim while another
// timer has a start pending (c4b). The test of copy from frame starts again
// and aims no effect in a frame where a start is pending in the player
// without the ring (WS_XPEND), so the frame code reads the select where the
// rig reads it.
func TestCopiesBesideADeferredStartHaveTheReadsOfTheRig(t *testing.T) {
	tunes := tickedTunes(t, "copies.json")
	if len(tunes) != len(copyReads) {
		t.Fatalf("%d tunes of c4, c4p, c4b and c5", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != copyReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("tune %d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), copyReads[i])
		}
	}
}

// A target whose first register's place is past the source's first row: the
// second column on setNoiseA (h1 to h4), and the frame value of register 4
// for copy from frame on syncToneC (h5, h6). h1 defers no start, and the
// others defer two.
func TestColumnsHaveTheReadsOfTheRig(t *testing.T) {
	tunes := tickedTunes(t, "columns.json")
	if len(tunes) != len(columnReads) {
		t.Fatalf("%d tunes of h1 to h6", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if tickedCore(tune).Defers != (i > 0) || run.Reads != columnReads[i] ||
			len(run.Otherwise) != 0 {
			t.Errorf("h%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), columnReads[i])
		}
	}
}

// A remap after the halt of a recut of a lookup kind (s15): the resolve of
// the recuts finds the halt in the frame or before it and writes the
// select, the frame's first access to it in each pass but the first.
func TestAResolvePastTheHaltWritesTheSelect(t *testing.T) {
	tunes := tickedTunes(t, "resolves.json")
	if len(tunes) != 1 {
		t.Fatalf("%d tunes", len(tunes))
	}
	run := tickedRun(t, tunes[0])
	if run.Reads != resolveReads || len(run.Otherwise) != 0 {
		t.Errorf("s15: %d reads, %d otherwise; the rig's %d, 0 otherwise", run.Reads,
			len(run.Otherwise), resolveReads)
	}
}

// A row that changes the timer of a source that plays once without a
// start, and a start whose row leaves the timer or the place as it is: the
// model follows the timer from the row (pass 3b), and answers each read as
// the timer.
func TestTheRowsOfPass3bHaveTheReadsOfTheRigAndAnswerEachAsTheTimer(t *testing.T) {
	tunes := tickedTunes(t, "rows.json")
	if len(tunes) != len(rowReads) {
		t.Fatalf("%d tunes of q1 to q12", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if run.Reads != rowReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("q%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), rowReads[i])
		}
	}
}

// The gap from a source that plays once to a square and to a source of one
// row, and back, and a first start of a square whose row leaves the timer
// and the place as they are (g1 to g6): the model counts the place of the
// source that loops from the row, and answers each read as the timer. The
// gap from a square to a square (g7) ends the model's count in a tune whose
// starts are each at the frame, and the read of the select after the halt
// remains in the warning.
func TestTheGapToASquareHasTheReadsOfTheRigAndAnswersEachAsTheTimer(t *testing.T) {
	tunes := tickedTunes(t, "gaps.json")
	if len(tunes) != len(gapReads) {
		t.Fatalf("%d tunes of g1 to g7", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		var want []sndh.TickedRead
		if i == 6 {
			want = every(gapFirst, 16)
		}
		if run.Reads != gapReads[i] || !slices.Equal(run.Otherwise, want) {
			t.Errorf("g%d: %d reads, %d otherwise; the rig's %d, %d otherwise", i+1,
				run.Reads, len(run.Otherwise), gapReads[i], len(want))
		}
	}
}

// A deferred start after a row of pass 3b, a recut, a switch or the halt of
// a switch's source: the model derives the start's anchor from the timer it
// follows, and answers each read as the timer.
func TestADeferredStartAfterARowHasTheReadsOfTheRigAndAnswersEachAsTheTimer(
	t *testing.T) {
	tunes := tickedTunes(t, "deferred-rows.json")
	if len(tunes) != len(deferredRowReads) {
		t.Fatalf("%d tunes of d1 to d17", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != deferredRowReads[i] ||
			len(run.Otherwise) != 0 {
			t.Errorf("d%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), deferredRowReads[i])
		}
	}
}

// A row that writes the running timer's count or select while a deferred
// start is pending (SPEC.md 4.8), the rows after its switch, and a switch
// to a cut's rows: the model keeps the count of the start apart from the
// running timer's, ends a source that plays once at the cut's last row, and
// answers each read as the timer.
func TestARowWhileAStartIsPendingHasTheReadsOfTheRigAndAnswersEachAsTheTimer(
	t *testing.T) {
	tunes := tickedTunes(t, "pending-rows.json")
	if len(tunes) != len(pendingRowReads) {
		t.Fatalf("%d tunes of n1 to n5", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != pendingRowReads[i] ||
			len(run.Otherwise) != 0 {
			t.Errorf("n%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), pendingRowReads[i])
		}
	}
}

// A start and a stop that drop a deferred start before its switch (SPEC.md
// 4.8): the model follows the running timer on, has the halt of the source
// a later row starts, and answers each read as the timer.
func TestAStartDroppedBeforeItsSwitchLeavesTheTimerFollowed(t *testing.T) {
	tunes := tickedTunes(t, "dropped-starts.json")
	if len(tunes) != len(droppedReads) {
		t.Fatalf("%d tunes of m1 to m5", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != droppedReads[i] ||
			len(run.Otherwise) != 0 {
			t.Errorf("m%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), droppedReads[i])
		}
	}
}

// A row of pass 3b, the gap and a remap on the fall with the marker of row
// 5 set, which ends the pass at that row (SPEC.md 3.2.2): the model
// follows the timer from the place to the first marked row, answers each
// read as the timer, and e5 and e6 read the select after that row's halt,
// before the last row's.
func TestAMarkerBeforeTheLastRowStopsTheFollowingAndEachReadIsTheTimers(t *testing.T) {
	files := tickedFiles(t, "markers.json")
	if len(files) != len(markerReads) {
		t.Fatalf("%d tunes of e1 to e8", len(files))
	}
	fall := make([]byte, 16)
	for row := range 15 {
		fall[row] = byte(15 - row)
	}
	fall[15] = 0x80
	for i, file := range files {
		at := bytes.Index(file, fall)
		if at <= 0 || bytes.Index(file[at+1:], fall) >= 0 {
			t.Fatalf("e%d: the fall at %d, and not once", i+1, at)
		}
		file[at+marked] |= 0x80
		tune, err := ymxr.Read(file)
		if err != nil {
			t.Fatal(err)
		}
		run := tickedRun(t, tune)
		if run.Reads != markerReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("e%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), markerReads[i])
		}
	}
}

// The warning lists the first five frames of a timer and a count of the
// rest, a timer after another, and the subtune where the file has several
// (tools.md 7.2).
func TestTheWarningListsTheFramesOfEachTimer(t *testing.T) {
	said := "the buffered core's model of the ticks answers reads of a select otherwise" +
		" than the timer: "
	for _, one := range []struct {
		reads []sndh.TickedRead
		want  string
	}{
		{everyTwelfth(1), "Timer A in frames 1, 13, 25, 37, 49 and 245 more"},
		{[]sndh.TickedRead{{Frame: 3, Effect: 1}}, "Timer D in frame 3"},
		{[]sndh.TickedRead{{Frame: 1}, {Frame: 2}, {Frame: 3}, {Frame: 4, Effect: 3},
			{Frame: 5, Effect: 3}}, "Timer A in frames 1, 2 and 3; Timer C in frames 4 and 5"},
	} {
		if got := sndh.TickedWarning(one.reads); got != said+one.want {
			t.Errorf("%q, not %q", got, said+one.want)
		}
	}
	tunes := append(tickedTunes(t, "warned.json"), tickedTunes(t, "probes.json")[3])
	lengths := [][]int64{{sndh.LengthOf(50)}, {sndh.LengthOf(50)}}
	core := tickedCore(tunes[0])
	want := said + "Timer A in frames 3, 15, 27, 39, 51 and 245 more"
	if got := sndh.TickedWarnings(tunes, lengths, core); !reflect.DeepEqual(got,
		[]string{"tune 1: " + want}) {
		t.Errorf("%q", got)
	}
	if got := sndh.TickedWarnings(tunes[:1], lengths, core); !reflect.DeepEqual(got,
		[]string{want}) {
		t.Errorf("%q", got)
	}
}

// w2, whose source halts between L0 of 108 Hz and the 22,784 MFP cycles of
// a program's frame from Timer C: the model answers each read as the timer
// at L0, and the remap's otherwise in the program.
func TestAHaltBetweenTheTwoLengthsWarnsInTheProgramAlone(t *testing.T) {
	files := tickedFiles(t, "lengths.json")
	file, err := sndh.Of(files, sndh.Options{Title: "w2", Link: true, Buffered: true})
	if err != nil {
		t.Fatal(err)
	}
	said, err := sndh.Warnings(file, nil)
	if err != nil || len(said) != 0 {
		t.Errorf("the SNDH file: %q, %v", said, err)
	}
	prg, err := sndh.Program(file, 0, sndh.AskedChosen)
	if err == nil {
		prg, err = sndh.Filled(prg, file, -sndh.FillFrames)
	}
	if err != nil {
		t.Fatal(err)
	}
	said, err = sndh.Warnings(file, prg)
	if err != nil || len(said) != 1 ||
		!strings.HasSuffix(said[0], "Timer A in frames 3, 15, 27, 39, 51 and 245 more") {
		t.Errorf("the program: %q, %v", said, err)
	}
}

// A subtune reads out of an SNDH file as its tune file (ReadBound): each
// tune of the kit alone, and each set of ym/ticked, whose subtunes share an
// image and sources, with the claims of a fill.
func TestASubtuneReadsAsItsTuneFile(t *testing.T) {
	fill := ymxr.Fill{Lazy: true, Gap: 50}
	var sets [][][]byte
	names, err := filepath.Glob("../../doc/conformance/tunes/*.ymxr")
	if err != nil || len(names) < 28 {
		t.Fatal(names, err)
	}
	for _, name := range names {
		if filepath.Base(name) == "wrong-version.ymxr" {
			continue
		}
		file, err := os.ReadFile(name)
		if err != nil {
			t.Fatal(err)
		}
		sets = append(sets, [][]byte{file})
	}
	for _, name := range []string{"gaps.json", "copies.json", "deferred-rows.json"} {
		sets = append(sets, tickedFiles(t, name))
	}
	for n, files := range sets {
		file, err := sndh.Of(files, sndh.Options{Title: "a set", Link: n%2 == 0, Fill: fill,
			Buffered: true})
		if err != nil {
			t.Fatal(err)
		}
		core := sndh.CoreAt(file, (ymxr.GetWord(file, 2)+3)&^1)
		table := core + ymxr.GetLong(file, core+28)
		for i, one := range files {
			want, err := ymxr.Read(one)
			if err == nil {
				want, err = ymxr.Filled(want, fill)
			}
			if err != nil {
				t.Fatal(err)
			}
			got, err := sndh.ReadBound(file, core+ymxr.GetLong(file, table+2+4*i))
			if err != nil {
				t.Fatalf("set %d, subtune %d: %v", n+1, i+1, err)
			}
			// the mark of version 14, and of an empty claim list, is left out
			want.Effects &^= ymxr.Evens
			want = want.WithClaims(want.Claims)
			want.Version, want.Packed, want.Transformations = sndh.BoundVersion(want), nil, nil
			if len(want.Claims.Entries) == 0 {
				want.Claims.Entries, got.Claims.Entries = nil, nil
			}
			if len(want.Cuts) == 0 {
				want.Cuts, got.Cuts = nil, nil
			}
			if len(want.Sources) == 0 {
				want.Sources, got.Sources, want.Counted, got.Counted = nil, nil, nil, nil
			}
			if !reflect.DeepEqual(want, got) {
				t.Errorf("set %d, subtune %d reads otherwise than its tune file", n+1, i+1)
			}
		}
	}
}

// An SNDH file with a subtune that does not read is an error, which a tool
// leaves without a warning: an offset of the subtune table past the file, a
// bound tune without its magic, an image whose table has another magic than
// DTX, and a file cut short past its core.
func TestASubtuneThatDoesNotReadHasNoWarning(t *testing.T) {
	file, err := sndh.Of(tickedFiles(t, "warned.json"), sndh.Options{Title: "w1", Link: true,
		Buffered: true})
	if err != nil {
		t.Fatal(err)
	}
	core := sndh.CoreAt(file, (ymxr.GetWord(file, 2)+3)&^1)
	table := core + ymxr.GetLong(file, core+28)
	tune := core + ymxr.GetLong(file, table+2)
	packed := tune + ymxr.GetLong(file, tune+sndh.ImageAt) +
		ymxr.GetLong(file, tune+sndh.BoundTableAt)
	for _, at := range []int{table, table + 2, tune, packed} {
		broken := slices.Clone(file)
		broken[at] = 0x7F
		if said, err := sndh.Warnings(broken, nil); err == nil || len(said) != 0 {
			t.Errorf("byte %d: %q, %v", at, said, err)
		}
	}
	for end := table; end < packed+64; end++ {
		if said, err := sndh.Warnings(file[:end], nil); err == nil || len(said) != 0 {
			t.Errorf("%d bytes: %q, %v", end, said, err)
		}
	}
}

// An SNDH file warns on a buffered core alone.
func TestAFileWarnsOnABufferedCoreAlone(t *testing.T) {
	files := tickedFiles(t, "warned.json")
	for _, buffered := range []bool{false, true} {
		file, err := sndh.Of(files, sndh.Options{Title: "w1", Link: true, Buffered: buffered})
		if err != nil {
			t.Fatal(err)
		}
		said, err := sndh.Warnings(file, nil)
		if err != nil {
			t.Fatal(err)
		}
		if buffered != (len(said) == 1) || len(said) > 1 {
			t.Errorf("buffered %v: %v", buffered, said)
		}
		for _, one := range said {
			if !strings.HasPrefix(one, "the buffered core's model") {
				t.Errorf("%q", one)
			}
		}
	}
}
