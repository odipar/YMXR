package ymxr

import (
	"cmp"
	"fmt"
	"slices"

	"github.com/odipar/dtx/go/dtx"
)

// Claims is the claim list of a tune file of version 16 (SPEC.md 3.6): the
// effects whose timers init keeps and claims, and the entries, each a
// claim or a restore of an effect's timer at the end of a row's call,
// after the call's last write. An effect the list names is explicit; init
// claims each other effect the tune runs and stop releases it (SPEC.md
// 4.1, 4.7).
//
//	offset  bytes  what it is
//	0       2      N, the entries
//	2       1      the claims at init: bit i where init keeps and claims
//	               effect i's timer, bits 7 to 4 0
//	3       1      0
//	4       6N     the entries: the row, a long; the effect, 0 to 3; 0 for
//	               a claim or 1 for a restore
//
// The entries are in row order, and within a row the restores before the
// claims, effects 0 to 3.
type Claims struct {
	Init    int
	Entries []ClaimEntry
}

// ClaimEntry is an entry of the claim list: at the end of the call that
// reads Row, a claim or, where Restore, a restore of the timer of Effect.
type ClaimEntry struct {
	Row     int
	Effect  int
	Restore bool
}

// The bytes before the entries, the bytes of an entry, and the most
// entries the word N counts.
const (
	ClaimHead       = 4
	ClaimEntryBytes = 6
	MostClaims      = 65535
)

// Empty is whether every timer of the tune is implicit.
func (c Claims) Empty() bool {
	return c.Init == 0 && len(c.Entries) == 0
}

// Effects is the effects the list names, bit i for effect i: the explicit
// effects.
func (c Claims) Effects() int {
	out := c.Init
	for _, entry := range c.Entries {
		out |= 1 << entry.Effect
	}
	return out
}

// Bytes is the list's bytes (SPEC.md 3.6).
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

// Wrap is the first entry the wrap returns to: the first whose row is
// repeat or later, or the entry count where none is.
func (c Claims) Wrap(repeat int) int {
	k := 0
	for k < len(c.Entries) && c.Entries[k].Row < repeat {
		k++
	}
	return k
}

// Claimed is the claims at the end of the call that reads row before, bit
// i for effect i.
func (c Claims) Claimed(before int) int {
	out := 0
	for _, entry := range c.Entries {
		if entry.Row == before && !entry.Restore {
			out |= 1 << entry.Effect
		}
	}
	return out
}

// Restored is the restores at the end of the call that reads row f, bit i
// for effect i.
func (c Claims) Restored(f int) int {
	out := 0
	for _, entry := range c.Entries {
		if entry.Row == f && entry.Restore {
			out |= 1 << entry.Effect
		}
	}
	return out
}

// Fill is the entries a tool fills in for the implicit timers of a tune
// (doc/claims.md 4.3): with Lazy a claim at the first row that runs the
// effect, and with Restores a restore at each Stop followed by Gap frames
// or more before the effect runs again. With Restores false, the player
// restores a filled timer at stop alone.
type Fill struct {
	Lazy     bool
	Restores bool
	Gap      int
}

// NoFill claims each implicit timer at init and releases it at stop.
var NoFill = Fill{}

// Gap is the gap of -restore with G absent, in frames.
const Gap = 50

// Any is whether the tool fills in any timer.
func (f Fill) Any() bool {
	return f.Lazy || f.Restores
}

// change is a change the fill places: at the end of call at, where it
// begins, and within calls first to last, -1 for init.
type change struct {
	effect  int
	restore bool
	at      int
	first   int
	last    int
}

// FillClaims is the list with the implicit timers of a tune filled in
// (doc/claims.md 4.3), effects its effects byte with the bits above it and
// table its table. The tune has the timer of effect i after a call where
// the timer may run after it, in the first pass or a loop, and where the
// next row runs the effect (SPEC.md 4.1.1). The host has it in the other
// calls of a stretch the fill returns: the calls before the first run
// with Lazy; with a gap, the calls after the Stop of the last run, and the
// calls between a Stop and the next run where they are the gap or more.
// In a tune that repeats, the one of the two that has the timer after the
// last row has it after row RR - 1, the host where the fill returns both
// stretches and the tune otherwise. The list's explicit effects keep their
// entries.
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
		// index k is the state after the call that reads row k - 1, index
		// 0 after init
		for k := 1; k <= rows; k++ {
			if tune[k] && !tune[k-1] {
				first := k - 1
				for first > 0 && !tune[first-1] && !(loops && first == repeat+1) {
					first--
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
	// in row order, and within a row effects 0 to 3; a claim moves one call
	// earlier and a restore one later until it is the only change of its
	// call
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

// owner is which of the two has the timer of effect i after init and after
// each call, true for the tune, index k after the call that reads row k -
// 1; nil where no row runs the effect.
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
	// the timer may run after call f where the last row before it that
	// runs the effect is other than a Stop, in the first pass or a loop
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
		// the stretch before the repeat row, and the one through the wrap:
		// the host has the timer at the wrap where the fill returns both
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

// Filled is the tune with the claim list fill writes for its implicit
// timers (doc/claims.md 4.3).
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

// back is whether the fill returns a stretch of frames calls between a
// Stop and the next run.
func back(fill Fill, frames int) bool {
	return fill.Restores && frames >= max(fill.Gap, 1)
}

// compareEntries orders two entries as the list has them: in row order,
// and within a row the restores before the claims, effects 0 to 3.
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
