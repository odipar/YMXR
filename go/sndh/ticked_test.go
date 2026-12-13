package sndh_test

// The model of the ticks (ticked.go) against the 68000 rig's -ticked check
// (tools.md 17), as TickedTest in the Java tree: on each tune of the kit,
// of the rig's cases of a deferred start and of the probes (ym/ticked),
// the reads of a select it counts and those it answers otherwise are the
// rig's, over the rig's 3,000 frames at L0 of the tune's rate, on the core
// the tools build for the tune alone.

import (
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
	"sync-copies.ymxr":       5250,
	"sync-even.ymxr":         2252,
	"sync-heads.ymxr":        3004,
	"sync-start-copies.ymxr": 7875,
	"sync-starts.ymxr":       625,
	"sync-targets.ymxr":      6750,
	"sync-volume.ymxr":       2250,
	"sync.ymxr":              4875,
}

// deferredReads is the rig's reads of a select in each case of a deferred
// start, in the order of deferred-starts.json.
var deferredReads = []int{125, 125, 250, 125, 250, 125, 125, 125, 125, 125, 125, 125, 125,
	250, 375, 875, 375, 500, 875, 750}

// probeReads is the rig's reads of a select in p1 to p14.
var probeReads = []int{500, 500, 500, 500, 750, 1000, 750, 750, 500, 500, 1000, 750, 1000,
	1000}

// probeFirst is the first frame of each probe the rig answers otherwise,
// all on Timer A, one every 12 frames after it; 0 where it answers none.
var probeFirst = []int{1, 1, 2, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0}

// rowReads is the rig's reads of a select in q1 to q12, the rows of pass
// 3b.
var rowReads = []int{0, 0, 0, 0, 0, 750, 0, 0, 0, 0, 250, 0}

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
	var out []sndh.TickedRead
	for f := first; f < sndh.TickedFrames; f += 12 {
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

func TestTheProbesHaveTheReadsOfTheRigAndTheReadsItAnswersOtherwise(t *testing.T) {
	tunes := append(tickedTunes(t, "probes.json"), tickedTunes(t, "deferred-probes.json")...)
	if len(tunes) != len(probeReads) {
		t.Fatalf("%d probes", len(tunes))
	}
	for i, tune := range tunes {
		run := tickedRun(t, tune)
		var want []sndh.TickedRead
		if probeFirst[i] != 0 {
			want = everyTwelfth(probeFirst[i])
		}
		if run.Reads != probeReads[i] || !reflect.DeepEqual(run.Otherwise, want) {
			t.Errorf("p%d: %d reads, %d otherwise; the rig's %d, %d otherwise", i+1,
				run.Reads, len(run.Otherwise), probeReads[i], len(want))
		}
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
	tunes := tickedTunes(t, "probes.json")[2:4]
	lengths := [][]int64{{sndh.LengthOf(50)}, {sndh.LengthOf(50)}}
	core := tickedCore(tunes[0])
	want := said + "Timer A in frames 2, 14, 26, 38, 50 and 245 more"
	if got := sndh.TickedWarnings(tunes, lengths, core); !reflect.DeepEqual(got,
		[]string{"tune 1: " + want}) {
		t.Errorf("%q", got)
	}
	if got := sndh.TickedWarnings(tunes[:1], lengths, core); !reflect.DeepEqual(got,
		[]string{want}) {
		t.Errorf("%q", got)
	}
}

// An SNDH file warns on a buffered core alone.
func TestAFileWarnsOnABufferedCoreAlone(t *testing.T) {
	files := tickedFiles(t, "probes.json")[:1]
	for _, buffered := range []bool{false, true} {
		file, err := sndh.Of(files, sndh.Options{Title: "p1", Link: true, Buffered: buffered})
		if err != nil {
			t.Fatal(err)
		}
		said, err := sndh.Warnings(file, files, ymxr.NoFill, true, nil)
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
