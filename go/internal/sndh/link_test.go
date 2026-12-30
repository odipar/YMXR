package sndh_test

import (
	"fmt"
	"os"
	"path/filepath"
	"reflect"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// The text of every table of pieces must be the same after it is read and
// written, also for a field with several pieces, which is read as one move
// for each piece.
func TestPiecesReadBack(t *testing.T) {
	runs := 0
	for _, core := range binaries.All() {
		if !strings.HasPrefix(core, "YMXR_sndh") {
			continue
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

// kitTune reads a tune of the conformance kit.
func kitTune(t *testing.T, name string) ymxr.File {
	t.Helper()
	file, err := os.ReadFile("../../../doc/conformance/tunes/" + name)
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// The effects of the kit that need the block with the count and another
// prescaler of a running timer (SPEC.md 1.9.4). In claims.ymxr and cuts.ymxr
// each effect has one prescaler, and in deferred.ymxr and mapped.ymxr these
// rows are deferred starts. t9 to t12 have such a row in every frame, on
// Timers A, B, C and D.
func TestTheRatesOfTheKitsTunes(t *testing.T) {
	paths, err := filepath.Glob("../../../doc/conformance/tunes/*.ymxr")
	if err != nil || len(paths) == 0 {
		t.Fatalf("no tunes: %v", err)
	}
	rates := map[string][]int{}
	for _, path := range paths {
		name := filepath.Base(path)
		if name == "wrong-version.ymxr" {
			continue
		}
		tune := kitTune(t, name)
		for i := 0; i < 4; i++ {
			if tune.Effects&(1<<i) != 0 && sndh.RatesOf(tune, i) {
				rates[name] = append(rates[name], i)
			}
		}
	}
	if want := map[string][]int{"retune.ymxr": {0}, "sync-starts.ymxr": {0},
		"synergy.ymxr": {0, 1}}; !reflect.DeepEqual(rates, want) {
		t.Errorf("the effects are %v, not %v", rates, want)
	}
	both := tickedTunes(t, "prescalers.json")[8:]
	for k, effect := range []int{0, 2, 3, 1} {
		blocks := sndh.BlocksOf(both[k:k+1], 0, false)
		if !slices.Contains(blocks, fmt.Sprintf("rate%d", effect)) {
			t.Errorf("t%d does not have rate%d: %v", k+9, effect, blocks)
		}
	}
}

// The code for pitch sources is linked for the effects that start one, so the
// player of a tune without the pitch columns does not have it.
func TestOnlyATuneWithPitchSourcesHasTheirBlocks(t *testing.T) {
	paths, err := filepath.Glob("../../../doc/conformance/tunes/*.ymxr")
	if err != nil || len(paths) == 0 {
		t.Fatalf("no tunes: %v", err)
	}
	pitches := map[string][]string{}
	for _, path := range paths {
		name := filepath.Base(path)
		if name == "wrong-version.ymxr" {
			continue
		}
		for _, block := range sndh.BlocksOf([]ymxr.File{kitTune(t, name)}, 0, false) {
			if strings.HasPrefix(block, "pitch") {
				pitches[name] = append(pitches[name], block)
			}
		}
	}
	if want := map[string][]string{"pitch.ymxr": {"pitch", "pitch0", "pitch1", "pitch2"},
		"pitch-cut.ymxr": {"pitch", "pitch0", "pitch1", "pitch2"},
		"pitch-deferred.ymxr": {"pitch", "pitch0", "pitch1", "pitch2", "pitchcut", "pitchcut0",
			"pitchcut1", "pitchwait", "pitchwait0"}}; !reflect.DeepEqual(pitches, want) {
		t.Errorf("the blocks are %v, not %v", pitches, want)
	}
}

// A tune of version 18 needs the code for a cut on each effect with a cut or a
// deferred start on a pitch source, and that for a wait on an effect with a
// deferred start from or to one. Effect 2 has a pitch source without them.
func TestOnlyATuneWithACutOnAPitchTargetHasTheBlocksForIt(t *testing.T) {
	want := []string{"pitch", "pitch0", "pitch1", "pitch2", "pitchcut", "pitchcut0", "pitchcut1"}
	for _, defers := range []bool{true, false} {
		columns, waits := built.PitchedParts(), []string{"pitchwait", "pitchwait0"}
		if !defers {
			columns.Column[ymxr.Effect+2][3] &^= ymxr.Deferred
			waits = nil
		}
		blocks := slices.DeleteFunc(sndh.BlocksOf([]ymxr.File{pitchTune(t, columns)}, 0, false),
			func(block string) bool { return !strings.HasPrefix(block, "pitch") })
		if all := append(slices.Clone(want), waits...); !slices.Equal(blocks, all) {
			t.Errorf("the blocks are %v, not %v", blocks, all)
		}
	}
}

// An effect that only starts pitch sources reads its cut column in their code.
// It needs the block for that column with a deferred start (effect 0), with a
// cut in another row than a note, and with a timer that the tune claims
// (effect 1). The shared code for a cut is for another source, for a claimed
// timer and for a cut before the first start.
func TestACutOfPitchSourcesAloneLeavesOutTheOtherCode(t *testing.T) {
	e1, e2, cut := ymxr.Effect+4, ymxr.Effect+8, ymxr.CutColumn
	for name, one := range map[string]struct {
		edit func(c [][]byte, columns *ymxr.Columns)
		want []string
	}{
		"a deferred start": {func([][]byte, *ymxr.Columns) {}, []string{"map0", "cut0"}},
		"notes and starts": {func(c [][]byte, _ *ymxr.Columns) {
			c[ymxr.Effect+2][3] &^= ymxr.Deferred
		}, nil},
		"a cut in another row": {func(c [][]byte, _ *ymxr.Columns) {
			c[ymxr.Effect+2][3] &^= ymxr.Deferred
			c[cut+1][5] = 0x81
		}, []string{"map1", "cut1"}},
		"a cut before the first start": {func(c [][]byte, _ *ymxr.Columns) {
			c[ymxr.Effect+2][3] &^= ymxr.Deferred
			c[e1+1][0], c[cut+1][1] = 0, 0x81
		}, []string{"map1", "cut", "cut1"}},
		"a claim": {func(c [][]byte, columns *ymxr.Columns) {
			c[ymxr.Effect+2][3] &^= ymxr.Deferred
			columns.Effects |= ymxr.ClaimList
			columns.Claims = ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 1},
				{Row: 1, Effect: 1, Restore: true}, {Row: 3, Effect: 1}}}
		}, []string{"map1", "cut", "cut1"}},
		"another source": {func(c [][]byte, _ *ymxr.Columns) {
			c[ymxr.Effect+2][3] &^= ymxr.Deferred
			c[e2][8], c[cut+2][8] = 0x88, 0x81
		}, []string{"counted", "counted2", "map2", "cut", "cut2"}},
	} {
		columns := built.PitchedParts()
		for c := range columns.Column { // without effect 3
			if c >= ymxr.Effect+12 && c < ymxr.Effect+16 || c == cut+3 || c == cut-1 {
				clear(columns.Column[c])
			}
		}
		columns.Effects &^= 1 << 3
		one.edit(columns.Column, &columns)
		tune := pitchTune(t, columns)
		of := func(buffered bool) []string {
			return slices.DeleteFunc(sndh.BlocksOf([]ymxr.File{tune}, 0, buffered),
				func(block string) bool {
					return !slices.Contains([]string{"map", "cut", "counted", "several"},
						strings.TrimRight(block, "0123"))
				})
		}
		if blocks := of(false); !slices.Equal(blocks, one.want) {
			t.Errorf("%s: the blocks are %v, not %v", name, blocks, one.want)
		}
		if blocks := of(true); !slices.Contains(blocks, "cut") {
			t.Errorf("%s: with the ring the blocks do not have cut: %v", name, blocks)
		}
	}
}

// The pitch block of a file can have a pair on an effect that the tune does
// not use. Init still reads the timer of that effect and writes its chains, so
// the linked player has the blocks of the effect.
func TestAPairOnAnUnusedEffectHasTheBlocksOfTheEffect(t *testing.T) {
	tune := kitTune(t, "pitch.ymxr")
	for _, unused := range []int{0b100, 0b111} {
		tune.Effects &^= unused
		blocks := sndh.BlocksOf([]ymxr.File{tune}, 0, false)
		for _, block := range []string{"pitch", "pitch2", "effect2", "effects"} {
			if !slices.Contains(blocks, block) {
				t.Errorf("without the effects %03b the blocks do not have %s: %v", unused,
					block, blocks)
			}
		}
	}
}

// An effect has the block buzzer if its last start was on one of the three
// targets whose ticks write R13, and a row stops it, or sets R13 and starts a
// source or sets the control column (SPEC.md 4.3).
func TestARowThatChangesTheTimerOfAnEffectOnR13HasTheBlockForIt(t *testing.T) {
	tune := kitTune(t, "four-timers.ymxr")
	for name, one := range map[string]struct {
		target, source, control byte
		shaped, want            bool
	}{
		"setR13":                 {13, 0x81, 0xC1, true, true},
		"setBuzzer":              {21, 0x81, 0xC1, true, true},
		"pitchBuzzer":            {34, 0x81, 0xC1, true, true},
		"no reset":               {13, 0x81, 0x81, true, true},
		"a control column alone": {13, 0, 0x81, true, true},
		"a stop without R13":     {13, 0x80, 0, false, true},
		"a start without R13":    {13, 0x81, 0xC1, false, false},
		"R13 alone":              {13, 0, 0, true, false},
		"setR8":                  {8, 0x81, 0xC1, true, false},
	} {
		column := make([][]byte, tune.Table.Columns())
		for c := range column {
			column[c] = make([]byte, 3)
		}
		effect := ymxr.Effect + 4*2
		column[effect][0] = 0x80 | one.target
		column[effect+1][0] = 0x81
		column[effect+1][1] = one.source
		column[effect+2][1] = one.control
		if one.shaped {
			column[13][1] = 0x80 | 13
		}
		table, err := dtx.NewTable(3, 0, 1, column)
		if err != nil {
			t.Fatal(err)
		}
		changed := tune
		changed.Table = table
		blocks := sndh.BlocksOf([]ymxr.File{changed}, 0, false)
		if slices.Contains(blocks, "buzzer") != one.want ||
			slices.Contains(blocks, "buzzer2") != one.want ||
			slices.Contains(blocks, "buzzer0") {
			t.Errorf("%s: the blocks are %v", name, blocks)
		}
	}
}

// Byte 11 of a bound tune has a bit for each effect with that block
// (BINARIES.md 1.1).
func TestTheBinderMarksTheEffectsWithTheBlockBuzzer(t *testing.T) {
	for name, want := range map[string]byte{"four-timers.ymxr": 1 << 2, "turrican.ymxr": 0} {
		file, err := os.ReadFile("../../../doc/conformance/tunes/" + name)
		if err != nil {
			t.Fatal(err)
		}
		bound, err := sndh.Bound(file)
		if err != nil {
			t.Fatal(err)
		}
		if bound[sndh.RampsAt] != want {
			t.Errorf("%s: byte 11 is %d, not %d", name, bound[sndh.RampsAt], want)
		}
	}
}

// All tunes of a set run the code of rate0. If one of them starts a source of
// effect 0 on a sync target or on one with R13, the code must test whether the
// timer runs, also if another one has the row that needs rate0.
func TestTheRatesOfASetWithASync(t *testing.T) {
	synergy, even := kitTune(t, "synergy.ymxr"), kitTune(t, "sync-even.ymxr")
	retune := kitTune(t, "retune.ymxr")
	if blocks := sndh.BlocksOf([]ymxr.File{synergy}, 0, false); slices.Contains(blocks, "ratesync0") {
		t.Errorf("synergy.ymxr has %v", blocks)
	}
	if blocks := sndh.BlocksOf([]ymxr.File{retune}, 0, false); !slices.Contains(blocks, "buzzer0") ||
		!slices.Contains(blocks, "ratesync0") {
		t.Errorf("retune.ymxr has %v", blocks)
	}
	if blocks := sndh.BlocksOf([]ymxr.File{even}, 0, false); slices.Contains(blocks, "rate0") {
		t.Errorf("sync-even.ymxr has %v", blocks)
	}
	for _, set := range [][]ymxr.File{{synergy, even}, {even, synergy}, {synergy, retune}} {
		blocks := sndh.BlocksOf(set, 0, false)
		if !slices.Contains(blocks, "rate0") || !slices.Contains(blocks, "ratesync0") {
			t.Errorf("the set has %v", blocks)
		}
	}
}
