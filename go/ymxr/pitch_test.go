package ymxr

import (
	"fmt"
	"math"
	"os"
	"reflect"
	"strings"
	"testing"
)

// chords is a block with two sources. The first has a pair on two effects, and
// the second is for the envelope.
func chords() Pitch {
	return Pitch{
		Tables: [2]PitchTable{{Period: 1000 << 16, Entries: 400, Steps: 1024},
			{Period: 40 << 16, Entries: 90, Steps: 128}},
		Pairs: []PitchPair{{Effect: 0, Source: 2, Voice: 0, Levels: 3, List: 0},
			{Effect: 2, Source: 2, Voice: 1, Levels: 3, List: 0},
			{Effect: 1, Source: 5, Voice: PitchEnvelope, Levels: 2, List: 1}},
		Lists: [][]int{{0, 1}, {2}},
		Maps:  [][]int{{40, -20, -60}, {0, 0, 0}, {12, 30}},
	}
}

func TestAPitchBlockReadsBack(t *testing.T) {
	block := chords().Bytes()
	read, err := ReadPitch(block, 0, len(block))
	if err != nil || !reflect.DeepEqual(read, chords()) {
		t.Fatalf("the block reads as %v, %v", read, err)
	}
}

// The pairs of a source share the code of its fill, so they are next to each
// other, with the same number of levels and one kind of target.
func TestThePairsOfAPitchSourceAreTogether(t *testing.T) {
	for name, change := range map[string]func(*Pitch){
		"place":  func(p *Pitch) { p.Pairs[1], p.Pairs[2] = p.Pairs[2], p.Pairs[1] },
		"levels": func(p *Pitch) { p.Pairs[1].Levels = 2 },
		"target": func(p *Pitch) { p.Pairs[1].Voice = PitchEnvelope },
	} {
		p := chords()
		change(&p)
		block := p.Bytes()
		if _, err := ReadPitch(block, 0, len(block)); err == nil ||
			!strings.Contains(err.Error(), "of that source has another place") {
			t.Errorf("a pair with another %s: %v", name, err)
		}
	}
}

func TestAPairIsInTheBlockOnce(t *testing.T) {
	p := chords()
	p.Pairs[1].Effect = 0
	block := p.Bytes()
	_, err := ReadPitch(block, 0, len(block))
	if want := "pairs 1 and 2 are both effect 0 and source 2"; err == nil || err.Error() != want {
		t.Fatalf("the error is %v, not %q", err, want)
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
	text, err := os.ReadFile("../../doc/BINARIES.md")
	if err != nil {
		t.Fatal(err)
	}
	for _, one := range []struct {
		name     string
		levels   []int
		envelope bool
	}{
		{"Four steps", []int{3, 3, 2, 2, 1, 1, 0, 0}, false},
		{"A falling line", line, false},
		{"A sine", sine(32), false},
		{"A sine", sine(64), false},
		{"Target 34", []int{1, 3, 0, 2}, true},
	} {
		row, numbers := pitchRow, map[int]bool{}
		if one.envelope {
			row = pitchShapeRow
		}
		for _, level := range one.levels {
			numbers[level] = true
		}
		want := fmt.Sprintf("| %s | %d | %d | %s | %s |", one.name, len(one.levels), len(numbers),
			thousands(pitchSource+pitchParts(one.levels, one.envelope)),
			thousands(2*row*len(one.levels)+pitchRecord+row-2))
		if !strings.Contains(string(text), want+"\n") {
			t.Errorf("BINARIES.md 1.6 has another row than %s", want)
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
