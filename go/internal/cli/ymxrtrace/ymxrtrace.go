// Package ymxrtrace is the tool ymxr-trace: cmd/ymxr-trace runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrtrace

import (
	"fmt"
	"os"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/flags"
	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ymxr"
)

func Main() {
	help.Of("ymxr-trace", os.Args[1:])
	t, args := tool.Of("ymxr-trace", os.Args[1:], flags.Rows...)
	flags.Only(t, args, flags.Rows)
	calls := int(flags.RowsOf(t, args, -1))
	said := report.Of(t.Reports())
	tune := t.Bytes()
	if ymxr.IsMulti(tune) {
		t.Wrong(tool.Wrong, "this is a multi file of several tunes, and a record is of"+
			" one tune")
	}
	// A file this reader does not read produces no record, and reports why
	// (SPEC.md 6, R6.1), so the report reads the header under the same
	// guard rather than failing where the record would not.
	if file, err := ymxr.Read(tune); err == nil {
		said.Say("the tune file: " + report.Count(len(tune), "byte", "bytes"))
		said.Row("the table", fmt.Sprintf("%s of %s, repeating at row %d",
			report.Count(file.Table.Rows(), "row", "rows"),
			report.Count(file.Table.Columns(), "column", "columns"), file.Table.Repeat()))
		said.Row("the frame rate", fmt.Sprintf("%d Hz", file.FrameRate))
		said.Row("the sources", fmt.Sprintf("%d", len(file.Sources)))
		if calls < 0 {
			said.Row("the rows to record", "one pass and the loop once")
		} else {
			said.Row("the rows to record", fmt.Sprintf("%d", calls))
		}
	} else {
		said.Say(fmt.Sprintf("the tune file: %s, which this reader does not read: %s",
			report.Count(len(tune), "byte", "bytes"), err.Error()))
	}
	rows := trace.Record(tune, calls)
	if len(rows) == 0 {
		// A file this reader does not read produces no record (R6.1), and
		// a caller reading the exit is told so.
		t.Wrong(tool.Wrong, "no record: this reader does not read the file")
	}
	t.Report(report.Count(len(rows), "byte", "bytes") + " of rows")
	t.WriteBytes(rows)
}
