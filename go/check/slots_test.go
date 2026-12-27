package check

import (
	"slices"
	"testing"

	"github.com/odipar/ymxs/go/ymxs"
)

// slot sets an effect on voice A in one of the two slots of a frame.
func slot(row *[16]byte, slot, kind int) {
	row[1+2*slot] |= byte(kind<<6 | 0x10)
	row[6+2*slot] |= 0x20
	row[14+slot] = byte(200 - 100*slot)
}

// The kinds of an effect in a YM6 dump.
const square, drum, sinus, buzzer = 0, 1, 2, 3

// Two effects of a dump on one register (YMXS, ym.md 7.3): the second of one
// frame plays, a drum that starts ends that of the other slot on its voice,
// and a drum has priority over a square wave, also beside a sinus. The cases
// are those of the Java ConversionTest.
func TestOneOfTwoEffectsOnARegisterPlays(t *testing.T) {
	dump := func(set func(rows *[6][16]byte)) []byte {
		var rows [6][16]byte
		for f := range rows {
			rows[f][7], rows[f][8], rows[f][13] = 0x38, 12, 255
		}
		set(&rows)
		return ym6(rows[:], 1000)
	}
	both := func(kind int) []byte {
		return dump(func(rows *[6][16]byte) {
			rows[1][8] = 0
			slot(&rows[1], 0, kind)
			slot(&rows[1], 1, kind)
		})
	}
	later := dump(func(rows *[6][16]byte) {
		rows[0][8], rows[1][8] = 0, 0
		slot(&rows[0], 0, drum)
		slot(&rows[1], 1, drum)
	})
	beside := dump(func(rows *[6][16]byte) {
		rows[0][8] = 0
		slot(&rows[0], 1, drum)
		slot(&rows[1], 0, square)
		slot(&rows[1], 1, sinus)
	})
	same := func([]ymxs.Row) {}
	for _, one := range []struct {
		named  string
		dump   []byte
		change func(rows []ymxs.Row)
		want   []string
	}{
		{"two square waves", both(square), same, nil},
		{"two drums", both(drum), same, nil},
		{"two buzzers", both(buzzer), same, nil},
		{"a drum on the voice of the other one", later, same, nil},
		{"a square wave beside a sinus", beside, same, nil},
		{"the first slot plays too", both(square), func(rows []ymxs.Row) {
			rows[1].Operations[ymxs.TimerA] = rows[1].Operations[ymxs.TimerD]
			rows[2].Operations[ymxs.TimerA] = ymxs.Stop{}
		}, []string{"1: effect 0 runs source 1, and effect 1 has the same target"}},
		{"the first drum goes on", later, func(rows []ymxs.Row) {
			delete(rows[1].Operations, ymxs.TimerA)
			rows[2].Operations[ymxs.TimerA] = ymxs.Stop{}
		}, []string{"1: effect 0 and effect 1 run on R8"}},
	} {
		if wrong := changed(t, one.dump, one.change); !slices.Equal(wrong, one.want) {
			t.Errorf("%s: %q, not %q", one.named, wrong, one.want)
		}
	}
}
