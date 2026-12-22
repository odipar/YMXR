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

	"github.com/odipar/ymxr/go/flags"
	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

func Main() {
	Run(nil)
}

// invocation is the tool, the files named and the flags.
func invocation() (*tool.Tool, []string, []string) {
	help.Of("ymxs-to-prg", os.Args[1:])
	t, args := tool.Of("ymxs-to-prg", os.Args[1:], append(append([]string(nil),
		flags.PackingFlags...), flags.Fill...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.PackingFlags, flags.Tags, flags.Rows, flags.Links, flags.Fills,
		flags.Clocks, flags.Fill, sndh.Notes)
	return t, files, args
}

// Run writes the program with the supplied plain packer, or the default.
func Run(plain dtx.Packer) {
	t, files, args := invocation()
	rows := flags.RowsOf(t, args, 0)
	pal := flags.PalOf(t, args)
	said := report.Of(t.Reports())
	multi := flags.Read(t, files)
	file := flags.SndhWithPacker(t, multi, args, said, plain)
	prg, err := sndh.ProgramBands(file, rows, flags.AskedOf(t, args), pal,
		slices.Contains(args, flags.Bar))
	if err == nil {
		prg, err = sndh.Filled(prg, file, flags.FillOfRing(t, args))
	}
	notes := notesOf(multi, sndh.NotesOf(args))
	if err == nil {
		prg, err = sndh.Details(prg, file, credits(multi, args), notes)
	}
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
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

// notesOf is the note of each tune: its comments, or the -note at its place
// where the flags set one, an empty one included. sndh.Details reports more
// notes than tunes.
func notesOf(multi ymxs.Multi, flagged []string) []string {
	notes := append([]string(nil), flagged...)
	for i := len(notes); i < len(multi.Tunes); i++ {
		notes = append(notes, multi.Tunes[i].Comments)
	}
	return notes
}

// credits is the author, the composer and the writer of each tune, those -c
// and -w name over the composer and the writer.
func credits(multi ymxs.Multi, args []string) []sndh.Credits {
	composer, writer := "", ""
	for _, flag := range args {
		switch {
		case strings.HasPrefix(flag, "-w"):
			writer = flag[2:]
		case strings.HasPrefix(flag, "-copies"), strings.HasPrefix(flag, "-cap"),
			flag == "-callbacks", flag == "-carried":
		case strings.HasPrefix(flag, "-c"):
			composer = flag[2:]
		}
	}
	all := make([]sndh.Credits, len(multi.Tunes))
	for i, tune := range multi.Tunes {
		all[i] = sndh.Credits{Author: tune.Author, Composer: composer, Writer: writer}
		if composer == "" {
			all[i].Composer = tune.Composer
		}
		if writer == "" {
			all[i].Writer = tune.Writer
		}
	}
	return all
}

// Plan visits the jobs for the plain packer of the same command. Under
// -dtx4 to -dtx6 the plain packer is not called, so the plan is empty and
// the command runs alone.
func Plan(visit func([]byte, int, int, int) error) error {
	t, files, args := invocation()
	flags.RowsOf(t, args, 0)
	flags.PalOf(t, args)
	multi := flags.Read(t, files)
	packing := flags.PackingOf(t, args)
	if packing.Variant.MAAT() {
		return nil
	}
	said := report.Of(false)
	for _, tune := range multi.Tunes {
		made := flags.PreparedTune(t, tune, packing.Unit, said)
		if err := ymxr.PlainJobs(made.Columns, packing.Unit, packing.Multiple, packing.Ring,
			visit); err != nil {
			return err
		}
	}
	return nil
}
