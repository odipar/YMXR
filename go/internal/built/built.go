// Package built has tunes of versions 10, 17 and 18 as columns, for the tests
// of the Go code. The Java tests use BuiltTunes for this.
package built

import (
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Fade returns transformation 1 of Mapped: sixteen entries, with entry k = 15
// - k.
func Fade() []byte {
	out := make([]byte, 16)
	for k := range out {
		out[k] = byte(15 - k)
	}
	return out
}

// Half returns transformation 2 of Mapped: three entries, with entry k = k /
// 2 rounded down.
func Half() []byte {
	return []byte{0, 0, 1}
}

// Mapped returns a tune of version 10 with six rows, which plays once. Effect
// 0 starts source 1 on setR8 with Fade, and is remapped to Half. It then
// starts without a mapping column, and stops with one, which is an error that
// the player must ignore. The last remap is to the identity.
func Mapped() ymxr.Columns {
	frames := 6
	c := make([][]byte, ymxr.Mapped)
	for i := range c {
		c[i] = make([]byte, frames)
	}
	e0 := ymxr.Effect
	m0 := ymxr.MappingColumn
	c[e0][0] = 0x80 | 8
	c[e0+1][0] = 0x80 | 1
	c[e0+2][0] = 0x80 | ymxr.TimerReset | ymxr.PlaceReset | 1
	c[e0+3][0] = 100
	c[m0][0] = 0x80 | 1
	c[m0][1] = 0x80 | 2
	c[e0+1][2] = 0x80 | 1
	c[e0+1][3] = 0x80
	c[m0][3] = 0x80 | 1
	c[m0][4] = 0x80
	return ymxr.Columns{Column: c, Repeat: frames, Effects: 0x01 | ymxr.Maps,
		Transformations: [][]byte{Fade(), Half()}}
}

// Unmapped returns Mapped without its mapping columns and transformations,
// which is a tune of version 9.
func Unmapped() ymxr.Columns {
	columns := Mapped()
	columns.Column = columns.Column[:ymxr.C]
	columns.Effects = 0x01
	columns.Transformations = nil
	return columns
}

// Sources returns the one source of both tunes: two rows of R8, with the
// marker on the second.
func Sources() *ymxr.Sources {
	return ymxr.Passed([]ymxr.Source{ymxr.SourceOf(ymxr.SID, 0, []byte{12, 0x80}, 0)})
}

// File returns the tune file for these columns, with this name, at 50 Hz and
// unit 1. The writer chooses the ring.
func File(columns ymxr.Columns, name string) ([]byte, error) {
	out, err := ymxr.Pack(columns, Sources(), 50, 1, ymxr.Choose, ymxr.Plain(),
		report.Quiet(), name)
	if err != nil {
		return nil, err
	}
	return out.File, nil
}

// Pitched returns a tune with pitch sources (SPEC.md 1.14, 3.7), the same as
// pitched of BuiltTunes. It has twelve rows and repeats to row 4, in which
// every effect starts again.
//
//   - Effect 0, Timer A: sources 1 and 2 on the tone of voice A. Row 1 has
//     another note in which each high byte stays the same, and row 3 starts
//     source 2 without a reset, after the eight rows of source 1.
//   - Effect 1, Timer D: source 3 on the period and the shape of the envelope.
//     Row 5 only resets its place, and row 9 also has another note and detune.
//   - Effect 2, Timer B: source 1 on the tone of voice C. Row 2 has another
//     detune. Row 6 stops the timer, and row 8 starts the source again without
//     a reset of the place.
func Pitched() ymxr.Columns {
	frames, repeat := 12, 4
	c := make([][]byte, ymxr.C+ymxr.PitchColumns)
	for i := range c {
		c[i] = make([]byte, frames)
	}
	// the registers without an effect: the mixer with three tones, the tone
	// period of voice B, and the volumes, of which voice B has the envelope
	c[7][0] = 0x80 | 0x38
	c[2][0] = 0x40
	c[3][0] = 0x80 | 2
	c[8][0] = 0x80 | 12
	c[9][0] = 0x80 | 16
	c[10][0] = 0x80 | 11
	e0, e1, e2 := ymxr.Effect, ymxr.Effect+4, ymxr.Effect+8
	start := byte(0x80 | ymxr.TimerReset | ymxr.PlaceReset)
	for _, row := range []int{0, repeat} {
		c[e0][row] = 0x80 | 31 // pitchToneA on Timer A
		c[e0+1][row] = 0x80 | 1
		c[e0+2][row] = start | 5
		c[e0+3][row] = 100
		c[e1][row] = 0x80 | 34 // pitchBuzzer on Timer D
		c[e1+1][row] = 0x80 | 3
		c[e1+2][row] = start | 7
		c[e1+3][row] = 60
		c[e2][row] = 0x80 | 33 // pitchToneC on Timer B
		c[e2+1][row] = 0x80 | 1
		c[e2+2][row] = start | 6
		c[e2+3][row] = 90
	}
	// note sets the pitch columns of effect i in a row: the number of the
	// detune, the note, and the coarse bit
	note := func(row, i, detune, note int, coarse bool) {
		high := byte(ymxr.NoteSet | note>>8)
		if coarse {
			high |= ymxr.NoteCoarse
		}
		c[ymxr.C+i][row], c[ymxr.C+4+i][row], c[ymxr.C+8+i][row] = byte(detune), high, byte(note)
	}
	note(0, 0, 0, 44, true)
	note(0, 1, 0, 100, true)
	note(0, 2, 1, 340, true)
	note(1, 0, 0, 40, false) // each high byte is 3, as before
	note(2, 0, 0, 100, true)
	note(2, 1, 0, 140, true)
	note(2, 2, 0, 340, false) // another detune, each high byte is 1
	c[e0+1][3] = 0x80 | 2     // source 2 at the place of source 1
	note(3, 0, 0, 240, true)
	note(repeat, 0, 1, 160, true)
	note(repeat, 1, 1, 100, true)
	note(repeat, 2, 0, 300, true)
	c[e1+2][5] = 0x80 | ymxr.PlaceReset | 7 // only a reset of the place
	c[e2+1][6] = 0x80                       // a stop
	note(7, 0, 0, 250, true)
	c[e2+1][8] = 0x80 | 1 // the same source at the same place
	c[e2+2][8] = 0x80 | ymxr.TimerReset | 6
	c[e2+3][8] = 90
	note(8, 2, 1, 400, true)
	c[e1+2][9] = 0x80 | ymxr.PlaceReset | 7
	note(9, 1, 0, 140, true)
	note(10, 0, 0, 256, true)
	note(11, 0, 0, 300, true)
	note(11, 1, 0, 60, true)
	return ymxr.Columns{Column: c, Repeat: repeat, Effects: 0x07 | ymxr.Pitches,
		Pitch: PitchBlock()}
}

// PitchBlock returns the pitch block of Pitched. Source 1 has two pairs.
func PitchBlock() ymxr.Pitch {
	return ymxr.Pitch{
		Scales: [2]ymxr.Scale{{Period: 1000 << 16, Entries: 425, Octave: 256},
			{Period: 600 << 16, Entries: 181, Octave: 128}},
		Pairs: []ymxr.PitchPair{{Effect: 0, Source: 1, Target: 31, Levels: 4, List: 0},
			{Effect: 2, Source: 1, Target: 33, Levels: 4, List: 0},
			{Effect: 0, Source: 2, Target: 31, Levels: 2, List: 1},
			{Effect: 1, Source: 3, Target: 34, Levels: 3, List: 2}},
		Lists: [][]int{{0, 1}, {2}, {3, 4}},
		Detunes: [][]int{{-12, -4, 4, 12}, {-24, -8, 8, 24}, {-6, 6}, {-40, 0, 40},
			{-20, 0, 20}},
	}
}

// PitchSources returns the sources of Pitched: two for a tone, and one for the
// buzzer, which has the level in bits 6 to 4 and the shape in bits 3 to 0.
func PitchSources() *ymxr.Sources {
	return ymxr.Passed([]ymxr.Source{
		ymxr.SourceOf(ymxr.SID, 0, []byte{0, 1, 2, 3, 3, 2, 1, 0x80}, 0),
		ymxr.SourceOf(ymxr.SID, 0, []byte{0, 0, 1, 0x81}, 0),
		ymxr.SourceOf(ymxr.Buzzer, 0, []byte{0x08, 0x1A, 0x2C, 0x9E}, 0)})
}

// PitchSourcesOf returns the sources of Pitched, and source 4 of PitchedCut if
// the tune has cuts.
func PitchSourcesOf(columns ymxr.Columns) *ymxr.Sources {
	sources := PitchSources()
	if ymxr.HasCuts(columns.Effects) {
		sources = ymxr.Passed(append(sources.All(),
			ymxr.SourceOf(ymxr.SID, 0, []byte{15, 10, 5, 0x80}, 0)))
	}
	return sources
}

// PitchedCut returns Pitched with mapping and cut columns, and with effect 3 on
// Timer C. It starts source 4 on setR10 through Fade. Row 2 changes the cut to
// rows 1 and 2 of the source, and row 4 starts it with all rows again.
func PitchedCut() ymxr.Columns {
	columns := Pitched()
	c := append([][]byte{}, columns.Column[:ymxr.C]...)
	for len(c) < ymxr.All {
		c = append(c, make([]byte, len(c[0])))
	}
	c = append(c, columns.Column[ymxr.C:]...)
	c[10][0] = 0 // the effect sets the volume of voice C
	e3 := ymxr.Effect + 12
	for _, row := range []int{0, columns.Repeat} {
		c[e3][row] = 0x80 | 10
		c[e3+1][row] = 0x80 | 4
		c[e3+2][row] = 0x80 | ymxr.TimerReset | ymxr.PlaceReset | 5
		c[e3+3][row] = 200
		c[ymxr.MappingColumn+3][row] = 0x80 | 1
		c[ymxr.CutColumn+3][row] = 0x80
	}
	c[ymxr.CutColumn+3][2] = 0x80 | 1
	columns.Column = c
	columns.Effects |= 0x08 | ymxr.Maps | ymxr.Cuts
	columns.Transformations = [][]byte{Fade()}
	columns.Cuts = []ymxr.Cut{{First: 1, Last: 2}}
	return columns
}

// PitchedParts returns PitchedCut with cuts and a deferred start on the pitch
// sources, which needs version 18 (SPEC.md 3.3.5).
//
//   - Effect 0 starts source 1 with rows 2 to 5, and row 2 changes these to
//     rows 4 to 7. Row 3 has the start of source 2 without a cut, and it waits
//     for the last of those rows.
//   - Effect 1 plays rows 1 and 2 of source 3 from row 9 on. Row 4 starts this
//     source with all rows again.
//   - Effect 2 has source 1 without a cut, so that pair has no flag.
func PitchedParts() ymxr.Columns {
	columns := PitchedCut()
	c, cut := columns.Column, ymxr.CutColumn
	c[cut][0], c[cut][2], c[cut][3], c[cut][columns.Repeat] = 0x82, 0x83, 0x80, 0x82
	c[ymxr.Effect+2][3], c[ymxr.Effect+3][3] = 0x80|ymxr.Deferred|5, 100
	c[cut+1][columns.Repeat], c[cut+1][9] = 0x80, 0x81
	columns.Effects |= ymxr.Defers | ymxr.PitchCuts
	columns.Cuts = append(columns.Cuts, ymxr.Cut{First: 2, Last: 5}, ymxr.Cut{First: 4, Last: 7})
	pairs := columns.Pitch.Pairs
	pairs[0].Cuts, pairs[0].Waits = true, true
	pairs[2].Cuts, pairs[3].Cuts = true, true
	return columns
}

// PitchFile returns the tune file for these columns, with the sources of
// Pitched and source 4 of PitchedCut, and without padding.
func PitchFile(columns ymxr.Columns) ([]byte, error) {
	out, err := ymxr.Pack(columns, PitchSourcesOf(columns), 50, 1, 256, ymxr.Plain(),
		report.Quiet(), "pitch")
	if err != nil {
		return nil, err
	}
	return out.File, nil
}
