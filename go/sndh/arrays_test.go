package sndh

import (
	"testing"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/ymxr"
)

// The binder makes lists of runs only for a tune in which the coarse value of
// a run stays on the chip until the next run (listsPlay). Each case changes
// one or two rows of a tune in which effect 0 plays voice A and effect 1 voice
// B, from row 0 to a stop in row 9. Source 1 is an array of tones, 2 an array
// for setBuzzer, and 3 has a table.
func TestATuneHasListsOfRunsIfTheCoarseValueStaysOnTheChip(t *testing.T) {
	const rows, set, kept, reset = 10, 0x80, 0x87, 0xA7
	two := &ymxr.Array{Pool: &ymxr.Pool{Blocks: [][][]byte{{make([]byte, 8)}}}}
	three := &ymxr.Array{Pool: &ymxr.Pool{Blocks: [][][]byte{{make([]byte, 8), make([]byte, 8)}}}}
	type cell struct{ row, column, value int }
	start := func(row, effect, target, source, control int) []cell {
		at := ymxr.Effect + 4*effect
		return []cell{{row, at, set | target}, {row, at + 1, set | source}, {row, at + 2, control}}
	}
	stop := func(row, effect int) []cell { return []cell{{row, ymxr.Effect + 4*effect + 1, set}} }
	both := func(one, other []cell) []cell { return append(one, other...) }
	for _, one := range []struct {
		name  string
		cells []cell
		want  bool
	}{
		{"only starts on two voices", nil, true},
		{"a start at the old place", start(4, 0, 14, 1, kept), true},
		{"a target that is only kept", []cell{{4, 14, set | 1}}, true},
		{"a start with a reset after a stop", both(stop(3, 0), start(5, 0, 14, 1, reset)), true},
		{"a start after a stop, at the old place",
			both(stop(3, 0), start(5, 0, 14, 1, kept)), false},
		{"a timer that starts again with a reset",
			both(stop(3, 0), []cell{{5, 16, reset}}), true},
		{"a timer that starts again at the old place",
			both(stop(3, 0), []cell{{5, 16, kept}}), false},
		{"another count", []cell{{5, 16, kept}, {5, 17, 40}}, true},
		{"another kind of source at the old place", start(4, 0, 8, 3, kept), false},
		{"another kind of source with a reset", start(4, 0, 8, 3, reset), true},
		{"a tone after it at the old place",
			both(start(4, 0, 8, 3, reset), start(6, 0, 14, 1, kept)), false},
		{"a target other than a tone", start(4, 0, 22, 1, reset), false},
		{"a coarse register of a free voice", []cell{{4, 5, set | 2}}, true},
		{"a coarse register of a voice of a list", []cell{{4, 3, set | 2}}, false},
		{"a coarse register in the row of a start",
			append(start(4, 0, 14, 1, reset), cell{4, 1, set | 2}), false},
		{"a coarse register in the row of a stop", append(stop(4, 0), cell{4, 1, set | 2}), true},
		{"three columns on another target", start(4, 2, 21, 2, reset), true},
		{"another timer on the coarse register", start(4, 2, 1, 3, reset), false},
		{"another timer on the voice", start(4, 2, 17, 2, reset), false},
		{"another timer on another voice", start(4, 2, 19, 2, reset), true},
		{"a voice that an earlier effect leaves",
			both(start(4, 0, 16, 1, kept), start(4, 1, 14, 1, kept)), true},
		{"a voice that a later effect leaves",
			both(start(4, 0, 15, 1, kept), start(4, 1, 16, 1, kept)), false},
		{"a voice that a later effect leaves with a stop",
			both(start(4, 0, 15, 1, kept), stop(4, 1)), false},
		// at the repeat, effect 0 starts on voice A while effect 1 plays it
		{"a voice in another order at the repeat", append(both(start(4, 0, 16, 1, kept),
			start(4, 1, 14, 1, kept)), cell{rows - 1, 19, 0}), false},
	} {
		columns := make([][]byte, 33)
		for c := range columns {
			columns[c] = make([]byte, rows)
		}
		cells := both(both(start(0, 0, 14, 1, reset), start(0, 1, 15, 1, reset)),
			both(stop(rows-1, 0), both(stop(rows-1, 1), stop(rows-1, 2))))
		for _, cell := range append(cells, one.cells...) {
			columns[cell.column][cell.row] = byte(cell.value)
		}
		table, err := dtx.NewTable(rows, 0, 1, columns)
		if err != nil {
			t.Fatal(err)
		}
		tune := ymxr.File{Table: table, Arrays: []*ymxr.Array{two, three, nil}}
		if got := listsPlay(tune); got != one.want {
			t.Errorf("%s: listsPlay reports %v", one.name, got)
		}
	}
}
