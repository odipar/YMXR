// Package ymxstoymxr is the tool ymxs-to-ymxr: cmd/ymxs-to-ymxr runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxstoymxr

import (
	"os"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func Main() {
	Run(nil)
}

// Run writes the tune file, or the multi file. plain is the packer for the
// columns without copies, or nil for the default.
func Run(plain dtx.Packer) {
	help.Of("ymxs-to-ymxr", os.Args[1:])
	t, args := tool.Of("ymxs-to-ymxr", os.Args[1:], append([]string{tool.Unheard},
		flags.PackingFlags...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.PackingFlags)
	said := report.Of(t.Reports())
	multi := flags.Read(t, files)
	packing := flags.PackingOf(t, args)
	flags.CheckPairs(t, args, len(multi.Tunes))
	packing.Plain = plain
	tunes := flags.TuneFiles(t, multi, packing, said)
	file := tunes[0]
	if len(tunes) > 1 {
		var names []string
		for _, tune := range multi.Tunes {
			names = append(names, flags.Title(tune))
		}
		made, err := ymxr.Multi(tunes, names)
		if err != nil {
			t.Wrong(tool.Wrong, err.Error())
		}
		file = made
		t.Report(report.Count(len(tunes), "tune", "tunes") + " in a multi file, " +
			report.Count(len(file), "byte", "bytes"))
	}
	for _, note := range said.Unsaid() {
		t.Note(note)
	}
	t.WriteBytes(file)
}
