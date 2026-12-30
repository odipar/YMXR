package ymxr

import (
	"cmp"
	"fmt"
	"slices"

	"github.com/odipar/dtx/go/dtx"
)

// Claims is the claim list of a tune file, from version 16 on (SPEC.md 3.6):
// the timers that init claims, and then the claims and restores during the tune.
// Each of these happens at the end of the call for its row, after the last
// register write. An effect in the list is explicit. The timers of the other
// effects are implicit: init claims them and stop restores them (SPEC.md 4.1,
// 4.7).
//
//	offset  bytes  what it is
//	0       2      N, the number of entries
//	2       1      the claims at init, bit i for effect i, bits 7 to 4 are 0
//	3       1      0
//	4       6N     the entries: the row, a long; the effect, 0 to 3; and 0
//	               for a claim or 1 for a restore
//
// The entries are in the order of their rows. Within a row the restores come
// before the claims, and each of these in the order of the effects.
type Claims struct {
	Init    int
	Entries []ClaimEntry
}

// ClaimEntry is a claim or a restore of the timer of an effect, at the end of
// the call for this row.
type ClaimEntry struct {
	Row     int
	Effect  int
	Restore bool
}

// The size of the list without its entries, the size of an entry, and the
// highest number of entries, which is a word.
const (
	ClaimHead       = 4
	ClaimEntryBytes = 6
	MostClaims      = 65535
)

// Empty reports whether all timers of the tune are implicit.
func (c Claims) Empty() bool {
	return c.Init == 0 && len(c.Entries) == 0
}

// Effects returns the explicit effects, bit i for effect i.
func (c Claims) Effects() int {
	out := c.Init
	for _, entry := range c.Entries {
		out |= 1 << entry.Effect
	}
	return out
}

// Bytes returns the list as in the file (SPEC.md 3.6).
func (c Claims) Bytes() []byte {
	out := make([]byte, ClaimHead+ClaimEntryBytes*len(c.Entries))
	PutWord(out, 0, len(c.Entries))
	out[2] = byte(c.Init)
	at := ClaimHead
	for _, entry := range c.Entries {
		PutLong(out, at, entry.Row)
		out[at+4] = byte(entry.Effect)
		if entry.Restore {
			out[at+5] = 1
		}
		at += ClaimEntryBytes
	}
	return out
}

// Wrap returns the entry with which the list continues when the tune repeats:
// the first with a row of at least repeat, or the number of entries without
// one.
func (c Claims) Wrap(repeat int) int {
	k := 0
	for k < len(c.Entries) && c.Entries[k].Row < repeat {
		k++
	}
	return k
}

// Claimed returns the claims at the end of the call for row before, bit i for
// effect i.
func (c Claims) Claimed(before int) int {
	out := 0
	for _, entry := range c.Entries {
		if entry.Row == before && !entry.Restore {
			out |= 1 << entry.Effect
		}
	}
	return out
}

// Restored returns the restores at the end of the call for row f, bit i for
// effect i.
func (c Claims) Restored(f int) int {
	out := 0
	for _, entry := range c.Entries {
		if entry.Row == f && entry.Restore {
			out |= 1 << entry.Effect
		}
	}
	return out
}

// Fill selects which entries a tool adds for the implicit timers of a tune
// (doc/claims.md 4.3). With Lazy, a timer is claimed just before the first
// row that uses it. With Restores, it is restored after a Stop if the effect
// is then idle for at least Gap frames. Without, only stop restores it.
type Fill struct {
	Lazy     bool
	Restores bool
	Gap      int
}

// NoFill does not add entries: init claims each implicit timer and stop
// restores it.
var NoFill = Fill{}

// Gap is the number of idle frames for -restore without a number.
const Gap = 50

// Any reports whether the tool adds entries.
func (f Fill) Any() bool {
	return f.Lazy || f.Restores
}

// change is a claim or a restore that is to be added. The best place is the
// end of call at, but any call from first to last is possible, where -1 is
// init.
type change struct {
	effect  int
	restore bool
	at      int
	first   int
	last    int
}

// FillClaims returns the list with entries added for the implicit timers, as
// fill selects them (doc/claims.md 4.3). effects has the effects used with
// the bits above the byte. The explicit effects keep their entries. The tune
// must have a timer after a call if the timer can run then, or if the next
// row uses the effect (SPEC.md 4.1.1). Between these calls there are
// stretches in which the timer is idle, and there the host can have it:
// before the first use with Lazy, and after a Stop if the stretch is long
// enough. The stretch after the last Stop of a tune that plays once is always
// long enough.
//
// When a tune repeats, the owner after the last row must be the owner after
// the row before the repeat row. If an idle stretch reaches both places, the
// host has the timer only if it could have it in both. Otherwise the tune
// keeps it.
func FillClaims(list Claims, table *dtx.Table, effects int, fill Fill) (Claims, error) {
	if !fill.Any() {
		return list, nil
	}
	rows := table.Rows()
	repeat := table.Repeat()
	loops := repeat < rows
	taken := make([]bool, rows)
	for _, entry := range list.Entries {
		taken[entry.Row] = true
	}
	var changes []change
	init := list.Init
	implicit := effects & 0xF &^ list.Effects()
	for i := 0; i < 4; i++ {
		if implicit&(1<<i) == 0 {
			continue
		}
		tune := owner(table, effects, i, fill)
		if tune == nil {
			continue
		}
		if tune[0] {
			init |= 1 << i
		}
		// index k is for after the call for row k - 1, and index 0 for after
		// init
		for k := 1; k <= rows; k++ {
			if tune[k] && !tune[k-1] {
				first := k - 1
				for first > 0 && !tune[first-1] && !(loops && first == repeat+1) {
					first--
				}
				if loops && k-1 == repeat {
					// Each pass claims the timer in the call for the repeat
					// row. An earlier call is not in the loop.
					first = k
				}
				changes = append(changes, change{i, false, k - 1, first - 1, k - 1})
			} else if !tune[k] && tune[k-1] {
				last := k
				for last < rows && !tune[last+1] && !(loops && last == repeat) {
					last++
				}
				changes = append(changes, change{i, true, k - 1, k - 1, last - 1})
			}
		}
	}
	// The order is that of the rows, and then of the effects. A call can only
	// have one change here. If its place is in use, a claim moves to an
	// earlier call and a restore to a later one.
	slices.SortStableFunc(changes, func(a, b change) int {
		return cmp.Or(cmp.Compare(a.at, b.at), cmp.Compare(a.effect, b.effect))
	})
	entries := append([]ClaimEntry(nil), list.Entries...)
	restored := [4]int{-2, -2, -2, -2}
	for _, one := range changes {
		at := one.at
		if one.restore {
			for p := one.at; p <= one.last; p++ {
				if !taken[p] {
					at = p
					break
				}
			}
			restored[one.effect] = at
		} else {
			first := max(one.first, restored[one.effect]+1)
			for p := one.at; p >= first; p-- {
				if p < 0 || !taken[p] {
					at = p
					break
				}
			}
		}
		if at < 0 {
			init |= 1 << one.effect
			continue
		}
		taken[at] = true
		entries = append(entries, ClaimEntry{Row: at, Effect: one.effect,
			Restore: one.restore})
	}
	slices.SortStableFunc(entries, compareEntries)
	if len(entries) > MostClaims {
		return Claims{}, fmt.Errorf("the tune claims and restores a timer %d times, and a"+
			" claim list has %d entries", len(entries), MostClaims)
	}
	return Claims{Init: init, Entries: entries}, nil
}

// owner returns, for the timer of effect i, whether the tune has it (true) or
// the host (false): at index 0 after init, and at index k after the call for
// row k - 1. It returns nil if the effect is not used.
func owner(table *dtx.Table, effects, i int, fill Fill) []bool {
	rows := table.Rows()
	repeat := table.Repeat()
	loops := repeat < rows
	runs := make([]bool, rows)
	stops := make([]bool, rows)
	t := Effect + 4*i
	m := MappingColumnOf(effects, i)
	x := CutColumnOf(effects, i)
	any := false
	columns := TableColumns(table)
	for f := 0; f < rows; f++ {
		source := columns[t+1][f]
		control := columns[t+2][f]
		var mapping, cut byte
		if m >= 0 {
			mapping = columns[m][f]
		}
		if x >= 0 {
			cut = columns[x][f]
		}
		runs[f] = (source|control|mapping|cut)&0x80 != 0 || columns[t+3][f] != 0
		stops[f] = source == 0x80
		any = any || runs[f]
	}
	if !any {
		return nil
	}
	// The timer can run after call f if the last row that used the effect was
	// not a Stop. In a loop, that can be a row of the pass before.
	running := make([]bool, rows)
	on := false
	passes := 1
	if loops {
		passes = 3
	}
	for pass := 0; pass < passes; pass++ {
		f := 0
		if pass != 0 {
			f = repeat
		}
		for ; f < rows; f++ {
			if runs[f] {
				on = !stops[f]
			}
			running[f] = running[f] || on
		}
	}
	need := make([]bool, rows+1)
	need[0] = runs[0]
	inLoop := false
	for f := 0; f < rows; f++ {
		if f+1 < rows {
			need[f+1] = running[f] || runs[f+1]
		} else {
			need[f+1] = running[f] || loops && runs[repeat]
		}
		inLoop = inLoop || loops && f >= repeat && need[f+1]
	}
	host := false
	if loops && !need[repeat] && !need[rows] {
		// Here the timer is idle both at the repeat row and at the end. The
		// host can have it there only if it can have it in both stretches:
		// the one before the repeat row, and the one from the end back to the
		// repeat row.
		a := repeat
		for a > 0 && !need[a-1] {
			a--
		}
		end := rows
		for end > repeat+1 && !need[end-1] {
			end--
		}
		start := repeat
		if !need[repeat+1] {
			start++
			for start < rows && !need[start+1] {
				start++
			}
		}
		across := (rows - end + 1) + (start - repeat)
		if !inLoop {
			host = a > 0 && fill.Restores
		} else {
			before := fill.Lazy
			if a != 0 {
				before = back(fill, repeat-a+1+start-repeat)
			}
			host = before && back(fill, across)
		}
	}
	if loops && !host {
		need[repeat] = true
		need[rows] = true
	}
	tune := make([]bool, rows+1)
	for s := 0; s <= rows; s++ {
		if need[s] {
			tune[s] = true
			continue
		}
		e := s
		for e < rows && !need[e+1] && !(loops && e == repeat) {
			e++
		}
		wrap := host && (e == repeat || e == rows || s == repeat+1)
		var given bool
		switch {
		case wrap:
			given = host
		case s == 0:
			given = fill.Lazy
		case !loops && e == rows:
			given = fill.Restores
		default:
			given = back(fill, e-s+1)
		}
		for k := s; k <= e; k++ {
			tune[k] = !given
		}
		s = e
	}
	return tune
}

// Filled returns the tune with the claim list that FillClaims returns.
func Filled(tune File, fill Fill) (File, error) {
	if !fill.Any() {
		return tune, nil
	}
	list, err := FillClaims(tune.Claims, tune.Table, tune.Effects, fill)
	if err != nil {
		return File{}, err
	}
	return tune.WithClaims(list), nil
}

// back reports whether an idle stretch of this many frames after a Stop is
// long enough for a restore.
func back(fill Fill, frames int) bool {
	return fill.Restores && frames >= max(fill.Gap, 1)
}

// compareEntries compares two entries in the order of the list: by row, then
// restores before claims, then by effect.
func compareEntries(a, b ClaimEntry) int {
	restore := func(e ClaimEntry) int {
		if e.Restore {
			return 0
		}
		return 1
	}
	return cmp.Or(cmp.Compare(a.Row, b.Row), cmp.Compare(restore(a), restore(b)),
		cmp.Compare(a.Effect, b.Effect))
}
