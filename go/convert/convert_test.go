package convert

import (
	"bytes"
	"os"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

// A unit other than 1, 2 or 4 must be an error before rows are added for it,
// and in DTX7 also a unit of 4 (tools.md 4.9).
func TestAUnitOtherThan12And4IsAnError(t *testing.T) {
	dump, err := os.ReadFile("../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	for _, flag := range []string{"-k0", "-k3", "-k8", "-k-1"} {
		_, err := Of(dump, []string{flag, "-dtx3"}, report.Quiet())
		if err == nil || !strings.HasPrefix(err.Error(), "the unit is 1, 2 or 4, not ") {
			t.Errorf("%s reports %v", flag, err)
		}
	}
	for _, flag := range []string{"-k0", "-k3", "-k4"} {
		_, err := Of(dump, []string{flag, "-dtx7"}, report.Quiet())
		if err == nil || err.Error() != "the unit of DTX7 is 1 or 2, not "+flag[2:] {
			t.Errorf("%s -dtx7 reports %v", flag, err)
		}
	}
}

// The number of seconds in -copiesS is a decimal number (tools.md 4.3), and
// the report has it without an exponent.
func TestTheSecondsOfTheSearchAreADecimalNumber(t *testing.T) {
	dump, err := os.ReadFile("../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	for _, flag := range []string{"-copiesnan", "-copiesinf", "-copies0_1", "-copies0x1p-4"} {
		_, err := Of(dump, []string{flag, "-dtx7"}, report.Quiet())
		if err == nil || err.Error() != "not a number: "+flag {
			t.Errorf("%s reports %v", flag, err)
		}
	}
	if _, said := reported(t, "-dtx3", "-copies1e-2"); !strings.Contains(said,
		"yes, 0.01 seconds of search") {
		t.Errorf("the report of -copies1e-2:\n%s", said)
	}
}

// reported converts a dump of the tests with these flags, and returns the
// report too.
func reported(t *testing.T, flags ...string) (Converted, string) {
	t.Helper()
	return reportedOf(t, "Digidrum preempt, built", flags...)
}

// reportedOf is reported for the dump with this name.
func reportedOf(t *testing.T, name string, flags ...string) (Converted, string) {
	t.Helper()
	dump, err := os.ReadFile("../../ym/test/" + name + ".ym")
	if err != nil {
		t.Fatal(err)
	}
	var out bytes.Buffer
	made, err := Of(dump, flags, report.To(true, &out))
	if err != nil {
		t.Fatal(err)
	}
	return made, out.String()
}

// DTX7 packs at unit 1 by default, and the report has a line for each flag that
// it ignores (tools.md 4.9).
func TestTheReportListsTheFlagsThatDtx7Ignores(t *testing.T) {
	plain, said := reported(t, "-dtx7")
	if !strings.Contains(said, "-k, the unit") || !strings.Contains(said, "1, the default") ||
		strings.Contains(said, "-period") || !strings.Contains(said, "as DTX7") {
		t.Fatalf("the report of -dtx7:\n%s", said)
	}
	all, said := reported(t, "-dtx7", "-copies", "-cap9", "-period2")
	for _, line := range []string{
		"-period                ignored: a DTX7 table does not have a period multiple",
		"-cap                   ignored: the cap is DTX4's and DTX5's, and the table is DTX7",
		"-copies                ignored: DTX7 packs a live column with MAAT"} {
		if !strings.Contains(said, line) {
			t.Errorf("the report has no line %q:\n%s", line, said)
		}
	}
	if !bytes.Equal(plain.Written.File, all.Written.File) {
		t.Error("a flag that DTX7 ignores changes the file")
	}
}

// -pairs is for DTX7. The report has the line of the flag, and the heading of
// the table ends with the rings if there are two in a page (tools.md 4.5, 4.9).
func TestTheReportHasTwoRingsAPage(t *testing.T) {
	const two = ", two rings a page\n"
	line := func(value string) string { return "-pairs                 " + value + "\n" }
	for _, one := range []struct {
		flags  string
		row    string
		paired bool
	}{
		{"-dtx7 -m128", "", false},
		{"-dtx7 -m128 -pairs", "yes: two rings in a page of 256 bytes, if they are 128 bytes" +
			" or less", true},
		{"-dtx7 -m160 -pairs", "yes: two rings in a page of 256 bytes, if they are 128 bytes" +
			" or less", false},
		{"-dtx6 -pairs", "ignored: two rings in a page are DTX7's, and the table is DTX6", false},
		{"-dtx3 -pairs", "ignored: two rings in a page are DTX7's, and the table is DTX3", false},
	} {
		_, said := reported(t, strings.Fields(one.flags)...)
		if one.row == "" && strings.Contains(said, "-pairs") ||
			one.row != "" && !strings.Contains(said, line(one.row)) ||
			strings.Contains(said, two) != one.paired {
			t.Errorf("the report of %s:\n%s", one.flags, said)
		}
	}
}

// -dD is for DTX5 to DTX7. The table is the one that DTX packs with that depth,
// and its rows are the same. The report has the limit, or the reason why the
// flag is ignored (tools.md 4.9).
func TestTheDepthLimitsTheNestedCalls(t *testing.T) {
	packed := func(flags string) ([]byte, *dtx.Table, ymxr.Payload, string) {
		made, said := reportedOf(t, "Turrican - world 4-3", strings.Fields(flags)...)
		tune, err := ymxr.Read(made.Written.File)
		if err != nil {
			t.Fatal(err)
		}
		payload, err := ymxr.PayloadOf(made.Written.Table)
		if err != nil {
			t.Fatal(err)
		}
		return made.Written.Table, tune.Table, payload, said
	}
	for _, flags := range []string{"-dtx5", "-dtx6", "-dtx7", "-dtx7 -pairs"} {
		plain, rows, payload, said := packed(flags)
		if payload.Depth < 2 || !strings.Contains(said, ", at most 6 calls open at once\n") {
			t.Fatalf("%s has a depth of %d:\n%s", flags, payload.Depth, said)
		}
		for _, one := range []struct {
			flag  string
			depth int
			limit string
		}{{"-d1", 1, "1 call"}, {"-d6", 6, "6 calls"}, {"-d12", 12, "12 calls"}} {
			table, read, payload, said := packed(flags + " " + one.flag)
			if payload.Depth > one.depth ||
				!strings.Contains(said, ", at most "+one.limit+" open at once\n") {
				t.Errorf("%s %s has a depth of %d:\n%s", flags, one.flag, payload.Depth, said)
			}
			if same := bytes.Equal(table, plain); one.depth == 6 && !same ||
				one.depth == 1 && same {
				t.Errorf("%s %s: the same table as without the flag: %v", flags, one.flag, same)
			}
			for c := 0; c < rows.Columns(); c++ {
				if !bytes.Equal(rows.Column(c), read.Column(c)) {
					t.Fatalf("%s %s: column %d unpacks to other rows", flags, one.flag, c)
				}
			}
			var want []byte
			var err error
			switch payload.Variant {
			case dtx.DTX5:
				want, err = dtx.WriteDtx5Period(rows, payload.Unit, payload.Ring, 0, one.depth,
					payload.Multiple)
			case dtx.DTX6:
				want, err = dtx.WriteDtx6Period(rows, payload.Unit, one.depth, payload.Multiple)
			default:
				options := dtx.DefaultDtx7()
				options.Refill, options.Depth = ymxr.Refill, one.depth
				options.Pairs = strings.Contains(flags, ymxr.PairsFlag)
				want, err = dtx.WriteDtx7(rows, options)
			}
			if err != nil {
				t.Fatal(err)
			}
			if !bytes.Equal(table, want) {
				t.Errorf("%s %s is not the table of DTX with this depth", flags, one.flag)
			}
		}
	}
	for flags, variant := range map[string]string{"-dtx3": "3", "-dtx4": "4"} {
		plain, _, _, without := packed(flags)
		table, _, _, said := packed(flags + " -d1")
		line := "-d                     ignored: nested calls are those of DTX5 to DTX7, and the" +
			" table is DTX" + variant + "\n"
		if !strings.Contains(said, line) || strings.Contains(without, "nested") ||
			!bytes.Equal(table, plain) {
			t.Errorf("%s -d1 is not ignored:\n%s", flags, said)
		}
	}
}
