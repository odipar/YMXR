package ymxr_test

import (
	"fmt"
	"hash/crc32"
	"reflect"
	"slices"
	"testing"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// starting returns the start of a source at divisor 200 and count 122, a little
// less than half a frame at 50 Hz, with this number of rows and both resets.
func starting(rows int, deferred bool) ymxr.TimerRow {
	return ymxr.TimerRow{Starts: true, Deferred: deferred, Repeats: true, Select: 7, Count: 122,
		Rows: rows, Timer: true, Place: true}
}

// changing returns a change without an effect.
func changing() ymxr.TimerRow {
	return ymxr.TimerRow{Select: -1, Count: -1, Rows: -1}
}

// Each of these tables has the rows in which a source before a deferred start
// can still run. A start waits for the ticks of the rows and one more.
func TestADeferredStartWaitsForTheRowsOfTheSource(t *testing.T) {
	left := changing()
	resets, faster, slower, place, cut := left, left, left, left, left
	resets.Timer = true
	faster.Count = 41
	slower.Count = 244
	place.Place = true
	cut.Rows = 8
	stops, restores := left, left
	stops.Stops, restores.Restores = true, true
	plays, waits := starting(4, false), starting(4, true)
	once, quick, goes := plays, waits, waits
	once.Repeats = false
	quick.Count = 41
	goes.Timer = false
	slow, keeps, counts := waits, plays, plays
	slow.Count = 244
	keeps.Select, keeps.Count, keeps.Timer = -1, -1, false
	counts.Select, counts.Count, counts.Timer = -1, 41, false
	long := ymxr.TimerRow{Starts: true, Repeats: true, Select: 1, Count: 8, Rows: 2972}
	for _, one := range []struct {
		name   string
		repeat int
		rows   []ymxr.TimerRow
		after  [2][][]int // of the first pass and of the loop
	}{
		{"4 rows and one tick are 2.5 frames", 6,
			[]ymxr.TimerRow{plays, waits, left, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, nil, nil}, {nil, {0}, {0}, {0}, nil, nil}}},
		{"a reset of the timer adds a tick, and 3 frames end before row 4", 6,
			[]ymxr.TimerRow{plays, waits, resets, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, nil, nil}, {nil, {0}, {0}, {0}, nil, nil}}},
		{"two resets add two", 6,
			[]ymxr.TimerRow{plays, waits, resets, resets, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, {0}, nil}, {nil, {0}, {0}, {0}, {0}, nil}}},
		{"the ticks that are left have the new rate", 6,
			[]ymxr.TimerRow{plays, waits, faster, left, left, left},
			[2][][]int{{nil, {0}, {0}, nil, nil, nil}, {nil, {0}, {0}, nil, nil, nil}}},
		{"a slower rate", 8,
			[]ymxr.TimerRow{plays, waits, slower, left, left, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, {0}, nil, nil, nil},
				{nil, {0}, {0}, {0}, {0}, nil, nil, nil}}},
		{"a reset of the place starts the rows again", 8,
			[]ymxr.TimerRow{plays, waits, left, place, left, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, {0}, {0}, nil, nil},
				{nil, {0}, {0}, {0}, {0}, {0}, nil, nil}}},
		{"another cut has other rows", 9,
			[]ymxr.TimerRow{plays, waits, cut, left, left, left, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, {0}, {0}, {0}, nil, nil},
				{nil, {0}, {0}, {0}, {0}, {0}, {0}, nil, nil}}},
		{"1.997 frames, and one tick more for each 512 rows", 5,
			[]ymxr.TimerRow{long, waits, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, nil}, {nil, {0}, {0}, {0}, nil}}},
		{"a stop ends the wait", 4, []ymxr.TimerRow{plays, waits, stops, left},
			[2][][]int{{nil, {0}, nil, nil}, {nil, {0}, nil, nil}}},
		{"a restore ends it after the row", 4, []ymxr.TimerRow{plays, waits, restores, left},
			[2][][]int{{nil, {0}, {0}, nil}, {nil, {0}, {0}, nil}}},
		{"an immediate start ends it", 4, []ymxr.TimerRow{plays, waits, plays, left},
			[2][][]int{{nil, {0}, nil, nil}, {nil, {0}, nil, nil}}},
		{"a second deferred start can come after the switch to the first", 7,
			[]ymxr.TimerRow{plays, waits, waits, left, left, left, left},
			[2][][]int{{nil, {0}, {0, 1}, {0, 1}, {1}, nil, nil},
				{nil, {0}, {0, 1}, {0, 1}, {1}, nil, nil}}},
		{"it does not come before the switch if that is certain", 8,
			[]ymxr.TimerRow{plays, waits, left, left, waits, left, left, left},
			[2][][]int{{nil, {0}, {0}, {0}, {1}, {1}, {1}, nil},
				{nil, {0}, {0}, {0}, {1}, {1}, {1}, nil}}},
		{"on a stopped timer it does not wait", 4, []ymxr.TimerRow{waits, left, stops, left},
			[2][][]int{{nil, nil, nil, nil}, {nil, nil, nil, nil}}},
		{"a source that plays once can still run, or has ended", 4,
			[]ymxr.TimerRow{once, left, waits, left},
			[2][][]int{{nil, nil, {0}, nil}, {nil, nil, {0}, nil}}},
		{"it has ended for certain", 5, []ymxr.TimerRow{once, left, left, waits, left},
			[2][][]int{{nil, nil, nil, nil, nil}, {nil, nil, nil, nil, nil}}},
		{"the start waits through the wrap", 0, []ymxr.TimerRow{plays, left, left, waits},
			[2][][]int{{nil, nil, nil, {0}}, {nil, nil, nil, {0}}}},
		{"the start waits in the rows after the wrap", 1,
			[]ymxr.TimerRow{plays, left, left, waits},
			[2][][]int{{nil, nil, nil, {0}}, {nil, {0, 3}, {0, 3}, {3}}}},
		{"the period of the source before it goes on", 7,
			[]ymxr.TimerRow{plays, goes, quick, left, left, left, left},
			[2][][]int{{nil, {0}, {0, 1}, {0, 1}, {1}, nil, nil},
				{nil, {0}, {0, 1}, {0, 1}, {1}, nil, nil}}},
		{"a start that leaves the rate has that of the timer, which can be the slow one", 10,
			[]ymxr.TimerRow{plays, slow, faster, keeps, waits, left, left, left, left, left},
			[2][][]int{{nil, {0}, {0}, nil, {3}, {3}, {3}, {3}, {3}, nil},
				{nil, {0}, {0}, nil, {3}, {3}, {3}, {3}, {3}, nil}}},
		{"a start that sets the count alone", 6,
			[]ymxr.TimerRow{plays, slow, faster, counts, waits, left},
			[2][][]int{{nil, {0}, {0}, nil, {3}, nil}, {nil, {0}, {0}, nil, {3}, nil}}},
	} {
		got := ymxr.WaitsOf(len(one.rows), one.repeat, 50, func(pass, row int) ymxr.TimerRow {
			return one.rows[row]
		})
		if !reflect.DeepEqual(got.After, one.after) {
			t.Errorf("%s: %v, and it is %v", one.name, got.After, one.after)
		}
	}
}

// The place of a timer is that of the last source that ran. A stop, a restore and
// an immediate start each end a wait, and it is then not known whether the
// deferred start was performed. The next start is performed for certain, except
// a deferred one on a timer that runs.
func TestTheSourcesThatCanBeTheLastOne(t *testing.T) {
	left, stops, restores := changing(), changing(), changing()
	stops.Stops, restores.Restores = true, true
	plays, waits := starting(4, false), starting(4, true)
	for _, one := range []struct {
		name   string
		repeat int
		rows   []ymxr.TimerRow
		places [2][][]int // of the first pass and of the loop
	}{
		{"a stop", 7, []ymxr.TimerRow{plays, waits, stops, left, stops, plays, left},
			[2][][]int{{nil, nil, {0}, {0}, {0}, {0}, nil}, {nil, nil, {0}, {0}, {0}, {0}, nil}}},
		{"a stop after the switch", 7, []ymxr.TimerRow{plays, waits, left, left, stops, plays, left},
			[2][][]int{{nil, nil, {0}, {0}, nil, nil, nil}, {nil, nil, {0}, {0}, nil, nil, nil}}},
		{"a restore", 5, []ymxr.TimerRow{plays, waits, restores, left, waits},
			[2][][]int{{nil, nil, {0}, {0}, {0}}, {nil, nil, {0}, {0}, {0}}}},
		{"a restore in the row of the start", 4,
			[]ymxr.TimerRow{plays, {Starts: true, Deferred: true, Repeats: true, Restores: true,
				Select: 7, Count: 122, Rows: 4}, left, plays},
			[2][][]int{{nil, nil, {0}, {0}}, {nil, nil, {0}, {0}}}},
		{"an immediate start", 5, []ymxr.TimerRow{plays, waits, plays, plays, left},
			[2][][]int{{nil, nil, {0}, nil, nil}, {nil, nil, {0}, nil, nil}}},
		{"two deferred starts", 5, []ymxr.TimerRow{plays, waits, waits, stops, plays},
			[2][][]int{{nil, nil, {0}, {0, 1}, {0, 1}}, {nil, nil, {0}, {0, 1}, {0, 1}}}},
		{"a stop before the wrap", 0, []ymxr.TimerRow{plays, waits, stops},
			[2][][]int{{nil, nil, {0}}, {{0}, nil, {0}}}},
	} {
		got := ymxr.WaitsOf(len(one.rows), one.repeat, 50, func(pass, row int) ymxr.TimerRow {
			return one.rows[row]
		})
		if !reflect.DeepEqual(got.Places, one.places) {
			t.Errorf("%s: %v, and it is %v", one.name, got.Places, one.places)
		}
	}
	// In the first pass the rate is faster, and the wait ends before the stop.
	rows, quick := []ymxr.TimerRow{plays, waits, left, stops}, plays
	quick.Count = 41
	got := ymxr.WaitsOf(4, 0, 50, func(pass, row int) ymxr.TimerRow {
		if pass == 0 && row == 0 {
			return quick
		}
		return rows[row]
	})
	places := [2][][]int{{nil, nil, nil, nil}, {{0}, nil, {0}, {0}}}
	if !reflect.DeepEqual(got.Places, places) {
		t.Errorf("a stop in the loop: %v, and it is %v", got.Places, places)
	}
}

// sequence returns the numbers of a sequence that depends on its first value,
// the same as in the Java test.
type sequence struct {
	state uint32
}

func (s *sequence) below(most int) int {
	s.state = s.state*1664525 + 1013904223
	return int(s.state>>16) % most
}

func (s *sequence) one(faces int) bool {
	return s.below(faces) == 0
}

// randomTimerRow returns a row for a timer. Most rows are changes without an
// effect. One start in four leaves the select as it is, and one in four the
// count.
func randomTimerRow(s *sequence) ymxr.TimerRow {
	out := changing()
	switch s.below(8) {
	case 0, 1, 2:
		out = ymxr.TimerRow{Starts: true, Deferred: !s.one(3), Repeats: !s.one(4),
			Select: 1 + s.below(7), Count: s.below(256),
			Rows: 1 + s.below([]int{4, 64, 3000}[s.below(3)]), Timer: s.one(2), Place: s.one(2)}
		if s.one(4) {
			out.Select = -1
		}
		if s.one(4) {
			out.Count = -1
		}
	case 3:
		if s.one(2) {
			out.Select = 1 + s.below(7)
		}
		if s.one(2) {
			out.Count = s.below(256)
		}
		if s.one(6) {
			out.Rows = 1 + s.below(16)
		}
		out.Timer, out.Place = s.one(3), s.one(6)
	case 4:
		out.Stops = s.one(6)
	}
	out.Restores = s.one(40)
	return out
}

// player plays the rows of a timer in units of which a frame has ymxr.MFP. The
// row of a source is that of its start, or -1 if the timer is stopped. last
// has the row of the source that ran last, also after a stop. kept has the
// last select and count that a row set.
type player struct {
	rate, next                int
	runs, waits, kept         ymxr.TimerRow
	row, pending, place, last int
	divisor, count, rows      int
}

func steps(count int) int {
	if count == 0 {
		return 256
	}
	return count
}

// sets sets a rate at this time. A new divisor applies to the steps that are
// left of the period, and a new count is used from the next period on.
func (p *player) sets(now, selects, count int, resets bool) {
	divisor := ymxr.Prescaler[selects] * p.rate
	if resets {
		p.next = now + divisor*steps(count)
	} else if divisor != p.divisor {
		p.next = now + (p.next-now+p.divisor-1)/p.divisor*divisor
	}
	p.divisor, p.count = divisor, steps(count)
}

// connects connects a source at this time. The place is random without a reset.
func (p *player) connects(s *sequence, now, row int, start ymxr.TimerRow) {
	stopped := p.row < 0
	p.runs, p.row, p.last, p.rows, p.pending = start, row, row, start.Rows, -1
	if p.place = s.below(p.rows); start.Place {
		p.place = 0
	}
	p.sets(now, start.Select, start.Count, start.Timer || stopped)
}

// plays performs a row at this time. An immediate start on a timer that runs
// can leave its rate as it is, and any other start then has the kept one.
func (p *player) plays(s *sequence, now, f int, row ymxr.TimerRow) {
	if row.Select >= 0 {
		p.kept.Select = row.Select
	}
	if row.Count >= 0 {
		p.kept.Count = row.Count
	}
	if row.Starts {
		rate := p.kept
		if p.row >= 0 && !row.Deferred {
			rate = p.runs
		}
		if row.Select < 0 {
			row.Select = rate.Select
		}
		if row.Count < 0 {
			row.Count = rate.Count
		}
	}
	switch {
	case row.Stops:
		p.row, p.pending = -1, -1
	case row.Starts && row.Deferred && p.row >= 0:
		p.waits, p.pending = row, f
	case row.Starts:
		p.connects(s, now, f, row)
	case p.row >= 0:
		if row.Select >= 0 {
			p.runs.Select = row.Select
		}
		if row.Count >= 0 {
			p.runs.Count = row.Count
		}
		p.sets(now, p.runs.Select, p.runs.Count, row.Timer)
		if row.Rows >= 0 {
			p.rows = row.Rows
		}
		if row.Place || p.place >= p.rows {
			p.place = 0
		}
	}
}

// ticks plays the ticks before this time.
func (p *player) ticks(s *sequence, end int) {
	for p.row >= 0 && p.next < end {
		now := p.next
		p.next += p.divisor * p.count
		switch {
		case p.place < p.rows-1:
			p.place++
		case p.pending >= 0:
			p.connects(s, now, p.pending, p.waits)
		case p.runs.Repeats:
			p.place = 0
		default:
			p.row = -1
		}
	}
}

// A timer that plays random rows must not have a source before a deferred start
// in a row where the lists do not have it. Before a row, the source that ran last
// must be that of the last start, or one in the list for the place. A frame is a
// thousandth shorter here than at 50 Hz, and a row comes up to a sixteenth of a
// frame later. The lists are those of the Java test.
func TestNoStartWaitsLongerThanTheLists(t *testing.T) {
	sum, waits, longest, others := crc32.NewIEEE(), 0, 0, 0
	for seed := range 3000 {
		s := &sequence{state: uint32(seed)}
		rows := make([]ymxr.TimerRow, 1+s.below(30))
		for f := range rows {
			rows[f] = randomTimerRow(s)
		}
		repeat := s.below(len(rows) + 1)
		found := ymxr.WaitsOf(len(rows), repeat, 50, func(pass, row int) ymxr.TimerRow {
			return rows[row]
		})
		fmt.Fprint(sum, found.Before, found.After, found.Places)
		p := player{rate: 50, row: -1, pending: -1, last: -1,
			kept: ymxr.TimerRow{Select: len(ymxr.Prescaler) - 1}}
		f, since, last := 0, 0, -1
		for frame := 0; frame < 400 && f < len(rows); frame++ {
			pass := min(1, frame/len(rows))
			now := frame*(ymxr.MFP-ymxr.MFP/1000) + s.below(ymxr.MFP/16)
			expects := func(list [2][][]int, when string) {
				if p.pending < 0 {
					since = frame
					return
				}
				waits, longest = waits+1, max(longest, frame-since)
				if !slices.Contains(list[pass][f], p.row) {
					t.Fatalf("list %d: at frame %d the source of row %d runs %s row %d, and the"+
						" list has %v", seed, frame, p.row, when, f, list[pass][f])
				}
			}
			p.ticks(s, now)
			expects(found.Before, "before")
			if p.last != last {
				if p.row < 0 {
					others++
				}
				if !slices.Contains(found.Places[pass][f], p.last) {
					t.Fatalf("list %d: at frame %d the source of row %d ran last before row %d, and"+
						" the list has %v", seed, frame, p.last, f, found.Places[pass][f])
				}
			}
			if rows[f].Starts {
				last = f
			}
			p.plays(s, now, f, rows[f])
			expects(found.After, "after")
			if rows[f].Restores {
				p.row, p.pending = -1, -1
			}
			if f++; f == len(rows) {
				f = repeat
			}
		}
	}
	if waits < 50000 || longest < 20 || others < 1000 {
		t.Fatal(fmt.Sprintf("%d rows have a start that waits, up to %d frames, and %d a stopped"+
			" timer whose last start was not performed, and the test is for 50000, 20 and 1000 or"+
			" more", waits, longest, others))
	}
	if got, want := sum.Sum32(), uint32(0x0d85173b); got != want {
		t.Fatalf("the sum of the lists is %#x, and it is %#x in Java", got, want)
	}
}
