package sndh_test

// These tests are about the warning for the load (load.go, tools.md 12.6),
// with the tunes of ym/load, each of which has one kind of tick. LoadTest in
// the Java tree does the same and also reads the figures in performance.md.
// ParityTest compares the warnings of the tools.

import (
	"fmt"
	"math"
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// The flags of a core: the raster monitor, the lean tick, rows that are read
// through the program counter, the deferred start, and the lookup.
const monitorFlag, leanFlag, pcrelFlag, deferFlag, mapFlag = 1, 2, 4, 8, 16

// loads has the tunes for the warning, which are beside ym/ticked.
const loads = "../load/loads.json"

// loadCase has the count of the timer of a tune, at 50 Hz with a prescaler of
// 4, the cycles of a tick on the normal core and on the lean one, and the
// number of columns in a row.
type loadCase struct {
	count   int
	cycles  [2]int
	columns int
}

func plus(cycles [2]int, more int) [2]int {
	return [2]int{cycles[0] + more, cycles[1] + more}
}

// highest returns the cycles of the highest effect. A tune with one effect
// has no other.
func highest(cycles [2]int) [2]int {
	return [2]int{cycles[0] - sndh.LoadHighest, cycles[1]}
}

// loadCases has l1 to l18; l19 and l20 have the two timers of issue 356.
var loadCases = []loadCase{
	{8, highest(sndh.LoadOne), 0},
	{8, highest(sndh.LoadSquare), 0},
	{12, highest(sndh.LoadMarked[0]), 1},
	{16, highest(sndh.LoadMarked[1]), 2},
	{16, highest(sndh.LoadMarked[2]), 3},
	{12, highest(sndh.LoadCounted[0]), 1},
	{16, highest(sndh.LoadCounted[1]), 2},
	{12, highest(sndh.LoadCounted[0]), 1},
	{16, highest(sndh.LoadCounted[1]), 2},
	{16, highest(sndh.LoadCounted[2]), 3},
	{12, sndh.LoadCopied[0], 1},
	{16, sndh.LoadCopied[1], 2},
	{16, sndh.LoadCopied[2], 3},
	{24, highest(sndh.LoadSync), 2},
	{32, plus(highest(sndh.LoadSync), 3*sndh.LoadStep), 2},
	{16, sndh.LoadSyncCopied, 0},
	{12, plus(highest(sndh.LoadMarked[0]), sndh.LoadMapped), 1},
	{16, plus(highest(sndh.LoadMarked[1]), sndh.LoadMapped), 2},
}

func loadWarning(tune ymxr.File, flags int) string {
	return sndh.LoadWarning(tune, sndh.LengthOf(tune.FrameRate), flags, 0)
}

// everyFrame returns the warning for ticks of this many cycles in every
// frame.
func everyFrame(cycles int) string {
	frame := sndh.LoadCycles(sndh.LengthOf(50))
	if int64(cycles)+sndh.LoadCall <= frame {
		return ""
	}
	return fmt.Sprintf("the ticks use up to %.0f%% of the cycles of an 8 MHz ST and leave"+
		" the play call less than 6656 cycles in frames 0, 1, 2, 3, 4 and 2995 more",
		math.Round(100*float64(cycles)/float64(frame)))
}

func TestEachKindOfTickCostsItsFigureOnEachCore(t *testing.T) {
	tunes := tickedTunes(t, loads)
	if len(tunes) != len(loadCases)+2 {
		t.Fatalf("loads.json has %d tunes", len(tunes))
	}
	for i, one := range loadCases {
		ticks := ymxr.MFP / 4 / 50 / one.count
		for lean, tick := range one.cycles {
			for _, core := range []struct{ flags, tick int }{
				{pcrelFlag, tick},
				{pcrelFlag | monitorFlag, tick + sndh.LoadMonitor},
				{0, tick + one.columns*sndh.LoadAbsolute},
			} {
				want := everyFrame(ticks * core.tick)
				if got := loadWarning(tunes[i], core.flags|lean*leanFlag); got != want {
					t.Errorf("l%d, flags %d: %q, want %q", i+1, core.flags|lean*leanFlag,
						got, want)
				}
			}
		}
	}
}

// A core with deferred starts, the lookup or a ring has the same two handlers
// for a square as the plain core.
func TestASquareCostsTheSameOnEveryCore(t *testing.T) {
	square := tickedTunes(t, loads)[1]
	for _, lean := range []int{0, leanFlag} {
		want := loadWarning(square, pcrelFlag|lean)
		if want == "" {
			t.Errorf("flags %d: the tune has no warning", pcrelFlag|lean)
		}
		for _, flag := range []int{deferFlag, mapFlag, sndh.CoreBuffered} {
			if got := loadWarning(square, flag|pcrelFlag|lean); got != want {
				t.Errorf("flags %d: %q, want %q", flag|pcrelFlag|lean, got, want)
			}
		}
	}
}

// A short loop costs a square in a player with a handler for each of its rows,
// also through a transformation: l3 and l17, which have 16 rows on effect 0.
func TestAShortLoopCostsASquareInAPlayerWithItsHandlers(t *testing.T) {
	tunes := tickedTunes(t, loads)
	for _, i := range []int{2, 16} {
		tune, one := tunes[i], loadCases[i]
		length := sndh.LengthOf(tune.FrameRate)
		for lean := 0; lean < 2; lean++ {
			flags := pcrelFlag | lean*leanFlag
			want := everyFrame(ymxr.MFP / 4 / 50 / one.count * highest(sndh.LoadSquare)[lean])
			if got := sndh.LoadWarning(tune, length, flags, 1); got != want {
				t.Errorf("l%d, flags %d: %q, want %q", i+1, flags, got, want)
			}
			want = loadWarning(tune, flags)
			if got := sndh.LoadWarning(tune, length, flags, 2); got != want {
				t.Errorf("l%d with the handlers of another effect, flags %d: %q, want %q",
					i+1, flags, got, want)
			}
		}
	}
}

// The targets above 27 are left to a later version (SPEC.md 8.2). A tune with
// one has no warning, and each value of its bar column is 0. Byte 388 of
// claims.ymxr is the target of a start.
func TestATargetAbove27HasNoWarningAndNoBar(t *testing.T) {
	file, err := os.ReadFile("../../doc/conformance/tunes/claims.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	if file[388] != 0x89 {
		t.Fatalf("byte 388 is %#x, and setR9 is 0x89", file[388])
	}
	for _, target := range []byte{0x9C, 0xFF} {
		file[388] = target
		tune, err := ymxr.Read(file)
		if err != nil {
			t.Fatal(err)
		}
		if got := loadWarning(tune, 0); got != "" {
			t.Errorf("target %d has the warning %q", target&0x7F, got)
		}
		for row, value := range sndh.LoadBar(tune) {
			if value != 0 {
				t.Errorf("target %d: row %d of the bar is %d", target&0x7F, row, value)
			}
		}
	}
}

func TestTheTunesOfIssue356AreWarnedOfWhereTheyOverflowTheStack(t *testing.T) {
	tunes := tickedTunes(t, loads)
	fast, slow := tunes[18], tunes[19]
	if got := loadWarning(fast, pcrelFlag); !strings.HasPrefix(got,
		"the ticks use up to 115% of") {
		t.Errorf("19,200 ticks a second: %q", got)
	}
	if got := loadWarning(slow, pcrelFlag); got != "" {
		t.Errorf("15,360 ticks a second: %q", got)
	}
	if got := loadWarning(slow, pcrelFlag|monitorFlag); !strings.HasPrefix(got,
		"the ticks use up to 107% of") {
		t.Errorf("15,360 ticks a second with the raster monitor: %q", got)
	}
	got := sndh.LoadWarnings([]ymxr.File{fast, slow},
		[][]int64{{sndh.LengthOf(50)}, {sndh.LengthOf(50), sndh.VBLLength}}, pcrelFlag, 0)
	if len(got) != 1 || got[0] != "tune 1: "+loadWarning(fast, pcrelFlag) {
		t.Errorf("the two as subtunes: %q", got)
	}
}
