package flags

import (
	"fmt"
	"os"
	"reflect"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/maat/go/maat"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ym"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// packed is the arguments of a call of the packer of DTX7.
type packed struct {
	columns [][]byte
	o       maat.RowOptions
}

// atTwoVolumes returns a tune with one sample at two volumes, as two sources.
// With Share it has one source and a transformation.
func atTwoVolumes() ymxs.Tune {
	tune := ymxs.Tune{Metadata: ymxs.Metadata{Title: "at two volumes", Writer: "rows_test"}, Rate: 50}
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
	dump, err := os.ReadFile("../../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	song, err := ym.Read(dump)
	if err != nil {
		t.Fatal(err)
	}
	silence := ymxs.Tune{Metadata: ymxs.Metadata{Title: "silence", Writer: "rows_test"}, Rate: 50,
		Table: ymxs.Repeating(make([]ymxs.Row, 64), 0)}
	multi := ymxs.Multi{Tunes: []ymxs.Tune{silence, ym.Of(song, "ym-to-ymxs"), atTwoVolumes()}}
	for _, flags := range []string{"", "-k2", "-m96", "-d2", ymxr.PairsFlag, Bar,
		Share, Separate} {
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

// A file of one tune has the player for that tune alone, so ymxs-to-sndh and
// ymxs-to-prg pack a DTX7 table with Pairs (tools.md 4.9). ymxs-to-ymxr does so
// with -pairs. The tunes of a set are always packed without it.
func TestPairsIsForOneTune(t *testing.T) {
	alone := ymxs.Tune{Metadata: ymxs.Metadata{Title: "alone", Writer: "rows_test"}, Rate: 50,
		Table: ymxs.Repeating(make([]ymxs.Row, 64), 0)}
	// the rows must have a value that changes, for a live column
	alone.Table.Rows[1].Registers = map[ymxs.Register]int{ymxs.R0: 1}
	pairs := func(run func(tl *tool.Tool, multi ymxs.Multi, args []string, plain dtx.Packer),
		flags string, tunes int) (out []bool) {
		tl, args := tool.Of("ymxs-to-ymxr", strings.Fields(flags), PackingFlags...)
		multi := ymxs.Multi{}
		for i := 0; i < tunes; i++ {
			multi.Tunes = append(multi.Tunes, alone)
		}
		run(tl, multi, args, ymxr.Maat{
			Rows: func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error) {
				out = append(out, o.Pairs)
				return maat.PackRows(columns, o)
			}})
		return out
	}
	tuneFile := func(tl *tool.Tool, multi ymxs.Multi, args []string, plain dtx.Packer) {
		packing := PackingOf(tl, args)
		packing.Plain = plain
		TuneFiles(tl, multi, packing, report.Quiet())
	}
	file := func(program bool) func(*tool.Tool, ymxs.Multi, []string, dtx.Packer) {
		return func(tl *tool.Tool, multi ymxs.Multi, args []string, plain dtx.Packer) {
			SndhWithPacker(tl, multi, args, report.Quiet(), plain, program)
		}
	}
	for _, one := range []struct {
		name  string
		run   func(*tool.Tool, ymxs.Multi, []string, dtx.Packer)
		flags string
		tunes int
		want  []bool
	}{
		{"a tune file", tuneFile, "-dtx7", 1, []bool{false}},
		{"a tune file", tuneFile, "-dtx7 -pairs", 1, []bool{true}},
		{"a multi file", tuneFile, "-dtx7 -pairs", 2, []bool{false, false}},
		{"an SNDH file", file(false), "-dtx7", 1, []bool{true}},
		{"an SNDH file", file(false), "-dtx7 -m160", 1, []bool{true}},
		{"an SNDH file", file(false), "-dtx7", 2, []bool{false, false}},
		{"a program", file(true), "-dtx7", 1, []bool{true}},
		{"a program", file(true), "-dtx7", 2, []bool{false, false}},
	} {
		if got := pairs(one.run, one.flags, one.tunes); !slices.Equal(got, one.want) {
			t.Errorf("%s of %d tunes with %s: Pairs is %v, not %v", one.name, one.tunes,
				one.flags, got, one.want)
		}
	}
}
