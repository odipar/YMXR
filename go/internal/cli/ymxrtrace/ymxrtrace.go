// Package ymxrtrace is the tool ymxr-trace: cmd/ymxr-trace runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrtrace

import (
	"fmt"
	"os"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func Main() {
	help.Of("ymxr-trace", os.Args[1:])
	t, args := tool.Of("ymxr-trace", os.Args[1:], flags.Rows...)
	flags.Only(t, args, flags.Rows)
	calls := int(flags.RowsOf(t, args, -1))
	said := report.Of(t.Reports())
	tune := t.Bytes()
	flags.NoStructure(t, "", tune, flags.ToTune)
	if ymxr.IsMulti(tune) {
		t.Wrong(tool.Wrong, "this is a multi file of several tunes, and a record is of"+
			" one tune")
	}
	// A file that this reader does not support has no record (SPEC.md
	// 3.3.4, 7.4, R6.1). The report therefore ignores the error here, and the message
	// comes below.
	file, err := ymxr.Read(tune)
	if err == nil {
		said.Say("the tune file: " + report.Count(len(tune), "byte", "bytes"))
		said.Row("the table", trace.Said(file.Table))
		said.Row("the frame rate", fmt.Sprintf("%d Hz", file.FrameRate))
		said.Row("the sources", fmt.Sprintf("%d", len(file.Sources)))
		record := fmt.Sprintf("%d", calls)
		if calls < 0 && file.Table.Repeat() < file.Table.Rows() {
			record = "one pass and the loop once"
		} else if calls < 0 {
			record = "one pass"
		}
		said.Row("the rows to record", record)
	} else {
		said.Say("the tune file: " + report.Count(len(tune), "byte", "bytes"))
		// Without a record the exit code is an error, for programs that test
		// it (R6.1).
		t.Wrong(tool.Wrong, "no record: "+err.Error())
	}
	if calls < 0 {
		calls = trace.Calls(file.Table)
	}
	rows := counted{to: t}
	if trace.Trace(&rows, file, calls) != nil {
		t.Wrong(tool.Failed, "cannot write standard output")
	}
	t.Report(report.Count(rows.bytes, "byte", "bytes") + " of rows")
}

// counted writes to the standard output of a tool, and counts the bytes.
type counted struct {
	to    *tool.Tool
	bytes int
}

func (c *counted) Write(rows []byte) (int, error) {
	c.to.WriteBytes(rows)
	c.bytes += len(rows)
	return len(rows), nil
}
