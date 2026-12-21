package sndh

import (
	"fmt"
	"sort"

	"github.com/odipar/dtx/go/pack"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// The front of the core in an SNDH file (doc/BINARIES.md 3.5), as Front in
// the Java tree. A set whose tunes need one DTX reader at more than one
// period has one reader and the front, 68k/YMXR_set.S, whose init writes
// the period of the subtune into it. A set whose tunes end past the reach
// of the PC-relative ticks has the front and a room within the reach, into
// which init copies the subtune. Every other file is the core alone.
//
// The front has the entries and the descriptor of a core, with its offsets
// from the front, so every reader of a core reads a core with the front.
const (
	// CoreFront is bit 8 of the flags word, set in the descriptor of a
	// front.
	CoreFront = 256
	// frontCoreAt is where the front records its bytes, after which the
	// core begins, a word; frontRoomAt the room's offset, a long, 0 where
	// no subtune is copied; and frontTableAt the core's subtune table.
	frontCoreAt  = 42
	frontRoomAt  = 44
	frontTableAt = 48
	// frontWords is the bytes before each bound tune behind a front: the
	// period of its reader, and the longs init copies into the room.
	frontWords = 4
)

// InnerCore is where the core begins whose descriptor or whose front's is
// at at of file.
func InnerCore(file []byte, at int) int {
	if ymxr.GetWord(file, at+CoreFlagsAt)&CoreFront != 0 {
		return at + ymxr.GetWord(file, at+frontCoreAt)
	}
	return at
}

// RoomOf is where the room of the front at at begins and its bytes, to the
// subtune table, and 0 and 0 where the file has none.
func RoomOf(file []byte, at int) (int, int) {
	if ymxr.GetWord(file, at+CoreFlagsAt)&CoreFront == 0 {
		return 0, 0
	}
	room := ymxr.GetLong(file, at+frontRoomAt)
	if room == 0 {
		return 0, 0
	}
	return at + room, ymxr.GetLong(file, at+coreTableAt) - room
}

// Copied is whether init copies subtune subtune, from 0, into the room of
// the front at at.
func Copied(file []byte, at, subtune int) bool {
	if room, _ := RoomOf(file, at); room == 0 {
		return false
	}
	table := at + ymxr.GetLong(file, at+coreTableAt)
	tune := at + ymxr.GetLong(file, table+2+4*subtune)
	return ymxr.GetWord(file, tune-2) != 0
}

// fronted is the core behind its front: the front's descriptor is the
// core's, bit 8 set and the offsets of the state byte and of the handlers
// from the front.
func fronted(core []byte) ([]byte, error) {
	front, err := binaries.Read(binaries.Front)
	if err != nil {
		return nil, err
	}
	flags := ymxr.GetWord(core, CoreFlagsAt)
	end := coreTableAt
	copy(front[18:end], core[18:end])
	ymxr.PutWord(front, CoreFlagsAt, flags|CoreFront)
	ymxr.PutWord(front, coreStateAt, len(front)+ymxr.GetWord(core, coreStateAt))
	ymxr.PutWord(front, coreHandlers, len(front)+ymxr.GetWord(core, coreHandlers))
	if flags&CoreBuffered != 0 {
		ymxr.PutWord(front, FrameAt(flags), ymxr.GetWord(core, FrameAt(flags)))
	}
	return append(front, core...), nil
}

// OneReader is the set with one image a variant, unit and width: the
// longest reader of its tables, since the reader of a table with copies
// reads a table without them (DTX, abi.md 1), then the tables. The front
// writes the period, which the images of Bind separate the tables by.
func (set Set) OneReader(tuneFiles [][]byte) (Set, error) {
	type group struct {
		reader []byte
		state  int
		tables []int
	}
	var groups []*group
	var keys []string
	out := set
	out.Images, out.Shapes = nil, nil
	out.Image = make([]int, len(tuneFiles))
	out.Table = make([]int, len(tuneFiles))
	out.Periods = make([]int, len(tuneFiles))
	out.Tunes = make([][]byte, len(tuneFiles))
	packed := make([][]byte, len(tuneFiles))
	for i, file := range tuneFiles {
		read, err := readable(file)
		if err != nil {
			return Set{}, err
		}
		image, err := pack.Image(read.Packed)
		if err != nil {
			return Set{}, err
		}
		packed[i] = read.Packed
		reader := image[:ymxr.GetLong(image, FormatAt+FormatTableAt)]
		out.Periods[i] = ymxr.GetWord(image, readerPeriodAt)
		key := fmt.Sprintf("%s, values of %d", ReaderShape(reader, 0), reader[readerWidthAt])
		at := 0
		for at < len(keys) && keys[at] != key {
			at++
		}
		if at == len(keys) {
			keys = append(keys, key)
			groups = append(groups, &group{})
		}
		one := groups[at]
		if len(reader) > len(one.reader) {
			one.reader = reader
		}
		one.state = max(one.state, ymxr.GetLong(image, FormatAt+FormatStateAt))
		one.tables = append(one.tables, i)
		out.Image[i] = at
	}
	for _, one := range groups {
		image := append([]byte(nil), one.reader...)
		ymxr.PutLong(image, FormatAt+FormatStateAt, one.state)
		for _, i := range one.tables {
			image = append(image, make([]byte, ymxr.Align(len(image))-len(image))...)
			out.Table[i] = len(image)
			image = append(image, packed[i]...)
			out.Tunes[i] = append([]byte(nil), set.Tunes[i]...)
			ymxr.PutLong(out.Tunes[i], BoundTableAt, out.Table[i])
		}
		out.Images = append(out.Images, image)
	}
	out.Shapes = keys
	return out, nil
}

// arrangement is where the parts of an SNDH file up to its images are, from
// the core's first byte, or from its front's.
type arrangement struct {
	pages, area, room, table int
	// tunes is where each subtune's bound tune is, tables each table of the
	// shared sources, and copied each subtune init copies into the room.
	tunes, tables []int
	copied        []bool
	// reached is the end of what a tick reads, and end the end of the bound
	// tunes and the shared sources.
	reached, end int
}

// after is the end of what a tick reads from the core's field 26, behind a
// front of front bytes.
func (parts arrangement) after(core []byte, front int) int {
	return parts.reached - front - ymxr.GetWord(core, coreHandlers)
}

// arrange lays out a set behind the core core, or its front of front bytes.
// The subtunes of order from the first moved on play from a room of room
// bytes, and the others before them.
func arrange(core []byte, set Set, front int, order []int, moved, room int) arrangement {
	n := len(set.Tunes)
	out := arrangement{tunes: make([]int, n), copied: make([]bool, n),
		tables: make([]int, len(set.sources.tables))}
	out.pages = front + even(len(core))
	out.area = max(0, Area(core, set))
	at := out.pages + out.area
	if room > 0 {
		out.room = ymxr.Align(at)
		at = out.room + room
		out.reached = at
	}
	out.table = even(at)
	at = out.table + 2 + 4*n
	words := 0
	if front > 0 {
		words = frontWords
	}
	put := func(subtunes []int) {
		for _, i := range subtunes {
			out.tunes[i] = even(at) + words
			at = out.tunes[i] + set.TuneBytes(i)
		}
	}
	put(order[:moved])
	if moved > 0 {
		out.reached = at
	}
	for _, i := range order[moved:] {
		out.copied[i] = true
	}
	put(order[moved:])
	// The shared sources come after every bound tune, since an index entry
	// is unsigned, those of the subtunes in the reach first.
	read := make([]bool, len(set.sources.tables))
	for _, i := range order[:moved] {
		for _, table := range set.sources.of(i) {
			read[table] = true
		}
	}
	for _, near := range []bool{true, false} {
		for table, bytes := range set.sources.tables {
			if read[table] == near {
				out.tables[table] = ymxr.Align(at)
				at = out.tables[table] + ymxr.Align(len(bytes))
				if near {
					out.reached = at
				}
			}
		}
	}
	out.end = at
	return out
}

// inOrder is the subtunes of the set from the first.
func inOrder(set Set) []int {
	order := make([]int, len(set.Tunes))
	for i := range order {
		order[i] = i
	}
	return order
}

// nearBytes is the bytes a subtune needs of the room: its bound tune and
// each shared source it reads, each on a long.
func nearBytes(set Set, i int) int {
	bytes := ymxr.Align(set.TuneBytes(i))
	for _, table := range set.sources.of(i) {
		bytes += ymxr.Align(len(set.sources.tables[table]))
	}
	return bytes
}

// roomed is the arrangement of a set past the reach with the smallest
// room: the subtunes of the most bytes stay in the reach, as many as fit
// beside a room for the largest of the rest. False for a set of one, and
// where the ticks reach no such room.
func roomed(core []byte, set Set, front int) (arrangement, bool) {
	order := inOrder(set)
	if len(order) < 2 {
		return arrangement{}, false
	}
	sort.SliceStable(order, func(a, b int) bool {
		return nearBytes(set, order[a]) > nearBytes(set, order[b])
	})
	for moved := len(order) - 1; moved >= 0; moved-- {
		at := arrange(core, set, front, order, moved, nearBytes(set, order[moved]))
		if at.after(core, front) <= pcrelReach {
			return at, true
		}
	}
	return arrangement{}, false
}
