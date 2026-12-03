package ymxr_test

import (
	"reflect"
	"testing"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxr/go/ymxr"
)

// A table of thirty columns, rows long and repeating to repeat, whose
// source column of effect i is runs[i]: 0x81 a start, 0x80 a Stop and 0 a
// row that leaves the effect as it is.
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

// One effect of a tune that plays once: started at row 2, stopped at row
// 5, started again at row 9.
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
	// the Stop at row 5, then rows 6 to 8 before the run at row 9: a gap of
	// three calls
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
	// effects 0 and 1 start at row 2: effect 0's claim is at call 1, and
	// effect 1's moves one call earlier
	table := runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81}, 1: {2: 0x81}})
	got := filled(t, ymxr.Claims{}, table, 3, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 1}, {Row: 1, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("two claims fill %+v, not %+v", got, want)
	}
	// both start at row 1: effect 1's claim moves before row 0, to init
	table = runsTable(t, 10, 10, map[int]map[int]byte{0: {1: 0x81}, 1: {1: 0x81}})
	got = filled(t, ymxr.Claims{}, table, 3, ymxr.Fill{Lazy: true})
	want = ymxr.Claims{Init: 2, Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 0}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("two claims at row 1 fill %+v, not %+v", got, want)
	}
}

func TestAChangeMovesPastTheWritersChanges(t *testing.T) {
	// effect 1 is explicit, claimed at the end of call 1; effect 0's lazy
	// claim moves to call 0
	table := runsTable(t, 10, 10, map[int]map[int]byte{0: {2: 0x81}, 1: {2: 0x81}})
	list := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 1, Effect: 1}}}
	got := filled(t, list, table, 3, ymxr.Fill{Lazy: true})
	want := ymxr.Claims{Entries: []ymxr.ClaimEntry{{Row: 0, Effect: 0}, {Row: 1, Effect: 1}}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("the fill beside the writer's claim is %+v, not %+v", got, want)
	}
}

func TestAGapEndsAtTheWrap(t *testing.T) {
	// a tune of 10 rows repeating to row 4: the effect starts at row 6 and
	// stops at row 8, so the loop runs it; the tune has the timer at the
	// wrap, and the lazy claim comes before the loop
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
