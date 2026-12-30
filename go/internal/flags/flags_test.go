package flags

import (
	"bytes"
	"errors"
	"os"
	"os/exec"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"
)

// palArgs is the environment variable with the arguments for PalOf in a
// separate process. An error in a call ends the process, so the test starts
// itself again.
const palArgs = "YMXR_PAL_ARGS"

// onlyArg is the same for an argument of Only.
const onlyArg = "YMXR_ONLY_ARG"

// endedBy is the same for the kind of error of Ended.
const endedBy = "YMXR_ENDED_BY"

// A flag without a value is compared in full, and one with a value by its
// name (tools.md 3.2). -callbacksx is -c with a composer.
func TestASwitchWithExtraCharactersIsAnError(t *testing.T) {
	if arg := os.Getenv(onlyArg); arg != "" {
		tl, _ := tool.Of("ymxs-to-prg", nil, "-")
		Only(tl, []string{arg}, PackingFlags, Tags, Rows, Links, Fills, Clocks, Fill, Host, Banks,
			Uses, sndh.Notes)
		os.Exit(0)
	}
	flags := map[string]bool{}
	for _, flag := range []string{"-k2", "-m64", "-copies", "-copies2", "-cap20", "-d3",
		"-period2", "-tOne", "-cTwo", "-wThree", "-r", "-r20", "-restore", "-restore50", "-bank3",
		"-useGAME.YMI", "-fill", "-fill4f", "-note", "-noteText", "-callbacksx", "-carriedx",
		"-tcx"} {
		flags[flag] = true
	}
	for _, flag := range []string{"-dtx3", "-dtx7", "-pairs", "-perf", "-share", "-separate",
		"-lean", "-pcrel", "-abs", "-buffered", "-vbl", "-pal", "-lazy", "-host"} {
		flags[flag] = true
		flags[flag+"x"] = false
	}
	flags["-dtx8"] = false
	for flag, is := range flags {
		run := exec.Command(os.Args[0], "-test.run=^TestASwitchWithExtraCharactersIsAnError$")
		run.Env = append(os.Environ(), onlyArg+"="+flag)
		var said bytes.Buffer
		run.Stderr = &said
		want := ""
		if !is {
			want = "ymxs-to-prg: not a flag of the tool: " + flag + "\n"
		}
		if err := run.Run(); (err == nil) != is || said.String() != want {
			t.Errorf("%s ends with %v and %q", flag, err, said.String())
		}
	}
}

// A tool that cannot read a core from YMXR_68K has exit code 2, as for any
// failed read (tools.md 3.6), and 1 for an error of the file that it makes.
func TestACoreThatCannotBeReadHasExitCode2(t *testing.T) {
	if by := os.Getenv(endedBy); by != "" {
		tl, _ := tool.Of("ymxr-sndh", nil)
		err := errors.New("no tune files")
		if by == "core" {
			_, err = binaries.Read(binaries.Core)
		}
		Ended(tl, err)
	}
	for _, one := range []struct {
		by, said string
		exit     int
	}{
		{"file", "no tune files\n", tool.Wrong},
		{"core", "cannot read YMXR_sndh.bin from the directory in YMXR_68K: open" +
			" missing/YMXR_sndh.bin: no such file or directory\n", tool.Failed},
	} {
		run := exec.Command(os.Args[0], "-test.run=^TestACoreThatCannotBeReadHasExitCode2$")
		run.Env = append(os.Environ(), endedBy+"="+one.by, "YMXR_68K=missing")
		var said bytes.Buffer
		run.Stderr = &said
		err := run.Run()
		var exit *exec.ExitError
		if !errors.As(err, &exit) || exit.ExitCode() != one.exit {
			t.Errorf("the error of the %s exits %v", one.by, err)
		}
		if said.String() != "ymxr-sndh: "+one.said {
			t.Errorf("the error of the %s is %q", one.by, said.String())
		}
	}
}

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
		{"-buffered", schema.ShareSmaller, 6144 + 2048},
		{"-fill4", schema.ShareSmaller, 6144 + 2048},
		{"-buffered -fill", schema.ShareSmaller, 6144 + 2048},
		{"-carried", schema.ShareSmaller, 6144 + 18432},
		{"-carried -buffered", schema.ShareSmaller, 6144 + 18432 + 2048 + 6144},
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
		if got := Title(ymxs.Tune{Metadata: ymxs.Metadata{Title: title}}); got != want {
			t.Errorf("the title %q is %q, not %q", title, got, want)
		}
	}
}

// The sample is the output of the command in its README. Where a change of the
// writer has other bytes for it, write the file again.
func TestTheSampleWithSquareSyncIsTheOutputOfTheTool(t *testing.T) {
	const sample = "../../../ym/square-sync/"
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
