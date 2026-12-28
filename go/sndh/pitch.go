package sndh

// The pitch block of a bound tune with pitch tables (BINARIES.md 7). From the
// rows of the tune it has everything that init needs to make the table of
// periods and the chains: which part of the table the tune uses, and which
// sources play on which effect and voice.

import (
	"fmt"

	"github.com/odipar/ymxr/go/ymxr"
)

// BoundPitch is the version of a bound tune with a pitch block. The offset of
// the block is at BoundPitchAt, and the source index comes after it.
const (
	BoundPitch   = 0x000C
	BoundPitchAt = 24
)

// CorePitch is the flag of the core with the pitch table.
const CorePitch = 1 << 8

// LoadPitch is the most cycles that a tick on a pitch target needs.
const LoadPitch = 168

// The sizes of the player's data (68k/player/pitch.S).
const (
	pitchOctave = 2048 // the octave from which init makes the table
	pitchHead   = 80   // the header of a chain
	pitchRow    = 64   // the handler of a row
	pitchList   = 12   // the header of the pitch block
)

// Pitched is a chain: a source, on an effect and a voice.
type Pitched struct {
	Source, Effect, Voice int
}

// PitchUse is what a tune uses of the pitch table: the chains, and the first
// and the last entry of the table of periods.
type PitchUse struct {
	Chains      []Pitched
	First, Last int
}

// PitchStep returns the distance of two levels at a depth, in 1/65,536 of a
// byte of the table. It is D x 3.047619 bytes: an entry is 2 bytes and
// 1/1,024 of an octave, and a level is D / 672 of an octave (SPEC.md 9.2).
func PitchStep(depth int) int {
	return depth*3<<16 + depth*3121
}

// PitchEntry returns the entry of the table for a level at a position and a
// depth, with the same steps as the player.
func PitchEntry(position, depth, level int) int {
	step := PitchStep(depth)
	return ((4*position)<<16 + 1<<16 - 8*step + level*step) >> 17
}

// PitchUseOf plays the rows of a tune and returns what they use.
func PitchUseOf(tune ymxr.File) (PitchUse, error) {
	use := PitchUse{First: 1 << 30, Last: -1 << 30}
	type effect struct{ voice, source, depth int }
	effects := [4]effect{{voice: -1}, {voice: -1}, {voice: -1}, {voice: -1}}
	position := [3]int{-1, -1, -1}
	known := map[Pitched]bool{}
	voices := map[[2]int]int{}
	columns := ymxr.TableColumns(tune.Table)
	at := func(row, column int) int { return int(columns[column][row]) }
	// The second pass is for the values with which the loop begins.
	for pass := 0; pass < 2; pass++ {
		for row := 0; row < tune.Table.Rows(); row++ {
			for v := range position {
				if coarse := at(row, 2*v+1); coarse&ymxr.PitchPosition != 0 {
					position[v] = coarse&15<<8 | at(row, 2*v)
				}
			}
			for i := range effects {
				one := &effects[i]
				if target := at(row, ymxr.Effect+4*i); target&0x80 != 0 {
					one.voice = target&0x7F - ymxr.PitchTarget
					if one.voice < 0 || one.voice > 2 {
						one.voice = -1
					}
				}
				if one.voice < 0 {
					continue
				}
				one.depth = at(row, ymxr.DepthColumnOf(tune.Effects, i))
				if source := at(row, ymxr.Effect+4*i+1); source&0x80 != 0 {
					one.source = source & 0x7F
				}
				if one.source == 0 || position[one.voice] < 0 {
					continue
				}
				if one.source > len(tune.Sources) {
					return use, fmt.Errorf("row %d starts source %d, and the tune has %d", row,
						one.source, len(tune.Sources))
				}
				chain := Pitched{one.source, i, one.voice}
				if !known[chain] {
					pair := [2]int{one.source, i}
					if voice, found := voices[pair]; found {
						return use, fmt.Errorf("row %d: source %d plays on voice %d with effect"+
							" %d, and on voice %d before", row, one.source, one.voice, i, voice)
					}
					voices[pair] = one.voice
					known[chain] = true
					use.Chains = append(use.Chains, chain)
				}
				// Init makes a value for each of the 16 levels.
				for _, level := range []int{0, 15} {
					entry := PitchEntry(position[one.voice], one.depth, level)
					use.First = min(use.First, entry)
					use.Last = max(use.Last, entry)
				}
			}
		}
	}
	if len(use.Chains) == 0 {
		use.First, use.Last = 0, 0
	}
	return use, nil
}

// chainBytes returns the size of a chain for these levels, without the
// padding before its first row.
func chainBytes(levels []byte) int {
	n := len(levels)
	size := pitchHead + 2*pitchRow*n
	fill, coarse := 2, 2+4
	used := [16]bool{}
	for i, one := range levels {
		level, before := one&15, levels[(i+n-1)%n]&15
		two := levels[(i+n-1)%n]&15 > levels[(i+2*n-2)%n]&15
		used[level] = true
		switch {
		case level > before:
			fill += 8
		case level < before:
			fill += 4
		default:
			continue
		}
		coarse += 6 + 22
		if two {
			coarse += 4
		}
	}
	for _, one := range used {
		if one {
			fill += 10 + 8 + 2
		} else {
			fill += 2 + 2
		}
	}
	return size + ymxr.Align(fill+coarse)
}

// pitchBlock returns the pitch block of a tune whose reader has a state block
// of this size, and the size of the area that init fills after that block.
func pitchBlock(tune ymxr.File, state int) ([]byte, int, error) {
	use, err := PitchUseOf(tune)
	if err != nil {
		return nil, 0, err
	}
	entries := use.Last - use.First + 1
	index := 16 * len(tune.Sources)
	area, most := index, 0
	for _, chain := range use.Chains {
		size := pitchRow + chainBytes(tune.Sources[chain.Source-1].Column(0))
		area += size
		most = max(most, size)
	}
	// The two copies of a chain are in one block of 65,536 bytes. A chain that
	// would cross the end of a block begins at the next one.
	area += most * (area>>16 + 1)
	area = max(area, pitchOctave) + 2*entries
	block := make([]byte, pitchList+4*len(use.Chains))
	ymxr.PutWord(block, 0, len(use.Chains))
	ymxr.PutWord(block, 2, use.First&0xFFFF)
	ymxr.PutWord(block, 4, entries)
	ymxr.PutLong(block, 8, state)
	for i, chain := range use.Chains {
		at := pitchList + 4*i
		block[at], block[at+1], block[at+2] = byte(chain.Source), byte(chain.Effect), byte(chain.Voice)
	}
	return block, ymxr.Align(area), nil
}
