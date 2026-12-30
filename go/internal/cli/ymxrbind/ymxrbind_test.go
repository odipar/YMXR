package ymxrbind

import (
	"bytes"
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// said returns the lines that bound_ reports for the tune file, from the
// header on.
func said(t *testing.T, tune []byte) string {
	t.Helper()
	bound, err := sndh.Bound(tune)
	if err != nil {
		t.Fatal(err)
	}
	var out bytes.Buffer
	bound_(report.To(true, &out), tune, bound)
	return out.String()
}

func TestTheImageOfFourTimersIsItsBytesToTheEnd(t *testing.T) {
	tune, err := os.ReadFile("../../../../doc/conformance/tunes/four-timers.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	want := strings.Join([]string{
		"bound: DTX's reader for the table in place of the table",
		"  the reader's image     at 184, 2876 bytes",
		"  the source tables      5 of 140 bytes",
		"  the state block        30360 bytes, which the host finds the workspace for",
		"  in all                 3060 bytes, 1468 over the tune file",
	}, "\n") + "\n"
	if got := said(t, tune); got != want {
		t.Fatalf("ymxr-bind reports\n%sand the image follows the sources:\n%s", got, want)
	}
}

// claims.ymxr has version 16 and becomes a bound tune of version 9, which does
// not have the offset of a transformation block.
func TestATuneOfVersion16WithoutMappingsHasNoTransformations(t *testing.T) {
	tune, err := os.ReadFile("../../../../doc/conformance/tunes/claims.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	got := said(t, tune)
	if !strings.Contains(got, "  the reader's image     at 88, 1928 bytes\n") ||
		strings.Contains(got, "the transformations") {
		t.Fatalf("ymxr-bind reports\n%sand the image is 1928 bytes, to the end", got)
	}
}

func TestTheImageOfVersion10EndsAtTheTransformationBlock(t *testing.T) {
	tune, err := built.File(built.Mapped(), "")
	if err != nil {
		t.Fatal(err)
	}
	want := strings.Join([]string{
		"bound: DTX's reader for the table in place of the table",
		"  the reader's image     at 52, 1664 bytes",
		"  the source tables      1 of 20 bytes",
		"  the transformations    at 1716, 2 of 40 bytes",
		"  the state block        700 bytes, which the host finds the workspace for",
		"  in all                 1756 bytes, 1456 over the tune file",
	}, "\n") + "\n"
	if got := said(t, tune); got != want {
		t.Fatalf("ymxr-bind reports\n%sand reads\n%s", got, want)
	}
}

// A tune of version 17 becomes a bound tune of version 12, and one of version
// 18 a bound tune of version 13. The report has its pitch block, and the bytes
// that the pitch sources need in the state block. With the cuts and the deferred
// start the four pairs need 404, 84, 276 and 276 bytes more, and the longest
// chain 192.
func TestTheReportHasThePitchBlock(t *testing.T) {
	for _, one := range []struct {
		columns ymxr.Columns
		want    []string
	}{
		{built.PitchedCut(), []string{
			"bound: DTX's reader for the table in place of the table",
			"  the reader's image     at 248, 2512 bytes",
			"  the source tables      4 of 84 bytes",
			"  the transformations    at 2760, 1 of 32 bytes",
			"  the pitch block        at 64, 98 bytes, and 4168 bytes in the state block",
			"  the state block        13824 bytes, which the host finds the workspace for",
			"  in all                 2792 bytes, 1444 over the tune file",
		}},
		{built.PitchedParts(), []string{
			"bound: DTX's reader for the table in place of the table",
			"  the reader's image     at 268, 2580 bytes",
			"  the source tables      4 of 84 bytes",
			"  the transformations    at 2848, 1 of 32 bytes",
			"  the pitch block        at 84, 98 bytes, and 5416 bytes in the state block",
			"  the state block        15668 bytes, which the host finds the workspace for",
			"  in all                 2880 bytes, 1448 over the tune file",
		}},
	} {
		tune, err := built.PitchFile(one.columns)
		if err != nil {
			t.Fatal(err)
		}
		want := strings.Join(one.want, "\n") + "\n"
		if got := said(t, tune); got != want {
			t.Errorf("ymxr-bind reports\n%sand not\n%s", got, want)
		}
	}
}
