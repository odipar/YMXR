// Package ymxsmerge is YMXS's tool ymxs-merge: cmd/ymxs-merge runs it as an
// executable, and the WebAssembly module (wasm/) runs it by name. Main is
// the main of YMXS's cmd/ymxs-merge at the version go.mod requires, line for
// line and over the same packages, with -help, -h and --help read first
// (doc/tools.md 22).
package ymxsmerge

import (
	"os"

	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/help"
)

func Main() {
	help.Of("ymxs-merge", os.Args[1:])
	t, _ := tool.Of("ymxs-merge", os.Args[1:])
	read, err := text.ReadAll(t.Text())
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	var tunes []ymxs.Tune
	for _, one := range read {
		tunes = append(tunes, one.Tunes...)
	}
	if len(tunes) == 0 {
		t.Wrong(tool.Wrong, "no tune to merge: a multi is one tune at least")
	}
	multi := ymxs.Multi{Tunes: tunes}
	t.Warnings(multi)
	t.Write(text.Write(multi))
	t.Report(tool.Count(len(read), "file", "files") + " with " +
		tool.Count(len(tunes), "tune", "tunes"))
}
