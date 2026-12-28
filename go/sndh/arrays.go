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

// RoomBytes is the size of a room, for the four handlers for two columns.
const RoomBytes = 448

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
	var out []byte
	for c, column := range array.Pool.Blocks[number] {
		out = append(out, make([]byte, c<<shiftOf(array)-len(out))...)
		out = append(out, column...)
	}
	return out
}

// arrayBytes returns the size of an array, with its header and its list.
func arrayBytes(array *ymxr.Array) int {
	return arrayListAt + 2*len(array.First) + len(array.First)<<shiftOf(array)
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
			g = &arrayGroup{room: true, afterEnd: RoomBytes}
			groups = append(groups, g)
		}
		more, bytes := g.missing(array)
		after := even(g.blockBytes+bytes) + g.afterEnd
		switch {
		case !g.room:
			g.after = append(g.after, i)
		case g.beforeBytes+size <= pcrelReach-RoomBytes && after <= pcrelReach:
			g.before = append(g.before, i)
			g.beforeBytes += size
		case after+size <= pcrelReach:
			g.after = append(g.after, i)
			g.afterEnd += size
		default:
			g = &arrayGroup{room: true, before: []int{i}, beforeBytes: size,
				afterEnd: RoomBytes}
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
			out = append(out, make([]byte, RoomBytes)...)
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
			header[arrayRowsAt] = byte(array.Rows())
			ymxr.PutWord(header, arrayMembersAt, members)
			ymxr.PutLong(header, arrayFirstAt, start)
			if g.room {
				ymxr.PutLong(header, arrayRoomAt, room-at[i])
			}
			header[arrayShiftAt] = byte(shift)
			header[arrayClassAt] = byte(class)
			low, high := at[i]+start, at[i]+start+members<<shift-1
			for m, column := range array.First {
				copy(header[start+m<<shift:], column)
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
