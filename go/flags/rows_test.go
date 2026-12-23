package flags

import (
	"fmt"
	"os"
	"reflect"
	"strings"
	"testing"

	"github.com/odipar/maat/go/maat"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ym"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

// packed is the arguments of a call of the packer of DTX7.
type packed struct {
	columns [][]byte
	o       maat.RowOptions
}

// atTwoVolumes returns a tune with one sample at two volumes, as two sources.
// With Share it has one source and a transformation.
func atTwoVolumes() ymxs.Tune {
	tune := ymxs.Tune{Title: "at two volumes", Writer: "rows_test", Rate: 50}
	for _, down := range []int{0, 2} {
		values := make([]int, 2048)
		for row := range values {
			values[row] = max(0, row*7%16-down)
		}
		tune.Sources = append(tune.Sources, ymxs.OnceSource(fmt.Sprintf("lower by %d", down), values))
	}
	by10, _ := ymxs.PrescalerBy(10)
	rows := make([]ymxs.Row, 64)
	for f := 0; f < len(rows); f += 8 {
		start := ymxs.Starting(1+f/8%2, ymxs.Setting(ymxs.R8), by10, 100, true, true, false,
			map[ymxs.Register]int{ymxs.R8: 0}, ymxs.Cut{})
		start.Change.Cut = nil
		rows[f].Operations = map[ymxs.Timer]ymxs.Operation{ymxs.TimerA: start}
	}
	tune.Table = ymxs.Repeating(rows, 0)
	return tune
}

// The workers of a page pack the tables of RowTables, and the tool then looks
// up each table that it needs. They must be the same ones, for a tune, for a
// set, and with the flags that change the columns or the options.
func TestRowTablesHasTheTablesThatTheToolPacks(t *testing.T) {
	dump, err := os.ReadFile("../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	song, err := ym.Read(dump)
	if err != nil {
		t.Fatal(err)
	}
	silence := ymxs.Tune{Title: "silence", Writer: "rows_test", Rate: 50,
		Table: ymxs.Repeating(make([]ymxs.Row, 64), 0)}
	multi := ymxs.Multi{Tunes: []ymxs.Tune{silence, ym.Of(song, "ym-to-ymxs"), atTwoVolumes()}}
	for _, flags := range []string{"", "-k2", "-m96", "-period4", Bar, Share, Separate} {
		for from := range multi.Tunes {
			some := ymxs.Multi{Tunes: multi.Tunes[from:]}
			tl, args := tool.Of("ymxs-to-ymxr", strings.Fields("-dtx7 "+flags), PackingFlags...)
			packing := PackingOf(tl, args)
			var planned, used []packed
			err := RowTables(tl, some, packing, func(columns [][]byte, o maat.RowOptions) error {
				planned = append(planned, packed{columns, o})
				return nil
			})
			if err != nil {
				t.Fatal(err)
			}
			packing.Plain = ymxr.Maat{Variant: packing.Variant,
				Rows: func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error) {
					used = append(used, packed{columns, o})
					o.Passes = 1
					return maat.PackRows(columns, o)
				}}
			TuneFiles(tl, some, packing, report.Quiet())
			if len(planned) != len(some.Tunes) || !reflect.DeepEqual(planned, used) {
				t.Errorf("%q, %d tunes: %d tables are planned, and %d packed", flags,
					len(some.Tunes), len(planned), len(used))
			}
		}
	}
}
