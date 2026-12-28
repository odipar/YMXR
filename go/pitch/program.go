package pitch

import "fmt"

// Row is a row of a pitch table: a level from 0 to 15, and the number of
// periods of the timer that it lasts, from 1 to 8.
type Row struct{ Level, Length int }

// The parts of a set and of a program (68k/player/equates.S, SET_ and PP_).
const (
	setRows = 64 // the first slot, after the periods and the list
	listAt  = 60
	write   = 8 // a write to the chip, and its value is 4 bytes from its start
	words   = 2 // the word before a slot, four times the number of the row
	aim     = 6 // the write of the vector, with the entry of the next row at 2
	rte     = 0x4E73
	toChip  = 0x21FC // move.l #value,d16.w
)

// Pairs has the pairs of an effect and a voice that start a table: the pair of
// effect e and voice v is at 3e + v.
type Pairs [12]bool

// slot is the code of a row in a set (68k/player/pitch.S): its level and the
// level of the row before, and the places of its parts.
type slot struct {
	level, before int
	entry         int // the first instruction without a write of the coarse half
	next          int // the word with the entry of the next row
	fine, coarse  int // the two values
}

func (s slot) writes() bool { return s.level != s.before }

// layout returns the slots of a table and the size of a set.
func layout(rows []Row, lean bool) ([]slot, int) {
	slots := make([]slot, len(rows))
	at := setRows
	for i, row := range rows {
		one := slot{level: row.Level, before: rows[(i+len(rows)-1)%len(rows)].Level}
		at += words
		if one.level < one.before { // a longer period: the coarse half first
			one.coarse, one.fine = at+4, at+write+4
			one.entry = at + write
			at += 2 * write
		} else {
			one.entry = at
		}
		one.next = at + 2
		at += aim
		if !lean {
			at += 6 // the end of interrupt
		}
		if rows[(i+1)%len(rows)].Length != row.Length {
			at += 6 // the count
		}
		if one.level > one.before { // a shorter one: the fine half first
			one.fine, one.coarse = at+4, at+write+4
			at += 2 * write
		}
		at += 2
		slots[i] = one
	}
	return slots, at
}

// PairBytes returns the size of the two sets of a pair in the workspace, with
// the multiples of the count.
func PairBytes(rows []Row, lean bool) int {
	_, size := layout(rows, lean)
	return 8 + 2*size
}

// used returns the levels of a table from the highest to the lowest.
func used(rows []Row) []int {
	var out []int
	for level := 15; level >= 0; level-- {
		for _, row := range rows {
			if row.Level == level {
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
func Program(rows []Row, pairs Pairs, lean bool) ([]byte, error) {
	if len(rows) < 2 || len(rows) > 256 {
		return nil, fmt.Errorf("%d rows, and a pitch table has 2 to 256", len(rows))
	}
	longest := 1
	for i, row := range rows {
		if row.Level < 0 || row.Level > 15 || row.Length < 1 || row.Length > 8 {
			return nil, fmt.Errorf("row %d has level %d and length %d, and a row has 0 to 15"+
				" and 1 to 8", i+1, row.Level, row.Length)
		}
		longest = max(longest, row.Length)
	}
	if first := rows[0].Length; first != 1 || rows[len(rows)-1].Length != 1 {
		return nil, fmt.Errorf("the first and the last row of a pitch table have length 1")
	}
	slots, size := layout(rows, lean)
	c := &code{labels: map[string]int{}}
	c.word("full")
	c.word("fast")
	c.put(size, len(rows), longest-1)
	c.word("lengths")
	for _, pair := range pairs {
		c.put(0)
		if pair {
			c.put(1)
		} else {
			c.put(0)
		}
	}
	if c.at() != listAt {
		return nil, fmt.Errorf("the rows are at %d, not at %d", c.at(), listAt)
	}
	for i := range len(rows) + 1 {
		k := (i + len(rows) - 1) % len(rows)
		c.put(slots[k].next, 2*rows[k].Level)
	}
	steps := used(rows)

	// Only the fine halves: each level is read once, and written to its rows.
	c.label("fast")
	c.times(steps[0] - 8)
	for i, level := range steps {
		if i > 0 {
			c.times(level - steps[i-1])
		}
		var at []slot
		for _, one := range slots {
			if one.level == level && one.writes() {
				at = append(at, one)
			}
		}
		if len(at) == 1 {
			c.put(readToSet, at[0].fine)
			continue
		}
		c.put(readD0)
		for _, one := range at {
			c.put(d0ByteToSet, one.fine)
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
				c.put(d4ByteToSet, one.fine)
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
				shorter := one.level >= high && one.before <= low
				if !shorter && !(one.level <= low && one.before >= high) {
					continue
				}
				if crosses {
					c.put(setToSet, 2*one.level, one.coarse)
				}
				switch {
				case shorter && crosses:
					c.put(immediateToSet, toChip, one.coarse-4)
				case shorter:
					c.put(immediateToSet, rte, one.coarse-4)
				default:
					entry := one.entry
					if crosses {
						entry -= write
					}
					before := slots[(k+len(slots)-1)%len(slots)]
					c.put(immediateD0, entry, addBase, d0ToSet, before.next)
				}
			}
			c.put(rts)
		}
	}
	c.label("lengths")
	for i := 0; i <= len(rows); i += 2 {
		c.put(rows[i%len(rows)].Length<<8 | rows[(i+1)%len(rows)].Length)
	}
	return c.bytes()
}
