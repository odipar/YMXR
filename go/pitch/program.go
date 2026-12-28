package pitch

import "fmt"

// The parts of a set and of a program (68k/player/equates.S, SET_ and PP_).
const (
	setRows  = 64 // the first slot, after the periods and the list
	fastAt   = 60
	pairsAt  = 12
	write    = 8 // a write to the chip
	tailNext = 2 // in a tail: the entry of the next row
)

// tailBytes returns the size of a tail, which is shorter with lean ticks.
func tailBytes(lean bool) int {
	if lean {
		return 12
	}
	return 18
}

// Pairs has the pairs of an effect and a voice that start a table: the pair of
// effect e and voice v is at 3e + v.
type Pairs [12]bool

// slot is the code of a row in a set: its level, the level of the row before,
// and where its tail is. Rows with the level of the row before only have the
// tail.
type slot struct {
	level, before int
	tail          int
}

func (s slot) writes() bool { return s.level != s.before }

// The entries of a slot: only the fine half, the coarse half before it, and
// 255 in the fine half before both (68k/player/pitch.S). The values are two
// bytes before the end of a write.
func (s slot) entry(crosses bool) int {
	switch {
	case !s.writes():
		return s.tail
	case !crosses:
		return s.tail - write
	case s.level < s.before:
		return s.tail - 2*write
	}
	return s.tail - 3*write
}

func (s slot) fine() int   { return s.tail - 4 }
func (s slot) coarse() int { return s.tail - write - 4 }

// layout returns the slots of a table and the size of a set.
func layout(levels []int, lean bool) ([]slot, int) {
	slots := make([]slot, len(levels))
	at := setRows
	for i, level := range levels {
		one := slot{level: level, before: levels[(i+len(levels)-1)%len(levels)]}
		switch {
		case level < one.before:
			at += 2 * write
		case level > one.before:
			at += 3 * write
		}
		one.tail = at
		at += tailBytes(lean)
		slots[i] = one
	}
	return slots, at
}

// SetBytes returns the size of one set of a table in the workspace.
func SetBytes(levels []int, lean bool) int {
	_, size := layout(levels, lean)
	return size
}

// used returns the levels of a table from the highest to the lowest.
func used(levels []int) []int {
	var out []int
	for level := 15; level >= 0; level-- {
		for _, one := range levels {
			if one == level {
				out = append(out, level)
				break
			}
		}
	}
	return out
}

// Program returns the program of a table: the code that calculates its periods
// and writes them into a set (BINARIES.md 1.6). The first byte is that of the
// payload of the source.
func Program(levels []int, pairs Pairs, lean bool) ([]byte, error) {
	if len(levels) < 2 || len(levels) > 256 {
		return nil, fmt.Errorf("%d levels, and a pitch table has 2 to 256", len(levels))
	}
	for i, level := range levels {
		if level < 0 || level > 15 {
			return nil, fmt.Errorf("level %d is %d, and a level is 0 to 15", i+1, level)
		}
	}
	slots, size := layout(levels, lean)
	last := slots[len(slots)-1]
	c := &code{labels: map[string]int{}}
	c.word("full")
	c.word("levels")
	c.put(len(levels)-1, size, last.tail+tailNext, 2*last.level)
	for _, pair := range pairs {
		c.put(0)
		if pair {
			c.put(1)
		} else {
			c.put(0)
		}
	}
	if c.at() != fastAt {
		return nil, fmt.Errorf("the code begins at %d, not at %d", c.at(), fastAt)
	}
	steps := used(levels)

	// Only the fine halves: each level is read once, and written to its rows.
	c.times(steps[0] - 8)
	for i, level := range steps {
		if i > 0 {
			c.times(level - steps[i-1])
		}
		var rows []slot
		for _, one := range slots {
			if one.level == level && one.writes() {
				rows = append(rows, one)
			}
		}
		if len(rows) <= 2 {
			for _, one := range rows {
				c.put(readToSet, one.fine())
			}
			continue
		}
		c.put(readD0)
		for _, one := range rows {
			c.put(d0ByteToSet, one.fine())
		}
	}
	c.put(rts)

	// A whole set. d4 has the coarse half in its high byte, and a6 is the
	// position below which it is one higher. The coarse half of the highest
	// level comes first.
	c.label("full")
	c.times(steps[0] - 8)
	c.label("search")
	c.put(nextBound, pastBound)
	c.near(ifNot, "level 0")
	c.put(nextHigh)
	c.near(branch, "search")
	for i, level := range steps {
		here, cross := fmt.Sprintf("level %d", i), fmt.Sprintf("cross %d", i)
		if i > 0 {
			c.times(level - steps[i-1])
			c.put(pastBound)
			c.near(ifNot, here)
			c.label(cross)
			c.put(nextHigh, nextBound, pastBound)
			c.near(ifPast, cross)
			c.far(push, fmt.Sprintf("new %d", i))
			c.put(list)
			c.word(fmt.Sprintf("old %d", i))
		}
		c.label(here)
		c.put(readD4, d4ToSet, 2*level)
		for _, one := range slots {
			if one.level == level && one.writes() {
				c.put(d4ByteToSet, one.fine())
			}
		}
	}
	c.put(endList, rts)

	// The rows that step from one side to the other of two levels. If the
	// coarse half changes between these levels, the code pushes "new", which
	// runs at the end, and lists "old" for the next fill of this set.
	for i := 1; i < len(steps); i++ {
		high, low := steps[i-1], steps[i]
		for _, crosses := range []bool{true, false} {
			if crosses {
				c.label(fmt.Sprintf("new %d", i))
			} else {
				c.label(fmt.Sprintf("old %d", i))
			}
			for k, one := range slots {
				if !(one.level <= low && one.before >= high) &&
					!(one.level >= high && one.before <= low) {
					continue
				}
				if crosses {
					c.put(setToSet, 2*one.level, one.coarse())
				}
				before := slots[(k+len(slots)-1)%len(slots)]
				c.put(immediateD0, one.entry(crosses), addBase, d0ToSet, before.tail+tailNext)
			}
			c.put(rts)
		}
	}
	c.label("levels")
	for i := 0; i < len(levels); i += 2 {
		word := levels[i] << 8
		if i+1 < len(levels) {
			word |= levels[i+1]
		}
		c.put(word)
	}
	return c.bytes()
}
