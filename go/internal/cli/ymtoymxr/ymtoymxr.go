// Package ymtoymxr is the tool ym-to-ymxr: cmd/ym-to-ymxr runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymtoymxr

import (
	"errors"
	"os"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/convert"
	"github.com/odipar/ymxr/go/flags"
	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

func Main() {
	help.Of("ym-to-ymxr", os.Args[1:])
	t, args := tool.Of("ym-to-ymxr", os.Args[1:], "-k", "-m", "-copies", "-r", "-dtx3",
		"-dtx4", "-dtx5", "-dtx6", "-dtx7", ymxr.PairsFlag, "-cap", ymxr.DepthFlag,
		ymxr.PeriodFlag)
	flags.Only(t, args, flags.PackingFlags, flags.Rows)
	// The flags are read before the input, so that an error in a number ends
	// the tool with exit 2 before it reads standard input.
	flags.Numbers(t, args)
	said := report.Of(t.Reports())
	made, err := convert.Of(t.Bytes(), args, said)
	var call convert.WrongCall
	if errors.As(err, &call) {
		t.Usage(call.Said)
	}
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	t.Report(made.Said)
	for _, note := range said.Unsaid() {
		t.Note(note)
	}
	t.WriteBytes(made.Written.File)
}
