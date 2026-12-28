package convert

import (
	"bytes"
	"os"
	"slices"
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
	var busy []int
	packed := func(flags string) ([]byte, *dtx.Table, ymxr.Payload, string) {
		made, said := reportedOf(t, "Turrican - world 4-3", strings.Fields(flags)...)
		tune, err := ymxr.Read(made.Written.File)
		if err != nil {
			t.Fatal(err)
		}
		busy = busyOf(tune)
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
				options.Extra, options.Busy = ymxr.Extra, busy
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

// busyOf returns the cycles of the player beside each advance: those of the
// row before it, and for the advance to the repeat row those of the last row if
// they are more.
func busyOf(tune ymxr.File) []int {
	var sources []ymxr.Source
	for n, source := range tune.Sources {
		sources = append(sources, ymxr.Source{Columns: ymxr.TableColumns(source),
			Repeat: source.Repeat(), Counted: tune.Counted[n]})
	}
	cycles := ymxr.RowCycles(ymxr.TableColumns(tune.Table), tune.Effects, sources, tune.Pitch)
	busy := append([]int{0}, cycles[:len(cycles)-1]...)
	if repeat := tune.Table.Repeat(); repeat < len(busy) {
		busy[repeat] = max(busy[repeat], cycles[len(cycles)-1])
	}
	return busy
}

// Slot 0 has its refills in the calls for rows 0, 32 and so on. In this tune
// effects start in some of these rows, and column 0 has the longest refills.
// The packer therefore selects another slot for it, also with -extra0. The file
// then has the bytes of the table in the order of the columns (tools.md 4.9).
func TestAColumnWithLongRefillsHasAnotherSlotThanTheLongRows(t *testing.T) {
	made, _ := reported(t, "-extra0")
	tune, err := ymxr.Read(made.Written.File)
	if err != nil {
		t.Fatal(err)
	}
	options := dtx.DefaultDtx7()
	options.Refill = ymxr.Refill
	plain, err := dtx.WriteDtx7(tune.Table, options)
	if err != nil {
		t.Fatal(err)
	}
	slots := func(table []byte) dtx.Payload7 {
		header, err := dtx.ReadHeader(table)
		if err != nil {
			t.Fatal(err)
		}
		payload, err := dtx.ReadPayload7(table, header)
		if err != nil {
			t.Fatal(err)
		}
		return payload
	}
	table := slots(made.Written.Table)
	if slots(plain).Map[0] != 0 || table.Map[0] == 0 {
		t.Errorf("column 0 has slot %d in the order of the columns, and slot %d in this tune",
			slots(plain).Map[0], table.Map[0])
	}
	if len(made.Written.Table) != len(plain) {
		t.Errorf("a table of %d bytes, and of %d in the order of the columns",
			len(made.Written.Table), len(plain))
	}
	// the size of each column in the report is that of its stream
	payload, err := ymxr.PayloadOf(made.Written.Table)
	if err != nil {
		t.Fatal(err)
	}
	streams := 0
	for c, size := range payload.Bytes {
		if payload.IsLive(c) {
			streams += size
		}
	}
	if want := len(table.Rows.Bytes()) - slices.Min(table.Rows.Starts); streams != want {
		t.Errorf("streams of %d bytes, and the file has %d", streams, want)
	}
}

// -extraN is for DTX7 (tools.md 4.9). A table has at most N thousandths more
// bytes than with -extra0. The report has a line if the flag is passed.
func TestTheExtraBytesAreForDtx7(t *testing.T) {
	const ignored = "ignored: a shorter longest play call is DTX7's, and the table is DTX"
	for _, one := range []struct{ flags, row string }{
		{"-dtx7", ""},
		{"-extra1", "at most 1 thousandth more bytes, for a shorter longest play call"},
		{"-dtx7 -extra25", "at most 25 thousandths more bytes, for a shorter longest play call"},
		{"-dtx6 -extra25", ignored + "6"},
		{"-dtx3 -extra0", ignored + "3"},
	} {
		_, said := reported(t, strings.Fields(one.flags)...)
		if one.row == "" && strings.Contains(said, ymxr.ExtraFlag) ||
			!strings.Contains(said, one.row+"\n") {
			t.Errorf("the report of %s:\n%s", one.flags, said)
		}
	}
	least, _ := reportedOf(t, "Synergy Credits", "-extra0")
	plain, _ := reportedOf(t, "Synergy Credits")
	named, _ := reportedOf(t, "Synergy Credits", "-extra10")
	few, more := len(least.Written.Table), len(plain.Written.Table)
	if more <= few || more > few+few/100 || !bytes.Equal(plain.Written.Table, named.Written.Table) {
		t.Errorf("a table of %d bytes, and of %d with -extra0", more, few)
	}
}
