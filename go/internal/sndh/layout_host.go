package sndh

import (
	"bytes"
	"fmt"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// The records of the files for a host (BINARIES.md 6.6 to 6.8): the host
// player, the host tune and the resident bank.

// layoutHostPlayer reports a host player (6.6): the three entries, the
// header, the core, the page area, the room and the DTX reader.
func layoutHostPlayer(out *bytes.Buffer, file []byte) {
	layoutEntries(out, file, 0)
	fmt.Fprintf(out, "{\"part\":\"header\",\"version\":%d,\"workspace\":%d,\"player\":%d}\n",
		ymxr.GetWord(file, 16), ymxr.GetLong(file, hostWorkAt),
		ymxr.GetLong(file, hostPlayerMemoryAt))
	core := ymxr.GetWord(file, hostCoreAt)
	room, size := ymxr.GetLong(file, hostRoomAt), ymxr.GetLong(file, hostRoomBytesAt)
	reader := ymxr.GetLong(file, hostReaderAt)
	// init writes the offset of the workspace, so the line leaves it out
	if pages := layoutCore(out, file, core, -1); pages != 0 {
		layoutPart(out, file, "pages", core+pages, room-core-pages)
	}
	if size != 0 {
		layoutPart(out, file, "room", room, size)
	}
	within(file, reader, len(file)-reader)
	fmt.Fprintf(out, "{\"part\":\"reader\",\"at\":%d,\"bytes\":%d,\"variant\":%d,\"unit\":%d}\n",
		reader, len(file)-reader, file[reader+readerVariantAt], file[reader+readerUnitAt])
}

// layoutHostTune reports a host tune (6.7): the header, the near part with
// its claims, cuts, pitch block and sources, the list of the tables in the
// bank in version 2, the packed table and the transformation block.
func layoutHostTune(out *bytes.Buffer, file []byte) {
	version := ymxr.GetWord(file, 4)
	near, table := ymxr.GetLong(file, HostNearAt), ymxr.GetLong(file, HostTuneTableAt)
	block := ymxr.GetLong(file, HostTransformationsAt)
	fmt.Fprintf(out, "{\"part\":\"header\",\"version\":%d,\"variant\":%d,\"unit\":%d,"+
		"\"period\":%d,\"workspace\":%d", version, file[HostVariantAt], file[HostUnitAt],
		ymxr.GetWord(file, HostPeriodAt), ymxr.GetLong(file, HostMemoryAt))
	head, room, listed := HostBanked(file)
	if version == hostBankVersion {
		fmt.Fprintf(out, ",\"bank\":%d,\"room\":%d", ymxr.GetLong(file, hostBankAt), room)
	}
	out.WriteString("}\n")
	within(file, head, near)
	// the list has the offset in the bank for an entry of the source index
	list := head + near
	within(file, list, bankEntry*listed)
	banked := map[int]int{}
	for i := 0; i < listed; i++ {
		banked[ymxr.GetLong(file, list+bankEntry*i)] = ymxr.GetLong(file, list+bankEntry*i+4)
	}
	bound := ymxr.GetWord(file, head+4)
	fmt.Fprintf(out, "{\"part\":\"near\",\"at\":%d,\"bytes\":%d,\"version\":%d,\"rate\":%d,"+
		"\"effects\":%d,\"sources\":%d,\"stateblock\":%d", head, near, bound,
		ymxr.GetWord(file, head+6), file[head+ymxr.EffectsAt], file[head+ymxr.CountAt],
		ymxr.GetLong(file, head+StateAt))
	if hasCutIndex(file, head) {
		fmt.Fprintf(out, ",\"cuts\":%d", head+signedLong(file, head+BoundCutsAt))
	}
	if bound >= BoundPitch {
		fmt.Fprintf(out, ",\"pitch\":%d", head+signedLong(file, head+BoundPitchAt))
	}
	out.WriteString("}\n")
	layoutClaims(out, file, head)
	layoutCuts(out, file, head)
	layoutPitch(out, file, head)
	index := BoundIndex(bound)
	for i := 0; i < int(file[head+ymxr.CountAt]); i++ {
		if at, found := banked[index+4*i]; found {
			fmt.Fprintf(out, "{\"part\":\"source\",\"number\":%d,\"bank\":%d}\n", i+1, at)
			continue
		}
		fmt.Fprintf(out, "{\"part\":\"source\",\"number\":%d,\"at\":%d}\n", i+1,
			head+ymxr.GetLong(file, head+index+4*i)&^ymxr.Counted)
	}
	if version == hostBankVersion {
		fmt.Fprintf(out, "{\"part\":\"list\",\"at\":%d,\"count\":%d,\"bytes\":%d}\n", list,
			listed, bankEntry*listed)
	}
	ends := len(file)
	if block != 0 {
		ends = block
	}
	layoutPart(out, file, "packed", table, ends-table)
	if block != 0 {
		fmt.Fprintf(out, "{\"part\":\"transformations\",\"at\":%d,\"count\":%d,"+
			"\"bytes\":%d}\n", block, ymxr.GetWord(file, block), len(file)-block)
	}
}

// layoutBank reports a resident bank (6.8): the header, and a line for each
// table.
func layoutBank(out *bytes.Buffer, file []byte) {
	tables := ymxr.GetWord(file, bankTablesAt)
	fmt.Fprintf(out, "{\"part\":\"header\",\"version\":%d,\"tables\":%d,\"id\":%d}\n",
		ymxr.GetWord(file, 4), tables, ymxr.GetLong(file, bankIDAt))
	at := bankHead
	for i := 0; i < tables; i++ {
		rows, columns := ymxr.GetLong(file, at+4), ymxr.GetWord(file, at+8)
		size := bankTableBytes(rows, columns)
		within(file, at, size)
		fmt.Fprintf(out, "{\"part\":\"table\",\"number\":%d,\"at\":%d,\"bytes\":%d,"+
			"\"rows\":%d,\"columns\":%d}\n", i+1, at, size, rows, columns)
		at += size
	}
}

// layoutPart reports a part of a file for a host: its name, where it is, and
// its size.
func layoutPart(out *bytes.Buffer, file []byte, name string, at, size int) {
	within(file, at, size)
	fmt.Fprintf(out, "{\"part\":\"%s\",\"at\":%d,\"bytes\":%d}\n", name, at, size)
}

// within reads the part of file with size bytes from at on. If the file ends
// before the part does, Layout returns the error of tools.md 9.7.
func within(file []byte, at, size int) {
	_ = file[at:len(file):len(file)][:size:size]
}
