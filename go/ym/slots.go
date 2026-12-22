package ym

import "github.com/odipar/ymxr/go/ymxr"

// Slot is one of the two effect slots in a frame of a dump, as an effect of
// the schema: the kind, the target of the ticks, the value for the source,
// and the select and the count of the timer (SPEC.md 1.8, 1.9).
type Slot struct {
	Kind   int
	Voice  int
	Target int
	Data   int
	Select int
	Count  int
}

// On reports whether a player runs this slot.
func (s Slot) On() bool {
	return s.Kind != 0
}

// where has the registers of each slot: those with its code, its select and
// its count.
var where = [2][3]int{{1, 6, 14}, {3, 8, 15}}

// Slots returns the two slots of a frame. In YM6, bits 7 and 6 of the code
// are the kind. YM5 does not have these: its first slot is always a SID
// voice, and its second a digidrum. A slot is empty if its select or its
// count is 0, as in the reference player.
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
