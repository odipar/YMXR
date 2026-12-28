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
//	4       2      R, the rows of each member
//	6       2      M, the number of members
//	8       4      the offset of the first fine column
//	12      4      the offset of the room for handlers, or 0
//	16      4      the offset of the lowest byte that a tick reads
//	20      4      the offset of the highest byte that a tick reads
//	24      1      the shift: a fine column has 1 << shift bytes
//	25      1      the class
//	26      2M     the coarse column of each member, member 0 last
//	        ..     the fine column of each member, member 0 first
//
// Each offset is signed, and is from the first byte of the header. The word of
// a member is the distance from the first fine column to its coarse column,
// modulo 65,536.
//
// A tick reads the rows with a displacement of a signed word. If the arrays
// are out of reach of the handlers of the core, they are in groups, and each
// group has a room. Init copies the handlers for two columns into the room,
// and every row of the group is within reach of these copies. Two arrays with
// the same number of rows in the same group have the same class. A start from
// one to the other is the short one of the player.

// BoundArrays is the version of a bound tune with arrays.
const BoundArrays = 0x000C

// RoomBytes is the size of a room, for the four handlers for two columns.
const RoomBytes = 448

// The offsets in the header of an array.
const (
	arrayRowsAt    = 4
	arrayMembersAt = 6
	arrayFirstAt   = 8
	arrayRoomAt    = 12
	arrayLowAt     = 16
	arrayHighAt    = 20
	arrayShiftAt   = 24
	arrayClassAt   = 25
	arrayListAt    = 26
)

// arrayGroup is a group of arrays that share a room and their coarse columns.
// before has the arrays before the room, and after those after the room and
// the coarse columns.
type arrayGroup struct {
	before, after         []int
	beforeBytes, afterEnd int
	coarse                [][]byte
	coarseBytes           int
}

// shiftOf returns the shift for the fine columns of an array: the lowest with
// which a column has room for its rows.
func shiftOf(array *ymxr.Array) int {
	return max(1, bits.Len(uint(array.Rows()-1)))
}

// arrayBytes returns the size of an array, with its header and its list.
func arrayBytes(array *ymxr.Array) int {
	return arrayListAt + 2*len(array.Fine) + len(array.Fine)<<shiftOf(array)
}

// missing returns the coarse columns of an array that the group does not have,
// and their size. A column that is the end of a longer one is part of it,
// since the marker is in the last row of both.
func (g *arrayGroup) missing(array *ymxr.Array) ([][]byte, int) {
	var out [][]byte
	size := 0
	seen := map[int]bool{}
	for _, number := range array.Coarse {
		if seen[number] {
			continue
		}
		seen[number] = true
		column := array.Pool.Columns[number]
		if endOf(g.coarse, column) < 0 && endOf(out, column) < 0 {
			out = append(out, column)
			size += len(column)
		}
	}
	return out, size
}

// endOf returns the number of the first column that ends in this one, or -1.
func endOf(columns [][]byte, column []byte) int {
	for k, one := range columns {
		if bytes.HasSuffix(one, column) {
			return k
		}
	}
	return -1
}

// groupsOf divides the arrays over groups of which every row is within reach
// of the room. Without rooms there is one group.
func groupsOf(arrays []*ymxr.Array, rooms bool) []*arrayGroup {
	groups := []*arrayGroup{{afterEnd: RoomBytes}}
	for i, array := range arrays {
		if array == nil {
			continue
		}
		size := arrayBytes(array)
		g := groups[len(groups)-1]
		more, bytes := g.missing(array)
		after := even(g.coarseBytes+bytes) + g.afterEnd
		switch {
		case !rooms:
			g.after = append(g.after, i)
		case g.beforeBytes+size <= pcrelReach-RoomBytes && after <= pcrelReach:
			g.before = append(g.before, i)
			g.beforeBytes += size
		case after+size <= pcrelReach:
			g.after = append(g.after, i)
			g.afterEnd += size
		default:
			g = &arrayGroup{before: []int{i}, beforeBytes: size, afterEnd: RoomBytes}
			more, bytes = g.missing(array)
			groups = append(groups, g)
		}
		g.coarse = append(g.coarse, more...)
		g.coarseBytes += bytes
	}
	return groups
}

// layArrays returns the arrays as they are in a bound tune, with the offset of
// the header of each, or -1 for a source with a table.
func layArrays(arrays []*ymxr.Array, rooms bool) ([]byte, []int, error) {
	at := make([]int, len(arrays))
	for i := range at {
		at[i] = -1
	}
	classes := map[[2]int]int{}
	var out []byte
	for n, g := range groupsOf(arrays, rooms) {
		// The longest coarse columns are first, so that a shorter one can be
		// the end of a longer one.
		var coarse [][]byte
		all := append([][]byte(nil), g.coarse...)
		sort.SliceStable(all, func(a, b int) bool { return len(all[a]) > len(all[b]) })
		for _, column := range all {
			if endOf(coarse, column) < 0 {
				coarse = append(coarse, column)
			}
		}
		for _, i := range g.before {
			at[i] = len(out)
			out = append(out, make([]byte, arrayBytes(arrays[i]))...)
		}
		room := len(out)
		if rooms {
			out = append(out, make([]byte, RoomBytes)...)
		}
		first := make([]int, len(coarse))
		for k, column := range coarse {
			first[k] = len(out)
			out = append(out, column...)
		}
		out = append(out, make([]byte, len(out)&1)...)
		for _, i := range g.after {
			at[i] = len(out)
			out = append(out, make([]byte, arrayBytes(arrays[i]))...)
		}
		for _, i := range append(append([]int(nil), g.before...), g.after...) {
			array := arrays[i]
			key := [2]int{n, array.Rows()}
			class, found := classes[key]
			if !found {
				class = len(classes)
				classes[key] = class
			}
			if class > 255 {
				return nil, nil, errors.New("the arrays of the tune have more than 256" +
					" classes, and a class is a byte")
			}
			header := out[at[i]:]
			shift := shiftOf(array)
			members := len(array.Fine)
			fine := arrayListAt + 2*members
			copy(header, ymxr.ArrayMagic)
			ymxr.PutWord(header, arrayRowsAt, array.Rows())
			ymxr.PutWord(header, arrayMembersAt, members)
			ymxr.PutLong(header, arrayFirstAt, fine)
			if rooms {
				ymxr.PutLong(header, arrayRoomAt, room-at[i])
			}
			header[arrayShiftAt] = byte(shift)
			header[arrayClassAt] = byte(class)
			low, high := at[i]+fine, at[i]+fine+members<<shift-1
			for m, column := range array.Fine {
				copy(header[fine+m<<shift:], column)
				marked := array.Pool.Columns[array.Coarse[m]]
				k := endOf(coarse, marked)
				from := first[k] + len(coarse[k]) - len(marked)
				ymxr.PutWord(header, fine-2*m-2, (from-at[i]-fine)&0xFFFF)
				low, high = min(low, from), max(high, from+len(marked)-1)
			}
			ymxr.PutLong(header, arrayLowAt, low-at[i])
			ymxr.PutLong(header, arrayHighAt, high-at[i])
		}
	}
	return out, at, nil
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
	if options.Lean || options.Monitor || options.Callbacks || options.Buffered ||
		options.Ticks == Absolute {
		return fmt.Errorf("a tune with arrays of sources plays on one core, %s, which has"+
			" none of -perf, -lean, -abs, -callbacks and -buffered", ArrayCore)
	}
	return nil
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
