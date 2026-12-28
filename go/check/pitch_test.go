package check

import (
	"slices"
	"testing"

	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

// pitchTune is a tune with a pitch block. columns has the columns, and also
// the block.
type pitchTune struct {
	columns ymxr.Columns
	sources []ymxr.Source
	claims  ymxr.Claims
}

// note sets the pitch columns of an effect. high has the set bit and the
// coarse bit, or is 0 to clear the three columns.
func (p *pitchTune) note(row, effect int, high byte, note, detune int) {
	at := ymxr.PitchColumnOf(p.columns.Effects) + effect
	p.columns.Column[at][row] = byte(detune)
	p.columns.Column[at+4][row] = high | byte(note>>8)
	p.columns.Column[at+8][row] = byte(note)
}

// effect sets the target, the source, the control and the count of an effect.
func (p *pitchTune) effect(row, effect int, values ...byte) {
	for c, value := range values {
		p.columns.Column[ymxr.Effect+4*effect+c][row] = value
	}
}

// Each condition of rule 7 has its lines (SPEC.md 6.2, 6.4). Each case changes
// the tune of package built, in which Timers A and B play a tone and Timer D
// the buzzer. It repeats from row 4.
func TestAPitchTuneIsCheckedAgainstRule7(t *testing.T) {
	const coarse, fine = ymxr.NoteSet | ymxr.NoteCoarse, ymxr.NoteSet
	const immediate = 0x80 | ymxr.TimerReset
	other := ymxr.SourceOf(ymxr.SID, 0, []byte{15, 10, 5, 0x80}, 0)
	for _, one := range []struct {
		name   string
		change func(p *pitchTune)
		want   []string
	}{
		{"the tune", func(*pitchTune) {}, nil},
		{"two columns", func(p *pitchTune) {
			p.sources[1].Columns = [][]byte{{0, 0, 1, 0x81}, {0, 0, 0, 0}}
		}, []string{"source 2 has 2 columns, and a pitch source has 1"}},
		{"one row", func(p *pitchTune) {
			p.sources[1].Columns = [][]byte{{0x80}}
		}, []string{"source 2 has 1 row, and a pitch source has 2 to 64"}},
		{"65 rows", func(p *pitchTune) {
			p.sources[1].Columns = [][]byte{append(make([]byte, 64), 0x81)}
		}, []string{"source 2 has 65 rows, and a pitch source has 2 to 64"}},
		{"a source that plays once", func(p *pitchTune) {
			p.sources[1].Repeat = 4
		}, []string{"source 2 plays once, and a pitch source repeats from row 0"}},
		{"another repeat row", func(p *pitchTune) {
			p.sources[1].Repeat = 1
		}, []string{"source 2 repeats from row 1, and a pitch source repeats from row 0"}},
		{"the markers", func(p *pitchTune) {
			p.sources[1].Columns = [][]byte{{0x80, 0, 1, 1}}
		}, []string{"source 2 row 0 is a marker", "source 2 row 3 is not the marker"}},
		{"levels above the last one", func(p *pitchTune) {
			p.sources[1].Columns = [][]byte{{0, 2, 1, 0x81}}
			p.sources[2].Columns = [][]byte{{0x08, 0x1A, 0x2C, 0xBE}}
		}, []string{"source 2 row 1 has level 2, and its pair has 2 levels",
			"source 3 row 3 has level 3, and its pair has 3 levels"}},
		{"the order of the levels", func(p *pitchTune) {
			p.columns.Pitch.Detunes[2] = []int{6, -6}
			p.columns.Pitch.Detunes[4] = []int{20, 0, -20} // the buzzer can have any
		}, []string{"detune 0 of pair 3 has a lower entry for level 1 than for level 0, and" +
			" the levels of a tone are in the order of their entries"}},
		{"a source without a pair", func(p *pitchTune) {
			p.effect(3, 0, 0, 0x83)
		}, []string{"3: effect 0 starts source 3 on target 31, and the pitch block does not" +
			" have this pair"}},
		{"the pair of another target", func(p *pitchTune) {
			p.effect(8, 2, 0x80|32)
		}, []string{"8: effect 2 starts source 1 on target 32, and its pair is for target 33"}},
		{"a source that the file does not have", func(p *pitchTune) {
			p.effect(3, 0, 0, 0x84)
		}, []string{"3: effect 0 starts source 4, and the file has 3 sources"}},
		{"a deferred start", func(p *pitchTune) {
			p.effect(3, 0, 0, 0x82, 0x80|ymxr.Deferred|5)
		}, []string{"3: effect 0 defers the start of source 2, and a start from or to a pitch" +
			" source is immediate"}},
		{"a source of another kind, at the place of a pitch source", func(p *pitchTune) {
			p.sources = append(p.sources, other)
			p.effect(8, 2, 0x80|10, 0x84)
			p.note(8, 2, 0, 0, 0)
		}, []string{"8: effect 2 starts source 4 at the place of source 1, and only one of the" +
			" two is a pitch source"}},
		{"and the pitch source in the loop, at the place of the other", func(p *pitchTune) {
			p.sources = append(p.sources, other)
			p.effect(8, 2, 0x80|10, 0x84, immediate|ymxr.PlaceReset|6)
			p.note(8, 2, 0, 0, 0)
			p.effect(4, 2, 0x80|33, 0x81, immediate|6)
		}, []string{"4: effect 2 starts source 1 at the place of source 4, and only one of the" +
			" two is a pitch source"}},
		{"a start without a note", func(p *pitchTune) {
			p.note(3, 0, 0, 0, 0)
		}, []string{"3: effect 0 starts source 2, and its note is unset"}},
		{"a note without a pitch source", func(p *pitchTune) {
			p.note(6, 2, coarse, 100, 0) // the row that stops it
			p.note(7, 2, coarse, 100, 0)
			p.note(7, 3, coarse, 100, 0) // an effect without a start
		}, []string{"6: effect 2 sets its note, and it does not run a pitch source",
			"7: effect 2 sets its note, and it does not run a pitch source",
			"7: effect 3 sets its note, and it does not run a pitch source"}},
		{"a restore of the timer", func(p *pitchTune) {
			p.claims = ymxr.Claims{Init: 2, Entries: []ymxr.ClaimEntry{
				{Row: 9, Effect: 1, Restore: true}, {Row: 11, Effect: 1}}}
			p.columns.Column[11][10] = 1 // which leaves R11 to the rows
		}, []string{"11: effect 1 sets its note, and it does not run a pitch source"}},
		{"the number of a detune", func(p *pitchTune) {
			p.note(3, 0, coarse, 240, 1)
			p.note(10, 0, coarse, 256, 2)
		}, []string{"3: effect 0 selects detune 1, and the list of source 2 has 1 detune",
			"10: effect 0 selects detune 2, and the list of source 1 has 2 detunes"}},
		{"entries outside the scale", func(p *pitchTune) {
			p.note(7, 0, coarse, 5, 0)
			p.note(10, 0, coarse, 420, 0)
			p.note(11, 1, coarse, 141, 0)
		}, []string{"7: effect 0 selects entry -7 for level 0, and the scale has 425 entries",
			"10: effect 0 selects entry 432 for level 3, and the scale has 425 entries",
			"11: effect 1 selects entry 181 for level 2, and the scale has 181 entries"}},
		{"the coarse bit", func(p *pitchTune) {
			p.note(2, 0, fine, 100, 0) // 888 to 755 for level 2
			p.note(3, 0, fine, 240, 0)
			p.note(9, 1, fine, 140, 0)
		}, []string{
			"2: effect 0 sets its note with a coarse bit of 0, and the coarse half of level 2" +
				" changes",
			"3: effect 0 sets its note with a coarse bit of 0, and it starts source 2",
			"9: effect 1 sets its note with a coarse bit of 0, and it resets the place"}},
		{"the coarse bit for one level", func(p *pitchTune) {
			p.sources[2].Columns = [][]byte{{0x18, 0x1A, 0x1C, 0x9E}}
			p.note(2, 1, fine, 140, 0) // 349 to 281
		}, []string{"2: effect 1 sets its note with a coarse bit of 0, and source 3 has one" +
			" level"}},
		{"the coarse bit in the loop", func(p *pitchTune) {
			p.effect(3, 0, 0, 0)
			p.effect(4, 0, 0, 0, 0, 0)
			p.note(4, 0, fine, 241, 0) // after 240 in row 3, and 300 in row 11
		}, []string{"4: effect 0 sets its note with a coarse bit of 0, and the coarse half of" +
			" level 0 changes"}},
		{"the registers of the targets", func(p *pitchTune) {
			p.columns.Column[0][5] = 1
			p.columns.Column[1][5] = 0x81
			p.columns.Column[4][5] = 1
			p.columns.Column[12][5] = 1
			p.columns.Column[13][5] = 0x88 // R13 is without this rule
			p.columns.Column[5][6] = 0x81  // the row that stops effect 2
		}, []string{"5: R0's column is set while effect 0 runs on it",
			"5: R1's column is set while effect 0 runs on it",
			"5: R12's column is set while effect 1 runs on it",
			"5: R4's column is set while effect 2 runs on it"}},
	} {
		p := pitchTune{columns: built.Pitched(), sources: built.PitchSources().All()}
		one.change(&p)
		written, err := ymxr.Pack(p.columns, ymxr.Passed(p.sources), 50, 1, 256, ymxr.Plain(),
			report.Quiet(), "pitch")
		if err != nil {
			t.Fatalf("%s: %v", one.name, err)
		}
		file, err := ymxr.Read(written.File)
		if err != nil {
			t.Fatalf("%s: %v", one.name, err)
		}
		if got := Places(file.WithClaims(p.claims)); !slices.Equal(got, one.want) {
			t.Errorf("%s: the lines are\n%q, not\n%q", one.name, got, one.want)
		}
	}
}

// A pitch source uses the whole source, so a cut that it does not have is not a
// fault. The next source on another target still gets it (SPEC.md 1.11.1).
func TestAPitchSourceIsNotCheckedAgainstTheCut(t *testing.T) {
	columns := built.PitchedCut()
	columns.Cuts = []ymxr.Cut{{First: 1, Last: 9}}
	for row, cuts := range columns.Column[ymxr.CutColumn+3] {
		if cuts != 0 {
			columns.Column[ymxr.CutColumn+3][row] = 0
		}
	}
	for _, row := range []int{0, 1, 3} { // a start, a row between two and a start
		columns.Column[ymxr.CutColumn][row] = 0x81
	}
	columns.Column[ymxr.Effect][8] = 0x80 | 8
	columns.Column[ymxr.Effect+1][8] = 0x84
	columns.Column[ymxr.Effect+2][8] = 0x80 | ymxr.PlaceReset | 5
	for c := range ymxr.PitchColumns {
		if c%4 == 0 { // no note of effect 0 after its pitch source
			for row := 8; row < 12; row++ {
				columns.Column[ymxr.PitchColumnOf(columns.Effects)+c][row] = 0
			}
		}
	}
	written, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	file, err := ymxr.Read(written)
	if err != nil {
		t.Fatal(err)
	}
	want := []string{"8: effect 0 runs source 4 of 4 rows under cut 1, rows 1 to 9"}
	if got := Places(file); !slices.Equal(got, want) {
		t.Errorf("the lines are\n%q, not\n%q", got, want)
	}
}
