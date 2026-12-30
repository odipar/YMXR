package flags

import (
	"cmp"
	"errors"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/maat/go/maat"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// RowTables passes the DTX7 table of each tune to visit, as columns and the
// options that they are packed with. It does not pack them.
func RowTables(t *tool.Tool, multi ymxs.Multi, packing Packing,
	visit func(columns [][]byte, o maat.RowOptions) error) error {
	packing = packing.shared(len(multi.Tunes))
	visited := errors.New("visited")
	packers := []dtx.Packer{ymxr.Maat{Variant: packing.Variant,
		Rows: func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error) {
			return maat.RowResult{}, cmp.Or(visit(columns, o), visited)
		}}}
	for i, tune := range Shared(multi.Tunes, packing, report.Quiet()) {
		number := Numbered(multi.Tunes, i)
		made := Barred(t, PreparedTune(t, tune, packing, report.Quiet(), number), packing,
			tune.Metadata.Title, number)
		_, err := ymxr.PackPeriod(made.Columns, made.Sources, made.Rate, packing.Unit,
			packing.Multiple, packing.Ring, packers, report.Quiet(), tune.Metadata.Title)
		if err != nil && !errors.Is(err, visited) {
			return err
		}
	}
	return nil
}
