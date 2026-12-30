package sndh_test

import (
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// The effects with a handler for each row of a short loop, for the tunes of
// ym/load. l3 and l17 have a source of 16 rows and one column, l17 with a
// mapping. The others have a source of one or two rows, of several columns, a
// counted source, a cut, or a target of a sync. LoopsTest in the Java tree
// tests the limits of the rule, and ParityTest compares the players.
func TestTheShortLoopsOfTheLoads(t *testing.T) {
	tunes := tickedTunes(t, loads)
	for i, tune := range tunes {
		want := 0
		if i == 2 || i == 16 {
			want = 1
		}
		if got := sndh.LoopsOf([]ymxr.File{tune}); got != want {
			t.Errorf("l%d: %d, want %d", i+1, got, want)
		}
	}
	if got := sndh.LoopsOf(nil); got != 0 {
		t.Errorf("no tunes: %d", got)
	}
}

// The blocks for l17, with the handlers for 16 rows, and without them. A short
// loop needs neither a lookup handler nor a page.
func TestTheBlocksOfAShortLoop(t *testing.T) {
	tune := tickedTunes(t, loads)[16]
	tunes := []ymxr.File{tune}
	with := sndh.BlocksOf(tunes, 1, false)
	for _, block := range []string{"square", "square0", "loop", "loop0", "four0", "eight0",
		"twelve0", "sixteen0"} {
		if !slices.Contains(with, block) {
			t.Errorf("the link does not have %s: %v", block, with)
		}
	}
	without := sndh.BlocksOf(tunes, 0, false)
	for _, block := range []string{"lk", "lk0"} {
		if slices.Contains(with, block) || !slices.Contains(without, block) {
			t.Errorf("the lookup handler %s: %v and %v", block, with, without)
		}
	}
	if slices.ContainsFunc(without, func(block string) bool {
		return strings.HasPrefix(block, "loop") || strings.HasPrefix(block, "square")
	}) {
		t.Errorf("a link without the short loops: %v", without)
	}
	if a, b := len(sndh.Pages(tune, 1)), len(sndh.Pages(tune, 0)); a >= b {
		t.Errorf("the list of the pages has %d bytes, and %d without the handlers", a, b)
	}
}

// Timer A has a short loop of 4 rows, and Timer D another one at 50 Hz.
const twoLoops = `{"format": "ymxs", "version": 15, "tunes": [{"title": "two short loops",
"composer": "", "writer": "by hand", "rate": 50, "rows": 4, "repeat": 0,
"sources": [{"name": "quick", "repeat": 0, "values": [15, 10, 5, 0]},
{"name": "slow", "repeat": 0, "values": [12, 9, 6, 3]}],
"transformations": [], "registers": {},
"timerA": {"source": [1, -3], "target": [8, -3], "prescaler": [50, -3], "count": [100, -3]},
"timerD": {"source": [2, -3], "target": [9, -3], "prescaler": [200, -3], "count": [246, -3]}}]}`

// An effect without the handlers for short loops plays such a loop on the
// general handler. Init tags the loop as a square, so the effect needs the
// start of a short loop too.
func TestTheBlocksOfAShortLoopWithoutItsHandlers(t *testing.T) {
	tune, err := ymxr.Read(filesOf(t, twoLoops)[0])
	if err != nil {
		t.Fatal(err)
	}
	with := sndh.BlocksOf([]ymxr.File{tune}, 1, false)
	for _, block := range []string{"square0", "loop0", "four0", "loop1"} {
		if !slices.Contains(with, block) {
			t.Errorf("the link does not have %s: %v", block, with)
		}
	}
	for _, block := range []string{"square1", "four1"} {
		if slices.Contains(with, block) {
			t.Errorf("the link has %s: %v", block, with)
		}
	}
	without := sndh.BlocksOf([]ymxr.File{tune}, 0, false)
	if slices.ContainsFunc(without, func(block string) bool {
		return strings.HasPrefix(block, "loop")
	}) {
		t.Errorf("a link without the short loops: %v", without)
	}
}

// With the ring, a source of one column that plays once needs the counted
// handler on each effect that any tune of the set cuts. In o1 one effect has
// both. In the set of o2 and o3 the cut on Timer A is in o2, and the source
// that plays once is in o3, which has its cut on Timer B.
func TestTheRingKeepsTheCountedKindOfASourceThatPlaysOnce(t *testing.T) {
	tunes := tickedTunes(t, "once-and-cuts.json")
	for _, set := range [][]ymxr.File{tunes[:1], tunes[1:], {tunes[2], tunes[1]}} {
		with := sndh.BlocksOf(set, 0, true)
		if !slices.Contains(with, "counted") || !slices.Contains(with, "counted0") {
			t.Errorf("with the ring: %v", with)
		}
		if without := sndh.BlocksOf(set, 0, false); slices.Contains(without, "counted0") {
			t.Errorf("without the ring: %v", without)
		}
	}
	if alone := sndh.BlocksOf(tunes[2:], 0, true); slices.Contains(alone, "counted0") {
		t.Errorf("o3 alone: %v", alone)
	}
}
