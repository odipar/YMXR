package sndh_test

import (
	"bytes"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

func files(t *testing.T) (nine, ten []byte) {
	t.Helper()
	nine, err := built.File(built.Unmapped(), "")
	if err != nil {
		t.Fatal(err)
	}
	ten, err = built.File(built.Mapped(), "")
	if err != nil {
		t.Fatal(err)
	}
	return nine, ten
}

// block returns the transformation index and the entries of a tune file, up
// to the DTX3 table, and the list of pages after them.
func block(t *testing.T, ten []byte) []byte {
	t.Helper()
	at := ymxr.GetLong(ten, ymxr.TransformationsAt)
	got := sndh.Block(ten, 0)
	read, err := ymxr.Read(ten)
	if err != nil {
		t.Fatal(err)
	}
	list := sndh.Pages(read, 0)
	own := len(got) - len(list)
	want := ten[at:ymxr.GetLong(ten, ymxr.TableAt)]
	if own < 0 || own > len(want) || !bytes.Equal(want[:own], got[:own]) ||
		ymxr.Align(at+own) != at+len(want) || !bytes.Equal(got[own:], list) {
		t.Fatalf("the block is %d bytes at %d, and the file has %d to the table", len(got),
			at, len(want))
	}
	return got
}

func TestABoundTuneOfVersion10HasTheBlockAfterTheImage(t *testing.T) {
	_, ten := files(t)
	bound, err := sndh.Bound(ten)
	if err != nil {
		t.Fatal(err)
	}
	if v := ymxr.GetWord(bound, 4); v != ymxr.Version {
		t.Fatalf("the bound tune is version %d", v)
	}
	sources := int(bound[ymxr.CountAt])
	first := ymxr.GetLong(bound, 28) &^ ymxr.Counted
	if want := ymxr.Align(28 + 4*sources); first != want {
		t.Fatalf("DTX1 table 1 is at %d, and align(28 + 4S) is %d", first, want)
	}
	image := ymxr.GetLong(bound, sndh.ImageAt)
	at := ymxr.GetLong(bound, sndh.BoundTransformationsAt)
	if image <= first || at <= image || at != ymxr.Align(at) {
		t.Fatalf("the block is at %d, the image at %d and source 1 at %d", at, image,
			first)
	}
	got := block(t, ten)
	if !bytes.Equal(bound[at:at+len(got)], got) || len(bound) != ymxr.Align(at+len(got)) {
		t.Fatalf("the block at %d of %d bytes is other than the tune file's", at,
			len(bound))
	}
	if ymxr.GetWord(bound, at) != 2 {
		t.Fatalf("the block counts %d transformations", ymxr.GetWord(bound, at))
	}
}

func TestABoundTuneOfVersion9HasTheIndexAt24(t *testing.T) {
	nine, _ := files(t)
	bound, err := sndh.Bound(nine)
	if err != nil {
		t.Fatal(err)
	}
	first := ymxr.GetLong(bound, sndh.BoundIndexAt) &^ ymxr.Counted
	if first != ymxr.Align(24+4*int(bound[ymxr.CountAt])) {
		t.Fatalf("DTX1 table 1 of version 9 is at %d", first)
	}
	if sndh.Block(nine, 0) != nil {
		t.Fatal("a tune file of version 9 has a block")
	}
	if image := ymxr.GetLong(bound, sndh.ImageAt); image <= first {
		t.Fatalf("the image of version 9 is at %d, and source 1 at %d", image, first)
	}
}

// A tag has only the bytes $20 to $7E, so a text in another script is blank
// in the file (doc/BINARIES.md 3.2). A blank title and a blank name are
// (untitled), a blank composer does not have a tag, and a blank converter is
// the default.
func TestATextWithoutTheCharactersOfATagIsBlank(t *testing.T) {
	for _, blank := range []string{"\u0391\u03b2\u03b3", " ", ""} {
		tags, err := sndh.Tags(sndh.Options{Title: blank, Composer: blank, Converter: blank,
			Names: []string{"One", blank}}, 50, 2, []int{0, 0}, 0)
		if err != nil {
			t.Fatal(err)
		}
		want := "SNDHTITL(untitled)\x00CONV" + sndh.Converter + "\x00##02\x00"
		if !bytes.HasPrefix(tags, []byte(want)) {
			t.Errorf("%q is in the tags as %q", blank, tags)
		}
		if !bytes.Contains(tags, []byte("!#SN\x00\x08\x00\x0cOne\x00(untitled)\x00")) {
			t.Errorf("the names with %q are %q", blank, tags)
		}
	}
}

// A file that cannot be read from the directory in YMXR_68K must be a
// binaries.Unread in the error, because the exit code of the tools is 2 for
// it (doc/tools.md 3.6). The core is there in the second case, without the
// table of its blocks.
func TestACoreThatCannotBeReadIsUnread(t *testing.T) {
	core, err := binaries.Read(binaries.Core)
	if err != nil {
		t.Skip(err)
	}
	tunes := [][]byte{tuneOf(t, "circus", 50)}
	file := sndhOf(t, sndh.AskedChosen, tunes...)
	where := t.TempDir()
	t.Setenv("YMXR_68K", where)
	unread := func(name string, err error) {
		t.Helper()
		var one binaries.Unread
		want := "cannot read " + name + " from the directory in YMXR_68K: "
		if !errors.As(err, &one) || !strings.HasPrefix(err.Error(), want) {
			t.Errorf("the error without %s is %v", name, err)
		}
	}
	options := sndh.Options{Link: true}
	_, err = sndh.Of(tunes, options)
	unread("YMXR_sndh.bin", err)
	_, err = sndh.Host(tunes, options)
	unread("YMXR_sndh.bin", err)
	_, err = sndh.Program(file, 0, sndh.AskedChosen)
	unread("YMXR_prg.bin", err)
	if err := os.WriteFile(filepath.Join(where, binaries.Core), core, 0o644); err != nil {
		t.Fatal(err)
	}
	_, err = sndh.Of(tunes, options)
	unread("YMXR_sndh.pieces", err)
	_, err = sndh.Host(tunes, options)
	unread("YMXR_sndh.pieces", err)
}

func TestASetOf30And34ColumnsBindsIntoTwoImages(t *testing.T) {
	nine, ten := files(t)
	set, err := sndh.Bind([][]byte{nine, ten, nine})
	if err != nil {
		t.Fatal(err)
	}
	want := []string{"DTX3 at unit 1, values of 1",
		"DTX3 at unit 1, 34 columns, values of 1"}
	if fmt.Sprintf("%q", set.Shapes) != fmt.Sprintf("%q", want) {
		t.Fatalf("the shapes are %q, and the key names 34 columns alone: %q", set.Shapes,
			want)
	}
	if fmt.Sprint(set.Image) != "[0 1 0]" {
		t.Fatalf("the images are %v", set.Image)
	}
	if set.Blocks[0] != nil || set.Blocks[2] != nil ||
		!bytes.Equal(set.Blocks[1], block(t, ten)) {
		t.Fatal("the set's blocks are other than the tune files'")
	}
	one := set.Tunes[1]
	if ymxr.GetLong(one, sndh.ImageAt) != 0 ||
		ymxr.GetLong(one, sndh.BoundTransformationsAt) != 0 {
		t.Fatal("a bound tune of a set has the field at 16 or at 24 set")
	}
	source := ymxr.GetLong(ten, ymxr.IndexAt(ymxr.Version)) &^ ymxr.Counted
	if len(one) != ymxr.Align(28+4*int(one[ymxr.CountAt]))+ymxr.Align(len(ten)-source) {
		t.Fatalf("a bound tune of a set of version 10 is %d bytes", len(one))
	}
}

// mappingCore returns a core with lookups, which plays versions 10 and 11.
func mappingCore(t *testing.T) []byte {
	t.Helper()
	core, err := binaries.Read(binaries.Named(false, false, true, false, true, false, false))
	if err != nil {
		t.Fatal(err)
	}
	if v := ymxr.GetWord(core, 18); v != ymxr.VersionCut {
		t.Fatalf("the core with the lookup reads bound tunes to version %d", v)
	}
	return core
}

// The period of a DTX7 table is the rows of a refill, so tables of 30 and 34
// columns share an image (SPEC.md 3.3.3).
func TestASetOf30And34ColumnsInDtx7SharesOneImage(t *testing.T) {
	packers := ymxr.PackersOf(ymxr.Variant{DTX: 7}, false, 0)
	var tunes [][]byte
	for _, columns := range []ymxr.Columns{built.Unmapped(), built.Mapped()} {
		out, err := ymxr.Pack(columns, built.Sources(), 50, 1, ymxr.Choose, packers,
			report.Quiet(), "")
		if err != nil {
			t.Fatal(err)
		}
		tunes = append(tunes, out.File)
	}
	set, err := sndh.Bind(tunes)
	if err != nil {
		t.Fatal(err)
	}
	if fmt.Sprintf("%q", set.Shapes) != `["DTX7 at unit 1, values of 1"]` ||
		fmt.Sprint(set.Image) != "[0 0]" {
		t.Fatalf("the set has the images %q, %v", set.Shapes, set.Image)
	}
	one, err := set.OneReader(tunes)
	if err != nil {
		t.Fatal(err)
	}
	if fmt.Sprint(one.Periods) != "[32 32]" || len(one.Images) != 1 {
		t.Fatalf("the periods are %v in %d images", one.Periods, len(one.Images))
	}
}

// A DTX7 tune with a ring of 128 bytes or less has a reader with two rings in a
// page if that reader is for this tune alone: in a bound tune, and in an SNDH
// file of one tune. The stride in the format block is then 128, and the state
// block is smaller. In a set, in a host player and in a host tune there is one
// ring in a page, and the stride is 256 (SPEC.md 3.3.3).
func TestOneDtx7TuneHasTwoRingsInAPage(t *testing.T) {
	long := ymxr.GetLong
	const strideAt = sndh.FormatAt + 24
	for _, unit := range []int{1, 2} {
		for _, ring := range []int{64, 96, 128, 160, 256} {
			out, err := ymxr.Pack(built.Unmapped(), built.Sources(), 50, unit, ring,
				ymxr.PackersOf(ymxr.Variant{DTX: 7}, false, 0), report.Quiet(), "")
			if err != nil {
				t.Fatal(err)
			}
			tune, stride, shape := out.File, 256, fmt.Sprintf("DTX7 at unit %d, values of 1",
				unit)
			shared, err := ymxr.State(out.Table, false)
			if err != nil {
				t.Fatal(err)
			}
			alone, err := ymxr.State(out.Table, true)
			if err != nil {
				t.Fatal(err)
			}
			two := shape
			if ring <= 128 {
				stride, two = 128, shape+", two rings a page"
			}
			if (alone < shared) != (ring <= 128) {
				t.Fatalf("a ring of %d: the state block has %d bytes for one tune and %d for"+
					" several", ring, alone, shared)
			}
			bound, err := sndh.Bound(tune)
			if err != nil {
				t.Fatal(err)
			}
			image := bound[long(bound, sndh.ImageAt):]
			if long(image, strideAt) != stride || long(bound, sndh.StateAt) != alone {
				t.Fatalf("a ring of %d: the bound tune has a stride of %d and a state block of"+
					" %d bytes, not %d and %d", ring, long(image, strideAt),
					long(bound, sndh.StateAt), stride, alone)
			}
			one, err := sndh.Bind([][]byte{tune})
			if err != nil {
				t.Fatal(err)
			}
			if !bytes.Equal(one.Images[0], image) || one.Shapes[0] != two ||
				long(one.Tunes[0], sndh.StateAt) != alone {
				t.Fatalf("a ring of %d: one tune is bound to %q with a state block of %d bytes",
					ring, one.Shapes[0], long(one.Tunes[0], sndh.StateAt))
			}
			file, err := sndh.Of([][]byte{tune}, sndh.Options{Title: "one", Link: true})
			if err != nil {
				t.Fatal(err)
			}
			if !bytes.Contains(file, image) {
				t.Fatalf("a ring of %d: the SNDH file does not have the image of the bound"+
					" tune", ring)
			}
			set, err := sndh.Bind([][]byte{tune, tune})
			if err != nil {
				t.Fatal(err)
			}
			host, err := sndh.HostTune(tune, ymxr.NoFill)
			if err != nil {
				t.Fatal(err)
			}
			player, err := sndh.Host([][]byte{tune}, sndh.Options{Link: true})
			if err != nil {
				t.Fatal(err)
			}
			reader := player.File[sndh.HostReader(player.File):]
			if long(set.Images[0], strideAt) != 256 || set.Shapes[0] != shape ||
				long(set.Tunes[1], sndh.StateAt) != shared ||
				long(reader, strideAt) != 256 ||
				long(host, sndh.HostMemoryAt) != ymxr.Align(shared) ||
				player.Workspace != sndh.HostPlayerMemory(player.File)+ymxr.Align(shared) {
				t.Fatalf("a ring of %d: a set has a stride of %d and a host player of %d, with"+
					" state blocks of %d and %d bytes, not %d", ring,
					long(set.Images[0], strideAt), long(reader, strideAt),
					long(set.Tunes[1], sndh.StateAt), long(host, sndh.HostMemoryAt), shared)
			}
		}
	}
}

// With one live column, the state block for two rings in a page is larger than
// that for one (DTX, abi.md 3). A tune with such a table therefore has the
// reader with one ring in a page, for every ring and also with Pairs.
func TestOneLiveColumnHasOneRingInAPage(t *testing.T) {
	columns := built.Unmapped()
	columns.Effects = 0
	for c, column := range columns.Column {
		columns.Column[c] = make([]byte, len(column))
	}
	for row := range columns.Column[0] {
		columns.Column[0][row] = byte(1 + row*row%15)
	}
	for _, ring := range []int{ymxr.Choose, 64, 128} {
		var said bytes.Buffer
		out, err := ymxr.Pack(columns, built.Sources(), 50, 1, ring, ymxr.PackersOf(
			ymxr.Variant{DTX: 7, Pairs: true}, false, 0), report.To(true, &said), "")
		if err != nil {
			t.Fatal(err)
		}
		if live := ymxr.Live(columns.Column); live != 1 {
			t.Fatalf("the table has %d live columns", live)
		}
		alone, err := ymxr.State(out.Table, true)
		if err != nil {
			t.Fatal(err)
		}
		shared, err := ymxr.State(out.Table, false)
		if err != nil {
			t.Fatal(err)
		}
		one, err := sndh.Bind([][]byte{out.File})
		if err != nil {
			t.Fatal(err)
		}
		stride := ymxr.GetLong(one.Images[0], sndh.FormatAt+24)
		if alone != shared || stride != 256 || strings.Contains(said.String(), ymxr.TwoRings) ||
			ymxr.GetLong(one.Tunes[0], sndh.StateAt) != alone ||
			strings.Contains(one.Shapes[0], ymxr.TwoRings) {
			t.Errorf("a ring of %d: a stride of %d and a state block of %d bytes, not %d, as %q\n%s",
				ring, stride, alone, shared, one.Shapes[0], said.String())
		}
	}
}

func TestAnSndhFileSharesBlocksAfterTheImages(t *testing.T) {
	nine, ten := files(t)
	tunes := [][]byte{ten, nine, ten}
	file, err := sndh.With(mappingCore(t), tunes, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatal(err)
	}
	record, err := sndh.Layout(file)
	if err != nil {
		t.Fatal(err)
	}
	set, err := sndh.Bind(tunes)
	if err == nil {
		set, err = set.OneReader(tunes)
	}
	if err != nil {
		t.Fatal(err)
	}
	if fmt.Sprintf("%q", set.Shapes) != `["DTX3 at unit 1, values of 1"]` ||
		fmt.Sprint(set.Image) != "[0 0 0]" {
		t.Fatalf("the set of one reader has the images %q, %v", set.Shapes, set.Image)
	}
	key := "\"part\":\"core\",\"at\":"
	var core int
	fmt.Sscanf(record[strings.Index(record, key)+len(key):], "%d", &core)
	table := core + ymxr.GetLong(file, core+28)
	tune := func(i int) int { return core + ymxr.GetLong(file, table+2+4*i) }
	// the images end before the first block
	last := 0
	for i := range tunes {
		at := tune(i) + ymxr.GetLong(file, tune(i)+sndh.ImageAt)
		if end := at + len(set.Images[set.Image[i]]); end > last {
			last = end
		}
	}
	want := block(t, ten)
	where := core + ymxr.Align(last-core)
	end := where + len(want)
	for _, i := range []int{0, 2} {
		at := tune(i) + ymxr.GetLong(file, tune(i)+sndh.BoundTransformationsAt)
		if at != where || !bytes.Equal(file[at:at+len(want)], want) {
			t.Fatalf("subtune %d's block is at %d, and the part before it ends at %d", i+1,
				at, last)
		}
		if !strings.Contains(record, fmt.Sprintf("\"transformations\":%d}", at)) {
			t.Fatalf("the record of subtune %d reads no block at %d:\n%s", i+1, at, record)
		}
	}
	if work := core + ymxr.GetLong(file, core+32); work != end+end%2 {
		t.Fatalf("the workspace is at %d, and the last block ends at %d", work, end)
	}
	if ymxr.GetWord(file, tune(1)+4) != ymxr.Unmapped {
		t.Fatal("subtune 2 is other than version 9")
	}
	if sndh.InnerCore(file, core) == core {
		t.Fatal("a set of 30 and 34 columns has no front")
	}
	for i := range tunes {
		if p := ymxr.GetWord(file, tune(i)-4); p != set.Periods[i] {
			t.Fatalf("subtune %d's period is %d in the file and %d in its image", i+1, p,
				set.Periods[i])
		}
		if ymxr.GetWord(file, tune(i)-2) != 0 {
			t.Fatalf("init copies subtune %d, which is in the reach", i+1)
		}
	}
	if set.Periods[0] == set.Periods[1] {
		t.Fatalf("tables of 30 and 34 columns have the period %d", set.Periods[0])
	}
}

// flagsOf returns the flags of the core in an SNDH file, without the bit for
// a front.
func flagsOf(file []byte) int {
	return ymxr.GetWord(file, (ymxr.GetWord(file, 2)+3)&^1+sndh.CoreFlagsAt) &^ sndh.CoreFront
}

func TestASetThatMapsAValueIsOnTheCoreWithTheLookupIn(t *testing.T) {
	nine, ten := files(t)
	file, err := sndh.Of([][]byte{nine, ten}, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatalf("an SNDH file with version 10 reads %v", err)
	}
	if flags := flagsOf(file); flags != 4|16 {
		t.Fatalf("the core under a set that maps a value reads flags %d", flags)
	}
	file, err = sndh.Of([][]byte{nine}, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatalf("an SNDH file of version 9 reads %v", err)
	}
	if flags := flagsOf(file); flags != 4 {
		t.Fatalf("the core under a set of version 9 reads flags %d", flags)
	}
}

// The mapped tune needs a core with deferred starts and lookups (BINARIES.md
// 2.1).
func TestASubtuneThatDefersAndMapsIsOnTheCoreWithBoth(t *testing.T) {
	both, err := os.ReadFile("../../doc/conformance/tunes/mapped.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	file, err := sndh.Of([][]byte{both}, sndh.Options{Title: "both"})
	if err != nil {
		t.Fatalf("an SNDH file of the kit's mapped tune reads %v", err)
	}
	if flags := flagsOf(file); flags != 4|8|16 {
		t.Fatalf("the core under the kit's mapped tune reads flags %d", flags)
	}
}

func TestACoreThatReadsTo9ReportsTheVersionLine(t *testing.T) {
	nine, ten := files(t)
	plain, err := binaries.Read(binaries.Core)
	if err != nil {
		t.Fatal(err)
	}
	line := "the core reads bound tunes to version 9, and this binds at 10"
	_, err = sndh.With(plain, [][]byte{nine, ten}, sndh.Options{Title: "set"})
	if err == nil || err.Error() != line {
		t.Fatalf("an SNDH file with version 10 on the plain core reads %v, and the line"+
			" is %q", err, line)
	}
}

func TestACoreWithoutBit4ReportsTheLineOfTheLookup(t *testing.T) {
	_, ten := files(t)
	core := append([]byte(nil), mappingCore(t)...)
	ymxr.PutWord(core, sndh.CoreFlagsAt, 4)
	line := "the core's flags at 22 read 4, and a subtune that maps a value, cuts a" +
		" source or copies from frame needs bit 4 set"
	if _, err := sndh.With(core, [][]byte{ten}, sndh.Options{Title: "set"}); err == nil ||
		err.Error() != line {
		t.Fatalf("a core with bit 4 clear reads %v, and the line is %q", err, line)
	}
}

func TestTheReachCountsFromTheFirstHandler(t *testing.T) {
	_, ten := files(t)
	set, err := sndh.Bind([][]byte{ten})
	if err != nil {
		t.Fatal(err)
	}
	core := mappingCore(t)
	handlers := ymxr.GetWord(core, 26)
	end := (len(core)+1)&^1 + 2 + 4 + len(set.Tunes[0])
	if handlers == 0 || sndh.TunesEnd(core, set, nil) != end-handlers {
		t.Fatalf("the tunes end %d from the core's first byte and %d from the field at"+
			" 26, %d", end, sndh.TunesEnd(core, set, nil), handlers)
	}
	// the core is made larger, so that the tune ends one byte out of reach of
	// the first handler
	padded := append(append([]byte(nil), core...),
		make([]byte, 32767-sndh.TunesEnd(core, set, nil)+2)...)
	line := fmt.Sprintf("the tunes end %d bytes past the core's first handler, at %d,"+
		" and a tick that reads a row through the program counter reaches 32767",
		sndh.TunesEnd(padded, set, nil), handlers)
	if _, err := sndh.With(padded, [][]byte{ten}, sndh.Options{Title: "far",
		Ticks: sndh.Pcrel}); err == nil || err.Error() != line {
		t.Fatalf("a set past the reach reads %v, and the line is %q", err, line)
	}
}

func TestTheCoresAreNamedByTheSevenSwitches(t *testing.T) {
	all := binaries.All()
	if len(all) != 103 || all[96] != binaries.Stub || all[97] != binaries.Clock ||
		all[98] != binaries.Host || all[99] != binaries.Front || all[100] != binaries.HostBank ||
		all[101] != binaries.Pitch || all[102] != binaries.PitchLean {
		t.Fatalf("the binaries are %d, the last %s", len(all), all[len(all)-1])
	}
	i := 0
	for _, callbacks := range []bool{false, true} {
		for _, mapped := range []bool{false, true} {
			for _, deferred := range []bool{false, true} {
				for _, pcrel := range []bool{true, false} {
					for _, lean := range []bool{false, true} {
						for _, monitor := range []bool{false, true} {
							if name := binaries.Named(monitor, lean, pcrel, deferred,
								mapped, callbacks, false); name != all[i] {
								t.Fatalf("binary %d is %s, and the switches name %s", i,
									all[i], name)
							}
							i++
						}
					}
				}
			}
		}
	}
	// the buffered cores follow in the same order, without the lean tick
	for _, callbacks := range []bool{false, true} {
		for _, mapped := range []bool{false, true} {
			for _, deferred := range []bool{false, true} {
				for _, pcrel := range []bool{true, false} {
					for _, monitor := range []bool{false, true} {
						if name := binaries.Named(monitor, false, pcrel, deferred, mapped,
							callbacks, true); name != all[i] {
							t.Fatalf("binary %d is %s, and the switches name %s", i,
								all[i], name)
						}
						i++
					}
				}
			}
		}
	}
	name := binaries.Named(true, true, false, true, true, false, false)
	if name != "YMXR_sndh-perf-lean-abs-defer-map.bin" {
		t.Fatalf("the five switches name %s", name)
	}
}

func TestTheRecordOfABoundTuneOfVersion10EndsTheImageAtTheBlock(t *testing.T) {
	_, ten := files(t)
	bound, err := sndh.Bound(ten)
	if err != nil {
		t.Fatal(err)
	}
	record, err := sndh.Layout(bound)
	if err != nil {
		t.Fatal(err)
	}
	image := ymxr.GetLong(bound, sndh.ImageAt)
	at := ymxr.GetLong(bound, sndh.BoundTransformationsAt)
	want := strings.Join([]string{
		fmt.Sprintf("{\"kind\":\"bound\",\"bytes\":%d}", len(bound)),
		fmt.Sprintf("{\"part\":\"header\",\"version\":10,\"rate\":50,\"effects\":%d,"+
			"\"sources\":1,\"stateblock\":%d,\"image\":%d,\"table\":%d,"+
			"\"transformations\":%d}", bound[ymxr.EffectsAt],
			ymxr.GetLong(bound, sndh.StateAt), image,
			ymxr.GetLong(bound, sndh.BoundTableAt), at),
		"{\"part\":\"source\",\"number\":1,\"at\":32}",
		fmt.Sprintf("{\"part\":\"image\",\"at\":%d,\"bytes\":%d}", image, at-image),
		fmt.Sprintf("{\"part\":\"transformations\",\"at\":%d,\"count\":2,"+
			"\"bytes\":%d}", at, len(bound)-at),
	}, "\n") + "\n"
	if record != want {
		t.Fatalf("the record is\n%sand reads\n%s", record, want)
	}
}

func TestTheRecordMasksBit31OfASourceEntry(t *testing.T) {
	_, ten := files(t)
	bound, err := sndh.Bound(ten)
	if err != nil {
		t.Fatal(err)
	}
	ymxr.PutLong(bound, 28, ymxr.GetLong(bound, 28)|ymxr.Counted)
	record, err := sndh.Layout(bound)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(record, "{\"part\":\"source\",\"number\":1,\"at\":32}\n") {
		t.Fatalf("a counted source reads its mark in the record:\n%s", record)
	}
}

func TestASetBindsAtVersion10WhereATuneFileIs(t *testing.T) {
	nine, ten := files(t)
	if v := sndh.Binds([][]byte{nine, nine}); v != ymxr.Unmapped {
		t.Fatalf("a set of version 9 binds at %d", v)
	}
	if v := sndh.Binds([][]byte{nine, ten}); v != ymxr.Version {
		t.Fatalf("a set with version 10 binds at %d", v)
	}
}

// transformationBlock returns the block of a tune file with these
// transformations: the index, each transformation at a multiple of 4 from the
// start of the block (SPEC.md 3.4.3), and then the list.
func transformationBlock(list []byte, entries ...[]byte) []byte {
	at := 2 + 4*len(entries)
	where := make([]int, len(entries))
	for n, entry := range entries {
		where[n] = ymxr.Align(at)
		at = where[n] + 2 + len(entry)
	}
	out := make([]byte, at+len(list))
	ymxr.PutWord(out, 0, len(entries))
	for n, entry := range entries {
		ymxr.PutLong(out, 2+4*n, where[n])
		ymxr.PutWord(out, where[n], len(entry))
		copy(out[where[n]+2:], entry)
	}
	copy(out[at:], list)
	return out
}

// TestTransformations is the same test as
// aTransformationTwoBlocksIndexIsStoredOnce in BinariesTest, with the same
// bytes: three blocks with transformations in common, the first block again,
// and a subtune without a block (BINARIES.md 3.1).
func TestTransformations(t *testing.T) {
	a, b, c := []byte{1, 2}, []byte{3, 4, 5}, []byte{9}
	one := transformationBlock([]byte{0x59, 0x50, 1, 0, 0, 1}, a, b)
	two := transformationBlock([]byte{0x59, 0x50, 1, 0, 1, 2}, b, c)
	three := transformationBlock([]byte{0x59, 0x50, 0}, a)
	laid, at := sndh.Transformations([][]byte{one, two, three, one, nil})
	want := "0002000000200000002400000002000000180000002400000001000000240000" +
		"00020102" + "0003030405" + "595001000001" + "00" + "000109" +
		"595001000102" + "000000" + "00020102" + "595000"
	if got := fmt.Sprintf("%x", laid); got != want {
		t.Fatalf("the transformations are %s, not %s", got, want)
	}
	if fmt.Sprint(at) != "[0 12 24 0 -1]" {
		t.Fatalf("the blocks' indexes are at %v, not [0 12 24 0 -1]", at)
	}
	if alone, _ := sndh.Transformations([][]byte{one}); !bytes.Equal(alone, one) {
		t.Fatalf("one block is laid out as %x, not as %x", alone, one)
	}
}

// Tables with period multiples 1 and 2 need separate images, because the
// image has the period (BINARIES.md 1.4).
func TestTwoPeriodMultiplesBindToTwoImages(t *testing.T) {
	one, err := built.File(built.Unmapped(), "")
	if err != nil {
		t.Fatal(err)
	}
	packed, err := ymxr.PackPeriod(built.Unmapped(), built.Sources(), 50, 1, 2, ymxr.Choose,
		ymxr.Plain(), report.Quiet(), "")
	if err != nil {
		t.Fatal(err)
	}
	set, err := sndh.Bind([][]byte{one, packed.File})
	if err != nil {
		t.Fatal(err)
	}
	if len(set.Images) != 2 || !strings.Contains(set.Shapes[1], ", period multiple 2") {
		t.Fatalf("%d images, shapes %q", len(set.Images), set.Shapes)
	}
}

// manyPages returns a tune as YMXS text, in which each timer plays one source
// through transformations. Timer A and Timer D have another one in each of the
// 127 rows, and Timer B and Timer C have one.
func manyPages() string {
	timer := func(target int, mapping string) string {
		return fmt.Sprintf(`{"source":[1,-126],"target":[%d,-126],"prescaler":[50,-126],`+
			`"count":[200,-126],"timerReset":[1,-126],"placeReset":[1,-126],`+
			`"mapping":{"r%d":%s}}`, target, target, mapping)
	}
	each := "[1"
	var transformations []string
	for i := 1; i <= 127; i++ {
		if i > 1 {
			each += fmt.Sprint(",", i)
		}
		entries := make([]string, 16)
		for v := range entries {
			entries[v] = fmt.Sprint((i + (2*(i/16)+1)*v) % 16)
		}
		transformations = append(transformations, fmt.Sprintf(`{"name":"t%d","entries":[%s]}`,
			i, strings.Join(entries, ",")))
	}
	return `{"format":"ymxs","version":15,"tunes":[{"title":"t","composer":"","writer":"",` +
		`"rate":50,"rows":127,"repeat":null,"sources":[{"name":"s","repeat":0,` +
		`"values":[3,8,13,2,7]}],"transformations":[` + strings.Join(transformations, ",") +
		`],"registers":{"r7":[56,-126]},"timerA":` + timer(8, each+"]") + `,"timerB":` +
		timer(6, "[1,-126]") + `,"timerC":` + timer(10, "[1,-126]") + `,"timerD":` +
		timer(9, each+"]") + `}]}`
}

// The tune needs 127, 127, 1 and 1 pages for the effects 0 to 3, one more than
// a list can have. Each effect has a page in the list (BINARIES.md 1.1).
func TestAFullListHasAPageForEachEffect(t *testing.T) {
	tune, err := ymxr.Read(filesOf(t, manyPages())[0])
	if err != nil {
		t.Fatal(err)
	}
	list := sndh.Pages(tune, 0)
	at := len(sndh.PagesTag)
	var count [4]int
	for k := at + 1; k < len(list); k += 3 {
		count[list[k]]++
	}
	if want := [4]int{127, 126, 1, 1}; count != want || list[at] != 255 {
		t.Errorf("the list of %d pages has %v of the four effects, not %v", list[at], count, want)
	}
}
