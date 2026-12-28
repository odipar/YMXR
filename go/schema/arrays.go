package schema

import (
	"slices"

	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/ymxr"
)

// numbering has, for each source of a tune with arrays, its number in the
// source column, and its member in the member column, or -1 for a source with a
// table. entries is the number of entries of the source index.
type numbering struct {
	number  []int
	member  []int
	marker  []int // the column with the marker, which a tick writes last
	entries int

	// values has the member at each start, by the effect and the row.
	values [4]map[int]int
}

// numberingOf numbers the sources, in the order of their first start. A source
// is a member of an array if it has two or three columns, one with the marker,
// and repeats from row 0. An array has sources with the same number of columns
// and of rows, up to ymxr.MembersOf of them. If there are more entries than
// numbers for them, each array has up to ymxr.MostMembers.
func numberingOf(rows []ymxs.Row, passes passes, started []int,
	sources []ymxs.Source) *numbering {
	out := filledTo(ymxr.MembersOf, rows, passes, started, sources)
	if out.entries > ymxr.Most {
		most := func(int) int { return ymxr.MostMembers }
		out = filledTo(most, rows, passes, started, sources)
	}
	return out
}

// filledTo does the same with a function that returns the most members of an
// array, by the number of rows.
func filledTo(most func(int) int, rows []ymxs.Row, passes passes, started []int,
	sources []ymxs.Source) *numbering {
	out := &numbering{number: make([]int, len(sources)), member: make([]int, len(sources))}
	for i := range out.values {
		out.values[i] = map[int]int{}
	}
	// An error here is reported later, where the tables of the sources are
	// made.
	marks, failed := markers(rows, passes, started, sources)
	out.marker = marks.column
	open := map[[2]int]int{} // the last array for a number of columns and of rows
	size := map[int]int{}    // the members of an array
	for n, source := range sources {
		to, repeats := source.Table.Repeat()
		columns, length := ymxs.SourceColumns(source), len(source.Table.Rows)
		if failed != nil || columns < 2 || marks.column[n] < 0 || !repeats || to != 0 ||
			length > ymxr.MostArrayRows {
			out.entries++
			out.number[n], out.member[n] = out.entries, -1
			continue
		}
		kind := [2]int{columns, length}
		array, found := open[kind]
		if !found || size[array] == most(length) {
			out.entries++
			array = out.entries
			open[kind] = array
		}
		out.number[n], out.member[n] = array, size[array]
		size[array]++
	}
	return out
}

// has reports whether a source is a member of an array.
func (n *numbering) has() bool {
	return n != nil && slices.ContainsFunc(n.member, func(m int) bool { return m >= 0 })
}

// start returns the number for the source column at a start of source s,
// counted from 0, and stores its member for row f of effect i.
func (n *numbering) start(s, i, f int) int {
	if n.member[s] >= 0 {
		n.values[i][f] = n.member[s]
	}
	return n.number[s]
}

// columns returns the four member columns. A row without a start of a member
// has the value of the row before it, which packs best.
func (n *numbering) columns(rows int) [][]byte {
	out := make([][]byte, 4)
	for i := range out {
		out[i] = make([]byte, rows)
		last := 0
		for f := range out[i] {
			if member, is := n.values[i][f]; is {
				last = member
			}
			out[i][f] = byte(last)
		}
	}
	return out
}

// join returns the entries of the source index: the sources with a table, and
// the arrays with their members. The arrays with the same number of columns and
// of rows share a pool.
func (n *numbering) join(built []ymxr.Source) []ymxr.Source {
	out := make([]ymxr.Source, n.entries)
	pools := map[[2]int]*ymxr.Pool{}
	for s, source := range built {
		at := n.number[s] - 1
		if n.member[s] < 0 {
			out[at] = source
			continue
		}
		if out[at].Array == nil {
			kind := [2]int{len(source.Columns), len(source.Columns[0])}
			if pools[kind] == nil {
				pools[kind] = &ymxr.Pool{}
			}
			out[at] = source
			out[at].Array = &ymxr.Array{Pool: pools[kind]}
		}
		var written [][]byte
		for c, column := range source.Columns {
			if c != n.marker[s] {
				written = append(written, column)
			}
		}
		out[at].Array.Add(append(written, source.Columns[n.marker[s]]))
	}
	return out
}
