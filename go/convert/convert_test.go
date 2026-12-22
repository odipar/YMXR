package convert

import (
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/report"
)

// A unit other than 1, 2 or 4 must be an error before rows are added for it.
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
}
