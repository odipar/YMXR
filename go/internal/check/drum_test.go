package check

import (
	"slices"
	"testing"

	"github.com/odipar/ymxs/go/ym"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/internal/convert"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// drumDump returns a YM6 dump of 40 frames, with a digidrum of 20 frames on
// voice A from frame at.
func drumDump(at int) []byte {
	dump := []byte("YM6!LeOnArD!\x00\x00\x00\x28\x00\x00\x00\x05\x00\x01" +
		"\x00\x1e\x84\x80\x00\x32\x00\x00\x00\x02\x00\x00\x00\x00\x01\x2c")
	for i := range 300 {
		dump = append(dump, byte(i%15))
	}
	dump = append(dump, 0, 0, 0)
	for r := range 16 {
		for f := range 40 {
			value := map[int]byte{7: 0x39, 8: 9, 13: 255}[r]
			if f == at {
				value = map[int]byte{1: 0x50, 6: 0x60, 7: 0x39, 13: 255, 14: 200}[r]
			}
			dump = append(dump, value)
		}
	}
	return append(dump, "End!"...)
}

// The check of a dump with a digidrum against a conversion in which the drum
// is played wrongly (SPEC.md 6.4). The tune repeats to row 2. The cases are
// those of the Java ConversionTest.
func TestADrumPlaysFromItsFirstRowToItsEnd(t *testing.T) {
	stop := map[ymxs.Timer]ymxs.Operation{ymxs.TimerA: ymxs.Stop{}}
	for _, one := range []struct {
		named  string
		at     int
		change func(rows []ymxs.Row)
		want   []string
	}{
		{"as converted", 4, func([]ymxs.Row) {}, nil},
		{"stopped after one frame of 20", 4, func(rows []ymxs.Row) {
			rows[5] = ymxs.Row{Registers: rows[24].Registers, Operations: stop}
			rows[24].Operations = nil
		}, []string{"5: effect 0 runs no source, and its drum has not ended",
			"5: effect 0 runs no source, and its drum has not ended"}},
		{"started without placeReset", 4, func(rows []ymxs.Row) {
			start := rows[4].Operations[ymxs.TimerA].(ymxs.Start)
			start.Change.PlaceReset = false
			rows[4].Operations = map[ymxs.Timer]ymxs.Operation{ymxs.TimerA: start}
		}, []string{"4: the drum is not started", "4: the drum is not started"}},
		{"at another rate from row 10", 4, func(rows []ymxs.Row) {
			rows[10].Operations = map[ymxs.Timer]ymxs.Operation{
				ymxs.TimerA: ymxs.Retune(ymxs.By4, 7, false, false)}
		}, []string{"10: effect 0 changes a drum that has not ended",
			"10: effect 0 changes a drum that has not ended"}},
		{"started again at row 10", 4, func(rows []ymxs.Row) {
			rows[10].Operations = rows[4].Operations
		}, []string{"10: effect 0 changes a drum that has not ended",
			"10: effect 0 changes a drum that has not ended"}},
		{"cut at the repeat row", 30, func([]ymxs.Row) {}, nil},
		{"runs on past the repeat row", 30, func(rows []ymxs.Row) {
			volume := map[ymxs.Register]int{ymxs.R8: rows[2].Registers[ymxs.R8]}
			delete(rows[2].Registers, ymxs.R8)
			rows[2].Operations = nil
			rows[4] = ymxs.Row{Registers: volume, Operations: stop}
		}, []string{"2: effect 0 runs source 1 where the dump flags no effect",
			"3: effect 0 runs source 1 where the dump flags no effect"}},
	} {
		wrong := changed(t, drumDump(one.at), one.change)
		if !slices.Equal(wrong, one.want) {
			t.Errorf("%s: %q, not %q", one.named, wrong, one.want)
		}
	}
}

// changed returns what the check of a dump reports for its conversion, if
// change edits the rows between the import and the encoding. The tune repeats
// to row 2.
func changed(t *testing.T, dump []byte, change func(rows []ymxs.Row)) []string {
	song, err := ym.Read(dump)
	if err != nil {
		t.Fatal(err)
	}
	reading, err := ym.AtRow(song, "test", 2, true)
	if err != nil {
		t.Fatal(err)
	}
	change(reading.Tune.Table.Rows)
	padded, frames := ymxr.PadToUnit(reading.Tune, 1, report.Quiet())
	made, err := schema.Padded(padded, frames)
	if err != nil {
		t.Fatal(err)
	}
	variant, err := ymxr.VariantOf(nil)
	if err != nil {
		t.Fatal(err)
	}
	written, err := ymxr.WritePeriod(made.Columns, made.Sources, song.PlayerHz, 1, 1,
		ymxr.Choose, ymxr.PackersOf(variant, false, 0), report.Quiet(), "")
	if err != nil {
		t.Fatal(err)
	}
	wrong, err := converted(dump, convert.Converted{Written: written,
		Sources: made.Sources, Frames: frames})
	if err != nil {
		t.Fatal(err)
	}
	return wrong
}
