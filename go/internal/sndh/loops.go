package sndh

import "github.com/odipar/ymxr/go/internal/ymxr"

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

// Cycles close to those of performance.md, Short loops. In each array, the
// first number is without a transformation and the second is with one.
var (
	// A tick saves LoopTick, and the tick of the last row saves LoopLast. For
	// the highest effect the last row saves LoadHighest cycles more.
	LoopTick = [2]int64{24, 48}
	LoopLast = [2]int64{10, 34}

	// A start or a remap adds LoopRow for each row.
	LoopRow = [2]int64{42, 64}

	// A start over a short loop or a square with as many rows, without a reset
	// of the place, adds LoopOver to the cycles of the rows. Any other start
	// adds LoopStart.
	LoopOver  = [2]int64{-110, -224}
	LoopStart = [2]int64{190, 240}

	// A start of a square over a square, without a reset of the place, adds
	// SquareOver.
	SquareOver = [2]int64{240, -150}
)

const (
	// Any other start also adds LoopKept if it does not reset the place,
	// LoopInside if the place is then another row than 0, and LoopClosed if
	// the last short loop or square of the effect had another number of rows.
	LoopKept   = 60
	LoopInside = 200
	LoopClosed = 200

	// A remap adds one of these to the cycles of the rows: to the identity,
	// from the identity, and between two transformations. The first two
	// move the general handler to another one, which costs more.
	LoopToIdentity   = -690
	LoopFromIdentity = -1030
	LoopRemap        = 410

	// A remap of a square adds SquareRemap.
	SquareRemap = 100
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
	closed           [4]int
	highest          int
	saved            [4]int64
	squares          int64
}

func newLoopModel(tune ymxr.File, s *song) *loopModel {
	length := LengthOf(tune.FrameRate)
	if tune.FrameRate == LoadVBLRate {
		length = VBLLength
	}
	l := &loopModel{plain: newPlain(s, length), looped: make([]bool, len(s.sources)),
		square: make([]bool, len(s.sources)), highest: highestOf(s.effects)}
	for i, source := range tune.Sources {
		l.looped[i+1] = ShortLoop(tune, i+1)
		l.square[i+1] = Kind(source, tune.Counted[i]) == "square" && !tune.Pitch.Has(i+1)
	}
	l.due = func(i int) {
		if fx := &l.fx[i]; fx.connected && l.looped[fx.source] {
			mapped := l.mapped(i)
			if fx.place < int64(s.rowsOf(fx.source))-1 {
				l.saved[i] += LoopTick[mapped]
			} else {
				l.saved[i] += LoopLast[mapped]
				if i == l.highest {
					l.saved[i] += LoadHighest
				}
			}
		}
	}
	return l
}

// mapped returns 1 if effect i has a transformation, and 0 otherwise.
func (l *loopModel) mapped(i int) int {
	if l.mapping[i] != 0 {
		return 1
	}
	return 0
}

// ShortLoop returns whether source s is a short loop. A pitch source is not
// one, because it has other handlers.
func ShortLoop(tune ymxr.File, s int) bool {
	if s < 1 || s > len(tune.Sources) || tune.Counted[s-1] || ymxr.HasCuts(tune.Effects) ||
		tune.Pitch.Has(s) {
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
		before := l.mapping[i]
		if mapping&0x80 != 0 {
			l.mapping[i] = mapping & 0x7F
		}
		if source&0x80 != 0 {
			l.running[i] = source & 0x7F
		}
		var cost int64
		if !l.looped[l.running[i]] && !l.square[l.running[i]] {
			continue
		} else if source&0x80 != 0 {
			cost = l.start(i, l.running[i], s.at(l.row, ymxr.Effect+4*i+2)&0xA0 == 0xA0)
		} else if l.mapping[i] != before {
			cost = l.remap(i, l.running[i], before)
		}
		if l.looped[l.running[i]] {
			l.saved[i] -= cost
		} else {
			l.squares += cost
		}
	}
	l.step()
}

// start returns the cycles that a start of source s on effect i adds. The
// source before it is still in fx[i].
func (l *loopModel) start(i, s int, reset bool) int64 {
	mapped := l.mapped(i)
	count := l.song.rowsOf(s)
	rows := LoopRow[mapped] * int64(count)
	last := 0
	if l.fx[i].connected {
		last = l.fx[i].source
	}
	same := l.closed[i] == count
	l.closed[i] = count
	if same && !reset && (l.looped[last] || l.square[last]) {
		if l.square[s] {
			return SquareOver[mapped]
		}
		return rows + LoopOver[mapped]
	}
	cost := rows + LoopStart[mapped]
	if !reset {
		cost += LoopKept
		if l.fx[i].place%int64(count) != 0 {
			cost += LoopInside
		}
	}
	if !same {
		cost += LoopClosed
	}
	return cost
}

// remap returns the cycles that a remap of source s on effect i adds. before
// is the mapping before it.
func (l *loopModel) remap(i, s, before int) int64 {
	rows := LoopRow[l.mapped(i)] * int64(l.song.rowsOf(s))
	switch {
	case l.square[s]:
		return SquareRemap
	case l.mapping[i] == 0:
		return rows + LoopToIdentity
	case before == 0:
		return rows + LoopFromIdentity
	default:
		return rows + LoopRemap
	}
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
		// not have, or has a reserved target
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
