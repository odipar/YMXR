package sndh

// The writes of the pitch sources in the plain player of ticked.go. The frame
// writes a period at a start, at a reset of the place, and at a change of the
// note or the detune whose coarse bit is set (SPEC.md 4.3.3). A tick writes the
// period of its row (5.1.4).

import (
	"slices"

	"github.com/odipar/ymxr/go/ymxr"
)

// tickedPitch has what the model needs of a tune with pitch sources: the first
// pitch column, or -1 without these columns, the pitch block, and the periods
// of its two scales.
type tickedPitch struct {
	at      int
	block   ymxr.Pitch
	periods [2][]int
}

// pitchByte is a write of a pitch source: the register and the value.
type pitchByte struct {
	register, value int
}

// pitchRow is a row of a pitch source: its level, the period of this level with
// the kept note and detune, and for the buzzer the shape.
type pitchRow struct {
	level, period, shape int
}

// PitchWrite is a write of a pitch source in a frame. Time is the number of MFP
// cycles from the call of play to the tick with the write, and 0 for a write of
// the call.
type PitchWrite struct {
	Frame           int
	Time            float64
	Effect          int
	Register, Value int
}

// PitchWrites returns the writes of the pitch sources in the first frames of a
// tune, in their order. length is the length of a frame in units of 1/65,536
// MFP cycle. It returns false for a tune that the model cannot play (Ticked).
func PitchWrites(tune ymxr.File, length int64, frames int) ([]PitchWrite, bool) {
	song, ok := songOf(tune)
	if !ok {
		return nil, false
	}
	var out []PitchWrite
	player := newPlain(song, length)
	frame := 0
	player.wrote = func(i int, one pitchByte) {
		out = append(out, PitchWrite{Frame: frame, Time: player.timers.now, Effect: i,
			Register: one.register, Value: one.value})
	}
	for ; frame < frames; frame++ {
		player.step()
	}
	return out, true
}

func pitchOf(tune ymxr.File) tickedPitch {
	out := tickedPitch{at: ymxr.PitchColumnOf(tune.Effects), block: tune.Pitch}
	if out.at >= 0 {
		for i, scale := range tune.Pitch.Scales {
			out.periods[i] = scale.Periods()
		}
	}
	return out
}

func (p *plain) write(i int, one pitchByte) {
	if p.wrote != nil {
		p.wrote(i, one)
	}
}

// pitchChange keeps the note and the detune that row r sets for effect i. If a
// pitch source runs on the effect and the row leaves it as it is, the note
// sounds from here on. This comes before every other step of the frame
// (SPEC.md 4.3.3).
func (p *plain) pitchChange(i, r int) {
	s := p.song
	if s.pitch.at < 0 {
		return
	}
	high := s.at(r, s.pitch.at+4+i)
	if high&ymxr.NoteSet == 0 {
		return
	}
	fx := &p.fx[i]
	fx.detune = s.at(r, s.pitch.at+i)
	fx.note = high&ymxr.NoteHigh<<8 | s.at(r, s.pitch.at+8+i)
	leaves := s.at(r, ymxr.Effect+4*i+1)&0x80 == 0
	if high&ymxr.NoteCoarse != 0 && leaves && p.counting(i) {
		p.pitchFrame(i)
	}
}

// pitchFrame makes the writes of the frame for the pitch source on effect i:
// the period of the row before its place, which is the last row if the place is
// 0. The fine half is 255 while the coarse half changes, so the period between
// two writes is at least the smaller of the old and the new one. For another
// source there are no writes.
func (p *plain) pitchFrame(i int) {
	fx := &p.fx[i]
	if !fx.connected || !ymxr.IsPitch(fx.using) {
		return
	}
	before, ok := p.pitchRow(i, p.rowBefore(fx))
	if !ok {
		return
	}
	fine := pitchRegister(fx.using)
	p.write(i, pitchByte{fine, 255})
	p.write(i, pitchByte{fine + 1, before.period >> 8})
	p.write(i, pitchByte{fine, before.period & 0xFF})
}

// pitchTick returns the writes of the next tick of effect i if a pitch source
// runs on it. In a row with the level of the row before, the registers have the
// period already. If every row of a tone source has that level, the player
// still writes it in row 0. The coarse half is left out if it stays the same.
// The order of the two halves is that of a tone period, so the period between
// them is at least the smaller of the old and the new one (SPEC.md 5.1.4).
func (p *plain) pitchTick(i int) []pitchByte {
	fx := &p.fx[i]
	if !fx.connected || !ymxr.IsPitch(fx.using) {
		return nil
	}
	row, ok := p.pitchRow(i, fx.place)
	before, was := p.pitchRow(i, p.rowBefore(fx))
	if !ok || !was {
		return nil
	}
	fine := pitchRegister(fx.using)
	low, high := pitchByte{fine, row.period & 0xFF}, pitchByte{fine + 1, row.period >> 8}
	coarse := row.period>>8 != before.period>>8
	var out []pitchByte
	switch {
	case row.level == before.level:
		if fx.place == 0 && fx.using != ymxr.PitchBuzzer && p.oneLevel(fx.source) {
			out = append(out, high, low)
		}
	case !coarse:
		out = append(out, low)
	case row.level > before.level && fx.using != ymxr.PitchBuzzer:
		out = append(out, low, high)
	default:
		out = append(out, high, low)
	}
	if fx.using == ymxr.PitchBuzzer {
		out = append(out, pitchByte{13, row.shape})
	}
	return out
}

// rowBefore returns the row before the place of an effect, which is the last
// row of the source if the place is 0.
func (p *plain) rowBefore(fx *plainEffect) int64 {
	rows := int64(p.song.rowsOf(fx.source))
	return (fx.place + rows - 1) % rows
}

// oneLevel reports whether every row of a tone source has the same level.
func (p *plain) oneLevel(source int) bool {
	rows := p.song.sources[source].columns[0]
	return !slices.ContainsFunc(rows, func(row byte) bool { return (row^rows[0])&0x7F != 0 })
}

// pitchRow returns a row of the pitch source on effect i, or false where the
// file does not have a period for it: without a pair for the source, a detune
// with that number, or an entry of the scale.
func (p *plain) pitchRow(i int, at int64) (pitchRow, bool) {
	fx, pitch := &p.fx[i], &p.song.pitch
	source := p.song.sources[fx.source]
	pair := pitch.block.PairOf(i, fx.source)
	if source == nil || source.columns == nil || pair == nil || pair.Target != fx.using {
		return pitchRow{}, false
	}
	row := int(source.columns[0][at]) & 0x7F
	level := row
	if fx.using == ymxr.PitchBuzzer {
		level >>= 4
	}
	detune := pitch.block.DetuneOf(*pair, fx.detune)
	if level >= len(detune) {
		return pitchRow{}, false
	}
	periods := pitch.periods[(fx.using-ymxr.PitchTarget)/3]
	entry := fx.note + detune[level]
	if entry < 0 || entry >= len(periods) {
		return pitchRow{}, false
	}
	return pitchRow{level: level, period: periods[entry], shape: row & 0x0F}, true
}

// pitchRegister returns the register with the fine half of the period of a
// pitch target. The coarse half is in the next one (SPEC.md 2.1).
func pitchRegister(target int) int {
	if target == ymxr.PitchBuzzer {
		return 11
	}
	return 2 * (target - ymxr.PitchTarget)
}
