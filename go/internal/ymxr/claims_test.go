package ymxr_test

import (
	"reflect"
	"testing"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// runsTable returns a table of thirty columns and this many rows that repeats
// to repeat. runs has the source column of each effect: 0x81 for a start and
// 0x80 for a stop. A row that is not in it has 0 and leaves the effect as it
// is.
func runsTable(t *testing.T, rows, repeat int, runs map[int]map[int]byte) *dtx.Table {
	t.Helper()
	columns := make([][]byte, ymxr.C)
	for c := range columns {
		columns[c] = make([]byte, rows)
	}
	for i, rowsOf := range runs {
		for f, source := range rowsOf {
			columns[ymxr.Effect+4*i+1][f] = source
		}
	}
	table, err := dtx.NewTable(rows, repeat, 1, columns)
	if err != nil {
		t.Fatal(err)
	}
	return table
}

func filled(t *testing.T, list ymxr.Claims, table *dtx.Table, effects int,
	fill ymxr.Fill) ymxr.Claims {
	t.Helper()
	out, err := ymxr.FillClaims(list, table, effects, fill)
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// onceTable has an effect in a tune that plays once: it starts in row 2,
// stops in row 5 and starts again in row 9.
func onceTable(t *testing.T) *dtx.Table {
	return runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81, 5: 0x80, 9: 0x81}})
}

func TestEachImplicitTimerIsClaimedAtInitWithoutAFill(t *testing.T) {
	got := filled(t, ymxr.Claims{}, onceTable(t), 1, ymxr.NoFill)
	if !got.Empty() {
		t.Fatalf("the list without a fill is %+v, and init claims an implicit timer", got)
	}
}

func TestLazyClaimsAtTheCallBeforeTheFirstRun(t *testing.T) {
	got := filled(t, ymxr.Claims{}, onceTable(t), 1, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 1, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("-lazy fills %+v, not %+v", got, want)
	}
}

func TestRestoreReturnsATimerOverAGapOfGFramesOrMore(t *testing.T) {
	// after the stop in row 5, rows 6 to 8 come before the start in row 9,
	// which is a gap of three calls
	got := filled(t, ymxr.Claims{}, onceTable(t), 1, ymxr.Fill{Restores: true, Gap: 2})
	want := ymxr.Claims{Init: 1, Entries: []ymxr.ClaimEntry{
		{Row: 5, Effect: 0, Restore: true}, {Row: 8, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("-restore2 fills %+v, not %+v", got, want)
	}
	if got := filled(t, ymxr.Claims{}, onceTable(t), 1,
		ymxr.Fill{Restores: true, Gap: 4}); !reflect.DeepEqual(got, ymxr.Claims{Init: 1}) {
		t.Fatalf("-restore4 fills %+v, and the gap is three calls", got)
	}
}

func TestGZeroRestoresAsGOne(t *testing.T) {
	zero := filled(t, ymxr.Claims{}, onceTable(t), 1, ymxr.Fill{Restores: true})
	one := filled(t, ymxr.Claims{}, onceTable(t), 1, ymxr.Fill{Restores: true, Gap: 1})
	if !reflect.DeepEqual(zero, one) {
		t.Fatalf("-restore0 fills %+v, and -restore1 %+v", zero, one)
	}
}

func TestATuneThatPlaysOnceRestoresAfterItsLastStop(t *testing.T) {
	table := runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81, 5: 0x80}})
	got := filled(t, ymxr.Claims{}, table, 1, ymxr.Fill{Lazy: true, Restores: true, Gap: 50})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{
		{Row: 1, Effect: 0}, {Row: 5, Effect: 0, Restore: true}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("-lazy -restore fills %+v, not %+v", got, want)
	}
}

func TestAChangeMovesUntilItIsTheOnlyChangeOfItsCall(t *testing.T) {
	// effects 0 and 1 both start in row 2: the claim of effect 0 is in call
	// 1, and that of effect 1 one call earlier
	table := runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81}, 1: {2: 0x81}})
	got := filled(t, ymxr.Claims{}, table, 3, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 1}, {Row: 1, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("two claims fill %+v, not %+v", got, want)
	}
	// both start in row 1: the claim of effect 1 would be before row 0, so it
	// is in init
	table = runsTable(t, 10, 10, map[int]map[int]byte{0: {1: 0x81}, 1: {1: 0x81}})
	got = filled(t, ymxr.Claims{}, table, 3, ymxr.Fill{Lazy: true})
	want = ymxr.Claims{Init: 2, Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("two claims at row 1 fill %+v, not %+v", got, want)
	}
}

func TestAChangeMovesPastTheWritersChanges(t *testing.T) {
	// the claim of effect 1 is explicit, at the end of call 1, so the lazy
	// claim of effect 0 is in call 0
	table := runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81}, 1: {2: 0x81}})
	list := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 1, Effect: 1}}}
	got := filled(t, list, table, 3, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 0}, {Row: 1, Effect: 1}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("the fill beside the writer's claim is %+v, not %+v", got, want)
	}
}

func TestAGapEndsAtTheWrap(t *testing.T) {
	// A tune of 10 rows that repeats to row 4. The effect starts in row 6 and
	// stops in row 8, so it runs in the loop. The tune then has the timer
	// when it repeats, and the lazy claim comes before the loop.
	table := runsTable(t, 10, 4, map[int]map[int]byte{0: {6: 0x81, 8: 0x80}})
	got := filled(t, ymxr.Claims{}, table, 1, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 3, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("-lazy in a loop fills %+v, not %+v", got, want)
	}
	if got.Wrap(4) != 1 {
		t.Fatalf("the wrap returns to entry %d, and every entry is before row 4",
			got.Wrap(4))
	}
}

// Each pass needs the claims in the call for the repeat row, so they stay
// there, also where the call has another entry (tools.md 4.8).
func TestAClaimAtTheRepeatRowStaysInTheLoop(t *testing.T) {
	fill := ymxr.Fill{Lazy: true, Restores: true, Gap: 1}
	later := map[int]byte{0: 0x81, 1: 0x80, 5: 0x81, 6: 0x80}
	for _, one := range []struct {
		list    ymxr.Claims
		table   *dtx.Table
		init    int
		entries []ymxr.ClaimEntry
	}{
		// Both effects start in row 1 and stop in row 2, and the tune repeats
		// to row 0. Each pass claims both timers in call 0, the only call
		// between the repeat and row 1.
		{ymxr.Claims{}, runsTable(t, 5, 0, map[int]map[int]byte{
			0: {1: 0x81, 2: 0x80}, 1: {1: 0x81, 2: 0x80}}), 0, []ymxr.ClaimEntry{
			{Row: 0, Effect: 0}, {Row: 0, Effect: 1},
			{Row: 2, Effect: 0, Restore: true}, {Row: 3, Effect: 1, Restore: true}}},
		// The repeat row is row 4. Call 3 is idle and has no entry, but it is
		// before the loop.
		{ymxr.Claims{}, runsTable(t, 9, 4, map[int]map[int]byte{0: later, 1: later}), 3,
			[]ymxr.ClaimEntry{
				{Row: 1, Effect: 0, Restore: true}, {Row: 2, Effect: 1, Restore: true},
				{Row: 4, Effect: 0}, {Row: 4, Effect: 1},
				{Row: 6, Effect: 0, Restore: true}, {Row: 7, Effect: 1, Restore: true}}},
		// The tune claims or restores the timer of effect 1 in every row.
		{ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 1},
			{Row: 1, Effect: 1, Restore: true}, {Row: 2, Effect: 1},
			{Row: 3, Effect: 1, Restore: true}}},
			runsTable(t, 4, 0, map[int]map[int]byte{0: {1: 0x81, 2: 0x80}}), 0,
			[]ymxr.ClaimEntry{{Row: 0, Effect: 0}, {Row: 0, Effect: 1},
				{Row: 1, Effect: 1, Restore: true}, {Row: 2, Effect: 0, Restore: true},
				{Row: 2, Effect: 1}, {Row: 3, Effect: 1, Restore: true}}},
	} {
		got := filled(t, one.list, one.table, 3, fill)
		if want := (ymxr.Claims{Init: one.init, Entries: one.entries}); !reflect.DeepEqual(got, want) {
			t.Errorf("-lazy -restore1 fills %+v, not %+v", got, want)
		}
	}
}

// The row of an entry is an unsigned long, so the reader must compare the
// order of two rows of 2^31 and more.
func TestTheRowsOfAListAreUnsigned(t *testing.T) {
	list := []byte{0, 2, 0, 0, 0x80, 0, 0, 5, 0, 0, 0x80, 0, 0, 1, 0, 1}
	_, err := ymxr.ReadClaims(list, 0)
	if err == nil || err.Error() != "entry 2 of the claim list comes before entry 1: the"+
		" entries are in row order, and within a row the restores before the claims,"+
		" effects 0 to 3" {
		t.Errorf("the rows $80000005 and $80000001 have the error %v", err)
	}
	list[7] = 1
	if _, err := ymxr.ReadClaims(list, 0); err == nil {
		t.Error("a claim and then a restore in the same row is no error")
	}
	list[13] = 5
	if read, err := ymxr.ReadClaims(list, 0); err != nil || len(read.Entries) != 2 {
		t.Errorf("the rows $80000001 and $80000005 are %+v, %v", read, err)
	}
}

func TestAListReadsBackFromItsBytes(t *testing.T) {
	list := ymxr.Claims{Init: 5, Entries: []ymxr.ClaimEntry{
		{Row: 3, Effect: 2, Restore: true}, {Row: 3, Effect: 1}, {Row: 70000, Effect: 3}}}
	want := []byte{0, 3, 5, 0, 0, 0, 0, 3, 2, 1, 0, 0, 0, 3, 1, 0, 0, 1, 0x11, 0x70, 3, 0}
	if got := list.Bytes(); !reflect.DeepEqual(got, want) {
		t.Fatalf("the list's bytes are % x, not % x", got, want)
	}
	if list.Effects() != 0xF {
		t.Fatalf("the list names effects %#x", list.Effects())
	}
	if list.Claimed(3) != 2 || list.Restored(3) != 4 {
		t.Fatalf("row 3 claims %#x and restores %#x", list.Claimed(3), list.Restored(3))
	}
}
