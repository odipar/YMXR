package schedule

import (
	"bytes"
	"os"
	"path/filepath"
	"testing"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

// The two sources of the crafted tunes, on setR8: source 1 three rows
// that play once, the marker on the last; source 2 two rows that repeat
// from row 0.
func craftedSources() *ymxr.Sources {
	return ymxr.Passed([]ymxr.Source{
		ymxr.SourceOf(ymxr.SID, 0, []byte{12, 10, 0x80 | 8}, 3),
		ymxr.SourceOf(ymxr.SID, 0, []byte{12, 0x80 | 10}, 0),
	})
}

// craftedFile is a tune of version 10 at 50 Hz of rows rows on effect 0,
// repeating to repeat: each row's target, source, control, count and
// mapping column.
func craftedFile(t *testing.T, rows [][5]byte, repeat int) []byte {
	t.Helper()
	c := make([][]byte, ymxr.Mapped)
	for i := range c {
		c[i] = make([]byte, len(rows))
	}
	for r, row := range rows {
		for k := 0; k < 4; k++ {
			c[ymxr.Effect+k][r] = row[k]
		}
		c[ymxr.MappingColumn][r] = row[4]
	}
	columns := ymxr.Columns{Column: c, Repeat: repeat, Effects: 0x01 | ymxr.Maps,
		Transformations: [][]byte{{3, 2, 1, 0, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}}}
	out, err := ymxr.Pack(columns, craftedSources(), 50, 1, ymxr.Choose, ymxr.Plain(),
		report.Quiet(), "")
	if err != nil {
		t.Fatal(err)
	}
	return out.File
}

// gapped starts source 1 at rows 0 and 8 with the timer's reset and
// without the place's (the gap, which following leaves as it is), a
// period of a quarter frame, and remaps it at rows 4 and 12: the timer
// halts in frames 0 and 8, and following reads it as counting at the
// remaps.
func gapped(t *testing.T) []byte {
	start := [5]byte{0x80 | 8, 0x81, 0x80 | ymxr.TimerReset | 5, 192, 0}
	remap := [5]byte{0, 0, 0, 0, 0x81}
	rows := make([][5]byte, 16)
	rows[0], rows[4], rows[8], rows[12] = start, remap, start, remap
	return craftedFile(t, rows, 0)
}

// drifting runs source 2 from row 0, then repeats rows 1 to 3: a select
// at row 1, which restarts the timer the pass before halted, source 1
// connected to the running timer at row 2, and a remap at row 3. The
// first pass's timer runs from row 0 and the second's from row 1, so
// source 1 halts a frame later in the second pass.
func drifting(t *testing.T) []byte {
	return craftedFile(t, [][5]byte{
		{0x80 | 8, 0x82, 0x80 | ymxr.TimerReset | ymxr.PlaceReset | 7, 170, 0},
		{0, 0, 0x80 | 7, 0, 0},
		{0, 0x81, 0, 0, 0},
		{0, 0, 0, 0, 0x81},
	}, 1)
}

// TestWriteCrafted writes the crafted tunes into testdata/tunes, where
// the rig's reference reads them (WRITE=1 go test -run TestWriteCrafted);
// without WRITE, it compares the files there with the tunes the functions
// above build.
func TestWriteCrafted(t *testing.T) {
	for name, file := range map[string][]byte{"crafted-gapped.ymxr": gapped(t),
		"crafted-drifting.ymxr": drifting(t)} {
		path := filepath.Join("testdata", "tunes", name)
		if os.Getenv("WRITE") != "" {
			if err := os.WriteFile(path, file, 0o644); err != nil {
				t.Fatal(err)
			}
			continue
		}
		if written, err := os.ReadFile(path); err != nil || !bytes.Equal(written, file) {
			t.Errorf("%s differs from the tune the test builds (WRITE=1 writes it)", path)
		}
	}
}
