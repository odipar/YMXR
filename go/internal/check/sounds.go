package check

import (
	"bytes"
	"math"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/internal/ym"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// park is the level of the last row of a digidrum: the middle of the scale,
// so that there is no click when a frame sets the register again.
const park = 13

// sounds makes the sources for the slots of a dump, from the dump alone. A
// SID voice has two rows, its level and 0. A sync buzzer has one row, its
// shape. A digidrum has the levels of the recording, and a last row in the
// middle of the scale (YMXS, doc/ym.md 5.1). The converter gets its sources
// from YMXS, so the check compares two independent readings of a dump.
type sounds struct {
	drums [][]byte
}

// levels has the level of each byte of an 8-bit sample.
var levels = levelsOf()

func levelsOf() (out [256]byte) {
	for sample := range out {
		for level := byte(1); level < 16; level++ {
			if math.Abs(amplitude(level)-float64(sample)) <
				math.Abs(amplitude(out[sample])-float64(sample)) {
				out[sample] = level
			}
		}
	}
	return out
}

// amplitude returns the amplitude of a level: 0 for level 0, 255 for level
// 15, and a factor of the square root of 2 between two levels above 0.
func amplitude(level byte) float64 {
	if level == 0 {
		return 0
	}
	return 255 * math.Pow(2, (float64(level)-15)/2)
}

// soundsOf returns the digidrums of the song as levels of 4 bits. If the file
// has values of 4 bits, the level is the byte as it is. An 8-bit sample is
// linear sound, and its level is the one with the nearest amplitude (YMXS,
// ym.md 2.2).
func soundsOf(song ym.Song) sounds {
	fourBit := song.Attributes&ym.Drums4Bit != 0
	out := sounds{drums: make([][]byte, len(song.Drums))}
	for i, one := range song.Drums {
		out.drums[i] = make([]byte, len(one))
		for j, level := range one {
			if fourBit {
				out.drums[i][j] = level & 15
			} else {
				out.drums[i][j] = levels[level]
			}
		}
	}
	return out
}

// of returns the source for a slot. It returns false if the slot is empty,
// for a sinus SID, and for a digidrum that the dump does not have.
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

// same reports whether a source of a tune file has the same rows and the same
// repeat row as sound.
func same(source *dtx.Table, sound ymxr.Source) bool {
	return source.Columns() == 1 && source.Repeat() == sound.Repeat &&
		bytes.Equal(source.Column(0), sound.Columns[0])
}

// kindOf returns the kind of a source in a tune file, which follows from its
// form: a digidrum plays once, a sync buzzer repeats one row, and a SID voice
// two.
func kindOf(source *dtx.Table) int {
	if source.Repeat() == source.Rows() {
		return ymxr.Drum
	}
	if source.Rows() == 1 {
		return ymxr.Buzzer
	}
	return ymxr.SID
}

// value returns the value of a source in a tune file: the level of a SID
// voice, the shape of a sync buzzer, or the number of the first digidrum in
// the dump with the same rows, or -1 if there is none.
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

// numberOf returns the number of the source in the file that has the rows of
// sound: the running one if it has them, otherwise the first one, and 0 if
// there is none.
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
