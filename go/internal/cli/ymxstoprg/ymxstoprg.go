// Package ymxstoprg is the tool ymxs-to-prg: cmd/ymxs-to-prg runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxstoprg

import (
	"os"
	"slices"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/tool"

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
		flags.Clocks, flags.Fill)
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
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	rowed := "until a key stops it"
	if rows != 0 {
		rowed = report.Count(rows, "row", "rows")
	}
	said.Row("the program", report.Count(len(prg), "byte", "bytes")+", "+rowed)
	flags.Warn(t, file, prg)
	t.WriteBytes(prg)
	for _, note := range said.Unsaid() {
		t.Note(note)
	}
}

// Plan visits the jobs for the plain packer of the same command. Under
// -dtx4 and -dtx5 the table is DTX4 or DTX5 and the plain packer is not
// called, so the plan is empty and the command runs alone.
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
