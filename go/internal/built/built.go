// Package built has a tune of version 10 as columns, for the tests of the Go
// code. The Java tests use BuiltTunes for this.
package built

import (
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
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
