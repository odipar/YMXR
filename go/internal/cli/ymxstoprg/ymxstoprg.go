// Package ymxstoprg is the tool ymxs-to-prg: cmd/ymxs-to-prg runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxstoprg

import (
	"os"
	"slices"
	"strings"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func Main() {
	Run(nil)
}

// Run writes the program. plain is the packer for the columns without copies,
// or nil for the default.
func Run(plain dtx.Packer) {
	help.Of("ymxs-to-prg", os.Args[1:])
	t, args := tool.Of("ymxs-to-prg", os.Args[1:], append(append([]string{tool.Unheard},
		flags.PackingFlags...), flags.Fill...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.PackingFlags, flags.Tags, flags.Rows, flags.Links, flags.Fills,
		flags.Clocks, flags.Fill, sndh.Notes)
	rows := flags.RowsOf(t, args, 0)
	ring := flags.FillOfRing(t, args)
	pal := flags.PalOf(t, args)
	said := report.Of(t.Reports())
	multi := flags.Read(t, files)
	file := flags.SndhWithPacker(t, multi, args, said, plain, true)
	prg, err := sndh.ProgramBands(file, rows, flags.AskedOf(t, args), pal,
		slices.Contains(args, flags.Bar))
	if err == nil {
		prg, err = sndh.Filled(prg, file, ring)
	}
	notes := notesOf(multi, sndh.NotesOf(args))
	if err == nil {
		prg, err = sndh.Details(prg, file, credits(multi, args), notes)
	}
	if err != nil {
		flags.Ended(t, err)
	}
	rowed := "until a key stops it"
	if rows != 0 {
		rowed = report.Count(rows, "row", "rows")
	}
	said.Row("the details", sndh.DetailsMade(prg, notes))
	said.Row("the program", report.Count(len(prg), "byte", "bytes")+", "+rowed)
	flags.Warn(t, file, prg)
	t.WriteBytes(prg)
	for _, note := range said.Unsaid() {
		t.Note(note)
	}
}

// notesOf returns the note of each tune: the -note at its place, which can be
// empty, or else the comments of the tune. sndh.Details reports an error if
// there are more notes than tunes.
func notesOf(multi ymxs.Multi, flagged []string) []string {
	notes := append([]string(nil), flagged...)
	for i := len(notes); i < len(multi.Tunes); i++ {
		notes = append(notes, multi.Tunes[i].Metadata.Comments)
	}
	return notes
}

// credits returns the author, the composer and the writer of each tune. -c
// and -w replace the composer and the writer, unless they are blank.
func credits(multi ymxs.Multi, args []string) []sndh.Credits {
	composer, writer := "", ""
	for _, flag := range args {
		switch {
		case strings.HasPrefix(flag, "-w"):
			writer = ymxr.Strip(flag[2:])
		case strings.HasPrefix(flag, "-copies"), strings.HasPrefix(flag, "-cap"),
			flag == "-callbacks", flag == "-carried":
		case strings.HasPrefix(flag, "-c"):
			composer = ymxr.Strip(flag[2:])
		}
	}
	all := make([]sndh.Credits, len(multi.Tunes))
	for i, tune := range multi.Tunes {
		all[i] = sndh.Credits{Author: tune.Metadata.Author, Composer: composer, Writer: writer}
		if composer == "" {
			all[i].Composer = tune.Metadata.Composer
		}
		if writer == "" {
			all[i].Writer = tune.Metadata.Writer
		}
	}
	return all
}
