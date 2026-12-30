package ymxr

import (
	"fmt"
	"os"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"
)

// TestTheCyclesOfARowAreThoseThatTheRigCounted compares the differences
// between the rows of a tune in 68k/test/row-cycles.txt with those of
// RowCycles. A row can be off by 100 cycles and a twentieth of its cycles.
func TestTheCyclesOfARowAreThoseThatTheRigCounted(t *testing.T) {
	list, err := os.ReadFile("../../../68k/test/row-cycles.txt")
	if err != nil {
		t.Fatal(err)
	}
	last, base, busy := "", 0, []int(nil)
	for _, line := range strings.Split(strings.TrimSpace(string(list)), "\n") {
		if strings.HasPrefix(line, "#") {
			continue
		}
		var name string
		var row, counted int
		if _, err := fmt.Sscan(line, &name, &row, &counted); err != nil {
			t.Fatal(line, err)
		}
		if name != last {
			file, err := os.ReadFile("../../../doc/conformance/tunes/" + name + ".ymxr")
			if err != nil {
				t.Fatal(err)
			}
			one, err := Read(file)
			if err != nil {
				t.Fatal(err)
			}
			busy = busyOfFile(PackersOf(Variant{DTX: dtx.DTX7}, false, 0), one)
			last, base = name, counted-busy[row+1]
		}
		if off := counted - base - busy[row+1]; max(off, -off) > 100+busy[row+1]/20 {
			t.Errorf("row %d of %s has %d cycles more than the first row of the list, and"+
				" the rig counts %d", row, name, busy[row+1], counted-base)
		}
	}
}

// The advance to a row is in the call of the row before it, and the one to
// the repeat row also in the call of the last row. A variant other than DTX7
// does not have the cycles.
func TestTheAdvanceToTheRepeatRowIsInTwoCalls(t *testing.T) {
	column := make([][]byte, C)
	for c := range column {
		column[c] = make([]byte, 4)
	}
	column[0] = []byte{0, 1, 0, 0}
	column[11] = []byte{0, 0, 0, 1}
	dtx7 := PackersOf(Variant{DTX: dtx.DTX7}, false, 0)
	for repeat, want := range [][]int{{44, 0, 30, 0}, {0, 44, 30, 0}, {0, 0, 44, 0}, {0, 0, 30, 44},
		{0, 0, 30, 0}} {
		if got := busyOf(dtx7, column, repeat, 0, nil, Pitch{}); fmt.Sprint(got) != fmt.Sprint(want) {
			t.Errorf("with a repeat to row %d: %v, not %v", repeat, got, want)
		}
	}
	if got := busyOf(Plain(), column, 0, 0, nil, Pitch{}); got != nil {
		t.Errorf("DTX3 has %v", got)
	}
}
