package ymxr

import (
	"bytes"
	"fmt"

	"github.com/odipar/dtx/go/dtx"
)

// Arrays of sources (the proposal in SPEC.md). With arrays, a tune has up to
// 32,512 sources: a source column selects an array, 1 to 127, and the member
// column of the effect a member of it, 0 to 255. The members of an array are
// sources with the same number of rows and the same number of columns, two or
// three. The columns are in the order in which a tick writes them, so the last
// one has the marker.
//
// The first column of each member is in the array. The columns after it are a
// block in a pool, because many members have the same one: the coarse periods
// of a tone, or the high bytes and the shapes of an envelope.
//
// An array is an entry of the source index, beside the sources with a table.
// In the file it has, in this order:
//
//	offset  bytes  what it is
//	0       4      YMXA
//	4       1      C, the columns of each member, 2 or 3
//	5       1      R, the rows of each member, 1 to 128
//	6       2      M, the number of members, 1 to 256
//	8       4      the offset of its pool from the first byte of the array
//	12      2M     the number of the block of each member
//	        MS     the first column of each member, S bytes: R, rounded up to
//	               an even number
//
// A pool has a word K, a byte C, a byte R, and K blocks of C - 1 columns, each
// of S bytes.

// VersionArray is the version with arrays of sources. The header is that of
// version 16, and the table has four member columns, after the mapping and the
// cut columns.
const VersionArray = 0x0011

// Arrays means that the tune has arrays of sources.
const Arrays = 0x2000

// MostMembers is the highest number of members of an array, since the member
// column has eight bits.
const MostMembers = 256

// arrayBytes is the size up to which the writer first fills an array. The
// binder puts whole arrays within reach of a room, and smaller arrays leave
// less space unused.
const arrayBytes = 4096

// MembersOf returns the number of members up to which the writer first fills
// an array of sources with this many rows.
func MembersOf(rows int) int {
	size := 2
	for size < rows {
		size *= 2
	}
	return min(MostMembers, arrayBytes/size)
}

// MostArrayRows is the highest number of rows of a member. A start shifts the
// member by the size of a column, and the result is a word.
const MostArrayRows = 128

// ArrayMagic is the first four bytes of an array.
var ArrayMagic = []byte{'Y', 'M', 'X', 'A'}

// The offsets in an array, and in a pool.
const (
	arrayColumnsAt = 4
	arrayRowsAt    = 5
	arrayMembersAt = 6
	arrayPoolAt    = 8
	arrayListAt    = 12
	poolBlocksAt   = 0
	poolColumnsAt  = 2
	poolRowsAt     = 3
	poolFirstAt    = 4
)

// Pool has the different blocks of arrays with the same number of columns and
// of rows. A block has the columns of a member after the first one.
type Pool struct {
	Blocks [][][]byte
	number map[string]int
}

// numberOf returns the number of a block, which is added if the pool does not
// have it.
func (p *Pool) numberOf(block [][]byte) int {
	if p.number == nil {
		p.number = map[string]int{}
	}
	key := string(bytes.Join(block, nil))
	at, found := p.number[key]
	if !found {
		at = len(p.Blocks)
		p.number[key] = at
		p.Blocks = append(p.Blocks, block)
	}
	return at
}

// Array is an array of sources: the first column of each member, and the
// number of its block in the pool.
type Array struct {
	First [][]byte
	Block []int
	Pool  *Pool
	// Runs is set by the binder for an array whose members have a list of
	// runs in place of the second column.
	Runs bool
}

// Rows returns R, the number of rows of each member.
func (a *Array) Rows() int {
	return len(a.First[0])
}

// Columns returns C, the number of columns of each member.
func (a *Array) Columns() int {
	return 1 + len(a.Pool.Blocks[0])
}

// Add adds a member, and returns its number. The columns are in the order of
// the writes.
func (a *Array) Add(columns [][]byte) int {
	a.First = append(a.First, columns[0])
	a.Block = append(a.Block, a.Pool.numberOf(columns[1:]))
	return len(a.First) - 1
}

// Member returns the columns of a member, in the order of the writes.
func (a *Array) Member(m int) [][]byte {
	return append([][]byte{a.First[m]}, a.Pool.Blocks[a.Block[m]]...)
}

// HasArrays reports whether the tune has arrays of sources.
func HasArrays(effects int) bool {
	return effects&Arrays != 0
}

// MemberColumnOf returns the member column of effect i, or -1 if the table does
// not have one. It comes after the mapping and the cut columns.
func MemberColumnOf(effects, i int) int {
	if !HasArrays(effects) {
		return -1
	}
	at := C + i
	if HasMapping(effects) {
		at += 4
	}
	if HasCuts(effects) {
		at += 4
	}
	return at
}

// claimed reports whether the header of this version has the claim list, and
// marks in the word at 10.
func claimed(version int) bool {
	return version == VersionClaim || version == VersionArray
}

// stride returns the bytes of a column of this many rows.
func stride(rows int) int {
	return (rows + 1) &^ 1
}

// bytes returns the array as it is in the file, with its pool at this offset
// from its first byte.
func (a *Array) bytes(pool int) []byte {
	size := stride(a.Rows())
	out := make([]byte, arrayListAt+(2+size)*len(a.First))
	copy(out, ArrayMagic)
	out[arrayColumnsAt] = byte(a.Columns())
	out[arrayRowsAt] = byte(a.Rows())
	PutWord(out, arrayMembersAt, len(a.First))
	PutLong(out, arrayPoolAt, pool)
	for m, number := range a.Block {
		PutWord(out, arrayListAt+2*m, number)
		copy(out[arrayListAt+2*len(a.First)+size*m:], a.First[m])
	}
	return out
}

// bytes returns the pool as it is in the file.
func (p *Pool) bytes() []byte {
	after, rows := len(p.Blocks[0]), len(p.Blocks[0][0])
	size := stride(rows)
	out := make([]byte, poolFirstAt+after*size*len(p.Blocks))
	PutWord(out, poolBlocksAt, len(p.Blocks))
	out[poolColumnsAt] = byte(1 + after)
	out[poolRowsAt] = byte(rows)
	for k, block := range p.Blocks {
		for c, column := range block {
			copy(out[poolFirstAt+size*(after*k+c):], column)
		}
	}
	return out
}

// isArray reports whether the entry of the source index at this offset is an
// array.
func isArray(file []byte, at int) bool {
	return at >= 0 && at+arrayListAt <= len(file) &&
		bytes.Equal(file[at:at+4], ArrayMagic)
}

// readArray reads the array at an offset of the file. pools has the pools that
// were read before, by their offset.
func readArray(file []byte, at int, pools map[int]*Pool) (*Array, error) {
	columns, rows := int(file[at+arrayColumnsAt]), int(file[at+arrayRowsAt])
	members := GetWord(file, at+arrayMembersAt)
	size := stride(rows)
	if columns < 2 || columns > 3 || rows < 1 || rows > MostArrayRows || members < 1 ||
		members > MostMembers || at+arrayListAt+(2+size)*members > len(file) {
		return nil, fmt.Errorf("the array at %d has %d members of %d columns and %d rows, and"+
			" an array has 1 to %d members of 2 or 3 columns and 1 to %d rows, inside the"+
			" file", at, members, columns, rows, MostMembers, MostArrayRows)
	}
	from := at + GetLong(file, at+arrayPoolAt)
	pool := pools[from]
	if pool == nil {
		if from < 0 || from+poolFirstAt > len(file) {
			return nil, fmt.Errorf("the pool at %d is outside the file", from)
		}
		blocks := GetWord(file, from+poolBlocksAt)
		if from+poolFirstAt+(columns-1)*size*blocks > len(file) ||
			int(file[from+poolColumnsAt]) != columns || int(file[from+poolRowsAt]) != rows {
			return nil, fmt.Errorf("the pool at %d has blocks of another size than the array"+
				" at %d", from, at)
		}
		pool = &Pool{}
		for k := 0; k < blocks; k++ {
			var block [][]byte
			for c := 0; c < columns-1; c++ {
				first := from + poolFirstAt + size*((columns-1)*k+c)
				block = append(block, file[first:first+rows])
			}
			pool.Blocks = append(pool.Blocks, block)
		}
		pools[from] = pool
	}
	out := &Array{Pool: pool}
	for m := 0; m < members; m++ {
		number := GetWord(file, at+arrayListAt+2*m)
		if number >= len(pool.Blocks) {
			return nil, fmt.Errorf("member %d of the array at %d has block %d, and its pool"+
				" has %d", m, at, number, len(pool.Blocks))
		}
		first := at + arrayListAt + 2*members + size*m
		out.First = append(out.First, file[first:first+rows])
		out.Block = append(out.Block, number)
	}
	return out, nil
}

// first returns the first member as a table, for a tool that only needs the
// number of columns and rows of a source.
func (a *Array) first() (*dtx.Table, error) {
	return dtx.NewTable(a.Rows(), 0, 1, a.Member(0))
}
