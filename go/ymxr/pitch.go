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

// PitchTarget is the first pitch target, that of voice A. 29 and 30 are those
// of voices B and C.
const PitchTarget = 28

// PitchEnvelope is the target of a source for the envelope, less PitchTarget. A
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
//	20      8N     the pairs: the effect, the source, the voice, the number of
//	               levels; a word with the offset of its list from the first
//	               byte of the block; and a word with the number of its maps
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
	lists, maps := map[int]int{}, map[int]int{}
	for i := 0; i < pairs; i++ {
		one := block[PitchHead+PitchPairBytes*i:]
		pair := PitchPair{Effect: int(one[0]), Source: int(one[1]), Voice: int(one[2]),
			Levels: int(one[3])}
		if pair.Effect > 3 || pair.Source < 1 || pair.Source > 127 ||
			pair.Voice > PitchEnvelope || pair.Levels < 2 || pair.Levels > 16 {
			return Pitch{}, fmt.Errorf("pair %d has effect %d, source %d, voice %d and %d levels",
				i+1, pair.Effect, pair.Source, pair.Voice, pair.Levels)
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
// bytes of a row of a chain, and those of the record of a pair.
const (
	pitchRow    = 64
	pitchRecord = 20
)

// Room returns the bytes that the player needs in its workspace for the tables
// of periods and the pairs. The rows of the two chains of a pair do not cross a
// multiple of 65,536, for which there is room for the longest pair once more.
func (p Pitch) Room(sources []*dtx.Table) int {
	room := Align(2 * (p.Tables[0].Entries + p.Tables[1].Entries))
	longest := 0
	for _, pair := range p.Pairs {
		envelope := pair.Voice == PitchEnvelope
		levels := levelsOf(sources[pair.Source-1], envelope)
		chain := pitchChain(levels, envelope)
		// the address of the rows, the levels with three more, and a multiple
		// of pitchRow
		room += 4 + len(levels) + 3 + pitchRow + 2*chain + pitchRecord
		longest = max(longest, chain+pitchRow*len(levels))
	}
	return Align(room + longest)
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

// pitchChain returns the bytes of one chain with its fill, a multiple of
// pitchRow.
func pitchChain(levels []int, envelope bool) int {
	type step struct{ low, high int }
	size := pitchRow*len(levels) + 2
	seen, steps := map[int]bool{}, map[step]bool{}
	before := func(row, back int) int {
		return levels[(row-back+2*len(levels))%len(levels)]
	}
	for row, level := range levels {
		if !seen[level] {
			seen[level] = true
			size += 4
		}
		last := before(row, 1)
		if last == level && !envelope {
			continue
		}
		// the writes of the row, and the aims at it in the row before
		size += 8 + 6
		if level > last && !envelope {
			size += 4
		}
		if before(row, 2) < last && !envelope {
			size += 6
		}
		if last == level {
			continue
		}
		one := step{min(level, last), max(level, last)}
		if !steps[one] {
			steps[one] = true
			size += 16
			if one.high-one.low > 1 {
				size += 2
			}
		}
	}
	return (size + pitchRow - 1) &^ (pitchRow - 1)
}
