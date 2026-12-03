// Package ymxscheck is YMXS's tool ymxs-check: cmd/ymxs-check runs it as an
// executable, and the WebAssembly module (wasm/) runs it by name. Main is
// the main of YMXS's cmd/ymxs-check at the version go.mod requires, line for
// line and over the same packages, with -help, -h and --help read first
// (doc/tools.md 22).
package ymxscheck

import (
	"os"

	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/help"
)

func Main() {
	help.Of("ymxs-check", os.Args[1:])
	t, _ := tool.Of("ymxs-check", os.Args[1:])
	said := t.Text()
	multi, err := text.Read(said)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	t.Write(said)
	rows := 0
	sources := 0
	for _, tune := range multi.Tunes {
		rows += len(ymxs.Rows(tune))
		sources += len(tune.Sources)
	}
	t.Report(tool.Count(len(multi.Tunes), "tune", "tunes") + ", " +
		tool.Count(rows, "row", "rows") + ", " + tool.Count(sources, "source", "sources"))
	warnings := t.Warnings(multi)
	if warnings == 0 {
		t.Report("every rule of SPEC.md 6 is satisfied")
	} else {
		t.Report(tool.Count(warnings, "warning", "warnings"))
	}
}
