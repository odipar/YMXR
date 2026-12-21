package check

import (
	"bytes"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/ym"
	"github.com/odipar/ymxr/go/ymxr"
)

// park is the level a digidrum's last row leaves its register at:
// mid-scale, so the frame write that sets the register back does not click.
const park = 13

// sounds is the sources the slots of a dump select, built from the dump
// alone: a SID voice is two rows, its level and 0, a sync buzzer one row,
// its shape, and a digidrum the recording's levels and a closing row at
// mid-scale (YMXS, SPEC.md 3.2). The converter's sources are YMXS's, so the
// check compares two readings of one dump.
type sounds struct {
	drums [][]byte
}

// soundsOf is the song's digidrums as 4-bit levels: the high nibble of an
// 8-bit sample, or the byte as it is where the file has 4-bit values.
func soundsOf(song ym.Song) sounds {
	fourBit := song.Attributes&ym.Drums4Bit != 0
	out := sounds{drums: make([][]byte, len(song.Drums))}
	for i, one := range song.Drums {
		out.drums[i] = make([]byte, len(one))
		for j, level := range one {
			if fourBit {
				out.drums[i][j] = level & 15
			} else {
				out.drums[i][j] = level >> 4
			}
		}
	}
	return out
}

// of is the source of a slot, and false where the slot is empty, a sinus
// SID or a digidrum outside the dump.
func (s sounds) of(slot ym.Slot) (ymxr.Source, bool) {
	data := slot.Data & 15
	if slot.Kind == ymxr.Drum {
		data = slot.Data & 31
	}
	switch {
	case slot.Kind == ymxr.SID:
		return ymxr.SourceOf(slot.Kind, data, []byte{byte(data), byte(ymxr.Mark)}, 0), true
	case slot.Kind == ymxr.Buzzer:
		return ymxr.SourceOf(slot.Kind, data, []byte{byte(ymxr.Mark | data)}, 0), true
	case slot.Kind == ymxr.Drum && data < len(s.drums):
		return s.drum(data), true
	}
	return ymxr.Source{}, false
}

func (s sounds) drum(data int) ymxr.Source {
	rows := append(append([]byte{}, s.drums[data]...), byte(ymxr.Mark|park))
	return ymxr.SourceOf(ymxr.Drum, data, rows, len(rows))
}

// same is whether a source of a tune file has the rows and the repeat row
// of sound.
func same(source *dtx.Table, sound ymxr.Source) bool {
	return source.Columns() == 1 && source.Repeat() == sound.Repeat &&
		bytes.Equal(source.Column(0), sound.Columns[0])
}

// kindOf is the kind of a source of a tune file, by its shape: a digidrum
// plays once, a sync buzzer repeats one row and a SID voice two.
func kindOf(source *dtx.Table) int {
	if source.Repeat() == source.Rows() {
		return ymxr.Drum
	}
	if source.Rows() == 1 {
		return ymxr.Buzzer
	}
	return ymxr.SID
}

// value is the value of a source of a tune file: the level of a SID voice,
// the shape of a sync buzzer, or the first digidrum of the dump with its
// rows, -1 where the dump has none.
func (s sounds) value(source *dtx.Table) int {
	if kindOf(source) != ymxr.Drum {
		return int(source.Column(0)[0]) &^ ymxr.Mark
	}
	for i := range s.drums {
		if same(source, s.drum(i)) {
			return i
		}
	}
	return -1
}

// numberOf is the number of the file's source with the rows of sound: the
// running one where it has them, else the first, and 0 where the file has
// none.
func numberOf(sources []*dtx.Table, sound ymxr.Source, running int) int {
	if same(sources[running-1], sound) {
		return running
	}
	for i, one := range sources {
		if same(one, sound) {
			return i + 1
		}
	}
	return 0
}
