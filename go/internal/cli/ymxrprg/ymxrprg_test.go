package ymxrprg

import (
	"bytes"
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
)

// plays returns the row "it plays from" of the report (tools.md 13.3) for a
// program with the tune of the conformance kit, with or without -pal.
func plays(t *testing.T, name string, asked sndh.Asked, pal bool) string {
	t.Helper()
	tune, err := os.ReadFile("../../../../doc/conformance/tunes/" + name + ".ymxr")
	if err != nil {
		t.Fatal(err)
	}
	file, err := sndh.Of([][]byte{tune}, sndh.Options{Title: "Clock", Asked: asked})
	if err != nil {
		t.Fatal(err)
	}
	prg, err := sndh.ProgramPAL(file, 0, sndh.AskedChosen, pal)
	if err != nil {
		t.Fatal(err)
	}
	var out bytes.Buffer
	made(report.To(true, &out), file, prg, 0, sndh.AskedChosen, nil)
	for _, line := range strings.Split(out.String(), "\n") {
		if strings.HasPrefix(line, "  it plays from") {
			return line
		}
	}
	t.Fatalf("the report has no clock row:\n%s", out.String())
	return ""
}

func TestTheClockLeftToTheDisplayIsReportedAsBothClocks(t *testing.T) {
	for _, one := range []struct {
		name  string
		asked sndh.Asked
		pal   bool
		row   string
	}{
		{"chambers", sndh.AskedChosen, true, "the VBL on a 50 Hz colour display, otherwise" +
			" Timer C, 150 ticks a second and a row every 3"},
		{"chambers", sndh.AskedChosen, false, "Timer C, 150 ticks a second and a row every 3"},
		{"chambers", sndh.AskedVBL, true, "the VBL on a 50 Hz colour display, otherwise" +
			" Timer C, 150 ticks a second and a row every 3"},
		{"chambers", sndh.AskedVBL, false, "the VBL on a 50 Hz colour display alone," +
			" the file's clock tag"},
	} {
		want := "  it plays from          " + one.row
		if got := plays(t, one.name, one.asked, one.pal); got != want {
			t.Fatalf("ymxr-prg reports\n%s\nand reads\n%s", got, want)
		}
	}
}
