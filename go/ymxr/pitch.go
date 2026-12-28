package ymxr

import (
	"fmt"

	"github.com/odipar/dtx/go/dtx"
)

// Pitches means that the table has the twelve pitch columns, and the file a
// pitch block (a proposal, SPEC.md 8.11). Like Syncs, the bit is above the
// effects byte of the file, where the version marks it.
const Pitches = 0x2000

// PitchColumns is the number of pitch columns: for each effect the number of
// a map, and the position of the note, the high byte and the low one.
const PitchColumns = 12

// PitchTarget is the first pitch target, that of voice A. 32 and 33 are those
// of voices B and C. YMXS has 28 to 30 for a voice with a sync.
const PitchTarget = 31

// PitchEnvelope is target 34, a source for the envelope, less PitchTarget. A
// row has the shape in bits 3 to 0, and the level in bits 6 to 4.
const PitchEnvelope = 3

// PitchHead is the size of a pitch block without its pairs, lists and maps,
// and PitchPairBytes that of a pair.
const (
	PitchHead      = 20
	PitchPairBytes = 8
)

// HasPitch reports whether the table has the pitch columns.
func HasPitch(effects int) bool {
	return effects&Pitches != 0
}

// PitchPair is a source of levels on an effect, for which the player has a
// handler in each row. Levels is the number of its levels, and List the list
// with its maps.
type PitchPair struct {
	Effect, Source, Voice, Levels, List int
}

// PitchTable is a table of periods. Entry k is period 0 times 2^(-k/S),
// rounded.
//
//	offset  bytes  what it is
//	0       4      period 0, 16.16 fixed point
//	4       2      the number of entries, or 0 if no source reads the table
//	6       2      S, the number of entries in an octave, 128 times a power of
//	               two
type PitchTable struct {
	Period, Entries, Steps int
}

// Pitch is the pitch block of a tune.
//
//	offset  bytes  what it is
//	0       8      the table of periods of the voices
//	8       8      that of the envelope
//	16      2      N, the number of pairs
//	18      2      0, and in a bound tune the size of the block
//	20      8N     the pairs, those of a source next to each other: the effect,
//	               the source, the voice, the number of levels; a word with
//	               the offset of its list from the first byte of the block;
//	               and a word with the number of its maps
//	        ..     the lists: a word for each map, its offset from the first
//	               byte of the list
//	        ..     the maps: a word for each level
//
// The first word of a map is the distance of the highest level of the source
// from the position of the note, in bytes of its table of periods. Each other
// word is that of the next lower level from the level before it, which is 0 or
// less for a voice.
type Pitch struct {
	Tables [2]PitchTable
	Pairs  []PitchPair
	Lists  [][]int
	Maps   [][]int
}

// Bytes returns the block.
func (p Pitch) Bytes() []byte {
	here := PitchHead + PitchPairBytes*len(p.Pairs)
	listAt := make([]int, len(p.Lists))
	for i, list := range p.Lists {
		listAt[i] = here
		here += 2 * len(list)
	}
	mapAt := make([]int, len(p.Maps))
	for i, one := range p.Maps {
		mapAt[i] = here
		here += 2 * len(one)
	}
	out := make([]byte, here)
	for i, one := range p.Tables {
		PutLong(out, 8*i, one.Period)
		PutWord(out, 8*i+4, one.Entries)
		PutWord(out, 8*i+6, one.Steps)
	}
	PutWord(out, 16, len(p.Pairs))
	for i, one := range p.Pairs {
		at := PitchHead + PitchPairBytes*i
		copy(out[at:], []byte{byte(one.Effect), byte(one.Source), byte(one.Voice),
			byte(one.Levels)})
		PutWord(out, at+4, listAt[one.List])
		PutWord(out, at+6, len(p.Lists[one.List]))
	}
	for i, list := range p.Lists {
		for k, one := range list {
			PutWord(out, listAt[i]+2*k, mapAt[one]-listAt[i])
		}
	}
	for i, one := range p.Maps {
		for k, step := range one {
			PutWord(out, mapAt[i]+2*k, step&0xFFFF)
		}
	}
	return out
}

// PitchEntries is the most entries of the table of periods: the
// play call reads it at a signed word of bytes.
const PitchEntries = 16384

// isPitchSteps reports whether an octave of the table of periods can have this
// number of entries, 128 times a power of two.
func isPitchSteps(steps int) bool {
	return steps >= 128 && steps&(steps-1) == 0
}

// ReadPitch reads the block at at. It ends before end.
func ReadPitch(file []byte, at, end int) (Pitch, error) {
	if at < 0 || at+PitchHead > end || end > len(file) {
		return Pitch{}, fmt.Errorf("the pitch block at %d is outside the file", at)
	}
	block := file[at:end]
	var out Pitch
	for i := range out.Tables {
		one := PitchTable{Period: GetLong(block, 8*i), Entries: GetWord(block, 8*i+4),
			Steps: GetWord(block, 8*i+6)}
		if one.Entries > PitchEntries || one.Entries > 0 && !isPitchSteps(one.Steps) {
			return Pitch{}, fmt.Errorf("table of periods %d has %d entries, %d in an octave",
				i+1, one.Entries, one.Steps)
		}
		out.Tables[i] = one
	}
	pairs := GetWord(block, 16)
	if PitchHead+PitchPairBytes*pairs > len(block) {
		return Pitch{}, fmt.Errorf("the pitch block has %d pairs, and ends before the last",
			pairs)
	}
	lists, maps, of := map[int]int{}, map[int]int{}, map[int]int{}
	for i := 0; i < pairs; i++ {
		one := block[PitchHead+PitchPairBytes*i:]
		pair := PitchPair{Effect: int(one[0]), Source: int(one[1]), Voice: int(one[2]),
			Levels: int(one[3])}
		if pair.Effect > 3 || pair.Source < 1 || pair.Source > 127 ||
			pair.Voice > PitchEnvelope || pair.Levels < 2 || pair.Levels > 16 {
			return Pitch{}, fmt.Errorf("pair %d has effect %d, source %d, voice %d and %d levels",
				i+1, pair.Effect, pair.Source, pair.Voice, pair.Levels)
		}
		// the pairs of a source share the code of its fill
		if last, known := of[pair.Source]; known && (last != i-1 ||
			out.Pairs[last].Levels != pair.Levels ||
			(out.Pairs[last].Voice == PitchEnvelope) != (pair.Voice == PitchEnvelope)) {
			return Pitch{}, fmt.Errorf("pair %d has source %d, and pair %d of that source has"+
				" another place, number of levels or kind of target", i+1, pair.Source, last+1)
		}
		of[pair.Source] = i
		for k, one := range out.Pairs {
			if one.Source == pair.Source && one.Effect == pair.Effect {
				return Pitch{}, fmt.Errorf("pairs %d and %d are both effect %d and source %d",
					k+1, i+1, pair.Effect, pair.Source)
			}
		}
		if out.Tables[pair.Voice/PitchEnvelope].Entries == 0 {
			return Pitch{}, fmt.Errorf("pair %d has voice %d, and its table of periods is empty",
				i+1, pair.Voice)
		}
		from, count := GetWord(one, 4), GetWord(one, 6)
		if from+2*count > len(block) {
			return Pitch{}, fmt.Errorf("the list of pair %d is outside the pitch block", i+1)
		}
		number, known := lists[from]
		if !known {
			var list []int
			for k := 0; k < count; k++ {
				mapAt := from + GetWord(block, from+2*k)
				if mapAt+2*pair.Levels > len(block) {
					return Pitch{}, fmt.Errorf("map %d of pair %d is outside the pitch block",
						k, i+1)
				}
				if _, known := maps[mapAt]; !known {
					maps[mapAt] = len(out.Maps)
					var steps []int
					for v := 0; v < pair.Levels; v++ {
						steps = append(steps, int(int16(GetWord(block, mapAt+2*v))))
					}
					out.Maps = append(out.Maps, steps)
				}
				list = append(list, maps[mapAt])
			}
			number = len(out.Lists)
			lists[from] = number
			out.Lists = append(out.Lists, list)
		}
		pair.List = number
		out.Pairs = append(out.Pairs, pair)
	}
	return out, nil
}

// The parts of the workspace of a pitch block, as in 68k/player/pitch.S: the
// bytes of a handler for a voice and of one for the envelope, those of the
// record of a pair, and the addresses of the pairs of a source.
const (
	pitchRow      = 32
	pitchShapeRow = 64
	pitchRecord   = 42
	pitchSource   = 16
)

// Room returns the bytes that the player needs in its workspace for the tables
// of periods, the sources and the pairs. A chain does not cross a multiple of
// 65,536, so there is room for the longest one once more for each of these.
func (p Pitch) Room(sources []*dtx.Table) int {
	room := Align(2 * (p.Tables[0].Entries + p.Tables[1].Entries))
	longest, last := 0, 0
	for _, pair := range p.Pairs {
		envelope := pair.Voice == PitchEnvelope
		levels := levelsOf(sources[pair.Source-1], envelope)
		row := pitchRow
		if envelope {
			row = pitchShapeRow
		}
		if pair.Source != last {
			last = pair.Source
			room += pitchSource + pitchParts(levels, envelope)
		}
		chain := row * len(levels)
		room += row - 2 + 2*chain + pitchRecord
		longest = max(longest, chain)
	}
	return Align(room + longest*(room>>16+1))
}

// levelsOf returns the levels of a source, without the marker. A row for the
// envelope has its level above the shape.
func levelsOf(source *dtx.Table, envelope bool) []int {
	var out []int
	for _, one := range source.Column(0) {
		level := int(one) &^ Mark
		if envelope {
			level >>= 4
		}
		out = append(out, level)
	}
	return out
}

// pitchParts returns the bytes of the parts that the pairs of a source share:
// its levels with three more, the list of the rows, the fill and the short
// fill.
func pitchParts(levels []int, envelope bool) int {
	units := len(levels)
	if envelope {
		units *= pitchShapeRow / pitchRow
	}
	size := (len(levels)+4)&^1 + 4 + 4*units
	type step struct{ low, high int }
	halves, steps := map[int]int{}, map[step]bool{}
	for row, level := range levels {
		last := levels[(row+len(levels)-1)%len(levels)]
		if last != level || envelope {
			halves[level]++
			size += 8 // the two halves of the row, in the fill
		}
		if last == level {
			continue
		}
		size += 4 // its change
		one := step{min(level, last), max(level, last)}
		if steps[one] {
			continue
		}
		steps[one] = true
		size += 4 + 6 // the comparison, and the test of its bit
		if envelope {
			size += 2
		}
		if one.high-one.low > 1 {
			size += 4
		}
	}
	for _, rows := range halves {
		size += 4 + 2 // the period, in the fill and the short fill
		if rows == 1 {
			size += 4
		} else {
			size += 2 + 4*rows
		}
	}
	for left := len(steps); left > 0; left -= 16 {
		size += 22 // the mask of a group of comparisons
		if left < 16 && left != 8 {
			size += 2 // its shift
		}
	}
	return size + 4 + 2 + 2 // the list for the caller, and the two returns
}
