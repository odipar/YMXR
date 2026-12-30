package ymxr

import (
	"fmt"
	"math"
	"math/rand/v2"
	"os"
	"reflect"
	"regexp"
	"slices"
	"strconv"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"
)

// chords is a block with two sources. The first has a pair on two effects, and
// the second is for the buzzer. The first detune has the longest distance that
// a word of bytes can have, in both directions.
func chords() Pitch {
	return Pitch{
		Scales: [2]Scale{{Period: 1000 << 16, Entries: 400, Octave: 1024},
			{Period: 40 << 16, Entries: 90, Octave: 128}},
		Pairs: []PitchPair{{Effect: 0, Source: 2, Target: PitchTarget, Levels: 3, List: 0},
			{Effect: 2, Source: 2, Target: PitchTarget + 1, Levels: 3, List: 0},
			{Effect: 1, Source: 5, Target: PitchBuzzer, Levels: 2, List: 1}},
		Lists:   [][]int{{0, 1}, {2}},
		Detunes: [][]int{{-16383, 10, 16383}, {0, 0, 0}, {21, 6}},
	}
}

func TestAPitchBlockReadsBack(t *testing.T) {
	for _, cuts := range []bool{false, true} {
		block := chords().Bytes()
		read, err := ReadPitch(block, 0, len(block), 5, cuts)
		if err != nil || !reflect.DeepEqual(read, chords()) {
			t.Fatalf("the block reads as %v, %v", read, err)
		}
	}
}

// In version 18 a pair has three flags above the number of its detunes. In
// version 17 these bits are part of that number (SPEC.md 3.7).
func TestAPairHasThreeFlagsInVersion18(t *testing.T) {
	want := chords()
	want.Pairs[0].Cuts = true
	want.Pairs[1].Cuts, want.Pairs[1].Waits = true, true
	want.Pairs[2].Cuts, want.Pairs[2].Waits, want.Pairs[2].Again = true, true, true
	block := want.Bytes()
	plain := chords().Bytes()
	for i, word := range []int{0x8002, 0xC002, 0xE001} {
		at := PitchHead + PitchPairBytes*i + 6
		if got := GetWord(block, at); got != word {
			t.Errorf("the word of pair %d is %#x, not %#x", i+1, got, word)
		}
		copy(plain[at:], block[at:at+2])
	}
	if !slices.Equal(block, plain) {
		t.Error("the flags are also in other bytes")
	}
	read, err := ReadPitch(block, 0, len(block), 5, true)
	if err != nil || !reflect.DeepEqual(read, want) {
		t.Errorf("the block reads as %v, %v", read, err)
	}
	const rest = " detunes at 48 of the pitch block, and it is 1 to 256 inside the block"
	if _, err := ReadPitch(block, 0, len(block), 5, false); err == nil ||
		err.Error() != "the list of pair 1 is 32770"+rest {
		t.Errorf("the error of version 17 is %v", err)
	}
	for bit := 0x1000; bit > 0x100; bit /= 2 {
		PutWord(block, PitchHead+6, 0x8002|bit)
		if _, err := ReadPitch(block, 0, len(block), 5, true); err == nil ||
			err.Error() != fmt.Sprintf("the list of pair 1 is %d", 2+bit)+rest {
			t.Errorf("the error of bit %#x is %v", bit, err)
		}
	}
}

// The workspace of version 18 has more bytes before the rows of a chain, and in
// the record of each pair. A pair with the third flag has three chains. The
// third pair is for the buzzer, with 4 rows. The last term is the longest chain,
// once for each 65,536 bytes.
func TestTheWorkspaceOfVersion18(t *testing.T) {
	tables := func(rows []byte) *dtx.Table {
		table, err := dtx.NewTable(len(rows), 0, 1, [][]byte{rows})
		if err != nil {
			t.Fatal(err)
		}
		return table
	}
	tone, buzzer := tables([]byte{0, 1, 2, 1, 0, 1, 2, 0x81}), tables([]byte{0x08, 0x1A, 0x0C, 0x9E})
	sources := []*dtx.Table{nil, tone, nil, nil, buzzer}
	block := chords()
	shared := Align(2*(400+90)) + pitchSource + pitchParts([]int{0, 1, 2, 1, 0, 1, 2, 1}, 3, false) +
		pitchSource + pitchParts([]int{0, 1, 0, 1}, 2, true)
	pair := func(row, head, rows, record int) int { return row - 2 + 2*(head+row*rows) + record }
	for _, one := range []struct {
		cuts  bool
		flags [3][3]bool
		want  int
	}{
		{false, [3][3]bool{}, 2*pair(32, 0, 8, 44) + pair(64, 0, 4, 44) + 256},
		{true, [3][3]bool{}, 2*pair(32, 32, 8, 68) + pair(64, 64, 4, 68) + 320},
		{true, [3][3]bool{{true}}, pair(32, 128, 8, 68) + pair(32, 32, 8, 68) +
			pair(64, 64, 4, 68) + 384},
		{true, [3][3]bool{{true}, {true, true}, {true, true}}, pair(32, 128, 8, 68) +
			pair(32, 192, 8, 68) + pair(64, 192, 4, 68) + 448},
		{true, [3][3]bool{{true}, {true, true}, {true, true, true}}, pair(32, 128, 8, 68) +
			pair(32, 192, 8, 68) + pair(64, 192, 4, 68) + 448 + 448},
	} {
		for i, flags := range one.flags {
			block.Pairs[i].Cuts, block.Pairs[i].Waits = flags[0], flags[1]
			block.Pairs[i].Again = flags[2]
		}
		if got, want := block.Room(sources, one.cuts), Align(shared+one.want); got != want {
			t.Errorf("version 18 is %v, with the flags %v: %d bytes, not %d", one.cuts, one.flags,
				got, want)
		}
	}
}

// The errors of a block (SPEC.md 3.3.4). Each case changes a block that is
// right, as a structure or in its bytes.
func TestTheErrorsOfAPitchBlock(t *testing.T) {
	together := ": the pairs of a source are next to each other, with one number of levels" +
		" and one scale"
	for _, one := range []struct {
		change func(*Pitch)
		bytes  func([]byte)
		want   string
	}{
		{func(p *Pitch) { p.Scales[1].Entries = 16385 }, nil, "scale 2 of the pitch block has" +
			" 16385 entries, 128 in an octave: a scale has at most 16384, and an octave 128" +
			" times a power of two"},
		{func(p *Pitch) { p.Scales[0].Octave = 384 }, nil, "scale 1 of the pitch block has" +
			" 400 entries, 384 in an octave: a scale has at most 16384, and an octave 128" +
			" times a power of two"},
		{func(p *Pitch) { p.Scales[0].Period = 268402688 }, nil, "scale 1 of the pitch block" +
			" has a period of 268402688 for entry 0: it has 1 to 268402687, which is 65536" +
			" times the period"},
		{func(p *Pitch) { p.Scales[1].Period = 1 << 31 }, nil, "scale 2 of the pitch block" +
			" has a period of 2147483648 for entry 0: it has 1 to 2147483647, which is 65536" +
			" times the period"},
		{func(p *Pitch) { p.Scales[1].Period = 0 }, nil, "scale 2 of the pitch block has a" +
			" period of 0 for entry 0: it has 1 to 2147483647, which is 65536 times the" +
			" period"},
		{nil, func(b []byte) { b[17] = 100 }, "the pitch block at 0 is outside the file"},
		{nil, func(b []byte) { b[17] = 0 }, "the pitch block has 0 pairs, and it has 1 at least"},
		{func(p *Pitch) { p.Pairs[0].Effect = 4 }, nil, "pair 1 of the pitch block is effect 4" +
			" and source 2, and it is an effect of 0 to 3 and a source of 1 to 5"},
		{func(p *Pitch) { p.Pairs[2].Source = 6 }, nil, "pair 3 of the pitch block is effect 1" +
			" and source 6, and it is an effect of 0 to 3 and a source of 1 to 5"},
		{nil, func(b []byte) { b[PitchHead+2] = 4 }, "pair 1 of the pitch block is target 35" +
			" with 3 levels, and it is 31 to 33 with 2 to 16, or 34 with 2 to 8"},
		{nil, func(b []byte) { b[PitchHead+19] = 9 }, "pair 3 of the pitch block is target 34" +
			" with 9 levels, and it is 31 to 33 with 2 to 16, or 34 with 2 to 8"},
		{func(p *Pitch) { p.Scales[1].Entries = 0 }, nil, "pair 3 of the pitch block is target" +
			" 34, whose scale has 0 entries"},
		{func(p *Pitch) { p.Pairs[1].Effect = 0 }, nil, "pairs 1 and 2 of the pitch block are" +
			" both effect 0 and source 2"},
		{func(p *Pitch) { p.Pairs[1], p.Pairs[2] = p.Pairs[2], p.Pairs[1] }, nil, "pairs 1 and" +
			" 3 of the pitch block are both source 2" + together},
		{func(p *Pitch) { p.Pairs[1].Levels = 2 }, nil, "pairs 1 and 2 of the pitch block are" +
			" both source 2" + together},
		{func(p *Pitch) { p.Pairs[1].Target = PitchBuzzer }, nil, "pairs 1 and 2 of the pitch" +
			" block are both source 2" + together},
		{nil, func(b []byte) { b[PitchHead+7] = 0 }, "the list of pair 1 is 0 detunes at 48 of" +
			" the pitch block, and it is 1 to 256 inside the block"},
		{nil, func(b []byte) { b[PitchHead+4] = 1 }, "the list of pair 1 is 2 detunes at 304 of" +
			" the pitch block, and it is 1 to 256 inside the block"},
		{nil, func(b []byte) { b[50], b[51] = 128, 0 }, "detune 1 of pair 1 is 32768 bytes" +
			" after the start of its list, and a list reaches 32767 bytes"},
		{nil, func(b []byte) { b[50] = 1 }, "detune 1 of pair 1 is outside the pitch block"},
		{nil, func(b []byte) { b[55]++ }, "detune 0 of pair 1 has an odd distance"},
	} {
		p := chords()
		if one.change != nil {
			one.change(&p)
		}
		block := p.Bytes()
		if one.bytes != nil {
			one.bytes(block)
		}
		for _, cuts := range []bool{false, true} {
			if _, err := ReadPitch(block, 0, len(block), 5, cuts); err == nil ||
				err.Error() != one.want {
				t.Errorf("the error is %v, not %q", err, one.want)
			}
		}
	}
}

// The detunes of a file can have bytes in common, and a bound tune has them
// apart. The reader calculates the size of that block, which has the same
// limits (SPEC.md 3.7). Here each source has 256 detunes of 16 levels, and
// each detune begins 2 bytes after the one before it.
func TestTheLimitsOfABlockWhoseDetunesOverlap(t *testing.T) {
	for _, one := range []struct {
		sources int
		want    string
	}{
		{3, ""},
		{4, "the pitch block of the tune has a detune 32768 bytes after the start of its list," +
			" and a list reaches 32767 bytes"},
		{8, "the pitch block of the tune is 69720 bytes, and a pitch block is 65535 bytes at" +
			" most"},
	} {
		lists := PitchHead + PitchPairBytes*one.sources
		detunes := lists + 512*one.sources
		block := make([]byte, detunes+512*one.sources+30)
		copy(block, chords().Bytes()[:16])
		PutWord(block, 16, one.sources)
		for i := range one.sources {
			pair := block[PitchHead+PitchPairBytes*i:]
			pair[1], pair[3] = byte(i+1), 16
			PutWord(pair, 4, lists+512*i)
			PutWord(pair, 6, 256)
			for k := range 256 {
				PutWord(block, lists+512*i+2*k, detunes-lists+2*k)
			}
		}
		got := ""
		if _, err := ReadPitch(block, 0, len(block), one.sources, false); err != nil {
			got = err.Error()
		}
		if got != one.want {
			t.Errorf("%d sources: the error is %q, not %q", one.sources, got, one.want)
		}
	}
}

// The table of BINARIES.md 1.6 has the bytes of these sources.
func TestTheBytesOfAPitchSource(t *testing.T) {
	sine := func(rows int) []int {
		var out []int
		for i := range rows {
			out = append(out, int(math.RoundToEven(8+7*math.Sin(2*math.Pi*float64(i)/float64(rows)))))
		}
		return ranked(out)
	}
	line := make([]int, 16)
	for i := range line {
		line[i] = 15 - i
	}
	text, err := os.ReadFile("../../../doc/BINARIES.md")
	if err != nil {
		t.Fatal(err)
	}
	for _, one := range []struct {
		name   string
		levels []int
		buzzer bool
	}{
		{"Four steps", []int{3, 3, 2, 2, 1, 1, 0, 0}, false},
		{"A falling line", line, false},
		{"A sine", sine(32), false},
		{"A sine", sine(64), false},
		{"Target 34", []int{1, 3, 0, 2}, true},
	} {
		row, numbers := pitchRow, map[int]bool{}
		if one.buzzer {
			row = pitchShapeRow
		}
		for _, level := range one.levels {
			numbers[level] = true
		}
		want := fmt.Sprintf("| %s | %d | %d | %s | %s |", one.name, len(one.levels), len(numbers),
			thousands(pitchSource+pitchParts(one.levels, len(numbers), one.buzzer)),
			thousands(2*row*len(one.levels)+pitchRecord+row-2))
		if !strings.Contains(string(text), want+"\n") {
			t.Errorf("BINARIES.md 1.6 has another row than %s", want)
		}
	}
}

// BINARIES.md 1.6 has the bytes of a pair for each set of flags, with a source
// of 32 rows.
func TestTheBytesOfAPairByItsFlags(t *testing.T) {
	text, err := os.ReadFile("../../../doc/BINARIES.md")
	if err != nil {
		t.Fatal(err)
	}
	for _, one := range []struct {
		bits   string
		chains int
		pair   PitchPair
	}{
		{"None", 2, PitchPair{}},
		{"15", 2, PitchPair{Cuts: true}},
		{"15 and 14", 2, PitchPair{Cuts: true, Waits: true}},
		{"15, 14 and 13", 3, PitchPair{Cuts: true, Waits: true, Again: true}},
	} {
		head := strconv.Itoa(one.pair.head(pitchRow))
		if !one.pair.Cuts {
			head = "w"
		}
		want := fmt.Sprintf("| %s | %d | %s | %s |\n", one.bits, one.chains, head,
			thousands(one.chains*(one.pair.head(pitchRow)+32*pitchRow)+pitchRow+pitchCutRecord-2))
		if !strings.Contains(string(text), want) {
			t.Errorf("BINARIES.md 1.6 has another row than %s", want)
		}
	}
}

// The parts of a source in BINARIES.md 1.6 have together the bytes that the
// player needs for it, for sources with random levels.
func TestThePartsOfAPitchSource(t *testing.T) {
	text, err := os.ReadFile("../../../doc/BINARIES.md")
	if err != nil {
		t.Fatal(err)
	}
	for _, want := range []string{
		fmt.Sprintf("\n| Each pair in version 12 | 2wR + w + %d |\n", pitchRecord-2),
		fmt.Sprintf("\n| Each pair in version 13 | n(h + wR) + w + %d |\n", pitchCutRecord-2),
	} {
		if !strings.Contains(string(text), want) {
			t.Errorf("BINARIES.md 1.6 does not have the row %q", want)
		}
	}
	part := func(label string) []int {
		var out []int
		_, cell, _ := strings.Cut(string(text), "\n| "+label+" | ")
		cell, _, _ = strings.Cut(cell, "\n")
		for _, number := range regexp.MustCompile("[0-9]+").FindAllString(cell, -1) {
			value, _ := strconv.Atoi(number)
			out = append(out, value)
		}
		return out
	}
	fixed, levels, row := part("Fixed"), part("Levels of the rows"), part("Each row")
	writes := part("Each row that writes its period")
	other := part("Each row with another level than the row before")
	level := part("Each of the N levels (SPEC.md 3.7.3)")
	two := part("Each two levels in two rows that follow each other")
	group := part("Each 16 of these, and those left over")
	if counts := []int{len(fixed), len(levels), len(row), len(writes), len(other), len(level),
		len(two), len(group)}; !reflect.DeepEqual(counts, []int{1, 1, 3, 1, 1, 2, 5, 4}) {
		t.Fatalf("the parts in BINARIES.md 1.6 have %v numbers", counts)
	}
	random := rand.New(rand.NewPCG(1, 6))
	for range 2000 {
		buzzer := random.IntN(2)
		count := 2 + random.IntN([]int{15, 7}[buzzer])
		source := make([]int, 2+random.IntN(63))
		most := 1 + random.IntN(count)
		for i := range source {
			source[i] = random.IntN(most)
		}
		size := fixed[0] + (len(source)+levels[0]+1)/2*2 + len(source)*row[buzzer]
		one := slices.Min(source) == slices.Max(source)
		rows, pairs := make([]int, count), map[[2]int]bool{}
		for i, now := range source {
			before := source[(i+len(source)-1)%len(source)]
			if now != before || buzzer == 1 || one && i == 0 {
				rows[now]++
				size += writes[0]
			}
			if now != before {
				size += other[0]
				pairs[[2]int{min(now, before), max(now, before)}] = true
			}
		}
		for _, n := range rows {
			if n == 1 {
				size += level[1]
			} else {
				size += level[0]
			}
		}
		for pair := range pairs {
			size += two[0] + buzzer*two[1]
			if pair[1]-pair[0] >= two[4] {
				size += two[3]
			}
		}
		for left := len(pairs); left > 0; left -= group[3] {
			size += group[0]
			if left != group[2] && left < group[3] {
				size += group[1]
			}
		}
		if want := pitchSource + pitchParts(source, count, buzzer == 1); size != want {
			t.Fatalf("the parts of %v with %d levels are %d bytes, and the player needs %d",
				source, count, size, want)
		}
	}
}

// The example of SPEC.md 3.7.4 has the words of this detune, which are the last
// bytes of the block.
func TestTheWordsOfADetuneAreInTheSpecification(t *testing.T) {
	p := chords()
	p.Pairs = []PitchPair{{Effect: 0, Source: 1, Target: PitchTarget, Levels: 4}}
	p.Lists = [][]int{{0}}
	p.Detunes = [][]int{{-12, -4, 4, 12}}
	block := p.Bytes()
	entries, words := "| Entries from the note |", "| Word |"
	for k := range 4 {
		entries += fmt.Sprintf(" %d |", p.Detunes[0][3-k])
		words += fmt.Sprintf(" %d |", int16(GetWord(block, len(block)-8+2*k)))
	}
	text, err := os.ReadFile("../../../doc/SPEC.md")
	if err != nil {
		t.Fatal(err)
	}
	if want := entries + "\n" + words + "\n"; !strings.Contains(string(text), want) {
		t.Errorf("SPEC.md 3.7.4 has another example than %s", want)
	}
}

// A level without a row has 8 bytes. In a tone source with one level, row 0
// writes the period, which has the 8 bytes of a row and the 10 of a level. A
// source for the buzzer writes it in each row.
func TestTheBytesOfALevelWithoutARow(t *testing.T) {
	for _, one := range []struct {
		levels      []int
		count, want int
		buzzer      bool
	}{
		{[]int{0, 2, 2, 0}, 3, 126, false},
		{[]int{0, 2, 2, 0}, 4, 134, false},
		{[]int{1, 1}, 2, 52, false},
		{[]int{1, 1}, 3, 60, false},
		{[]int{1, 1}, 2, 74, true},
	} {
		if got := pitchParts(one.levels, one.count, one.buzzer); got != one.want {
			t.Errorf("the rows %v of %d levels, buzzer %t: %d bytes, not %d", one.levels,
				one.count, one.buzzer, got, one.want)
		}
	}
}

// ranked replaces each level by the number of lower ones.
func ranked(levels []int) []int {
	var out []int
	for _, level := range levels {
		lower := map[int]bool{}
		for _, other := range levels {
			if other < level {
				lower[other] = true
			}
		}
		out = append(out, len(lower))
	}
	return out
}

func thousands(n int) string {
	if n < 1000 {
		return fmt.Sprint(n)
	}
	return fmt.Sprintf("%d,%03d", n/1000, n%1000)
}
