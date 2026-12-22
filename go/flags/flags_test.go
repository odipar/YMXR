package flags

import (
	"bytes"
	"errors"
	"os"
	"os/exec"
	"strings"
	"testing"

	"github.com/odipar/ymxs/go/tool"
)

// palArgs is the environment variable with the arguments for PalOf in a
// separate process. An error in a call ends the process, so the test starts
// itself again.
const palArgs = "YMXR_PAL_ARGS"

func TestPalIsReadAlone(t *testing.T) {
	for _, one := range []struct {
		args []string
		pal  bool
	}{
		{[]string{"-pal"}, true},
		{[]string{"-pal", "-pal", "-r20"}, true},
		{[]string{"-r20"}, false},
		{[]string{"-vbl"}, false},
	} {
		tl, rest := tool.Of("ymxr-prg", one.args, Rows...)
		if got := PalOf(tl, rest); got != one.pal {
			t.Fatalf("%v reads -pal as %v", one.args, got)
		}
	}
}

// With two of -pal, -vbl and -tc, a call names two clocks. The error, with
// exit code 2, must have the first two in this order.
func TestPalWithAnotherClockNamesTwoClocks(t *testing.T) {
	if args := os.Getenv(palArgs); args != "" {
		tl, rest := tool.Of("ymxr-prg", strings.Fields(args), Rows...)
		PalOf(tl, rest)
		os.Exit(0)
	}
	for _, one := range []struct{ args, said string }{
		{"-pal -vbl", "-vbl and -pal"},
		{"-vbl -pal", "-vbl and -pal"},
		{"-tc -pal", "-tc and -pal"},
		{"-pal -tc", "-tc and -pal"},
		{"-pal -tc -vbl", "-vbl and -tc"},
	} {
		run := exec.Command(os.Args[0], "-test.run=^TestPalWithAnotherClockNamesTwoClocks$")
		run.Env = append(os.Environ(), palArgs+"="+one.args)
		var said bytes.Buffer
		run.Stderr = &said
		err := run.Run()
		var exit *exec.ExitError
		if !errors.As(err, &exit) || exit.ExitCode() != tool.Failed {
			t.Fatalf("%s exits %v", one.args, err)
		}
		if want := "ymxr-prg: " + one.said + " name two clocks\n"; said.String() != want {
			t.Fatalf("%s reports %q, and reads %q", one.args, said.String(), want)
		}
	}
}
