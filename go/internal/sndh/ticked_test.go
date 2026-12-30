package sndh_test

// These tests compare the model of the ticks (ticked.go) with the -ticked
// check of the rig (tools.md 17), as TickedTest in the Java tree does. For
// each tune of the conformance kit and of ym/ticked, the number of reads of a
// select, and which of them are wrong, must be the same as in the rig. The
// run has the 3,000 frames of the rig, with L0 of the rate of the tune, on
// the core that the tools link for that tune alone. The figures are from a
// run of the rig with the current 68000 source.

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
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// kitReads has the number of reads of a select in each tune of the kit, as
// the rig counted them. A tune that is not in it does not have any.
var kitReads = map[string]int{
	"claims.ymxr":            749,
	"copy-from-frame.ymxr":   2250,
	"counted.ymxr":           1,
	"cut.ymxr":               2750,
	"cuts.ymxr":              3000,
	"deferred.ymxr":          314,
	"four-timers.ymxr":       67,
	"mapped.ymxr":            2429,
	"pitch-cut.ymxr":         4127,
	"pitch-deferred.ymxr":    4128,
	"pitch.ymxr":             2248,
	"retune.ymxr":            55,
	"sync-copies.ymxr":       4950,
	"sync-even.ymxr":         2252,
	"sync-heads.ymxr":        3004,
	"sync-start-copies.ymxr": 7750,
	"sync-starts.ymxr":       625,
	"sync-targets.ymxr":      6750,
	"sync-volume.ymxr":       2250,
	"sync.ymxr":              4875,
	"synergy.ymxr":           1197,
	"voices.ymxr":            47,
}

// deferredReads has the reads in each tune of deferred-starts.json, in their
// order.
var deferredReads = []int{125, 125, 250, 125, 250, 125, 125, 125, 125, 250, 125, 125,
	125, 250, 375, 875, 375, 625, 875, 750}

// probeReads has the reads in p1 to p14. The one of a recut, for a start that
// the model has not followed yet, is not counted if the select is not 0.
var probeReads = []int{250, 250, 250, 250, 500, 500, 500, 750, 750, 500, 500, 750, 1000,
	1000}

// warnedReads is the number of reads in w1, a remap after the end of a source
// whose start the model does not follow. warnedFirst is the first frame with
// a wrong read, on Timer A. After it there is one in every 12 frames.
const warnedReads, warnedFirst = 750, 3

// laterReads has the reads in u1 to u4, starts after the end of a source.
var laterReads = []int{1250, 1500, 750, 1250}

// loopReads has the reads in s12, s2 and s13, a remap and a select after the end
// of a source that was started without a reset of the place. In s12 a source
// that repeats runs before it, in s2 there is none, and in s13 it is copy
// from frame through a transformation.
var loopReads = []int{1000, 750, 3}

// copyReads has the reads in c4, c4p, c4b and c5, with copy from frame beside
// a deferred start.
var copyReads = []int{500, 500, 1000, 1126}

// columnReads has the reads in h1 to h6, with sources of two columns on
// setNoiseA and copy from frame on syncToneC.
var columnReads = []int{0, 376, 376, 376, 751, 751}

// resolveReads is the number of reads in s15, a remap after the end of a
// source with a recut and a mapping.
const resolveReads = 1001

// restoredReads has the reads in c6 and c7, with a restore of the timer on
// which copy from frame runs.
var restoredReads = []int{2, 1000}

// rowReads has the reads in q1 to q12, with timer changes.
var rowReads = []int{500, 0, 0, 0, 0, 1000, 250, 0, 500, 250, 500, 250}

// gapReads has the reads in g1 to g7, with the gap to a square or to a source
// of one row.
var gapReads = []int{751, 751, 563, 751, 751, 563, 751}

// gapFirst is the first frame with a wrong read in g7, on Timer A. After it
// there is one in every 16 frames.
const gapFirst = 11

// deferredRowReads has the reads in d1 to d17: a deferred start after a timer
// change or a recut, or after the end of a source that a switch started, and
// a switch to a square with a cut.
var deferredRowReads = []int{751, 563, 751, 939, 939, 751, 939, 751, 751, 751, 563, 751,
	1126, 752, 834, 750, 500}

// pendingRowReads has the reads in n1 to n6, with rows that write the timer
// while a deferred start is waiting.
var pendingRowReads = []int{1500, 1500, 2000, 2125, 1625, 1875}

// droppedReads has the reads in m1 to m5, with rows that drop a deferred
// start before its switch.
var droppedReads = []int{1875, 2250, 2125, 2125, 2000}

// restoredStartReads has the reads in r1 to r6, with a restore of a timer
// that a later row claims again.
var restoredStartReads = []int{1, 2, 2, 1, 2, 3}

// markerReads has the reads in e1 to e10, with a marker before the last row of
// the falling source.
var markerReads = []int{250, 0, 250, 250, 750, 750, 752, 751, 500, 500}

// marked is the row of the falling source with the extra marker in e1 to e10.
const marked = 5

// late has the changes after the end of a source that plays once: the first
// word of the title, the effect, the row, the control and the count. The
// converter leaves their columns unset, and the one of release 0.45.0 set
// them, so the model still has to follow such rows.
var late = []struct {
	named          string
	effect, row    int
	control, count byte
}{{"s12", 0, 4, 0xA7, 255}, {"s2", 0, 2, 0xA7, 255}, {"s15", 0, 5, 0xA7, 255},
	{"e2", 0, 6, 0, 100}, {"q4", 0, 5, 0xC4, 100}, {"q7", 2, 5, 0, 40}}

// tickedFiles returns the tune file of each structure in a file of ym/ticked,
// as ymxs-to-ymxr writes it, with the rows of late.
func tickedFiles(t *testing.T, name string) [][]byte {
	t.Helper()
	read, err := os.ReadFile(filepath.Join("../../../ym/ticked", name))
	if err != nil {
		t.Fatal(err)
	}
	return filesOf(t, string(read))
}

// filesOf returns the tune file of each tune in a text of YMXS structures.
func filesOf(t *testing.T, structures string) [][]byte {
	t.Helper()
	multis, err := text.ReadAll(structures)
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
			for _, one := range late {
				if strings.HasPrefix(tune.Metadata.Title, one.named+" ") {
					at := ymxr.Effect + 4*one.effect
					made.Columns.Column[at+2][one.row] = one.control
					made.Columns.Column[at+3][one.row] = one.count
				}
			}
			written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate, 2, 1,
				ymxr.Choose, ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX3}, false, 0), said,
				tune.Metadata.Title)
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

// tickedCore returns the core that the tools select for tune alone, complete.
func tickedCore(tune ymxr.File) sndh.TickedCore {
	mapped := tune.Effects&(ymxr.Maps|ymxr.Cuts|ymxr.Copies|ymxr.Pitches) != 0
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

// everyTwelfth returns a wrong read of Timer A in frame first, and in every
// 12th frame after it, up to the last one of the rig.
func everyTwelfth(first int) []sndh.TickedRead {
	return every(first, 12)
}

// every returns a wrong read of Timer A in frame first, and then every rows
// frames, up to the last one of the rig.
func every(first, rows int) []sndh.TickedRead {
	var out []sndh.TickedRead
	for f := first; f < sndh.TickedFrames; f += rows {
		out = append(out, sndh.TickedRead{Frame: f})
	}
	return out
}

func TestTheKitHasTheReadsOfTheRigAndAnswersEachAsTheTimer(t *testing.T) {
	names, err := filepath.Glob("../../../doc/conformance/tunes/*.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	sort.Strings(names)
	// every tune except the one with a version that the readers do not know
	names = slices.DeleteFunc(names, func(name string) bool {
		return filepath.Base(name) == "wrong-version.ymxr"
	})
	if len(names) != 32 {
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

// A recut can read a select that is not 0 for a start that the model has not
// followed yet, and this read is not counted (buffer.S, ymxr_bxhead). In p1,
// a recut to the cut (0, 2) comes after the end of the source, when the
// select is 4, and there must not be a warning.
func TestARecutOfAStartTheModelHasNotReadWarnsOfNoRead(t *testing.T) {
	tunes := tickedTunes(t, "probes.json")[:1]
	lengths := [][]int64{{sndh.LengthOf(50)}}
	if got := sndh.TickedWarnings(tunes, lengths, tickedCore(tunes[0])); len(got) != 0 {
		t.Errorf("%q", got)
	}
}

// w1: a row that only writes the count makes the model lose the count of the
// timer, here for a source that repeats. The model then cannot follow the
// next start, of a source that plays once, because it leaves the place as it
// is. A remap after the end of that source reads the select, which is wrong,
// and gets a warning.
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

// u1 to u4: a source that plays once has ended, and a row starts another one
// with a new prescaler and count, without a reset of both the timer and the
// place. In all but u3 that row reads the select, in u2 for the sync at the
// start. The start of the first source is still to be resolved then.
func TestALaterStartWithAnotherRateHasTheReadsOfTheRig(t *testing.T) {
	tunes := tickedTunes(t, "later-starts.json")
	if len(tunes) != len(laterReads) {
		t.Fatalf("%d tunes of u1 to u4", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if run.Reads != laterReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("u%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), laterReads[i])
		}
	}
}

// A source that plays once and starts without a reset of the place. In s12 it
// comes after a source that repeats, whose start reset the timer and the
// place. The model counts the place of that source from its start, and can
// follow the new one (emits.S, ETAKES). s2 has the same start without a
// source before it. In s13 copy from frame through a transformation comes
// before it.
func TestAStartAfterASourceThatLoopsHasTheReadsOfTheRigAndAnswersEachAsTheTimer(
	t *testing.T) {
	tunes := tickedTunes(t, "loops.json")
	if len(tunes) != len(loopReads) {
		t.Fatalf("%d tunes of s12, s2 and s13", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		named := []string{"s12", "s2", "s13"}[i]
		if run.Reads != loopReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("%s: %d reads, %d otherwise; the rig's %d, 0 otherwise", named,
				run.Reads, len(run.Otherwise), loopReads[i])
		}
	}
}

// Copy from frame together with deferred starts, on the core with lookups and
// deferred starts. c4 has a read in the frame of a start that the model has
// not followed yet. c4p and c5 have one and two deferred starts after a
// change of the rate, which the model follows for copy from frame. In c4b,
// copy from frame gets a new target while a deferred start waits on another
// timer. In the player without the ring, the check for copy from frame does
// not restart or change any effect in a frame in which a start waits. The
// code of the frame then reads the select in the same places as in the rig.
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

// c6 and c7 have a restore of the timer on which copy from frame runs. The
// frame after a row with an entry of the claim list reads the records of all
// effects again.
func TestARestoreOfATimerOfCopyFromFrameHasTheReadsOfTheRig(t *testing.T) {
	tunes := tickedTunes(t, "restored-copies.json")
	if len(tunes) != len(restoredReads) {
		t.Fatalf("%d tunes, not c6 and c7", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if run.Reads != restoredReads[i] || len(run.Otherwise) != 0 {
			t.Errorf("c%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+6,
				run.Reads, len(run.Otherwise), restoredReads[i])
		}
	}
}

// A target whose first register does not have the first column of the source:
// the second column on setNoiseA (h1 to h4), and the frame value of register
// 4 for copy from frame on syncToneC (h5, h6). h1 does not have a deferred
// start, and the others have two.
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

// s15: a remap after the end of a source with a recut and a mapping. The
// resolve of the recuts finds that the source ended in this frame or before
// it, and writes the select. That is the first access to the select in the
// frame, in each pass except the first.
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

// A row that changes the timer of a source that plays once without a start,
// and a start that does not reset the timer or the place. The model follows
// the timer from that row, and every read must be right.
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

// The gap from a source that plays once to a square or to a source of one
// row, and back, and a first start of a square without resets (g1 to g6). The
// model counts the place of the source that repeats from the row, and every
// read must be right. In g7, the gap from a square to a square makes the
// model lose the count, in a tune without deferred starts, so the read of the
// select after the end of the source gets a warning.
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

// A deferred start after a timer change, a recut or a switch, or after the
// end of a source that a switch started. The model calculates the time of the
// start from the timer that it follows, and every read must be right.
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

// A row that writes the count or the select of the running timer while a
// deferred start is waiting (SPEC.md 4.8), the rows after the switch, and a
// switch to the rows of a cut. The model has separate counts for the waiting
// start and for the running timer, and ends a source that plays once at the
// last row of the cut. Every read must be right.
func TestARowWhileAStartIsPendingHasTheReadsOfTheRigAndAnswersEachAsTheTimer(
	t *testing.T) {
	tunes := tickedTunes(t, "pending-rows.json")
	if len(tunes) != len(pendingRowReads) {
		t.Fatalf("%d tunes of n1 to n6", len(tunes))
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
// 4.8). The model still follows the running timer, and finds the end of the
// source that a later row starts. Every read must be right.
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

// A restore of a timer that a later row claims again (SPEC.md 4.1.1). The model
// stops the effect at the restore and drops its pending start, so a later start
// goes on from the place there. Every read must be right.
func TestARestoreStopsTheEffectInTheModel(t *testing.T) {
	tunes := tickedTunes(t, "restored-starts.json")
	if len(tunes) != len(restoredStartReads) {
		t.Fatalf("%d tunes of r1 to r6", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		if !tickedCore(tune).Defers || run.Reads != restoredStartReads[i] ||
			len(run.Otherwise) != 0 {
			t.Errorf("r%d: %d reads, %d otherwise; the rig's %d, 0 otherwise", i+1,
				run.Reads, len(run.Otherwise), restoredStartReads[i])
		}
	}
}

// A timer change, the gap and a remap for a falling source with an extra
// marker in row 5, where it ends (SPEC.md 3.2.2). The model follows the timer
// from the place to the first row with a marker, and every read must be
// right. e5 and e6 read the select after the end in that row, and before the
// time of the last row. In e9 and e10 the marker is not in the last column
// (SPEC.md 2.1).
func TestAMarkerBeforeTheLastRowStopsTheFollowingAndEachReadIsTheTimers(t *testing.T) {
	files := tickedFiles(t, "markers.json")
	if len(files) != len(markerReads) {
		t.Fatalf("%d tunes of e1 to e10", len(files))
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

// A warning lists the first five frames of a timer and the number of the
// others, then the next timer. If the file has several subtunes, it has the
// number of the subtune (tools.md 7.2).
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

// w2: its source ends at a time between L0 of 108 Hz and 22,784 MFP cycles,
// which is the length of a frame in a program with Timer C. With L0 every
// read of the model is right, and in the program the read of the remap is
// wrong.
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

// A subtune in an SNDH file must be read as the same tune as its tune file
// (ReadBound). This is tested with each tune of the kit alone, and with each
// set of ym/ticked, whose subtunes share an image and sources, with the
// claims that the flags add.
func TestASubtuneReadsAsItsTuneFile(t *testing.T) {
	fill := ymxr.Fill{Lazy: true, Gap: 50}
	var sets [][][]byte
	names, err := filepath.Glob("../../../doc/conformance/tunes/*.ymxr")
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
			// the mark of version 14 and that of an empty claim list are left
			// out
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

// An SNDH file with a subtune that cannot be read is an error here, and a
// tool then does not print a warning: an offset in the subtune table after
// the end of the file, a bound tune without its magic, an image whose table
// does not start with DTX or has too many rows, a source in another variant
// than DTX1, and a file that is cut off after its core.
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
	index := tune + sndh.BoundIndex(ymxr.GetWord(file, tune+4))
	zero := slices.Clone(file)
	zero[tune+ymxr.GetLong(file, index)&^ymxr.Counted+3] = dtx.DTX0
	if said, err := sndh.Warnings(zero, nil); err == nil ||
		err.Error() != "variant 0 is not DTX1" || len(said) != 0 {
		t.Errorf("a source in DTX0: %q, %v", said, err)
	}
	rows := slices.Clone(file)
	ymxr.PutLong(rows, packed+4, ymxr.MostRows+64)
	if said, err := sndh.Warnings(rows, nil); err == nil || err.Error() !=
		"the table is 1048832 rows, and a tune's table is 1048768 at most (SPEC.md 3.3.3)" ||
		len(said) != 0 {
		t.Errorf("a table with too many rows: %q, %v", said, err)
	}
	for end := table; end < packed+64; end++ {
		if said, err := sndh.Warnings(file[:end], nil); err == nil || len(said) != 0 {
			t.Errorf("%d bytes: %q, %v", end, said, err)
		}
	}
}

// An SNDH file only gets a warning with a buffered core.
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
