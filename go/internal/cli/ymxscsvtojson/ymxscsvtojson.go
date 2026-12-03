// Package ymxscsvtojson is YMXS's tool ymxs-csv-to-json: cmd/ymxs-csv-to-json
// runs it as an executable, and the WebAssembly module (wasm/) runs it by
// name. Main is the main of YMXS's cmd/ymxs-csv-to-json at the version go.mod
// requires, line for line and over the same packages, with -help, -h and
// --help read first (doc/tools.md 22).
package ymxscsvtojson

import (
	"fmt"
	"os"

	"github.com/odipar/ymxs/go/csv"
	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/help"
)

func Main() {
	help.Of("ymxs-csv-to-json", os.Args[1:])
	t, _ := tool.Of("ymxs-csv-to-json", os.Args[1:])
	said := t.Text()
	multi, err := csv.Read(said)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	json := text.Write(multi)
	t.Warnings(multi)
	t.Write(json)
	rows := 0
	for _, tune := range multi.Tunes {
		rows += len(ymxs.Rows(tune))
	}
	t.Report(fmt.Sprintf("%s, %s, %s in and %d out",
		tool.Count(len(multi.Tunes), "tune", "tunes"), tool.Count(rows, "row", "rows"),
		tool.Count(tool.Characters(said), "character", "characters"),
		tool.Characters(json)))
}
