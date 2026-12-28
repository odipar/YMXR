package ymxr

import (
	"bytes"
	"fmt"

	"github.com/odipar/dtx/go/dtx"
)

// Arrays of sources (the proposal in SPEC.md). With arrays, a tune has up to
// 32,512 sources: a source column selects an array, 1 to 127, and the member
// column of the effect a member of it, 0 to 255. The members of an array are
// sources of two columns with the same number of rows. The fine column of each
// member is in the array. Its coarse column is in a pool, because many members
// have the same one.
//
// An array is an entry of the source index, beside the sources with a table.
// In the file it has, in this order:
//
//	offset  bytes  what it is
//	0       4      YMXA
//	4       2      R, the rows of each member
//	6       2      M, the number of members, 1 to 256
//	8       4      the offset of its pool from the first byte of the array
//	12      2M     the number of the coarse column of each member
//	        MS     the fine column of each member, S bytes: R, rounded up to an
//	               even number
//
// A pool has a word K, a word R and K coarse columns of S bytes. The last row
// of a coarse column has the marker.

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

// The offsets in an array, and in a pool of coarse columns.
const (
	arrayRowsAt    = 4
	arrayMembersAt = 6
	arrayPoolAt    = 8
	arrayListAt    = 12
	poolColumnsAt  = 0
	poolRowsAt     = 2
	poolFirstAt    = 4
)

// Pool has the different coarse columns of arrays with the same number of
// rows.
type Pool struct {
	Columns [][]byte
	number  map[string]int
}

// numberOf returns the number of a coarse column, which is added if the pool
// does not have it.
func (p *Pool) numberOf(column []byte) int {
	if p.number == nil {
		p.number = map[string]int{}
	}
	at, found := p.number[string(column)]
	if !found {
		at = len(p.Columns)
		p.number[string(column)] = at
		p.Columns = append(p.Columns, column)
	}
	return at
}

// Array is an array of sources: the fine column of each member, and the number
// of its coarse column in the pool.
type Array struct {
	Fine   [][]byte
	Coarse []int
	Pool   *Pool
}

// Rows returns R, the number of rows of each member.
func (a *Array) Rows() int {
	return len(a.Fine[0])
}

// Add adds a member, and returns its number.
func (a *Array) Add(fine, coarse []byte) int {
	a.Fine = append(a.Fine, fine)
	a.Coarse = append(a.Coarse, a.Pool.numberOf(coarse))
	return len(a.Fine) - 1
}

// Member returns the two columns of a member.
func (a *Array) Member(m int) (fine, coarse []byte) {
	return a.Fine[m], a.Pool.Columns[a.Coarse[m]]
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
	out := make([]byte, arrayListAt+2*len(a.Fine)+size*len(a.Fine))
	copy(out, ArrayMagic)
	PutWord(out, arrayRowsAt, a.Rows())
	PutWord(out, arrayMembersAt, len(a.Fine))
	PutLong(out, arrayPoolAt, pool)
	for m, number := range a.Coarse {
		PutWord(out, arrayListAt+2*m, number)
		copy(out[arrayListAt+2*len(a.Fine)+size*m:], a.Fine[m])
	}
	return out
}

// bytes returns the pool as it is in the file.
func (p *Pool) bytes() []byte {
	size := stride(len(p.Columns[0]))
	out := make([]byte, poolFirstAt+size*len(p.Columns))
	PutWord(out, poolColumnsAt, len(p.Columns))
	PutWord(out, poolRowsAt, len(p.Columns[0]))
	for k, column := range p.Columns {
		copy(out[poolFirstAt+size*k:], column)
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
	rows := GetWord(file, at+arrayRowsAt)
	members := GetWord(file, at+arrayMembersAt)
	size := stride(rows)
	if rows < 1 || members < 1 || members > MostMembers ||
		at+arrayListAt+(2+size)*members > len(file) {
		return nil, fmt.Errorf("the array at %d has %d members of %d rows, and it has 1 to"+
			" %d members inside the file", at, members, rows, MostMembers)
	}
	from := at + GetLong(file, at+arrayPoolAt)
	pool := pools[from]
	if pool == nil {
		if from < 0 || from+poolFirstAt > len(file) {
			return nil, fmt.Errorf("the pool of coarse columns at %d is outside the file", from)
		}
		columns := GetWord(file, from+poolColumnsAt)
		if from+poolFirstAt+size*columns > len(file) ||
			GetWord(file, from+poolRowsAt) != rows {
			return nil, fmt.Errorf("the pool of coarse columns at %d has columns of another"+
				" size than the array at %d", from, at)
		}
		pool = &Pool{}
		for k := 0; k < columns; k++ {
			first := from + poolFirstAt + size*k
			pool.Columns = append(pool.Columns, file[first:first+rows])
		}
		pools[from] = pool
	}
	out := &Array{Pool: pool}
	for m := 0; m < members; m++ {
		number := GetWord(file, at+arrayListAt+2*m)
		if number >= len(pool.Columns) {
			return nil, fmt.Errorf("member %d of the array at %d has coarse column %d, and"+
				" its pool has %d", m, at, number, len(pool.Columns))
		}
		first := at + arrayListAt + 2*members + size*m
		out.Fine = append(out.Fine, file[first:first+rows])
		out.Coarse = append(out.Coarse, number)
	}
	return out, nil
}

// first returns the first member as a table, for a tool that only needs the
// number of columns and rows of a source.
func (a *Array) first() (*dtx.Table, error) {
	fine, coarse := a.Member(0)
	return dtx.NewTable(a.Rows(), 0, 1, [][]byte{fine, coarse})
}
