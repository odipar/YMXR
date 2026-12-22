package sndh

import (
	"bytes"
	"errors"
	"fmt"

	"github.com/odipar/dtx/go/pack"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// One player for tunes a host loads at any address (doc/BINARIES.md 7), as
// Host in the Java tree. A host player is the front 68k/YMXR_host.S, a
// core as an SNDH file has it, the page area, the room and one DTX reader.
// A host tune is a tune file bound without the reader: a header, the near
// part, the packed table and the transformation block. Init copies the
// near part into the room, within reach of the ticks, and the player reads
// the rest of the tune where the host loaded it.
//
//	the front        bytes  what it is
//	0                12     three bra.w, to init, exit and play
//	12               4      YMXH
//	16               2      the version, 1
//	18               2      where the core begins
//	20               4      the workspace's bytes: the player's and those of
//	                        the largest tune
//	24               4      where the room begins
//	28               4      the room's bytes, 0 where the ticks read a row
//	                        through an absolute address
//	32               4      where the reader begins
//	36               4      the player's bytes of the workspace
//
//	the host tune    bytes  what it is
//	0                4      YMXT
//	4                2      the version, 1
//	6                1      the DTX variant of the table
//	7                1      its unit
//	8                2      the period of its reader, P
//	10               2      0
//	12               4      the near part's bytes, a multiple of 4
//	16               4      where the packed table begins
//	20               4      where the transformation block begins, or 0
//	24               4      the tune's bytes of the workspace
//	28               ..     the near part, then the table and the block,
//	                        each on a long
//
// Every offset counts from the first byte of the player or of the tune.
const (
	hostWorkAt         = 20
	hostRoomAt         = 24
	hostRoomBytesAt    = 28
	hostReaderAt       = 32
	hostPlayerMemoryAt = 36
	// hostTableAt is the core's subtune table of one tune, in the front.
	hostTableAt = 40

	hostVersion = 1
	// hostBankVersion is a host tune that uses a resident bank (bank.go).
	hostBankVersion = 2
	// HostVariantAt to HostHead are the fields of a host tune.
	HostVariantAt         = 6
	HostUnitAt            = 7
	HostPeriodAt          = 8
	HostNearAt            = 12
	HostTuneTableAt       = 16
	HostTransformationsAt = 20
	HostMemoryAt          = 24
	HostHead              = 28

	// The reader's format block: the variant, the period, the unit and the
	// width, and the block's end (DTX, abi.md 1).
	readerVariantAt = FormatAt + 3
	readerPeriodAt  = FormatAt + 14
	readerUnitAt    = FormatAt + 18
	readerWidthAt   = FormatAt + 19
	readerFormatEnd = FormatAt + 28
)

// hostTuneMagic is the first four bytes of a host tune.
var hostTuneMagic = []byte("YMXT")

// HostPlayer is a host player, and what the report has of it.
type HostPlayer struct {
	File                                []byte
	Name                                string
	Core, Area, Room, Reader, Workspace int
}

// ReaderShape is the variant and unit of the reader at at, in words.
func ReaderShape(file []byte, at int) string {
	return fmt.Sprintf("DTX%d at unit %d", file[at+readerVariantAt], file[at+readerUnitAt])
}

// readerOf is the one reader of a set: the longest, since the reader of a
// table with copies reads a table without them (DTX, abi.md 1). A set
// whose tables need readers of two variants or two units is an error.
func readerOf(tunes []ymxr.File) ([]byte, error) {
	var longest []byte
	var readers [][]byte
	for _, tune := range tunes {
		image, err := pack.Image(tune.Packed)
		if err != nil {
			return nil, err
		}
		one := image[:ymxr.GetLong(image, FormatAt+FormatTableAt)]
		readers = append(readers, one)
		if len(one) > len(longest) {
			longest = one
		}
	}
	for i, one := range readers {
		if one[readerVariantAt] != longest[readerVariantAt] ||
			one[readerUnitAt] != longest[readerUnitAt] ||
			one[readerWidthAt] != longest[readerWidthAt] ||
			len(one) == len(longest) &&
				!bytes.Equal(one[readerFormatEnd:], longest[readerFormatEnd:]) {
			return nil, fmt.Errorf("a host player has one reader, of %s here, and tune %d is"+
				" %s: pack each tune with the same -dtx and -k", ReaderShape(longest, 0),
				i+1, ReaderShape(one, 0))
		}
	}
	return longest, nil
}

// Host is the host player for these tune files: the core their rows need,
// as an SNDH file of them has it, and the room and the workspace of the
// largest.
func Host(tuneFiles [][]byte, options Options) (HostPlayer, error) {
	var none HostPlayer
	if len(tuneFiles) == 0 {
		return none, errors.New("no tune files: a host player is linked for one tune at" +
			" least")
	}
	if options.Buffered && options.Lean {
		return none, errBufferedLean
	}
	var tunes []ymxr.File
	var lists []ymxr.Claims
	defers, maps := false, false
	for i, file := range tuneFiles {
		tune, err := ymxr.Read(file)
		if err == nil {
			tune, err = ymxr.Filled(tune, options.Fill)
		}
		if err != nil {
			return none, fmt.Errorf("tune %d: %w", i+1, err)
		}
		tunes = append(tunes, tune)
		lists = append(lists, tune.Claims)
		defers = defers || needsDefer(tune)
		maps = maps || needsMap(tune)
	}
	reader, err := readerOf(tunes)
	if err != nil {
		return none, err
	}
	set, err := BindClaims(tuneFiles, lists)
	if err != nil {
		return none, err
	}
	near, state := 0, 0
	for _, tune := range set.Tunes {
		near = max(near, len(tune))
		state = max(state, ymxr.GetLong(tune, StateAt))
	}
	pcrel := options.Ticks != Absolute
	core, err := chosen(options, pcrel, defers, maps, tunes)
	if err != nil {
		return none, err
	}
	if end := roomEnd(core, set, near); pcrel && end > pcrelReach {
		if options.Ticks == Pcrel {
			return none, fmt.Errorf("the room of the tunes ends %d bytes past the core's"+
				" first handler, and a tick that reads a row through the program counter"+
				" reaches %d", end, pcrelReach)
		}
		pcrel = false
		core, err = chosen(options, false, defers, maps, tunes)
		if err != nil {
			return none, err
		}
	}
	if err := checkArea(core, set); err != nil {
		return none, err
	}
	name := binaries.Host
	if options.Bank != nil && options.Bank.uses(set.Tunes) {
		name = binaries.HostBank
	}
	front, err := binaries.Read(name)
	if err != nil {
		return none, err
	}
	area := Area(core, set)
	room := 0
	if pcrel {
		room = near
	}
	pagesAt := even(len(core))
	roomAt := ymxr.Align(pagesAt + area)
	readerAt := roomAt + room
	fixed := ymxr.Align(ymxr.GetWord(core, CoreFixedAt))
	workspace := fixed + ymxr.Align(state)
	file := make([]byte, len(front)+readerAt+len(reader))
	copy(file, front)
	copy(file[len(front):], core)
	copy(file[len(front)+readerAt:], reader)
	ymxr.PutLong(file, hostWorkAt, workspace)
	ymxr.PutLong(file, hostRoomAt, len(front)+roomAt)
	ymxr.PutLong(file, hostRoomBytesAt, room)
	ymxr.PutLong(file, hostReaderAt, len(front)+readerAt)
	ymxr.PutLong(file, hostPlayerMemoryAt, fixed)
	ymxr.PutLong(file, len(front)+coreTableAt, hostTableAt-len(front))
	if area > 0 {
		ymxr.PutLong(file, len(front)+CorePagesAt, pagesAt)
	}
	return HostPlayer{File: file, Name: binaries.Named(options.Monitor, options.Lean, pcrel,
		defers, maps, options.Callbacks, options.Buffered), Core: len(core), Area: area,
		Room: room, Reader: len(reader), Workspace: workspace}, nil
}

// HostPlayerMemory is the bytes of the workspace a host player uses beside
// those of the tune.
func HostPlayerMemory(player []byte) int {
	return ymxr.GetLong(player, hostPlayerMemoryAt)
}

// HostReader is where the reader of a host player begins.
func HostReader(player []byte) int {
	return ymxr.GetLong(player, hostReaderAt)
}

// roomEnd is the end of a room of near bytes past the page area, from the
// first handler, at the core's field 26 (BINARIES.md 2.1).
func roomEnd(core []byte, set Set, near int) int {
	return ymxr.Align(even(len(core))+max(0, Area(core, set))) + near -
		ymxr.GetWord(core, coreHandlers)
}

// HostTune is the host tune of a tune file, with the claim list fill
// writes for its implicit timers (doc/claims.md 4.3).
func HostTune(tuneFile []byte, fill ymxr.Fill) ([]byte, error) {
	return HostTuneOf(tuneFile, fill, nil)
}

// HostTuneOf is the host tune of a tune file, the source tables that bank
// has left out of it. A tune without one of them, and one written without
// a bank, is a host tune of version 1.
func HostTuneOf(tuneFile []byte, fill ymxr.Fill, bank *Bank) ([]byte, error) {
	read, err := readable(tuneFile)
	if err != nil {
		return nil, err
	}
	tune, err := ymxr.Filled(read, fill)
	if err != nil {
		return nil, err
	}
	image, err := pack.Image(tune.Packed)
	if err != nil {
		return nil, err
	}
	state := ymxr.GetLong(image, FormatAt+FormatStateAt)
	near, err := build(tuneFile, nil, 0, state, tune.Claims)
	if err != nil {
		return nil, err
	}
	block := Block(tuneFile)
	head, version, listed := HostHead, hostVersion, []byte(nil)
	room := len(near)
	if bank != nil {
		if near, listed = bank.split(near); len(listed) > 0 {
			head, version = HostBankHead, hostBankVersion
		}
	}
	tableAt := head + len(near) + len(listed)
	blockAt := ymxr.Align(tableAt + len(tune.Packed))
	out := make([]byte, blockAt+ymxr.Align(len(block)))
	copy(out, hostTuneMagic)
	ymxr.PutWord(out, 4, version)
	out[HostVariantAt] = image[readerVariantAt]
	out[HostUnitAt] = image[readerUnitAt]
	ymxr.PutWord(out, HostPeriodAt, ymxr.GetWord(image, readerPeriodAt))
	ymxr.PutLong(out, HostNearAt, len(near))
	ymxr.PutLong(out, HostTuneTableAt, tableAt)
	if len(block) > 0 {
		ymxr.PutLong(out, HostTransformationsAt, blockAt)
	}
	ymxr.PutLong(out, HostMemoryAt, ymxr.Align(state))
	if version == hostBankVersion {
		ymxr.PutLong(out, hostBankAt, bank.ID)
		ymxr.PutLong(out, hostRoomNeedAt, room)
		ymxr.PutLong(out, hostListedAt, len(listed)/bankEntry)
	}
	copy(out[head:], near)
	copy(out[head+len(near):], listed)
	copy(out[tableAt:], tune.Packed)
	copy(out[blockAt:], block)
	return out, nil
}
