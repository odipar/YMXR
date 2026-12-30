package ymxr

import (
	"errors"
	"fmt"
	"math"
	"slices"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/ymxs"
)

// Pitches means that the table has the twelve pitch columns, and the file a
// pitch block (SPEC.md 1.14, 3.7). Like Syncs, the bit is above the effects
// byte of the file, where the version marks it.
const Pitches = 0x2000

// PitchCuts means that a pitch source can have a cut and a deferred start,
// which is in version 18. Pitches is then set too (SPEC.md 3.3.5).
const PitchCuts = 0x4000

// PitchColumns is the number of pitch columns: for each effect the number of
// a detune, and the note in a high and a low byte (SPEC.md 1.14).
const PitchColumns = 12

// The high byte of a note has the set bit, the coarse bit and the high bits
// of the entry (SPEC.md 1.14).
const (
	NoteSet    = 0x80
	NoteCoarse = 0x40
	NoteHigh   = 0x3F
)

// PitchTarget is the first pitch target, pitchToneA, and PitchBuzzer the last
// one. 32 and 33 are pitchToneB and pitchToneC, and YMXS has 28 to 30 for a
// voice with a sync (SPEC.md 2.1).
const (
	PitchTarget = 31
	PitchBuzzer = 34
)

// PitchRows is the highest number of rows of a pitch source, and PitchLevels
// that of its levels. A row for pitchBuzzer has its level in three bits, so
// there are at most half as many (SPEC.md 3.7).
const (
	PitchRows   = 64
	PitchLevels = 16
)

// PitchHead is the size of a pitch block without its pairs, lists and
// detunes, and PitchPairBytes that of a pair (SPEC.md 3.7).
const (
	PitchHead      = 24
	PitchPairBytes = 8
)

// The flags of a pair in version 18, above the number of its detunes in the
// word at 6 (SPEC.md 3.7).
const (
	pairCuts  = 0x8000
	pairWaits = 0x4000
	pairAgain = 0x2000
)

// ScaleEntries is the highest number of entries of a scale. The play call
// reads an entry at a signed word of bytes.
const ScaleEntries = 16384

// PitchDetunes is the highest number of detunes in a list, whose numbers are
// a byte. pitchReach is the highest offset of a detune from the first byte of
// its list, which the player adds as a signed word (SPEC.md 3.7.4). pitchBytes
// is the largest size of a block, whose offsets are words (SPEC.md 3.7.1).
const (
	PitchDetunes = 256
	pitchReach   = 32767
	pitchBytes   = 0xFFFF
)

// PitchPeriods is the highest period of entry 0, times 65,536, of each of the
// scales. The first one is the highest whose entry 0 fits the twelve bits of a
// tone period (YMXS, SPEC.md 1.11).
var PitchPeriods = [2]int{268402687, math.MaxInt32}

// HasPitch reports whether the table has the pitch columns.
func HasPitch(effects int) bool {
	return effects&Pitches != 0
}

// HasPitchCuts reports whether a pitch source can have a cut and a deferred
// start.
func HasPitchCuts(effects int) bool {
	return effects&PitchCuts != 0
}

// IsPitch reports whether a target is a pitch target.
func IsPitch(target int) bool {
	return target >= PitchTarget && target <= PitchBuzzer
}

// Scale has the periods of the pitch targets, in equal steps of pitch. Entry
// k is that of entry 0 times 2^(-k/Octave), rounded (SPEC.md 3.7).
//
//	offset  bytes  what it is
//	0       4      the period of entry 0, times 65,536
//	4       2      the number of entries, or 0 if no source uses the scale
//	6       2      the number of entries in an octave, 128 times a power of two
type Scale struct {
	Period, Entries, Octave int
}

// Periods returns the period of each entry of the scale, with the calculation
// of YMXS (SPEC.md 3.7).
func (s Scale) Periods() []int {
	return ymxs.Periods(ymxs.Scale{Period: s.Period, Octave: s.Octave}, s.Entries)
}

// PitchPair is a pitch source on an effect. The player has a tick handler for
// each of its rows. List is the index of the list with its detunes.
//
// Cuts, Waits and Again are for version 18 alone. Cuts means that the effect
// plays the source under a cut, that a deferred start of the source is in a row,
// or that such a start of any source waits while this one runs. Waits is that
// last case alone, and Again the case that the start is one of the same pair.
type PitchPair struct {
	Effect, Source, Target, Levels, List int
	Cuts, Waits, Again                   bool
}

// Pitch is the pitch block of a tune (SPEC.md 3.7).
//
//	offset  bytes  what it is
//	0       8      the scale of pitchToneA to pitchToneC
//	8       8      that of pitchBuzzer
//	16      2      N, the number of pairs
//	18      6      0, and in a bound tune two sizes (BINARIES.md 1.1)
//	24      8N     the pairs, those of a source next to each other: the effect,
//	               the source, the target less 31, the number of levels; a word
//	               with the offset of its list from the first byte of the
//	               block; and a word with the number of detunes in that list,
//	               and in version 18 three flags above it
//	        ..     the lists: a word for each detune, its offset from the first
//	               byte of the list
//	        ..     the detunes: a word for each level
//
// In a detune the first word is the distance of the highest level from the
// note, in bytes of the scale. Each other word is that of the next lower
// level from the level before it.
type Pitch struct {
	Scales [2]Scale
	Pairs  []PitchPair
	Lists  [][]int

	// Detunes has the detunes. Entry v is the distance of level v from the
	// note, in entries of the scale.
	Detunes [][]int
}

// ScaleOf returns the scale of a pitch target.
func (p Pitch) ScaleOf(target int) Scale {
	return p.Scales[(target-PitchTarget)/3]
}

// PairOf returns the pair of this effect and this source, or nil.
func (p Pitch) PairOf(effect, source int) *PitchPair {
	for i := range p.Pairs {
		if p.Pairs[i].Effect == effect && p.Pairs[i].Source == source {
			return &p.Pairs[i]
		}
	}
	return nil
}

// Has reports whether source s is a pitch source, for which the block has a
// pair.
func (p Pitch) Has(s int) bool {
	for _, pair := range p.Pairs {
		if pair.Source == s {
			return true
		}
	}
	return false
}

// DetuneOf returns the detune with this number in the list of a pair, or nil.
func (p Pitch) DetuneOf(pair PitchPair, number int) []int {
	if list := p.Lists[pair.List]; number < len(list) {
		return p.Detunes[list[number]]
	}
	return nil
}

// places returns where each list and each detune is in the block, and the size
// of the block.
func (p Pitch) places() (listAt, detuneAt []int, size int) {
	size = PitchHead + PitchPairBytes*len(p.Pairs)
	for _, list := range p.Lists {
		listAt = append(listAt, size)
		size += 2 * len(list)
	}
	for _, one := range p.Detunes {
		detuneAt = append(detuneAt, size)
		size += 2 * len(one)
	}
	return listAt, detuneAt, size
}

// Fits returns an error if the block is larger than its offsets reach, or if
// a detune is too far after a list (SPEC.md 3.7).
func (p Pitch) Fits() error {
	listAt, detuneAt, size := p.places()
	if size > pitchBytes {
		return fmt.Errorf("the pitch block of the tune is %d bytes, and a pitch block is"+
			" %d bytes at most", size, pitchBytes)
	}
	for i, list := range p.Lists {
		for _, one := range list {
			if offset := detuneAt[one] - listAt[i]; offset > pitchReach {
				return fmt.Errorf("the pitch block of the tune has a detune %d bytes after"+
					" the start of its list, and a list reaches %d bytes", offset, pitchReach)
			}
		}
	}
	return nil
}

// Bytes returns the block.
func (p Pitch) Bytes() []byte {
	listAt, detuneAt, size := p.places()
	out := make([]byte, size)
	for i, one := range p.Scales {
		PutLong(out, 8*i, one.Period)
		PutWord(out, 8*i+4, one.Entries)
		PutWord(out, 8*i+6, one.Octave)
	}
	PutWord(out, 16, len(p.Pairs))
	for i, one := range p.Pairs {
		at, count := PitchHead+PitchPairBytes*i, len(p.Lists[one.List])
		copy(out[at:], []byte{byte(one.Effect), byte(one.Source),
			byte(one.Target - PitchTarget), byte(one.Levels)})
		PutWord(out, at+4, listAt[one.List])
		if one.Cuts {
			count |= pairCuts
		}
		if one.Waits {
			count |= pairWaits
		}
		if one.Again {
			count |= pairAgain
		}
		PutWord(out, at+6, count)
	}
	for i, list := range p.Lists {
		for k, one := range list {
			PutWord(out, listAt[i]+2*k, detuneAt[one]-listAt[i])
		}
	}
	for i, one := range p.Detunes {
		from := 0
		for k := range one {
			entry := one[len(one)-1-k]
			PutWord(out, detuneAt[i]+2*k, 2*(entry-from)&0xFFFF)
			from = entry
		}
	}
	return out
}

// isOctave reports whether an octave of a scale can have this number of
// entries, 128 times a power of two.
func isOctave(entries int) bool {
	return entries >= 128 && entries <= ScaleEntries && entries&(entries-1) == 0
}

// ReadPitch reads the block at at, which ends before end, in a file with this
// number of sources (SPEC.md 3.3.4, 3.7). cuts is true if its pairs can have
// flags.
func ReadPitch(file []byte, at, end, sources int, cuts bool) (Pitch, error) {
	if at < 0 || at+PitchHead > end || end > len(file) {
		return Pitch{}, fmt.Errorf("the pitch block at %d is outside the file", at)
	}
	block := file[at:end]
	var out Pitch
	for i := range out.Scales {
		one := Scale{Period: GetLong(block, 8*i), Entries: GetWord(block, 8*i+4),
			Octave: GetWord(block, 8*i+6)}
		if one.Entries > ScaleEntries || one.Entries > 0 && !isOctave(one.Octave) {
			return Pitch{}, fmt.Errorf("scale %d of the pitch block has %d entries, %d in an"+
				" octave: a scale has at most %d, and an octave 128 times a power of two",
				i+1, one.Entries, one.Octave, ScaleEntries)
		}
		if one.Entries > 0 && (one.Period < 1 || one.Period > PitchPeriods[i]) {
			return Pitch{}, fmt.Errorf("scale %d of the pitch block has a period of %d for"+
				" entry 0: it has 1 to %d, which is 65536 times the period", i+1, one.Period,
				PitchPeriods[i])
		}
		out.Scales[i] = one
	}
	pairs := GetWord(block, 16)
	if PitchHead+PitchPairBytes*pairs > len(block) {
		return Pitch{}, fmt.Errorf("the pitch block at %d is outside the file", at)
	}
	if pairs == 0 {
		return Pitch{}, errors.New("the pitch block has 0 pairs, and it has 1 at least")
	}
	lists, detunes := map[[3]int]int{}, map[[2]int]int{}
	for i := 0; i < pairs; i++ {
		one := block[PitchHead+PitchPairBytes*i:]
		pair := PitchPair{Effect: int(one[0]), Source: int(one[1]),
			Target: PitchTarget + int(one[2]), Levels: int(one[3])}
		if err := out.pairError(pair, sources); err != nil {
			return Pitch{}, err
		}
		from, count := GetWord(one, 4), GetWord(one, 6)
		if cuts {
			pair.Cuts, pair.Waits = count&pairCuts != 0, count&pairWaits != 0
			pair.Again = count&pairAgain != 0
			count &^= pairCuts | pairWaits | pairAgain
		}
		if from+2*count > len(block) || count < 1 || count > PitchDetunes {
			return Pitch{}, fmt.Errorf("the list of pair %d is %d detunes at %d of the pitch"+
				" block, and it is 1 to %d inside the block", i+1, count, from, PitchDetunes)
		}
		var list []int
		for k := 0; k < count; k++ {
			offset := GetWord(block, from+2*k)
			if offset > pitchReach {
				return Pitch{}, fmt.Errorf("detune %d of pair %d is %d bytes after the start of"+
					" its list, and a list reaches %d bytes", k, i+1, offset, pitchReach)
			}
			detuneAt := from + offset
			if detuneAt+2*pair.Levels > len(block) {
				return Pitch{}, fmt.Errorf("detune %d of pair %d is outside the pitch block",
					k, i+1)
			}
			key := [2]int{detuneAt, pair.Levels}
			if _, known := detunes[key]; !known {
				detunes[key] = len(out.Detunes)
				entries, here := make([]int, pair.Levels), 0
				for v := range entries {
					here += GetWord(block, detuneAt+2*v)
					if here&1 != 0 {
						return Pitch{}, fmt.Errorf("detune %d of pair %d has an odd"+
							" distance", k, i+1)
					}
					entries[pair.Levels-1-v] = int(int16(here)) / 2
				}
				out.Detunes = append(out.Detunes, entries)
			}
			list = append(list, detunes[key])
		}
		key := [3]int{from, count, pair.Levels}
		if _, known := lists[key]; !known {
			lists[key] = len(out.Lists)
			out.Lists = append(out.Lists, list)
		}
		pair.List = lists[key]
		out.Pairs = append(out.Pairs, pair)
	}
	return out, out.Fits()
}

// pairError returns the error of the next pair of a block, or nil. The pairs
// of a source share the code that writes the periods of a note, so they are
// next to each other.
func (p Pitch) pairError(pair PitchPair, sources int) error {
	number := len(p.Pairs) + 1
	if pair.Effect > 3 || pair.Source < 1 || pair.Source > sources {
		return fmt.Errorf("pair %d of the pitch block is effect %d and source %d, and it is"+
			" an effect of 0 to 3 and a source of 1 to %d", number, pair.Effect, pair.Source,
			sources)
	}
	most := PitchLevels
	if pair.Target == PitchBuzzer {
		most /= 2
	}
	if !IsPitch(pair.Target) || pair.Levels < 2 || pair.Levels > most {
		return fmt.Errorf("pair %d of the pitch block is target %d with %d levels, and it is"+
			" 31 to 33 with 2 to 16, or 34 with 2 to 8", number, pair.Target, pair.Levels)
	}
	if p.ScaleOf(pair.Target).Entries == 0 {
		return fmt.Errorf("pair %d of the pitch block is target %d, whose scale has 0 entries",
			number, pair.Target)
	}
	for i, one := range p.Pairs {
		if one.Source == pair.Source && one.Effect == pair.Effect {
			return fmt.Errorf("pairs %d and %d of the pitch block are both effect %d and"+
				" source %d", i+1, number, pair.Effect, pair.Source)
		}
	}
	for i, one := range p.Pairs {
		if one.Source == pair.Source && (one.Levels != pair.Levels ||
			(one.Target == PitchBuzzer) != (pair.Target == PitchBuzzer) ||
			p.Pairs[number-2].Source != pair.Source) {
			return fmt.Errorf("pairs %d and %d of the pitch block are both source %d: the"+
				" pairs of a source are next to each other, with one number of levels and one"+
				" scale", i+1, number, pair.Source)
		}
	}
	return nil
}

// The parts of the workspace of a pitch block, as in 68k/player/pitch.S: the
// bytes of a handler for a tone and of one for the buzzer, those of the record
// of a pair, and the addresses of the pairs of a source. pitchCutRecord is the
// record of a pair in version 18.
const (
	pitchRow       = 32
	pitchShapeRow  = 64
	pitchRecord    = 44
	pitchCutRecord = 68
	pitchSource    = 16
)

// The bytes before the rows of a chain in version 18: for a pair with Cuts, and
// for one with Waits too. Without these flags they are those of a handler.
const (
	pitchCutHead  = 128
	pitchWaitHead = 192
)

// head returns the bytes before the rows of a chain in version 18. row is the
// size of a handler.
func (p PitchPair) head(row int) int {
	switch {
	case !p.Cuts:
		return row
	case p.Waits:
		return pitchWaitHead
	}
	return pitchCutHead
}

// Room returns the bytes that the player needs in its workspace for the
// scales, the sources and the pairs. cuts is true for version 18, where a chain
// has more bytes before its rows, and a pair with Again has a chain more. A chain
// that would cross a multiple of 65,536 begins at it instead. For each of these
// there is room for the longest chain once more, and that room is counted too:
// with n of them the bytes are fewer than n times 65,536.
func (p Pitch) Room(sources []*dtx.Table, cuts bool) int {
	room := Align(2 * (p.Scales[0].Entries + p.Scales[1].Entries))
	longest, last, record := 0, 0, pitchRecord
	if cuts {
		record = pitchCutRecord
	}
	for _, pair := range p.Pairs {
		buzzer := pair.Target == PitchBuzzer
		levels := LevelsOf(sources[pair.Source-1], pair.Target)
		row := pitchRow
		if buzzer {
			row = pitchShapeRow
		}
		if pair.Source != last {
			last = pair.Source
			room += pitchSource + pitchParts(levels, pair.Levels, buzzer)
		}
		chain := row * len(levels)
		if cuts {
			chain += pair.head(row)
		}
		chains := 2
		if pair.Again {
			chains = 3
		}
		room += row - 2 + chains*chain + record
		longest = max(longest, chain)
	}
	return Align(room + longest*(room/(1<<16-longest)+1))
}

// LevelsOf returns the levels of a source for this pitch target, without the
// marker. A row for pitchBuzzer has its level above the shape.
func LevelsOf(source *dtx.Table, target int) []int {
	var out []int
	for _, one := range source.Column(0) {
		level := int(one) &^ Mark
		if target == PitchBuzzer {
			level >>= 4
		}
		out = append(out, level)
	}
	return out
}

// pitchParts returns the bytes of the parts that the pairs of a source share:
// its levels with three more, the list of the rows, the fill and the short
// fill. levels has the level of each row, and count is the number of levels of
// the pairs, of which some can be without a row.
//
// In a tone source with one level, row 0 writes the period in each pass.
func pitchParts(levels []int, count int, buzzer bool) int {
	units := len(levels)
	if buzzer {
		units *= pitchShapeRow / pitchRow
	}
	size := (len(levels)+4)&^1 + 4 + 4*units
	type step struct{ low, high int }
	halves, steps := map[int]int{}, map[step]bool{}
	one := slices.Min(levels) == slices.Max(levels)
	for row, level := range levels {
		last := levels[(row+len(levels)-1)%len(levels)]
		if last != level || buzzer || one && row == 0 {
			halves[level]++
			size += 8 // the two halves of the row, in the fill
		}
		if last == level {
			continue
		}
		size += 4 // its change
		next := step{min(level, last), max(level, last)}
		if steps[next] {
			continue
		}
		steps[next] = true
		size += 4 + 6 // the comparison, and the test of its bit
		if buzzer {
			size += 2
		}
		if next.high-next.low > 1 {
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
	size += (4 + 4) * (count - len(halves)) // a level without a row
	for left := len(steps); left > 0; left -= 16 {
		size += 22 // the mask of a group of comparisons
		if left < 16 && left != 8 {
			size += 2 // its shift
		}
	}
	return size + 4 + 2 + 2 // the list for the caller, and the two returns
}
