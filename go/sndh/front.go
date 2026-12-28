package sndh

import (
	"fmt"
	"sort"

	"github.com/odipar/dtx/go/pack"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// The front of an SNDH file: code before the core, for a set of tunes that
// the core alone cannot play (doc/BINARIES.md 3.5). Front in the Java tree
// does the same. The code is 68k/YMXR_set.S.
//
// A front has the same entries and the same descriptor as a core, with
// offsets from the front. A program that can read a core can therefore read a
// core with a front. There are two reasons for a front:
//
//   - The tunes use the same DTX reader with different periods. The file then
//     has this reader once, and init writes the period of the subtune into it.
//   - The set is too large for the ticks, which can only read a limited
//     distance after their code. The file then has a room within that distance,
//     into which init copies the subtune.
const (
	// CoreFront is bit 8 of the flags in the descriptor, which is set for a
	// front.
	CoreFront = 256
	// Offsets in the front. At frontCoreAt is its size, a word, which is
	// where the core begins. At frontRoomAt is the offset of the room, a
	// long, which is 0 if init does not copy a subtune. At frontTableAt is
	// the subtune table for the core.
	frontCoreAt  = 42
	frontRoomAt  = 44
	frontTableAt = 48
	// frontWords is the number of bytes that come before each bound tune in a
	// file with a front: the period of its reader, and the number of longs
	// that init copies into the room.
	frontWords = 4
)

// InnerCore returns where the core begins, if the descriptor at at is that of
// a core or of its front.
func InnerCore(file []byte, at int) int {
	if ymxr.GetWord(file, at+CoreFlagsAt)&CoreFront != 0 {
		return at + ymxr.GetWord(file, at+frontCoreAt)
	}
	return at
}

// RoomOf returns where the room of the front at at begins, and its size up to
// the subtune table. Both are 0 if the file does not have a room.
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

// Copied reports whether init copies this subtune, counted from 0, into the
// room of the front at at.
func Copied(file []byte, at, subtune int) bool {
	if room, _ := RoomOf(file, at); room == 0 {
		return false
	}
	table := at + ymxr.GetLong(file, at+coreTableAt)
	tune := at + ymxr.GetLong(file, table+2+4*subtune)
	return ymxr.GetWord(file, tune-2) != 0
}

// fronted returns the core with a front before it. The descriptor of the
// front is that of the core, with bit 8 set and with the offsets of the state
// byte and of the handlers counted from the front.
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

// OneReader returns the set with one image for each combination of variant,
// unit and width: a reader, and then all tables for it. The reader is the
// longest one of these tables, since a reader for a table with copies can
// also read a table without them (DTX, abi.md 1). The tables can have
// different periods, because the front writes the period.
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

// arrangement has the place of each part of an SNDH file, up to the images.
// The offsets count from the first byte of the core, or of the front if there
// is one.
type arrangement struct {
	pages, area, room, table int
	// tunes is where the bound tune of each subtune is, tables where each
	// table of the shared sources is, and copied whether init copies each
	// subtune into the room
	tunes, tables []int
	copied        []bool
	// reached is the end of the bytes that a tick reads, and end the end of
	// the bound tunes and the shared sources
	reached, end int
}

// after returns how far a tick reads: the end of the bytes that it reads,
// counted from the handlers of the core (field 26). front is the size of the
// front.
func (parts arrangement) after(core []byte, front int) int {
	return parts.reached - front - ymxr.GetWord(core, coreHandlers)
}

// arrange returns the arrangement of a set after the core, or after the core
// and a front of front bytes. The first moved subtunes of order are played
// where they are. The others are copied into a room of room bytes before they
// are played.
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
		if last := order[moved-1]; set.far != nil {
			out.reached -= set.far[last]
		}
	}
	for _, i := range order[moved:] {
		out.copied[i] = true
	}
	put(order[moved:])
	// The shared sources come after all bound tunes, since the entries of an
	// index are unsigned. Those for the subtunes that are played where they
	// are come first, so that the ticks can reach them.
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

// inOrder returns the numbers of the subtunes in the order of the set.
func inOrder(set Set) []int {
	order := make([]int, len(set.Tunes))
	for i := range order {
		order[i] = i
	}
	return order
}

// nearBytes returns the number of bytes that a subtune needs in the room: its
// bound tune and each shared source that it uses, each at a multiple of four.
func nearBytes(set Set, i int) int {
	bytes := ymxr.Align(set.TuneBytes(i))
	for _, table := range set.sources.of(i) {
		bytes += ymxr.Align(len(set.sources.tables[table]))
	}
	return bytes
}

// roomed returns the arrangement with the smallest room for a set that is too
// large for the ticks. The largest subtunes are played where they are, as
// many as fit beside a room for the largest of the others. It returns false
// for a set of one tune, or if the ticks cannot reach the end of even the
// smallest arrangement.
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
