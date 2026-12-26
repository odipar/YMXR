package flags

import (
	"bytes"
	"errors"
	"os"
	"os/exec"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"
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

// The last of -share and -separate counts. The bytes for the lookups depend on
// the player that the other flags select (tools.md 7.8).
func TestSharingIsReadFromTheFlags(t *testing.T) {
	for _, one := range []struct {
		args    string
		share   schema.ShareWhen
		lookups int
	}{
		{"", schema.ShareSmaller, 6144},
		{"-share", schema.ShareAlways, 6144},
		{"-separate", schema.ShareNever, 6144},
		{"-separate -share", schema.ShareAlways, 6144},
		{"-share -separate", schema.ShareNever, 6144},
		{"-buffered", schema.ShareSmaller, 6144 + 8192},
		{"-fill4", schema.ShareSmaller, 6144 + 8192},
		{"-buffered -fill", schema.ShareSmaller, 6144 + 8192},
		{"-carried", schema.ShareSmaller, 6144 + 14336},
		{"-carried -buffered", schema.ShareSmaller, 6144 + 14336 + 8192},
	} {
		tl, rest := tool.Of("ymxs-to-prg", strings.Fields(one.args), "-")
		got := PackingOf(tl, rest)
		if got.Share != one.share || got.Lookups != one.lookups {
			t.Errorf("%q: sharing %v with %d bytes, not %v with %d", one.args, got.Share,
				got.Lookups, one.share, one.lookups)
		}
	}
}

// A title is without the characters below a space (tools.md 4.6): a zero byte
// ends a name in a multi file, and the names after it would move.
func TestATitleIsWithoutTheCharactersBelowASpace(t *testing.T) {
	for title, want := range map[string]string{
		"First\x00part": "Firstpart",
		"\x01 Second":   "Second",
		"\x00":          "(untitled)",
	} {
		if got := Title(ymxs.Tune{Title: title}); got != want {
			t.Errorf("the title %q is %q, not %q", title, got, want)
		}
	}
}

// The sample is the output of the command in its README. Where a change of the
// writer has other bytes for it, write the file again.
func TestTheSampleWithSquareSyncIsTheOutputOfTheTool(t *testing.T) {
	const sample = "../../ym/square-sync/"
	want, err := os.ReadFile(sample + "square-sync.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	tl, rest := tool.Of("ymxs-to-ymxr", []string{"-dtx3", "-silent"}, "-")
	multi := Read(tl, []string{sample + "square-sync.json"})
	made := TuneFiles(tl, multi, PackingOf(tl, rest), report.Quiet())
	if len(made) != 1 || !bytes.Equal(made[0], want) {
		t.Errorf("the tool writes %d bytes for square-sync.json, and the file has %d",
			len(made[0]), len(want))
	}
}
