package ym

import "github.com/odipar/ymxr/go/ymxr"

// Slot is one of the two effect slots in a dump's frame, read as the
// schema's effects: a kind, the target its ticks write, the value its
// source is built from, and the timer's select and count (SPEC.md 1.8,
// 1.9).
type Slot struct {
	Kind   int
	Voice  int
	Target int
	Data   int
	Select int
	Count  int
}

// On is whether a player runs this slot.
func (s Slot) On() bool {
	return s.Kind != 0
}

// where is the registers a slot reads: its code, its select and its count.
var where = [2][3]int{{1, 6, 14}, {3, 8, 15}}

// Slots is the two slots of one frame. YM6 files each slot's kind in its
// code's bits 7 and 6; YM5 has no kind bits, its first slot being a SID
// voice and its second a digidrum. A slot whose select or count is 0 is
// empty, as the reference player reads it.
func Slots(song Song, frame int) [2]Slot {
	ym6 := song.Format == "YM6!"
	r := song.Values
	var out [2]Slot
	for slot := 0; slot < 2; slot++ {
		code := int(r[where[slot][0]][frame]) & 0xF0
		voice := ((code >> 4) & 3) - 1
		selects := int(r[where[slot][1]][frame]) >> 5
		count := int(r[where[slot][2]][frame])
		if voice < 0 || selects == 0 || count == 0 {
			continue
		}
		kind := ymxr.Drum
		if ym6 {
			kind = (code >> 6) + 1
		} else if slot == 0 {
			kind = ymxr.SID
		}
		target := 13
		if kind != ymxr.Buzzer {
			target = 8 + voice
		}
		out[slot] = Slot{Kind: kind, Voice: voice, Target: target,
			Data: int(r[8+voice][frame]) & 0x1F, Select: selects, Count: count}
	}
	return out
}
