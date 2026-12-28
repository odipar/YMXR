package sndh_test

import (
	"math"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// pitched returns the file of a tune of two rows on voice A: a start of a
// pitch table with these tone columns, and a row that changes only the depth
// column.
func pitched(t *testing.T, fine, coarse, depth byte) ymxr.File {
	t.Helper()
	columns := make([][]byte, 33)
	for i := range columns {
		columns[i] = make([]byte, 2)
	}
	columns[0][0], columns[1][0], columns[30][0] = fine, coarse, depth
	columns[30][1] = 200
	columns[14][0], columns[15][0] = 0x80|ymxr.PitchTarget, 0x81
	columns[16][0], columns[17][0] = 0xE4, 100
	variant, err := ymxr.VariantOf(nil)
	if err != nil {
		t.Fatal(err)
	}
	levels := ymxr.Source{Columns: [][]byte{{8, 15, 8, 0x80}}}
	made, err := ymxr.WritePeriod(ymxr.Columns{Column: columns, Effects: 1 | ymxr.Pitch},
		ymxr.Passed([]ymxr.Source{levels}), 50, variant.Unit(), 1, ymxr.Choose,
		ymxr.PackersOf(variant, false, 0), report.Quiet(), "")
	if err != nil {
		t.Fatal(err)
	}
	if made.File[5] != ymxr.VersionPitch {
		t.Errorf("a tune with pitch tables is version %d", made.File[5])
	}
	tune, err := ymxr.Read(made.File)
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// The uses of a tune: one chain, one depth, because the second row has no
// position, and the entries from level 0 to level 15.
func TestPitchUse(t *testing.T) {
	use, err := sndh.PitchUseOf(pitched(t, 0x00, 0x94, 96))
	if err != nil {
		t.Fatal(err)
	}
	if len(use.Chains) != 1 || use.Chains[0] != (sndh.Pitched{Source: 1}) {
		t.Errorf("the chains are %v", use.Chains)
	}
	if len(use.Depths) != 1 || use.Depths[0] != 96 {
		t.Errorf("the depths are %v", use.Depths)
	}
	// 1,024 is two octaves above period 4,096. Level 15 is one octave higher.
	if use.First != 2048-1170 || use.Last != 2048+1024 {
		t.Errorf("the entries are %d to %d", use.First, use.Last)
	}
	if _, err := sndh.PitchUseOf(pitched(t, 0x00, 0x84, 96)); err == nil ||
		!strings.Contains(err.Error(), "without a position") {
		t.Errorf("a start without a position: %v", err)
	}
}

// Every entry is within half an entry of the exact one (SPEC.md 9.2.3).
func TestPitchEntry(t *testing.T) {
	for depth := 0; depth < 256; depth++ {
		for level := 0; level < 16; level++ {
			for _, position := range []int{0, 1, 1457, 4095} {
				exact := 2*float64(position) + float64((level-8)*depth)*1024/672
				entry := sndh.PitchEntry(position, depth, level)
				if math.Abs(float64(entry)-exact) > 0.502 {
					t.Fatalf("position %d, depth %d, level %d: entry %d, and not %.3f",
						position, depth, level, entry, exact)
				}
			}
		}
	}
}
