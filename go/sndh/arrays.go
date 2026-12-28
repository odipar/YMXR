package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"math/bits"
	"sort"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// Arrays of sources in a bound tune (the proposal in BINARIES.md). A tune with
// arrays binds at version 12. The entry of an array in the source index is the
// offset of its header:
//
//	offset  bytes  what it is
//	0       4      YMXA
//	4       1      C, the columns of each member, 2 or 3
//	5       1      R, the rows of each member
//	6       2      M, the number of members
//	8       4      the offset of the first column of member 0
//	12      4      the offset of the room for handlers, or 0
//	16      4      the offset of the lowest byte that a tick reads
//	20      4      the offset of the highest byte that a tick reads
//	24      1      the shift: a column has 1 << shift bytes
//	25      1      the class
//	26      2M     the block of each member, member 0 last
//	        ..     the first column of each member, member 0 first
//
// Each offset is signed, and is from the first byte of the header. The word of
// a member is the distance from the first column of member 0 to the second
// column of the member, modulo 65,536. A third column comes after the second
// one, 1 << shift bytes further.
//
// A tick reads the rows with a displacement of a signed word. If the arrays
// are out of reach of the handlers of the core, those of two columns are in
// groups, and each group has a room. Init copies the handlers for two columns
// into the room, and every row of the group is within reach of these copies.
// Arrays of three columns are before the first group, within reach of the core.
// Two arrays with the same number of columns and of rows in the same group have
// the same class. A start from one to the other is the short one of the player.

// BoundArrays is the version of a bound tune with arrays.
const BoundArrays = 0x000C

// RoomBytes is the size of a room, for the four handlers for two columns, and
// RunRoomBytes that for the four handlers for lists of runs.
const (
	RoomBytes    = 448
	RunRoomBytes = 576
)

// MostRuns is the largest number of runs in a list. A start searches the list
// for the row that sounds, 30 cycles for each run, and one after a member with
// other rows, or in another room, does so with the interrupts masked.
const MostRuns = 24

// listOf returns the list of runs of a coarse column: a word for each run,
// with the number of its rows and its value, and then the first word again,
// with bit 7 set. A run has 127 rows at most.
func listOf(coarse []byte) []byte {
	var out []byte
	for _, one := range coarse {
		value := one &^ ymxr.Mark
		if n := len(out); n > 0 && out[n-1] == value && out[n-2] < 127 {
			out[n-2]++
		} else {
			out = append(out, 1, value)
		}
	}
	return append(out, out[0], out[1]|ymxr.Mark)
}

// withRuns returns the arrays of a tune. Those of two columns have lists of
// runs if listsPlay reports true, and if the ticks need fewer cycles then: 165
// more for each run and 72 fewer for each row, against a tick that writes both
// columns in the right order.
func withRuns(tune ymxr.File) []*ymxr.Array {
	if !listsPlay(tune) {
		return tune.Arrays
	}
	runs, all := 0, 0
	for _, array := range tune.Arrays {
		if array == nil || array.Columns() != 2 {
			continue
		}
		for _, number := range array.Block {
			list := len(listOf(array.Pool.Blocks[number][0]))/2 - 1
			if list > MostRuns || array.Rows() > 127 {
				return tune.Arrays
			}
			runs, all = runs+list, all+array.Rows()
		}
	}
	if 165*runs >= 72*all {
		return tune.Arrays
	}
	out := make([]*ymxr.Array, len(tune.Arrays))
	for i, array := range tune.Arrays {
		out[i] = array
		if array != nil && array.Columns() == 2 {
			one := *array
			one.Runs = true
			out[i] = &one
		}
	}
	return out
}

// The offsets in the header of an array.
const (
	arrayColumnsAt = 4
	arrayRowsAt    = 5
	arrayMembersAt = 6
	arrayFirstAt   = 8
	arrayRoomAt    = 12
	arrayLowAt     = 16
	arrayHighAt    = 20
	arrayShiftAt   = 24
	arrayClassAt   = 25
	arrayListAt    = 26
)

// arrayGroup is a group of arrays that share their blocks, and a room if it
// has one. before has the arrays before the room, and after those after the
// room and the blocks.
type arrayGroup struct {
	room                  bool
	before, after         []int
	beforeBytes, afterEnd int
	blocks                [][]byte
	blockBytes            int
}

// shiftOf returns the shift for the columns of an array: the lowest with which
// a column has room for its rows.
func shiftOf(array *ymxr.Array) int {
	return max(1, bits.Len(uint(array.Rows()-1)))
}

// blockOf returns a block of an array as it is in a bound tune. A third column
// is 1 << shift bytes after the second.
func blockOf(array *ymxr.Array, number int) []byte {
	if array.Runs {
		return listOf(array.Pool.Blocks[number][0])
	}
	var out []byte
	for c, column := range array.Pool.Blocks[number] {
		out = append(out, make([]byte, c<<shiftOf(array)-len(out))...)
		out = append(out, column...)
	}
	return out
}

// arrayBytes returns the size of an array, with its header and its list.
func arrayBytes(array *ymxr.Array) int {
	return even(arrayListAt + 2*len(array.First) + len(array.First)*strideOf(array))
}

// strideOf returns the distance between two first columns. With a list of
// runs, a column has row 0 again after the last one.
func strideOf(array *ymxr.Array) int {
	stride := 1 << shiftOf(array)
	if array.Runs {
		stride++
	}
	return stride
}

// roomOf returns the size of the room that the handlers of an array need.
func roomOf(array *ymxr.Array) int {
	if array.Runs {
		return RunRoomBytes
	}
	return RoomBytes
}

// missing returns the blocks of an array that the group does not have, and
// their size. A block that is the end of a longer one is part of it: the
// marker is in the last row of both.
func (g *arrayGroup) missing(array *ymxr.Array) ([][]byte, int) {
	var out [][]byte
	size := 0
	seen := map[int]bool{}
	for _, number := range array.Block {
		if seen[number] {
			continue
		}
		seen[number] = true
		block := blockOf(array, number)
		if endOf(g.blocks, block) < 0 && endOf(out, block) < 0 {
			out = append(out, block)
			size += len(block)
		}
	}
	return out, size
}

// endOf returns the number of the first block that ends in this one, or -1.
func endOf(blocks [][]byte, block []byte) int {
	for k, one := range blocks {
		if bytes.HasSuffix(one, block) {
			return k
		}
	}
	return -1
}

// groupsOf divides the arrays over groups. The first one does not have a room,
// and has the arrays of three columns, and without rooms all arrays. Every row
// of another group is within reach of its room.
func groupsOf(arrays []*ymxr.Array, rooms bool) []*arrayGroup {
	groups := []*arrayGroup{{}}
	for i, array := range arrays {
		if array == nil {
			continue
		}
		size := arrayBytes(array)
		g := groups[len(groups)-1]
		if !rooms || array.Columns() == 3 {
			g = groups[0]
		} else if !g.room {
			g = &arrayGroup{room: true, afterEnd: roomOf(array)}
			groups = append(groups, g)
		}
		more, bytes := g.missing(array)
		after := even(g.blockBytes+bytes) + g.afterEnd
		switch {
		case !g.room:
			g.after = append(g.after, i)
		case g.beforeBytes+size <= pcrelReach-roomOf(array) && after <= pcrelReach:
			g.before = append(g.before, i)
			g.beforeBytes += size
		case after+size <= pcrelReach:
			g.after = append(g.after, i)
			g.afterEnd += size
		default:
			g = &arrayGroup{room: true, before: []int{i}, beforeBytes: size,
				afterEnd: roomOf(array)}
			more, bytes = g.missing(array)
			groups = append(groups, g)
		}
		g.blocks = append(g.blocks, more...)
		g.blockBytes += bytes
	}
	return groups
}

// arrayLayout is the arrays as they are in a bound tune. at has the offset of
// the header of each, or -1 for a source with a table. near is the number of
// bytes that the handlers of the core have to reach.
type arrayLayout struct {
	bytes []byte
	at    []int
	near  int
}

// layArrays returns the layout of the arrays.
func layArrays(arrays []*ymxr.Array, rooms bool) (arrayLayout, error) {
	at := make([]int, len(arrays))
	for i := range at {
		at[i] = -1
	}
	classes := map[[3]int]int{}
	var out []byte
	near := 0
	for n, g := range groupsOf(arrays, rooms) {
		// The longest blocks are first, so that a shorter one can be the end
		// of a longer one.
		var blocks [][]byte
		all := append([][]byte(nil), g.blocks...)
		sort.SliceStable(all, func(a, b int) bool { return len(all[a]) > len(all[b]) })
		for _, block := range all {
			if endOf(blocks, block) < 0 {
				blocks = append(blocks, block)
			}
		}
		for _, i := range g.before {
			at[i] = len(out)
			out = append(out, make([]byte, arrayBytes(arrays[i]))...)
		}
		room := len(out)
		if g.room {
			out = append(out, make([]byte, roomOf(arrays[g.before[0]]))...)
		}
		first := make([]int, len(blocks))
		for k, block := range blocks {
			first[k] = len(out)
			out = append(out, block...)
		}
		out = append(out, make([]byte, len(out)&1)...)
		for _, i := range g.after {
			at[i] = len(out)
			out = append(out, make([]byte, arrayBytes(arrays[i]))...)
		}
		if n == 0 {
			near = len(out)
		}
		for _, i := range append(append([]int(nil), g.before...), g.after...) {
			array := arrays[i]
			key := [3]int{n, array.Columns(), array.Rows()}
			class, found := classes[key]
			if !found {
				class = len(classes)
				classes[key] = class
			}
			if class > 255 {
				return arrayLayout{}, errors.New("the arrays of the tune have more than 256" +
					" classes, and a class is a byte")
			}
			header := out[at[i]:]
			shift := shiftOf(array)
			members := len(array.First)
			start := arrayListAt + 2*members
			copy(header, ymxr.ArrayMagic)
			header[arrayColumnsAt] = byte(array.Columns())
			if array.Runs {
				header[arrayColumnsAt] = 1
			}
			header[arrayRowsAt] = byte(array.Rows())
			ymxr.PutWord(header, arrayMembersAt, members)
			ymxr.PutLong(header, arrayFirstAt, start)
			if g.room {
				ymxr.PutLong(header, arrayRoomAt, room-at[i])
			}
			header[arrayShiftAt] = byte(shift)
			header[arrayClassAt] = byte(class)
			stride := strideOf(array)
			low, high := at[i]+start, at[i]+start+members*stride-1
			for m, column := range array.First {
				copy(header[start+m*stride:], column)
				if array.Runs {
					header[start+m*stride+len(column)] = column[0]
				}
				block := blockOf(array, array.Block[m])
				k := endOf(blocks, block)
				from := first[k] + len(blocks[k]) - len(block)
				ymxr.PutWord(header, start-2*m-2, (from-at[i]-start)&0xFFFF)
				low, high = min(low, from), max(high, from+len(block)-1)
			}
			ymxr.PutLong(header, arrayLowAt, low-at[i])
			ymxr.PutLong(header, arrayHighAt, high-at[i])
		}
	}
	return arrayLayout{bytes: out, at: at, near: near}, nil
}

// arraysPlay returns an error for a tune with arrays that also has something
// for which the prototype does not have a core.
func arraysPlay(tune ymxr.File, options Options) error {
	if !ymxr.HasArrays(tune.Effects) {
		return nil
	}
	if needsDefer(tune) || needsMap(tune) {
		return errors.New("a tune with arrays of sources and with deferred starts, mappings," +
			" cuts or copy from frame needs a core that is not built")
	}
	if ymxr.HasSyncs(tune.Effects) {
		return errors.New("a tune with arrays of sources and with syncs needs a core that is" +
			" not built")
	}
	if options.Lean || options.Monitor || options.Callbacks || options.Buffered ||
		options.Ticks == Absolute {
		return fmt.Errorf("a tune with arrays of sources plays on one core, %s, which has"+
			" none of -raster, -lean, -abs, -callbacks and -buffered", ArrayCore)
	}
	return nil
}

// listsPlay reports whether the members of two columns in a tune can have
// lists of runs. A tick then writes the coarse register only in the first row
// of a run, so the coarse value of the run must stay on the chip until the
// next one. The result is false if a row
//
//   - starts such a member on a target other than a tone,
//   - starts one after a stop, or after another kind of source, without a
//     reset of the place, or starts another kind after one without it,
//   - starts the timer of one again after a stop, without a source,
//   - sets the coarse register of a voice that one plays, also in the row of
//     its start, because a tick can come before that write (SPEC.md 4.2.1),
//   - or leaves two timers on the voice of one. A later effect that leaves the
//     voice in the row of the start is such a timer, because its ticks can come
//     after the start.
func listsPlay(tune ymxr.File) bool {
	type effect struct {
		kept, target    int  // the kept target, and that of the running source
		listed, running bool // the source is such a member, and its timer runs
	}
	now := [4]effect{{target: -1}, {target: -1}, {target: -1}, {target: -1}}
	rows, found := tune.Table.Rows(), false
	// the rows, and then the loop once more after the last one
	for _, from := range []int{0, tune.Table.Repeat()} {
		for r := from; r < rows; r++ {
			column := func(c int) (int, bool) {
				one := tune.Table.Column(c)[r]
				return int(one &^ 0x80), one&0x80 != 0
			}
			before, started := now, [4]bool{}
			for i := range now {
				one := &now[i]
				if target, set := column(14 + 4*i); set {
					one.kept = target
				}
				number, source := column(15 + 4*i)
				control, controlled := column(16 + 4*i)
				reset := controlled && control&0x20 != 0
				if source && number == 0 {
					one.running = false
				}
				switch {
				case source && number != 0:
					array := tune.Arrays[number-1]
					list := array != nil && array.Columns() == 2
					if list && (one.kept < 14 || one.kept > 16) ||
						!reset && (list || one.listed) && !(list && one.listed && one.running) {
						return false
					}
					one.target, one.listed, one.running, started[i] = one.kept, list, true, true
					found = found || list
				case controlled && !one.running:
					if one.listed && !reset {
						return false
					}
					one.running, started[i] = true, true
				}
			}
			for i, one := range now {
				if !one.listed || !one.running {
					continue
				}
				voice := one.target - 14
				if _, set := column(2*voice + 1); set {
					return false
				}
				for k := range now {
					if k != i && now[k].running && writesPeriod(now[k].target, voice) ||
						k > i && started[i] && before[k].running &&
							writesPeriod(before[k].target, voice) {
						return false
					}
				}
			}
		}
	}
	return found
}

// writesPeriod reports whether a target writes the period of a voice: one of
// its two registers, the tone or the voice.
func writesPeriod(target, voice int) bool {
	return target == 2*voice || target == 2*voice+1 || target == 14+voice || target == 17+voice
}

// ArrayCore is the core for a tune with arrays of sources.
const ArrayCore = "YMXR_sndh-arrays.bin"

// arrayCore returns the core for a tune with arrays, linked for it like every
// other core.
func arrayCore(options Options, tunes []ymxr.File, loops int) ([]byte, error) {
	core, err := binaries.Read(ArrayCore)
	if err != nil || !options.Link {
		return core, err
	}
	table, err := CarriedPieces(ArrayCore)
	if err != nil {
		return nil, err
	}
	return Link(core, table, BlocksOf(tunes, loops, false))
}
