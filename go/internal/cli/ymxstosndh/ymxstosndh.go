// Package ymxstosndh is the tool ymxs-to-sndh: cmd/ymxs-to-sndh runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxstosndh

import (
	"os"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
)

func Main() {
	Run(nil)
}

// Run writes the SNDH file. plain is the packer for the columns without
// copies, or nil for the default.
func Run(plain dtx.Packer) {
	help.Of("ymxs-to-sndh", os.Args[1:])
	t, args := tool.Of("ymxs-to-sndh", os.Args[1:], append([]string{tool.Unheard},
		flags.PackingFlags...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.PackingFlags, flags.Tags, flags.Links, flags.Fills)
	said := report.Of(t.Reports())
	multi := flags.Read(t, files)
	file := flags.SndhWithPacker(t, multi, args, said, plain, false)
	flags.Warn(t, file, nil)
	t.WriteBytes(file)
	for _, note := range said.Unsaid() {
		t.Note(note)
	}
}
