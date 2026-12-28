package sndh_test

import (
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// The text of every table of pieces must be the same after it is read and
// written, also for a field with several pieces, which is read as one move
// for each piece.
func TestPiecesReadBack(t *testing.T) {
	runs := 0
	for _, core := range binaries.All() {
		if !strings.HasPrefix(core, "YMXR_sndh") || core == binaries.Pitch ||
			core == binaries.PitchLean {
			continue // the prototype for pitch tables has no table of pieces
		}
		text, err := binaries.Read(strings.TrimSuffix(core, ".bin") + ".pieces")
		if err != nil || text == nil {
			t.Fatalf("%s: no table: %v", core, err)
		}
		table, err := sndh.ReadPieces(string(text))
		if err != nil {
			t.Fatalf("%s: %v", core, err)
		}
		if table.Text() != string(text) {
			t.Errorf("%s: the table writes back as other text", core)
		}
		runs += strings.Count(string(text), "..")
	}
	if runs == 0 {
		t.Errorf("no table has a run of pieces")
	}
}

func TestPiecesRun(t *testing.T) {
	text := "piece a_1 0 2\npiece b_1 2 4\npiece c_1 4 6\nfield 8 2 a_1..b_1+1 c_1-2\n"
	table, err := sndh.ReadPieces(text)
	if err != nil {
		t.Fatal(err)
	}
	moves := table.Fields[0].Moves
	if len(moves) != 3 || moves["a_1"] != 1 || moves["b_1"] != 1 || moves["c_1"] != -2 {
		t.Errorf("the moves read %v", moves)
	}
	if table.Text() != text {
		t.Errorf("the table writes back as %q", table.Text())
	}
	for _, bad := range []string{"b_1..a_1+1", "a_1..d_1+1", "d_1+1"} {
		if _, err := sndh.ReadPieces("piece a_1 0 2\npiece b_1 2 4\nfield 8 2 " + bad + "\n"); err == nil {
			t.Errorf("%s reads", bad)
		}
	}
}

// A row with a recut and a remap makes the recut first, so the link needs the
// counted handlers of both mappings. The six tunes have such a row for a
// source of one, two and three columns, to a transformation and to the
// identity.
func TestARecutWithARemapNeedsTheHandlersOfBothMappings(t *testing.T) {
	pairs := [][]string{{"counted", "lc"}, {"envelope", "lf"}, {"countedthree", "lg"}}
	tunes := tickedTunes(t, "recut-remap.json")
	if len(tunes) != 6 {
		t.Fatalf("%d tunes", len(tunes))
	}
	for k, tune := range tunes {
		blocks := sndh.BlocksOf([]ymxr.File{tune}, 0, false)
		for _, kind := range pairs[k/2] {
			if !slices.Contains(blocks, kind) || !slices.Contains(blocks, kind+"0") {
				t.Errorf("r%d does not have %s: %v", k+1, kind, blocks)
			}
		}
	}
}
