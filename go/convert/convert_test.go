package convert

import (
	"bytes"
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/report"
)

// A unit other than 1, 2 or 4 must be an error before rows are added for it,
// and in DTX7 also a unit of 4 (tools.md 4.9).
func TestAUnitOtherThan12And4IsAnError(t *testing.T) {
	dump, err := os.ReadFile("../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	for _, flag := range []string{"-k0", "-k3", "-k8", "-k-1"} {
		_, err := Of(dump, []string{flag}, report.Quiet())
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

// DTX7 packs at unit 1 by default, and the report has a line for each flag that
// it ignores (tools.md 4.9).
func TestTheReportListsTheFlagsThatDtx7Ignores(t *testing.T) {
	dump, err := os.ReadFile("../../ym/test/Digidrum preempt, built.ym")
	if err != nil {
		t.Fatal(err)
	}
	of := func(flags ...string) (Converted, string) {
		t.Helper()
		var out bytes.Buffer
		made, err := Of(dump, flags, report.To(true, &out))
		if err != nil {
			t.Fatal(err)
		}
		return made, out.String()
	}
	plain, said := of("-dtx7")
	if !strings.Contains(said, "-k, the unit") || !strings.Contains(said, "1, the default") ||
		strings.Contains(said, "-period") || !strings.Contains(said, "as DTX7") {
		t.Fatalf("the report of -dtx7:\n%s", said)
	}
	all, said := of("-dtx7", "-copies", "-cap9", "-period2")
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
