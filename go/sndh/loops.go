package sndh

import "github.com/odipar/ymxr/go/ymxr"

// Chooses the effects for which a linked player has a handler for each row of
// a short loop (doc/LINKER.md, Short loops). Loops in the Java tree does the
// same.
//
// A short loop is a source of 3 to 16 rows, with one column and a marker,
// that repeats from row 0, in a tune without cuts. With a handler for each
// row, its tick has the cycles of a tick of a square. A start and a remap
// then write the value of every row. In such a player a square is started in
// the same way.
//
// The model is the plain player of ticked.go, as for the load. It counts the
// cycles that the ticks save, less the cycles that the starts and the remaps
// add.

// LoopMost is the highest number of rows of a short loop.
const LoopMost = 16

// LoopTick and LoopMapped are the cycles that a tick saves, without and with
// a transformation (performance.md, Short loops).
const (
	LoopTick   = 24
	LoopMapped = 48
)

// LoopStart is the number of cycles that a start or a remap adds, and LoopRow
// that for each row. They are about those of the start of one source over
// another, which adds the most (performance.md, Short loops).
const (
	LoopStart = 300
	LoopRow   = 64
)

// LoopLeast is the number of cycles that the short loops of a player must save
// in a frame, and LoopEach that for each effect. An effect with them has about
// 100 to 450 bytes more, and the player about 500 bytes for all effects.
const (
	LoopLeast = 100
	LoopEach  = 25
)

// loopModel is a tune on the model of the plain player. saved has the cycles
// that the short loops of each effect save, and squares those that the starts
// and the remaps of all squares add.
type loopModel struct {
	*plain
	looped, square   []bool
	running, mapping [4]int
	saved            [4]int64
	squares          int64
}

func newLoopModel(tune ymxr.File, s *song) *loopModel {
	length := LengthOf(tune.FrameRate)
	if tune.FrameRate == LoadVBLRate {
		length = VBLLength
	}
	l := &loopModel{plain: newPlain(s, length), looped: make([]bool, len(s.sources)),
		square: make([]bool, len(s.sources))}
	for i, source := range tune.Sources {
		l.looped[i+1] = ShortLoop(tune, i+1)
		l.square[i+1] = Kind(source, tune.Counted[i]) == "square"
	}
	l.due = func(i int) {
		if fx := &l.fx[i]; fx.connected && l.looped[fx.source] {
			if l.mapping[i] != 0 {
				l.saved[i] += LoopMapped
			} else {
				l.saved[i] += LoopTick
			}
		}
	}
	return l
}

// ShortLoop returns whether source s is a short loop.
func ShortLoop(tune ymxr.File, s int) bool {
	if s < 1 || s > len(tune.Sources) || tune.Counted[s-1] || ymxr.HasCuts(tune.Effects) {
		return false
	}
	source := tune.Sources[s-1]
	return source.Columns() == 1 && source.Repeat() == 0 && source.Rows() > 2 &&
		source.Rows() <= LoopMost
}

// next plays the next frame. Its starts and remaps are those of the row that
// the player reads.
func (l *loopModel) next() {
	s := l.song
	for i := 0; i < 4 && !l.ended; i++ {
		if s.effects&(1<<i) == 0 {
			continue
		}
		source := s.at(l.row, ymxr.Effect+4*i+1)
		mapping := 0
		if s.mappingAt >= 0 {
			mapping = s.at(l.row, s.mappingAt+i)
		}
		if source == 0x80 {
			// a stop, which ignores its mapping column
			l.running[i] = 0
			continue
		}
		if mapping&0x80 != 0 {
			l.mapping[i] = mapping & 0x7F
		}
		if source&0x80 != 0 {
			l.running[i] = source & 0x7F
		}
		if (source|mapping)&0x80 != 0 {
			cost := int64(LoopStart + LoopRow*s.rowsOf(l.running[i]))
			if l.looped[l.running[i]] {
				l.saved[i] -= cost
			} else if l.square[l.running[i]] {
				l.squares += cost
			}
		}
	}
	l.step()
}

// LoopsOf returns the effects with a handler for each row of a short loop in
// a player that is linked for these tunes, with bit i for effect i. These are
// the effects whose short loops save LoopEach cycles or more in a frame. That
// is the mean of all frames that the model plays: at least 3,000 of each tune,
// and at least the first pass and one pass of the loop.
//
// In such a player, the squares of every effect have the longer start. The
// result is 0 if the player then saves less than LoopLeast cycles in a frame.
func LoopsOf(tunes []ymxr.File) int {
	if !anyShortLoop(tunes) {
		return 0
	}
	var frames, total int64
	var saved [4]int64
	for _, tune := range tunes {
		// false if a row starts a source or selects a cut that the file does
		// not have
		s, ok := songOf(tune)
		if !ok {
			continue
		}
		l := newLoopModel(tune, s)
		count := TickedFramesOf(tune)
		for f := 0; f < count; f++ {
			l.next()
		}
		frames += int64(count)
		total -= l.squares
		for i := range saved {
			saved[i] += l.saved[i]
		}
	}
	effects := 0
	for i := range saved {
		if frames > 0 && saved[i] >= LoopEach*frames {
			effects |= 1 << i
			total += saved[i]
		}
	}
	if total < LoopLeast*frames {
		return 0
	}
	return effects
}

// anyShortLoop returns whether any of these tunes has a short loop.
func anyShortLoop(tunes []ymxr.File) bool {
	for _, tune := range tunes {
		for s := range tune.Sources {
			if ShortLoop(tune, s+1) {
				return true
			}
		}
	}
	return false
}
