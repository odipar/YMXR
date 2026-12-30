package check

import (
	"encoding/binary"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/convert"
	"github.com/odipar/ymxr/go/internal/report"
)

// silent returns the period registers that are silent, one bit for each
// register. The cases are those of the Java ConversionTest.
func TestAPeriodIsSilentByR7OrByTheVolume(t *testing.T) {
	loud := [14]int{8: 12, 9: 16, 10: 1}
	quiet := [14]int{9: 16, 10: 1}
	for _, one := range []struct {
		named              string
		dump               [14]int
		mixer, owned, want int
	}{
		{"the three voices", loud, 0b000000, 0, 0},
		{"the noise of all three voices", loud, 0b111000, 0, 1 << 6},
		{"the noise of voice A is on", loud, 0b110010, 0, 0b001100},
		{"volume 0", quiet, 0b001000, 0, 0b000011},
		{"volume 0 is the noise too", quiet, 0b110000, 0, 0b1000011},
		{"an effect on R8", quiet, 0b110000, 1 << 8, 0},
	} {
		if got := silent(one.dump, one.mixer, one.owned); got != one.want {
			t.Errorf("%s: %07b, not %07b", one.named, got, one.want)
		}
	}
}

// tone returns a YM3 dump of six frames with these values of R0, R6 and R8.
// The tone and the noise of voice A are on.
func tone(tones, noises, volumes [6]byte) []byte {
	data := make([]byte, 4+14*6)
	copy(data, "YM3!")
	for f := range 6 {
		data[4+f] = tones[f]
		data[4+6*6+f] = noises[f]
		data[4+7*6+f] = 0b110110
		data[4+8*6+f] = volumes[f]
	}
	return data
}

// The check of a dump against the conversion of another one, which has older
// periods at rows 2 and 3. Voice A is silent there, and its noise is the only
// one (SPEC.md 6.4).
func TestASilentPeriodCanBeOlderThanThatOfTheDump(t *testing.T) {
	volumes := [6]byte{12, 12, 0, 0, 12, 12}
	dump := tone([6]byte{10, 11, 12, 13, 14, 15}, [6]byte{1, 2, 3, 4, 5, 6}, volumes)
	for _, one := range []struct {
		named string
		from  []byte
		want  string
	}{
		{"older values", tone([6]byte{10, 11, 11, 11, 14, 15}, [6]byte{1, 2, 2, 2, 5, 6},
			volumes), ""},
		{"voice A is heard at row 4", tone([6]byte{10, 11, 11, 11, 11, 15},
			[6]byte{1, 2, 2, 2, 2, 6}, volumes), "4: R0 is 11, not 14\n4: R6 is 2, not 5"},
		{"row 3 sets all three", tone([6]byte{10, 11, 11, 99, 14, 15},
			[6]byte{1, 2, 2, 9, 5, 6}, [6]byte{12, 12, 0, 12, 12, 12}),
			"3: R0 is 99, not 13\n3: R6 is 9, not 4\n3: R8 is 12, not 0"},
	} {
		made, err := convert.Of(one.from, []string{"-r"}, report.Quiet())
		if err != nil {
			t.Fatal(err)
		}
		wrong, err := converted(dump, made)
		if got := strings.Join(wrong, "\n"); err != nil || got != one.want {
			t.Errorf("%s: %q, not %q: %v", one.named, got, one.want, err)
		}
	}
}

// Slot 0 starts a drum on voice A at frame 0, and slot 1 one on voice C at
// frame 1. At frame 2 slot 1 has a square wave on voice A, where the drum of
// slot 0 still runs. The slot counts as off there, so the drum on voice C goes
// on (YMXS, doc/ym.md 7.3, 7.4).
func TestASquareWaveUnderADrumLeavesTheOtherDrumOfItsSlotOn(t *testing.T) {
	var rows [6][16]byte
	for f := range rows {
		rows[f][7], rows[f][13] = 0x38, 255
	}
	rows[0][1], rows[0][6], rows[0][14] = 0x50, 0x20, 50
	rows[1][3], rows[1][8], rows[1][15] = 0x70, 0x20, 50
	rows[2][3], rows[2][8], rows[2][15] = 0x10, 0x2C, 200
	dump := ym6(rows[:], 1000)
	made, err := convert.Of(dump, nil, report.Quiet())
	if err != nil {
		t.Fatal(err)
	}
	if wrong, err := converted(dump, made); err != nil || len(wrong) != 0 {
		t.Errorf("the check reports %q: %v", wrong, err)
	}
}

// ym6 returns a YM6 dump at 50 Hz of these rows of 16 registers, with one drum
// of this number of bytes.
func ym6(rows [][16]byte, samples int) []byte {
	at := binary.BigEndian
	out := []byte("YM6!LeOnArD!")
	out = at.AppendUint32(out, uint32(len(rows)))
	out = at.AppendUint32(out, 1)
	out = at.AppendUint16(out, 1)
	out = at.AppendUint32(out, 2_000_000)
	out = at.AppendUint16(out, 50)
	out = at.AppendUint32(out, 0)
	out = at.AppendUint16(out, 0)
	out = at.AppendUint32(out, uint32(samples))
	for i := range samples {
		out = append(out, byte(i%200))
	}
	out = append(out, 0, 0, 0)
	for register := range 16 {
		for _, row := range rows {
			out = append(out, row[register])
		}
	}
	return out
}
