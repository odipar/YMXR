package sndh

// The pitch block of a bound tune with pitch tables (BINARIES.md 8). From the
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

// PitchRows is the most rows of a pitch table. The player has a word for the
// distance between two of its handlers.
const PitchRows = 256

// LoadPitch is the most cycles that a tick on a pitch target needs.
const LoadPitch = 168

// The sizes of the player's data (68k/player/pitch.S).
const (
	pitchOctave = 2048 // the octave from which init makes the table
	pitchHead   = 60   // the header of a chain
	pitchRow    = 64   // the handler of a row
	pitchList   = 12   // the header of the pitch block
	pitchIndex  = 512  // the index of the depths
	pitchLevels = 32   // the distances of the levels for a depth
)

// Pitched is a chain: a source, on an effect and a voice.
type Pitched struct {
	Source, Effect, Voice int
}

// PitchUse has the parts of the pitch table that a tune uses: the chains, the
// depths, and the first and the last entry of the table of periods.
type PitchUse struct {
	Chains      []Pitched
	Depths      []int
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
	target := [4]int{}
	source := [4]int{}
	chains := map[Pitched]bool{}
	voices := map[[2]int]int{}
	depths := map[int]bool{}
	columns := ymxr.TableColumns(tune.Table)
	rows := tune.Table.Rows()
	// The second pass is for the effects with which the loop begins.
	for at := 0; at < 2*rows; at++ {
		row := at % rows
		for i := range target {
			if one := int(columns[ymxr.Effect+4*i][row]); one&0x80 != 0 {
				target[i] = one & 0x7F
			}
			starts := false
			if one := int(columns[ymxr.Effect+4*i+1][row]); one&0x80 != 0 {
				source[i] = one & 0x7F
				starts = source[i] != 0
			}
			voice := target[i] - ymxr.PitchTarget
			if voice < 0 || voice > 2 || source[i] == 0 {
				continue
			}
			coarse := int(columns[2*voice+1][row])
			if coarse&ymxr.PitchPosition == 0 {
				if starts {
					return use, fmt.Errorf("row %d starts source %d on a pitch target without"+
						" a position (SPEC.md 9.2)", row, source[i])
				}
				continue
			}
			if source[i] > len(tune.Sources) {
				return use, fmt.Errorf("row %d starts source %d, and the tune has %d", row,
					source[i], len(tune.Sources))
			}
			if rows := tune.Sources[source[i]-1].Rows(); rows > PitchRows {
				return use, fmt.Errorf("source %d has %d rows, and a pitch table has at most %d",
					source[i], rows, PitchRows)
			}
			chain := Pitched{source[i], i, voice}
			if !chains[chain] {
				pair := [2]int{source[i], i}
				if before, found := voices[pair]; found {
					return use, fmt.Errorf("row %d: source %d plays on voice %d with effect"+
						" %d, and on voice %d before", row, source[i], voice, i, before)
				}
				voices[pair] = voice
				chains[chain] = true
				use.Chains = append(use.Chains, chain)
			}
			depth := int(columns[ymxr.DepthColumnOf(tune.Effects, voice)][row])
			if !depths[depth] {
				depths[depth] = true
				use.Depths = append(use.Depths, depth)
			}
			// The play call reads an entry for each level of the source.
			position := coarse&15<<8 | int(columns[2*voice][row])
			for _, level := range tune.Sources[source[i]-1].Column(0) {
				entry := PitchEntry(position, depth, int(level&15))
				use.First = min(use.First, entry)
				use.Last = max(use.Last, entry)
			}
		}
	}
	if len(use.Chains) == 0 {
		use.First, use.Last = 0, 0
	}
	return use, nil
}

// chainBytes returns the most bytes of a chain for these levels, with the
// padding before its first row.
func chainBytes(levels []byte) int {
	n := len(levels)
	// The parts of the two routines that every chain has.
	first, second := 20+2+68+12, 4+2
	used := [16]bool{}
	flat := true
	for _, one := range levels {
		flat = flat && one&15 == levels[0]&15
	}
	for i, one := range levels {
		level, before := one&15, levels[(i+n-1)%n]&15
		used[level] = true
		// If all rows have one level, row 0 writes the period.
		if level == before && !(flat && i == 0) {
			continue
		}
		writes := 4
		if level > before {
			writes = 8
		}
		first += 2*writes + 4 + 6 + 2*22
		second += writes + 20 + 4
	}
	for _, one := range used {
		if one {
			first += 12 + 38
			second += 8
		} else {
			first += 4
			second += 4
		}
	}
	return pitchHead + first + second + 255 + copyBytes(levels)
}

// copyBytes returns the bytes of the two copies of the handlers of a chain.
func copyBytes(levels []byte) int {
	return 2 * ((pitchRow*len(levels) + 255) &^ 255)
}

// pitchBlock returns the pitch block of a tune whose reader has a state block
// of this size, and the size of the area that init fills after that block.
func pitchBlock(tune ymxr.File, state int) ([]byte, int, error) {
	use, err := PitchUseOf(tune)
	if err != nil {
		return nil, 0, err
	}
	entries := use.Last - use.First + 1
	area, most := pitchIndex+pitchLevels*len(use.Depths)+16*len(tune.Sources), 0
	for _, chain := range use.Chains {
		levels := tune.Sources[chain.Source-1].Column(0)
		area += chainBytes(levels)
		most = max(most, copyBytes(levels))
	}
	area = max(area, pitchOctave) + 2*entries
	// The two copies of a chain are in one block of 65,536 bytes. Copies that
	// would cross the end of a block begin at the next one.
	ends := 1
	for (area+ends*most)>>16 >= ends {
		ends++
	}
	area += ends * most
	block := make([]byte, pitchList, pitchList+4*len(use.Chains)+len(use.Depths))
	ymxr.PutWord(block, 0, len(use.Chains))
	ymxr.PutWord(block, 2, use.First&0xFFFF)
	ymxr.PutWord(block, 4, entries)
	ymxr.PutWord(block, 6, len(use.Depths))
	ymxr.PutLong(block, 8, state)
	for _, chain := range use.Chains {
		block = append(block, byte(chain.Source), byte(chain.Effect), byte(chain.Voice), 0)
	}
	for _, depth := range use.Depths {
		block = append(block, byte(depth))
	}
	return block, ymxr.Align(area), nil
}
