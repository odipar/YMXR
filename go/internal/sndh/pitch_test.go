package sndh_test

// These tests play Pitched of the package built, a tune of version 17 with
// pitch sources on three timers, and PitchedCut, which also has mappings and
// cuts. PitchTest in the Java tree does the same.

import (
	"fmt"
	"reflect"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func pitchFile(t *testing.T, columns ymxr.Columns) []byte {
	t.Helper()
	file, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	return file
}

func pitchTune(t *testing.T, columns ymxr.Columns) ymxr.File {
	t.Helper()
	tune, err := ymxr.Read(pitchFile(t, columns))
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// TestTheWritesOfACallForAPitchSource has every write that the calls of the
// first pass make. The timer of effect 0 has a period of 6,400 cycles, that of
// effect 1 one of 12,000 and that of effect 2 one of 9,000, and a frame has
// 49,152. The place of a source in a frame follows from these.
func TestTheWritesOfACallForAPitchSource(t *testing.T) {
	tune := pitchTune(t, built.Pitched())
	tones, buzzer := tune.Pitch.Scales[0].Periods(), tune.Pitch.Scales[1].Periods()
	var want []sndh.PitchWrite
	for _, one := range []struct {
		frame, effect, fine, period int
	}{
		{0, 0, 0, tones[44-12]},   // the last row of source 1, level 0
		{0, 1, 11, buzzer[100]},   // the last row of source 3, level 1
		{0, 2, 4, tones[340-24]},  // the last row of source 1
		{2, 0, 0, tones[100-4]},   // after 15 ticks: row 6, level 1
		{2, 1, 11, buzzer[140]},   // after 8 ticks: row 3
		{3, 0, 0, tones[240+6]},   // after 23 ticks: row 2 of source 2, level 1
		{4, 0, 0, tones[160-24]},  // the starts of the repeat row
		{4, 1, 11, buzzer[100]},   //
		{4, 2, 4, tones[300-12]},  //
		{5, 1, 11, buzzer[100]},   // the last row, at the note of row 4
		{7, 0, 0, tones[250-4]},   // after 23 ticks: row 6
		{8, 2, 4, tones[400-8]},   // 10 ticks before the stop: row 1, level 1
		{9, 1, 11, buzzer[140]},   // the change, after 16 ticks: row 3
		{9, 1, 11, buzzer[140]},   // and the reset
		{10, 0, 0, tones[256+4]},  // after 46 ticks: row 5, level 2
		{11, 0, 0, tones[300+12]}, // after 53 ticks: row 4, level 3
		{11, 1, 11, buzzer[60]},   // after 8 ticks: row 3
	} {
		for _, write := range [][2]int{{one.fine, 255}, {one.fine + 1, one.period >> 8},
			{one.fine, one.period & 0xFF}} {
			want = append(want, sndh.PitchWrite{Frame: one.frame, Effect: one.effect,
				Register: write[0], Value: write[1]})
		}
	}
	writes, ok := sndh.PitchWrites(tune, sndh.LengthOf(50), 12)
	if !ok {
		t.Fatal("the model does not read the tune")
	}
	got := slices.DeleteFunc(writes, func(one sndh.PitchWrite) bool { return one.Time > 0 })
	if !reflect.DeepEqual(got, want) {
		t.Errorf("the calls write\n%v, not\n%v", got, want)
	}
}

// The ticks with a write in frame 10 of effect 0, and in frame 11 of effect 1
// (SPEC.md 5.1.4). Effect 0 plays rows 6 to 4 of source 1. In rows 0 and 4 the
// level is that of the row before. In row 7 it is lower, so the coarse half
// comes first, and in row 1 it is higher, so it comes last. Effect 1 plays rows
// 0 to 3 of source 3.
func TestTheWritesOfTheTicksOfAPitchSource(t *testing.T) {
	for effect, want := range []string{
		"0: R0 255 R1 1 R0 239, 5888: R0 249, 12288: R1 2 R0 5, 25088: R0 249 R1 1," +
			" 31488: R0 239, 37888: R0 228",
		"0: R11 255 R12 1 R11 178, 3936: R12 2 R11 26 R13 8, 15936: R12 1 R11 178 R13 10," +
			" 27936: R11 93 R13 12, 39936: R11 178 R13 14",
	} {
		if got := writesOf(t, built.Pitched(), effect, 10+effect); got != want {
			t.Errorf("effect %d writes\n%s, not\n%s", effect, got, want)
		}
	}
}

// writesOf returns the writes of an effect in a frame. Those of one tick or of
// the call are after their time.
func writesOf(t *testing.T, columns ymxr.Columns, effect, frame int) string {
	t.Helper()
	writes, ok := sndh.PitchWrites(pitchTune(t, columns), sndh.LengthOf(50), frame+1)
	if !ok {
		t.Fatal("the model does not read the tune")
	}
	var out []string
	last := -1.0
	for _, one := range writes {
		if one.Effect != effect || one.Frame != frame {
			continue
		}
		if one.Time != last {
			out = append(out, fmt.Sprintf("%.0f:", one.Time))
		}
		last = one.Time
		out[len(out)-1] += fmt.Sprintf(" R%d %d", one.Register, one.Value)
	}
	return strings.Join(out, ", ")
}

// The writes of a source of version 18 (SPEC.md 1.11, 4.3.2, 4.8). Effect 0
// plays rows 2 to 5 of source 1 in frame 0, with levels 2, 3, 3 and 2. In frame
// 2 these become rows 4 to 7. The first tick after a change to other rows and
// the first one after a switch write the complete period. In frame 3 the source
// goes on at its note up to the switch, which is in the tick of row 7.
func TestTheWritesOfACutOfAPitchSource(t *testing.T) {
	const control = ymxr.Effect + 2
	from2 := "10496: R1 3 R0 3, 16896: R0 20, 23296: R0 226 R1 2, 29696: R0 243," +
		" 36096: R1 3 R0 3, 42496: R0 20, 48896: R0 226 R1 2"
	for _, one := range []struct {
		name          string
		change        func(c [][]byte)
		effect, frame int
		want          string
	}{
		{"a start", nil, 0, 0,
			"0: R0 255 R1 3 R0 110, 12800: R0 91, 25600: R0 110, 38400: R0 91"},
		{"other rows", nil, 0, 2, "4096: R0 255 R1 2 R0 243, " + from2},
		{"the same rows", func(c [][]byte) { c[ymxr.CutColumn][2] = 0x82 }, 0, 2,
			"0: R0 255 R1 2 R0 226, 4096: R0 243, 16896: R0 226, 29696: R0 243, 42496: R0 226"},
		{"other rows and a reset of the place", func(c [][]byte) {
			c[control][2] = 0x80 | ymxr.PlaceReset | 5
		}, 0, 2, "0: R0 255 R1 3 R0 20, 4096: R0 226 R1 2, 10496: R0 243, 16896: R1 3 R0 3," +
			" 23296: R0 20, 29696: R0 226 R1 2, 36096: R0 243, 42496: R1 3 R0 3, 48896: R0 20"},
		{"rows of one level", func(c [][]byte) { c[ymxr.CutColumn][2] = 0x84 }, 0, 2,
			"4096: R0 255 R1 2 R0 226"},
		{"a switch", nil, 0, 3, "6144: R0 243, 12544: R1 3 R0 3, 18944: R0 20," +
			" 25344: R0 255 R1 2 R0 19, 38144: R0 2"},
		// the timer has a period of more than a frame from row 2 on
		{"other rows, and a start before the next tick", func(c [][]byte) {
			c[control][2], c[control+1][2] = 0x80|ymxr.TimerReset|0x10|7, 0
			c[control][3], c[control+1][3] = 0x80|ymxr.PlaceReset|7, 0
		}, 0, 3, "0: R0 255 R1 2 R0 2, 2048: R0 19"},
		{"other rows of the buzzer and a reset of the place", nil, 1, 9,
			"0: R11 255 R12 0 R11 226, 6240: R12 1 R11 25 R13 10, 18240: R12 0 R11 226 R13 12," +
				" 30240: R12 1 R11 25 R13 10, 42240: R12 0 R11 226 R13 12"},
	} {
		columns := built.PitchedParts()
		columns.Cuts = append(columns.Cuts, ymxr.Cut{First: 3, Last: 4})
		if one.change != nil {
			one.change(columns.Column)
		}
		if got := writesOf(t, columns, one.effect, one.frame); got != one.want {
			t.Errorf("%s: effect %d writes\n%s, not\n%s", one.name, one.effect, got, one.want)
		}
	}
}

// A tune can have a deferred start on a pitch source and no cut columns. Effect
// 0 then writes as in the tune with cut columns in which it plays every row.
func TestADeferredStartOfAPitchSourceWithoutCutColumns(t *testing.T) {
	with, without := built.PitchedParts(), built.Pitched()
	clear(with.Column[ymxr.CutColumn])
	without.Column[ymxr.Effect+2][3] = 0x80 | ymxr.Deferred | 5
	without.Column[ymxr.Effect+3][3] = 100
	without.Effects |= ymxr.Defers | ymxr.PitchCuts
	without.Pitch = with.Pitch
	for frame := range without.Column[0] {
		got, want := writesOf(t, without, 0, frame), writesOf(t, with, 0, frame)
		if got != want || got == "" {
			t.Errorf("frame %d has the writes\n%s, not\n%s", frame, got, want)
		}
	}
}

// After a tick with a write, the registers have the period of its row, and no
// write leaves a tone period below both the old one and the new one. The run
// has the loop many times, where the sources begin at other places.
func TestThePeriodOfAPitchSourceIsRightAfterEachTick(t *testing.T) {
	tune := pitchTune(t, built.Pitched())
	writes, _ := sndh.PitchWrites(tune, sndh.LengthOf(50), 400)
	known := [2]map[int]bool{{}, {}}
	for i, scale := range tune.Pitch.Scales {
		for _, period := range scale.Periods() {
			known[i][period] = true
		}
	}
	var chip [16]int
	ticks := 0
	for i := 0; i < len(writes); {
		first := writes[i]
		fine := first.Register &^ 1
		if first.Register >= 11 {
			fine = 11
		}
		period := func() int { return chip[fine+1]<<8 | chip[fine] }
		before, least := period(), 1<<16
		n := i
		for ; n < len(writes) && writes[n].Effect == first.Effect &&
			writes[n].Frame == first.Frame && writes[n].Time == first.Time &&
			(n == i || first.Time > 0 || n < i+3); n++ {
			chip[writes[n].Register] = writes[n].Value
			least = min(least, period())
		}
		scale := 0
		if fine == 11 {
			scale = 1
		}
		if !known[scale][period()] {
			t.Fatalf("frame %d: effect %d leaves the period %d", first.Frame, first.Effect,
				period())
		}
		if fine < 11 && least < min(before, period()) {
			t.Fatalf("frame %d: effect %d goes from %d to %d through %d", first.Frame,
				first.Effect, before, period(), least)
		}
		if first.Time > 0 {
			ticks++
		}
		i = n
	}
	if ticks < 4000 {
		t.Errorf("only %d ticks have a write", ticks)
	}
}

// In version 17 a pitch source uses neither the mapping nor the cut of its
// effect. They are kept for the next source on another target (SPEC.md 1.10.1,
// 1.11.1).
func TestAPitchSourceUsesNoCut(t *testing.T) {
	for _, row := range []int{0, 1} {
		columns := built.PitchedCut()
		columns.Column[ymxr.CutColumn][row] = 0x81 // rows 1 and 2, for effect 0
		columns.Column[ymxr.MappingColumn][row] = 0x81
		with, _ := sndh.PitchWrites(pitchTune(t, columns), sndh.LengthOf(50), 30)
		without, _ := sndh.PitchWrites(pitchTune(t, built.PitchedCut()), sndh.LengthOf(50), 30)
		if !reflect.DeepEqual(with, without) {
			t.Errorf("a mapping and a cut in row %d change the writes", row)
		}
	}
}

// In a tone source with one level, only row 0 has writes, of the two halves. The
// first tick is after 676 cycles, 4 for each count of the timer. If the source
// plays a part of its rows, no tick has writes.
func TestATickOfAToneSourceWithOneLevel(t *testing.T) {
	rows := []byte{1, 1, 0x81}
	writes, _ := sndh.PitchWrites(pitchLoad(t, 31, 169, rows), sndh.LengthOf(50), 1)
	want := []sndh.PitchWrite{{Register: 0, Value: 255}, {Register: 1, Value: 500 >> 8},
		{Register: 0, Value: 500 & 0xFF}}
	part := pitchLoadOn(t, 0, 31, 169, rows, &ymxr.Cut{First: 0, Last: 1})
	if got, _ := sndh.PitchWrites(part, sndh.LengthOf(50), 1); !reflect.DeepEqual(got, want) {
		t.Errorf("the writes of a part are\n%v, not\n%v", got, want)
	}
	for n := range 3 {
		at := float64(676 * (3*n + 1))
		want = append(want, sndh.PitchWrite{Time: at, Register: 1, Value: 500 >> 8},
			sndh.PitchWrite{Time: at, Register: 0, Value: 500 & 0xFF})
	}
	if !reflect.DeepEqual(writes[:9], want) {
		t.Errorf("the writes are\n%v, not\n%v", writes[:9], want)
	}
}

// A row that sets the note of an effect without a running pitch source only
// keeps it, and so does a row that stops the source. A pitch target without its
// pair in the block, a detune that is not in the list, and an entry outside the
// scale leave the registers as they are.
func TestAPitchSourceWithoutAPeriodLeavesTheRegisters(t *testing.T) {
	for name, change := range map[string]func(ymxr.Columns){
		"a note in row 7, after the stop in row 6": func(c ymxr.Columns) {
			c.Column[ymxr.C+4+2][7], c.Column[ymxr.C+8+2][7] = 0x80|0x40|1, 60
		},
		"a note in row 6, with the stop": func(c ymxr.Columns) {
			c.Column[ymxr.C+4+2][6], c.Column[ymxr.C+8+2][6] = 0x80|0x40|1, 60
		},
		"a reset of the place in row 7": func(c ymxr.Columns) {
			c.Column[ymxr.Effect+4*2+2][7] = 0x80 | ymxr.PlaceReset
		},
	} {
		columns := built.Pitched()
		change(columns)
		writes, _ := sndh.PitchWrites(pitchTune(t, columns), sndh.LengthOf(50), 8)
		for _, one := range writes {
			if one.Effect == 2 && one.Frame >= 6 {
				t.Errorf("%s: frame %d has the write %v", name, one.Frame, one)
			}
		}
	}
	for name, change := range map[string]func(ymxr.Columns){
		"source 3 on pitchToneA":    func(c ymxr.Columns) { c.Column[ymxr.Effect+1][0] = 0x83 },
		"detune 2 of a list of two": func(c ymxr.Columns) { c.Column[ymxr.C][0] = 2 },
		"an entry above the scale":  func(c ymxr.Columns) { c.Column[ymxr.C+4][0] = 0xFF },
		"an entry below 0":          func(c ymxr.Columns) { c.Column[ymxr.C+8][0] = 3 },
	} {
		columns := built.Pitched()
		change(columns)
		writes, _ := sndh.PitchWrites(pitchTune(t, columns), sndh.LengthOf(50), 1)
		for _, one := range writes {
			if one.Effect == 0 && (name != "an entry below 0" || one.Time == 0) {
				t.Errorf("%s: frame 0 has the write %v", name, one)
			}
		}
	}
}

// A tick of a pitch source needs LoadPitch cycles, and LoadPitchWrite for each
// register that it writes. The timer starts again in each fourth frame, so a
// frame of a PAL VBL has 944 of these ticks, and one of LengthOf 945. The bar is
// 1 plus the cycles divided by 1,024.
func TestTheLoadOfAPitchSource(t *testing.T) {
	for _, one := range []struct {
		target, writes int
		rows           []byte
	}{
		{31, 2, []byte{0, 0x81}},    // the two halves
		{31, 1, []byte{1, 0x82}},    // the fine half
		{31, 1, []byte{1, 0x81}},    // one level, with the two halves in row 0
		{34, 1, []byte{0x18, 0x98}}, // the shape
		{34, 2, []byte{0x18, 0xA8}}, // the fine half and the shape
		{34, 3, []byte{0x08, 0x98}}, // the three registers
	} {
		tune := pitchLoad(t, one.target, 13, one.rows)
		want := byte(1 + 944*(sndh.LoadPitch[0]+one.writes*sndh.LoadPitchWrite)>>10)
		if bar := sndh.LoadBar(tune); bar[0] != want {
			t.Errorf("target %d, %d writes: the bar is %d, not %d", one.target, one.writes,
				bar[0], want)
		}
	}
	frames := "frames 0, 1, 2, 3, 4 and 2995 more"
	for _, one := range []struct{ count, flags, percent int }{
		{13, pcrelFlag, 99},                           // 945 ticks of 168 cycles
		{11, pcrelFlag | leanFlag, 103},               // 1,117 ticks of 148
		{13, pcrelFlag | monitorFlag, 139},            // 945 ticks of 236
		{13, pcrelFlag | leanFlag | monitorFlag, 127}, // 945 ticks of 216
	} {
		tune := pitchLoad(t, 31, one.count, []byte{0, 0x81})
		if got, want := loadWarning(tune, one.flags), loadSaid(one.percent, frames); got != want {
			t.Errorf("a count of %d, flags %d: %q, want %q", one.count, one.flags, got, want)
		}
	}
	// On Timer B, below Timer A, 945 ticks of 252 cycles.
	tune := pitchLoadOn(t, 2, 31, 13, []byte{0, 0x81}, nil)
	if got, want := loadWarning(tune, pcrelFlag|monitorFlag), loadSaid(148, frames); got != want {
		t.Errorf("on Timer B: %q, want %q", got, want)
	}
}

// pitchLoad returns a tune of four rows with a pitch source of these rows on
// Timer A, with a prescaler of 4. Its three levels have the periods 1,000, 500
// and 495.
func pitchLoad(t *testing.T, target, count int, rows []byte) ymxr.File {
	t.Helper()
	return pitchLoadOn(t, 0, target, count, rows, nil)
}

// pitchLoadOn does the same on another effect, and with a cut of the source if
// it is not nil. Timer A is a timer of the tune on every effect. On another one
// it does not run.
func pitchLoadOn(t *testing.T, effect, target, count int, rows []byte,
	cut *ymxr.Cut) ymxr.File {
	t.Helper()
	pitch := ymxr.C
	columns := ymxr.Columns{Effects: 1 | 1<<effect | ymxr.Pitches}
	if cut != nil {
		pitch = ymxr.All
		columns.Effects |= ymxr.Maps | ymxr.Cuts | ymxr.PitchCuts
		columns.Transformations, columns.Cuts = [][]byte{built.Fade()}, []ymxr.Cut{*cut}
	}
	c := make([][]byte, pitch+ymxr.PitchColumns)
	for i := range c {
		c[i] = make([]byte, 4)
	}
	if cut != nil {
		c[ymxr.CutColumn+effect][0] = 0x81
	}
	c[ymxr.Effect+4*effect][0] = byte(0x80 | target)
	c[ymxr.Effect+4*effect+1][0] = 0x81
	c[ymxr.Effect+4*effect+2][0] = 0x80 | ymxr.TimerReset | ymxr.PlaceReset | 1
	c[ymxr.Effect+4*effect+3][0] = byte(count)
	c[pitch+4+effect][0] = ymxr.NoteSet | ymxr.NoteCoarse
	columns.Column = c
	scale := ymxr.Scale{Period: 1000 << 16, Entries: 300, Octave: 256}
	columns.Pitch = ymxr.Pitch{Scales: [2]ymxr.Scale{scale, scale},
		Pairs: []ymxr.PitchPair{{Effect: effect, Source: 1, Target: target, Levels: 3,
			Cuts: cut != nil}},
		Lists:   [][]int{{0}},
		Detunes: [][]int{{0, 256, 260}}}
	out, err := ymxr.Pack(columns, ymxr.Passed([]ymxr.Source{ymxr.SourceOf(ymxr.SID, 0, rows,
		0)}), 50, 1, 256, ymxr.Plain(), report.Quiet(), "load")
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(out.File)
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// pitchCore returns the core with the lookup and deferred starts for bound
// tunes to version 13.
func pitchCore(t *testing.T) []byte {
	t.Helper()
	core, err := binaries.Read(binaries.Named(false, false, true, true, true, false, false))
	if err != nil {
		t.Fatal(err)
	}
	ymxr.PutWord(core, 18, ymxr.BoundPitchCut)
	return core
}

// sameTune compares a bound tune with the tune file that it is for: the
// effects, the table, the sources, the cuts and the pitch block.
func sameTune(t *testing.T, bound, tune ymxr.File) {
	t.Helper()
	// a tune file with a pitch block has a claim list, which is empty here
	if bound.Version != sndh.BoundVersion(tune) || bound.Effects != tune.Effects&^ymxr.ClaimList ||
		bound.FrameRate != tune.FrameRate {
		t.Errorf("version %d, effects %#x at %d Hz", bound.Version, bound.Effects,
			bound.FrameRate)
	}
	if !reflect.DeepEqual(bound.Pitch, tune.Pitch) || !reflect.DeepEqual(bound.Cuts, tune.Cuts) ||
		!reflect.DeepEqual(bound.Counted, tune.Counted) {
		t.Errorf("the pitch block is %v, the cuts are %v", bound.Pitch, bound.Cuts)
	}
	if !reflect.DeepEqual(ymxr.TableColumns(bound.Table), ymxr.TableColumns(tune.Table)) {
		t.Error("the table is another one")
	}
	for i := range tune.Sources {
		if !reflect.DeepEqual(bound.Sources[i].Column(0), tune.Sources[i].Column(0)) {
			t.Errorf("source %d is another one", i+1)
		}
	}
}

// A bound tune of version 12 has its source index at 36. One of version 13 has
// it at 40, after a long that is 0. Then come the cut index if it has cuts, and
// the pitch block. Its state block also has the workspace of the pitch sources
// (BINARIES.md 1.2, 1.6).
func TestABoundTuneWithAPitchBlockReadsBack(t *testing.T) {
	for _, one := range []struct {
		columns        ymxr.Columns
		version, index int
	}{{built.Pitched(), 12, 36}, {built.PitchedCut(), 12, 36}, {built.PitchedParts(), 13, 40}} {
		tune := pitchTune(t, one.columns)
		bound, err := sndh.Bound(pitchFile(t, one.columns))
		if err != nil {
			t.Fatal(err)
		}
		if version := ymxr.GetWord(bound, 4); version != one.version ||
			sndh.BoundVersion(tune) != one.version || sndh.BoundIndex(version) != one.index {
			t.Fatalf("the bound tune is of version %d, not %d", version, one.version)
		}
		if one.version == 13 && ymxr.GetLong(bound, 36) != 0 {
			t.Errorf("the long at 36 is %d, not 0", ymxr.GetLong(bound, 36))
		}
		read, err := sndh.ReadBound(bound, 0)
		if err != nil {
			t.Fatal(err)
		}
		sameTune(t, read, tune)
		at := one.index + 4*len(tune.Sources)
		if cuts := ymxr.GetLong(bound, sndh.BoundCutsAt); len(tune.Cuts) > 0 {
			if cuts != at {
				t.Errorf("the cut index is at %d, not %d", cuts, at)
			}
			at = ymxr.Align(at + 2 + 8*len(tune.Cuts))
		} else if cuts != 0 || ymxr.GetLong(bound, sndh.BoundTransformationsAt) != 0 {
			t.Errorf("the offset of the cut index is %d in a tune without cuts", cuts)
		}
		if got := ymxr.GetLong(bound, sndh.BoundPitchAt); got != at {
			t.Errorf("the pitch block is at %d, not %d", got, at)
		}
		size := len(tune.Pitch.Bytes())
		if got := ymxr.GetWord(bound, at+sndh.PitchSizeAt); got != size {
			t.Errorf("the pitch block has a size of %d, not %d", got, size)
		}
		if first := ymxr.GetLong(bound, one.index) &^ ymxr.Counted; first != ymxr.Align(at+size) {
			t.Errorf("source 1 is at %d, not %d", first, ymxr.Align(at+size))
		}
		image := bound[ymxr.GetLong(bound, sndh.ImageAt):]
		table := ymxr.Align(ymxr.GetLong(image, sndh.FormatAt+sndh.FormatStateAt))
		if got := ymxr.GetLong(bound, at+sndh.PitchStateAt); got != table {
			t.Errorf("the state of the table is %d bytes, not %d", got, table)
		}
		state := table + tune.Pitch.Room(tune.Sources, one.version == 13)
		if got := ymxr.GetLong(bound, sndh.StateAt); got != state {
			t.Errorf("the state block is %d bytes, not %d", got, state)
		}
	}
}

// The record of a layout has the pitch block after the cut index, with its
// number of pairs and its size. The near part of a host tune is at 28
// (BINARIES.md 6.3, 6.7).
func TestTheLayoutHasThePitchBlock(t *testing.T) {
	for _, tune := range []struct {
		columns                     ymxr.Columns
		cuts, count, pitch, sources int
	}{{built.PitchedCut(), 52, 1, 64, 164}, {built.PitchedParts(), 56, 3, 84, 184}} {
		file := pitchFile(t, tune.columns)
		bound, err := sndh.Bound(file)
		if err != nil {
			t.Fatal(err)
		}
		host, err := sndh.HostTune(file, ymxr.NoFill)
		if err != nil {
			t.Fatal(err)
		}
		for at, made := range map[int][]byte{0: bound, 28: host} {
			record, err := sndh.Layout(made)
			if err != nil {
				t.Fatal(err)
			}
			cuts, pitch := at+tune.cuts, at+tune.pitch
			for _, want := range []string{
				fmt.Sprintf(",\"cuts\":%d,\"pitch\":%d}\n", cuts, pitch),
				fmt.Sprintf("{\"part\":\"cuts\",\"at\":%d,\"count\":%d,\"bytes\":%d}\n"+
					"{\"part\":\"pitch\",\"at\":%d,\"count\":4,\"bytes\":98}\n"+
					"{\"part\":\"source\",\"number\":1,\"at\":%d}\n", cuts, tune.count,
					2+8*tune.count, pitch, at+tune.sources),
			} {
				if !strings.Contains(record, want) {
					t.Errorf("the record is\n%s, without\n%s", record, want)
				}
			}
		}
	}
}

// Version 12 is above the versions of a tune without a pitch block, and version
// 13 above version 12. A set binds at the highest one of its tunes, and a multi
// file has that version too (BINARIES.md 1.2, tools.md 11.1).
func TestASetWithAPitchBlockBindsAt12(t *testing.T) {
	nine, ten := files(t)
	pitch, both := pitchFile(t, built.Pitched()), pitchFile(t, built.PitchedCut())
	parts := pitchFile(t, built.PitchedParts())
	for _, one := range []struct {
		tunes [][]byte
		want  int
	}{
		{[][]byte{pitch}, 12}, {[][]byte{both}, 12}, {[][]byte{ten, pitch, nine}, 12},
		{[][]byte{ten, nine}, 10}, {[][]byte{parts}, 13}, {[][]byte{pitch, parts, ten}, 13},
	} {
		if got := sndh.Binds(one.tunes); got != one.want {
			t.Errorf("%d tunes bind at %d, not %d", len(one.tunes), got, one.want)
		}
	}
	multi, err := ymxr.Multi([][]byte{ten, pitch}, []string{"ten", "pitch"})
	if err != nil {
		t.Fatal(err)
	}
	if version := ymxr.GetWord(multi, 4); version != 12 {
		t.Errorf("the multi file is of version %d", version)
	}
	read, err := ymxr.ReadMulti(multi)
	if err != nil || !reflect.DeepEqual(read.Tunes[1], pitch) {
		t.Errorf("tune 2 of the multi file is another one: %v", err)
	}
}

// Four subtunes with pitch sources in an SNDH file. They have the same sources,
// which are once in the file. The state block is that of the subtune that needs
// the most.
func TestAnSndhFileHasThePitchBlockOfEachSubtune(t *testing.T) {
	last := built.Pitched()
	last.Column[ymxr.C+8][1]++
	columns := []ymxr.Columns{built.Pitched(), built.PitchedCut(), built.PitchedParts(), last}
	var tunes [][]byte
	for _, one := range columns {
		tunes = append(tunes, pitchFile(t, one))
	}
	player := pitchCore(t)
	file, err := sndh.With(player, tunes, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatal(err)
	}
	core := sndh.CoreAt(file, (ymxr.GetWord(file, 2)+3)&^1)
	table := core + ymxr.GetLong(file, core+28)
	sources := map[int]bool{}
	for i := range tunes {
		at := core + ymxr.GetLong(file, table+2+4*i)
		read, err := sndh.ReadBound(file, at)
		if err != nil {
			t.Fatalf("subtune %d: %v", i+1, err)
		}
		sameTune(t, read, pitchTune(t, columns[i]))
		index := at + []int{36, 36, 40, 36}[i]
		for s := range read.Sources {
			sources[at+ymxr.GetLong(file, index+4*s)&^ymxr.Counted] = true
		}
	}
	if len(sources) != 4 {
		t.Errorf("the fourteen sources are %d tables in the file", len(sources))
	}
	if said, err := sndh.Warnings(file, nil); err != nil || len(said) > 0 {
		t.Errorf("the warnings are %q, %v", said, err)
	}
	if record, err := sndh.Layout(file); err != nil ||
		strings.Count(record, "{\"part\":\"pitch\",") != 4 {
		t.Errorf("the record is\n%s, %v", record, err)
	}
	for binds, set := range map[int][][]byte{12: tunes[:2], 13: tunes} {
		ymxr.PutWord(player, 18, binds-1)
		if _, err := sndh.With(player, set, sndh.Options{Title: "set"}); err == nil ||
			err.Error() != fmt.Sprintf("the core reads bound tunes to version %d, and this binds"+
				" at %d", binds-1, binds) {
			t.Errorf("a core for version %d: %v", binds-1, err)
		}
	}
}

// A tune with more columns has a larger state block, whose size is also in the
// image that both subtunes share. The pitch block of the other tune has the
// size for that tune, after which its pitch sources are (BINARIES.md 1.1).
func TestAPitchTuneKeepsTheSizeOfItsStateInASet(t *testing.T) {
	first, larger := pitchFile(t, built.Pitched()), pitchFile(t, built.PitchedCut())
	alone, err := sndh.Bound(first)
	if err != nil {
		t.Fatal(err)
	}
	file, err := sndh.With(pitchCore(t), [][]byte{first, larger}, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatal(err)
	}
	core := sndh.CoreAt(file, (ymxr.GetWord(file, 2)+3)&^1)
	tune := file[core+ymxr.GetLong(file, core+ymxr.GetLong(file, core+28)+2):]
	of := func(bound []byte) (table, state, image int) {
		return ymxr.GetLong(bound, ymxr.GetLong(bound, sndh.BoundPitchAt)+sndh.PitchStateAt),
			ymxr.GetLong(bound, sndh.StateAt),
			ymxr.GetLong(bound[ymxr.GetLong(bound, sndh.ImageAt):], sndh.FormatAt+sndh.FormatStateAt)
	}
	table, state, image := of(tune)
	wantTable, wantState, small := of(alone)
	if table != wantTable || state != wantState || image <= small {
		t.Errorf("the sizes are %d and %d, with %d in the image, and alone %d, %d and %d",
			table, state, image, wantTable, wantState, small)
	}
}

// The memory of a host tune is the state block of its near part, with the
// workspace of the pitch sources. With a bank, the sources leave the near part
// and the pitch block stays (BINARIES.md 7).
func TestTheMemoryOfAHostTuneHasThePitchSources(t *testing.T) {
	file, plain := pitchFile(t, built.Pitched()), built.Pitched()
	tune := pitchTune(t, plain)
	host, err := sndh.HostTune(file, ymxr.NoFill)
	if err != nil {
		t.Fatal(err)
	}
	near := host[sndh.HostHead:]
	if at := ymxr.GetLong(host, sndh.HostMemoryAt); at != ymxr.Align(ymxr.GetLong(near,
		sndh.StateAt)) || at < tune.Pitch.Room(tune.Sources, false) {
		t.Errorf("the memory is %d bytes", at)
	}
	made, err := sndh.BankOf([][]byte{file, file}, 1)
	if err != nil {
		t.Fatal(err)
	}
	bank, err := sndh.ReadBank(made.File)
	if err != nil {
		t.Fatal(err)
	}
	banked, err := sndh.HostTuneOf(file, ymxr.NoFill, bank)
	if err != nil {
		t.Fatal(err)
	}
	pitch := ymxr.GetLong(near, sndh.BoundPitchAt)
	end := pitch + ymxr.GetWord(near, pitch+sndh.PitchSizeAt)
	if got := banked[sndh.HostBankHead:]; !reflect.DeepEqual(got[pitch:end], near[pitch:end]) {
		t.Error("the pitch block is another one with a bank")
	}
	if a, b := ymxr.GetLong(host, sndh.HostNearAt), ymxr.GetLong(banked, sndh.HostNearAt); b >= a {
		t.Errorf("the near part is %d bytes with a bank, and %d without", b, a)
	}
}

// A pitch source has its handlers in the workspace. The player does not need
// the handler of a square, a lookup handler or a page for it (SPEC.md 1.10.1,
// 3.4.4).
func TestThePlayerHasNoOtherHandlerForAPitchSource(t *testing.T) {
	short := pitchLoad(t, 31, 13, []byte{0, 0x81})
	if sndh.ShortLoop(short, 1) || sndh.LoopsOf([]ymxr.File{short}) != 0 {
		t.Error("a pitch source of two rows is a short loop")
	}
	for _, loops := range []int{0, 1} {
		blocks := sndh.BlocksOf([]ymxr.File{short}, loops, false)
		for _, block := range []string{"square", "square0", "loop", "loop0", "several"} {
			if slices.Contains(blocks, block) {
				t.Errorf("with the loops %d the player has the block %s", loops, block)
			}
		}
	}
	tune := pitchTune(t, built.PitchedCut())
	for _, pair := range tune.Pitch.Pairs {
		if kind := sndh.Lookup(tune, pair.Source, pair.Target); kind != "" {
			t.Errorf("source %d on target %d has the lookup %s", pair.Source, pair.Target, kind)
		}
		if form := sndh.PageForm(tune, pair.Source, pair.Target); form >= 0 {
			t.Errorf("source %d on target %d has a page of form %d", pair.Source, pair.Target,
				form)
		}
	}
}
