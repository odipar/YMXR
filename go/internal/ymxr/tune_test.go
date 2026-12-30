package ymxr_test

import (
	"bytes"
	"os"
	"reflect"
	"slices"
	"strconv"
	"strings"
	"testing"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/pack"
	"github.com/odipar/dtx/go/st4"
	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

var fade, half = built.Fade(), built.Half()

func written(t *testing.T, columns ymxr.Columns, name string) []byte {
	t.Helper()
	file, err := built.File(columns, name)
	if err != nil {
		t.Fatal(err)
	}
	return file
}

func TestAMappedTuneWritesVersion10(t *testing.T) {
	file := written(t, built.Mapped(), "fade")
	if v := ymxr.GetWord(file, 4); v != 10 {
		t.Fatalf("the version is %d, and a table of 34 columns writes 10", v)
	}
	if file[ymxr.EffectsAt] != 0x21 {
		t.Fatalf("the effects used are %#x, and the tune sets bits 5 and 0",
			file[ymxr.EffectsAt])
	}
	// the source index is at 20, the name at 24, and the transformation index
	// at the next multiple of 4 after the five bytes of the name
	if at := ymxr.GetWord(file, ymxr.NameAt); at != 24 {
		t.Fatalf("the name is at %d, and it follows the index at 20", at)
	}
	index := ymxr.GetLong(file, ymxr.TransformationsAt)
	if index != 32 {
		t.Fatalf("the transformation index is at %d, and it is the long after the name",
			index)
	}
	// T and two offsets, and then each transformation at a multiple of 4: E
	// and its entries
	want := []byte{0, 2, 0, 0, 0, 12, 0, 0, 0, 32, 0, 0, 0, 16}
	want = append(want, fade...)
	want = append(want, 0, 0, 0, 3, 0, 0, 1, 0, 0, 0)
	if got := file[index : index+len(want)]; !bytes.Equal(got, want) {
		t.Fatalf("the transformation index and the transformations are % x, not % x", got, want)
	}
	if table := ymxr.GetLong(file, ymxr.TableAt); table != index+40 {
		t.Fatalf("the DTX3 table is at %d, and it follows the transformations at %d", table,
			index+40)
	}
	if first := ymxr.GetLong(file, ymxr.IndexAt(10)) &^ ymxr.Counted; first%4 != 0 {
		t.Fatalf("source 1 is at %d, and a DTX1 table begins on a long", first)
	}
}

func TestAMappedTuneReadsBack(t *testing.T) {
	columns := built.Mapped()
	read, err := ymxr.Read(written(t, columns, "fade"))
	if err != nil {
		t.Fatal(err)
	}
	if read.Version != 10 || read.Effects != 0x21 || read.FrameRate != 50 {
		t.Fatalf("read as version %d, effects %d at %d Hz", read.Version, read.Effects,
			read.FrameRate)
	}
	if read.Table.Columns() != ymxr.Mapped {
		t.Fatalf("the table has %d columns, and version 10 has 34", read.Table.Columns())
	}
	for c := 0; c < ymxr.Mapped; c++ {
		if !bytes.Equal(read.Table.Column(c), columns.Column[c]) {
			t.Fatalf("column %d reads % x, not % x", c, read.Table.Column(c),
				columns.Column[c])
		}
	}
	if len(read.Transformations) != 2 || !bytes.Equal(read.Transformations[0], fade) ||
		!bytes.Equal(read.Transformations[1], half) {
		t.Fatalf("the transformations read % x", read.Transformations)
	}
	if len(read.Sources) != 1 || !bytes.Equal(read.Sources[0].Column(0), []byte{12, 0x80}) {
		t.Fatalf("the sources read %v", read.Sources)
	}
	if ymxr.TuneName(written(t, columns, "fade")) != "fade" {
		t.Fatal("the name reads otherwise")
	}
}

func TestATuneWithAPitchSourceWritesVersion17(t *testing.T) {
	columns := built.Pitched()
	file, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	if v := ymxr.GetWord(file, 4); v != 17 || file[ymxr.EffectsAt] != 0x07 {
		t.Fatalf("version %d with the effects used %#x", v, file[ymxr.EffectsAt])
	}
	// the source index is at 32, then come the name with its zero and the claim
	// list without an entry, each at a multiple of 4
	name := ymxr.GetWord(file, ymxr.NameAt)
	claims, pitch := ymxr.GetLong(file, ymxr.ClaimsAt), ymxr.GetLong(file, ymxr.PitchAt)
	if name != 32+4*3 || claims != name+8 || pitch != claims+4 {
		t.Fatalf("the name is at %d, the claim list at %d and the pitch block at %d", name,
			claims, pitch)
	}
	block := built.PitchBlock().Bytes()
	if !bytes.Equal(file[pitch:pitch+len(block)], block) ||
		ymxr.GetLong(file, ymxr.TableAt) != ymxr.Align(pitch+len(block)) {
		t.Fatalf("the pitch block at %d is another one, or the table does not follow it", pitch)
	}
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	if read.Version != 17 || read.Effects != 0x07|ymxr.ClaimList|ymxr.Pitches ||
		!reflect.DeepEqual(read.Pitch, columns.Pitch) || ymxr.TuneName(file) != "pitch" {
		t.Fatalf("version %d reads with effects %#x and the block %v", read.Version, read.Effects,
			read.Pitch)
	}
	for c := range columns.Column {
		if !bytes.Equal(read.Table.Column(c), columns.Column[c]) {
			t.Fatalf("column %d reads % x, not % x", c, read.Table.Column(c), columns.Column[c])
		}
	}
	// a file that ends in its header, and a block that begins outside the file
	if said := reads(file[:31]); said != "not a YMXR file" {
		t.Errorf("a file of 31 bytes reads as %q", said)
	}
	ymxr.PutLong(file, ymxr.PitchAt, len(file))
	if said := reads(file); said !=
		"the pitch block at "+strconv.Itoa(len(file))+" is outside the file" {
		t.Errorf("a block at the end of the file reads as %q", said)
	}
}

// A cut or a deferred start on a pitch source needs version 18. The header has
// the fields of version 17, and the pitch block has the flags of the pairs.
func TestATuneWithACutOnAPitchSourceWritesVersion18(t *testing.T) {
	columns := built.PitchedParts()
	file, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	const effects = 0x0F | ymxr.Defers | ymxr.Maps | ymxr.Cuts
	if v := ymxr.GetWord(file, 4); v != 18 || int(file[ymxr.EffectsAt]) != effects {
		t.Fatalf("version %d with the effects used %#x", v, file[ymxr.EffectsAt])
	}
	pitch, block := ymxr.GetLong(file, ymxr.PitchAt), columns.Pitch.Bytes()
	if !bytes.Equal(file[pitch:pitch+len(block)], block) {
		t.Fatalf("the pitch block at %d is another one", pitch)
	}
	for i, word := range []int{0xC002, 2, 0x8001, 0x8002} {
		if got := ymxr.GetWord(block, ymxr.PitchHead+ymxr.PitchPairBytes*i+6); got != word {
			t.Errorf("the word of pair %d is %#x, not %#x", i+1, got, word)
		}
	}
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	if read.Version != 18 ||
		read.Effects != effects|ymxr.ClaimList|ymxr.Pitches|ymxr.PitchCuts ||
		ymxr.Marked(file) != effects|ymxr.Pitches|ymxr.PitchCuts ||
		!reflect.DeepEqual(read.Pitch, columns.Pitch) || !reflect.DeepEqual(read.Cuts, columns.Cuts) {
		t.Fatalf("version %d reads with effects %#x, the cuts %v and the block %v", read.Version,
			read.Effects, read.Cuts, read.Pitch)
	}
	for c := range columns.Column {
		if !bytes.Equal(read.Table.Column(c), columns.Column[c]) {
			t.Fatalf("column %d reads % x, not % x", c, read.Table.Column(c), columns.Column[c])
		}
	}
	if said := reads(file[:31]); said != "not a YMXR file" {
		t.Errorf("a file of 31 bytes reads as %q", said)
	}
	// the same file as version 17 has a number of detunes above 256
	ymxr.PutWord(file, 4, 17)
	if said := reads(file); said != "the list of pair 1 is 49154 detunes at 56 of the pitch"+
		" block, and it is 1 to 256 inside the block" {
		t.Errorf("as version 17 the file reads as %q", said)
	}
}

// A table with every group has them in the order of SPEC.md 3.3.5, and its file
// marks them, so the report has the name of each column.
func TestATuneWithEveryGroupHasThePitchColumnsAfterTheCuts(t *testing.T) {
	columns := built.Pitched()
	pitches, none := columns.Column[ymxr.C:], make([]byte, len(columns.Column[0]))
	columns.Column = slices.Clone(columns.Column[:ymxr.C])
	for c := ymxr.C; c < ymxr.Whole+1; c++ {
		columns.Column = append(columns.Column, none)
	}
	copy(columns.Column[ymxr.PitchColumn:], pitches)
	columns.Effects |= ymxr.Maps | ymxr.Cuts | ymxr.Lengths | ymxr.Bar
	columns.Transformations, columns.Cuts = [][]byte{fade}, []ymxr.Cut{{First: 0, Last: 1}}
	file, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	if read.Table.Columns() != 54 || ymxr.PitchColumnOf(read.Effects) != 38 ||
		ymxr.LengthColumnOf(read.Effects, 0) != 50 || !reflect.DeepEqual(read.Pitch, columns.Pitch) ||
		len(read.Transformations) != 1 || len(read.Cuts) != 1 {
		t.Fatalf("the table has %d columns, with the pitches from %d and the sync lengths from %d",
			read.Table.Columns(), ymxr.PitchColumnOf(read.Effects),
			ymxr.LengthColumnOf(read.Effects, 0))
	}
	for c, name := range map[int]string{37: "effect 3 cut", 38: "effect 0 detune",
		41: "effect 3 detune", 42: "effect 0 note, high", 49: "effect 3 note, low",
		50: "voice A sync length", 53: "the bar"} {
		if got := ymxr.NameIn(c, ymxr.Marked(file)); got != name {
			t.Errorf("column %d is %q, not %q", c, got, name)
		}
	}
	// without the other groups the pitch columns come after the first thirty
	if file, err = built.PitchFile(built.Pitched()); err != nil {
		t.Fatal(err)
	}
	for c, name := range map[int]string{29: "effect 3 timer count", 30: "effect 0 detune",
		36: "effect 2 note, high", 41: "effect 3 note, low"} {
		if got := ymxr.NameIn(c, ymxr.Marked(file)); got != name {
			t.Errorf("column %d is %q, not %q", c, got, name)
		}
	}
}

// The cycles of the pitch sources in each row: 400 for a start, 710 for a new
// period with the coarse half and 262 for a new fine half, each with more for
// the rows and the levels of the source, and 522 for a reset of the place. The
// start in row 3 has 528 more, because it goes on at the place of a source with
// another number of rows.
//
// With cuts and a deferred start on effects 0 and 1, a new period has 960 more,
// a new fine half 290 and the deferred start in row 3 1,800. The start of effect
// 1 in row 0 leaves the cut column unset, and has 800 more.
func TestTheCyclesOfARowOfAPitchSource(t *testing.T) {
	for _, one := range []struct {
		columns ymxr.Columns
		want    []int
	}{
		{built.Pitched(), []int{1976, 414, 2334, 1040, 1976, 522, 0, 986, 676, 1456, 986, 1920}},
		{built.PitchedParts(),
			[]int{2776, 704, 4254, 2840, 1976, 522, 0, 1946, 676, 2416, 1946, 3840}},
	} {
		columns, sources := one.columns, built.PitchSourcesOf(one.columns).All()
		with := ymxr.RowCycles(columns.Column, columns.Effects, sources, columns.Pitch)
		for c := ymxr.PitchColumnOf(columns.Effects); c < len(columns.Column); c++ {
			columns.Column[c] = make([]byte, len(with))
		}
		got := ymxr.RowCycles(columns.Column, columns.Effects, sources, columns.Pitch)
		for row := range got {
			got[row] = with[row] - got[row]
		}
		if !slices.Equal(got, one.want) {
			t.Errorf("the rows have %v, not %v", got, one.want)
		}
	}
}

func TestAnUnmappedTuneWritesVersion9(t *testing.T) {
	file := written(t, built.Unmapped(), "")
	if v := ymxr.GetWord(file, 4); v != 9 {
		t.Fatalf("the version is %d, and a table of 30 columns writes 9", v)
	}
	// the source index is at 16 and the table after it, as before version 10
	if at := ymxr.GetLong(file, ymxr.TableAt); at != 20 {
		t.Fatalf("the DTX3 table is at %d, and it follows the index of one source", at)
	}
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	if len(read.Transformations) != 0 || read.Table.Columns() != ymxr.C {
		t.Fatalf("version 9 reads %d transformations and %d columns",
			len(read.Transformations), read.Table.Columns())
	}
}

// reads returns the message of the reader for the file, or an empty string.
func reads(file []byte) string {
	if _, err := ymxr.Read(file); err != nil {
		return err.Error()
	}
	return ""
}

func TestTheReaderReportsAVersion10FileInTheOrderOfSpec(t *testing.T) {
	good := written(t, built.Mapped(), "fade")
	index := ymxr.GetLong(good, ymxr.TransformationsAt)
	edit := func(change func(file []byte) []byte) []byte {
		return change(append([]byte(nil), good...))
	}
	nine := written(t, built.Unmapped(), "")
	cases := []struct {
		file []byte
		line string
	}{
		{good, ""},
		{edit(func(f []byte) []byte { f[ymxr.EffectsAt] = 0x01; return f }),
			"version 10 with bit 5 of the effects used clear"},
		{func() []byte {
			f := append([]byte(nil), nine...)
			f[ymxr.EffectsAt] |= ymxr.Maps
			return f
		}(), "version 9 with bit 5 of the effects used set"},
		{edit(func(f []byte) []byte { return f[:18] }), "not a YMXR file"},
		{edit(func(f []byte) []byte {
			ymxr.PutLong(f, ymxr.TransformationsAt, len(f)-1)
			return f
		}), "the transformation index at " + strconv.Itoa(len(good)-1) + " is outside the file"},
		{edit(func(f []byte) []byte { ymxr.PutWord(f, index, 0); return f }),
			"the file has 0 transformations, and a version 10 file has 1 to 127"},
		{edit(func(f []byte) []byte { ymxr.PutWord(f, index, 128); return f }),
			"the file has 128 transformations, and a version 10 file has 1 to 127"},
		{edit(func(f []byte) []byte {
			ymxr.PutLong(f, ymxr.TransformationsAt, len(f)-8)
			ymxr.PutWord(f, len(f)-8, 2)
			return f
		}), "the transformation index at " + strconv.Itoa(len(good)-8) + " is outside the file"},
		{edit(func(f []byte) []byte { ymxr.PutLong(f, index+6, len(f)); return f }),
			"transformation 2 at " + strconv.Itoa(index+len(good)) + " is outside the file"},
		{edit(func(f []byte) []byte { ymxr.PutWord(f, index+32, 0); return f }),
			"transformation 2 has 0 entries, and a transformation has 1 to 256"},
		{edit(func(f []byte) []byte { ymxr.PutWord(f, index+12, 257); return f }),
			"transformation 1 has 257 entries, and a transformation has 1 to 256"},
		{edit(func(f []byte) []byte {
			ymxr.PutLong(f, index+6, len(f)-index-4)
			ymxr.PutWord(f, len(f)-4, 3)
			return f
		}), "transformation 2 at " + strconv.Itoa(len(good)-4) + " is outside the file"},
		// 127 sources, which need an index of 508 bytes at 20, in a file of
		// 527 bytes
		{func() []byte {
			f := make([]byte, ymxr.IndexAt(10)+4*127-1)
			copy(f, good)
			f[ymxr.CountAt] = 127
			return f
		}(), "the source index at 20 is outside the file"},
		{append([]byte(nil), nine[:ymxr.HeaderLength+1]...),
			"the source index at 16 is outside the file"},
	}
	for i, one := range cases {
		if got := reads(one.file); got != one.line {
			t.Errorf("case %d reads %q, and the line is %q", i, got, one.line)
		}
	}
}

// A table has at most 1,048,768 rows (SPEC.md 3.3.3). The payload of a table
// that repeats can be a few bytes for any number of rows, so the reader must
// report the error from the header. The writer must report it for a column
// that is longer.
func TestATableOfMoreRowsThanTheMostIsAnError(t *testing.T) {
	file := written(t, built.Unmapped(), "")
	rows := ymxr.GetLong(file, ymxr.TableAt) + 4
	for _, one := range []struct {
		rows int
		line string
	}{
		{ymxr.MostRows + 1, "the table is 1048769 rows, and a tune's table is 1048768 at" +
			" most (SPEC.md 3.3.3)"},
		{1 << 30, "the table is 1073741824 rows, and a tune's table is 1048768 at most" +
			" (SPEC.md 3.3.3)"},
	} {
		wrong := append([]byte(nil), file...)
		ymxr.PutLong(wrong, rows, one.rows)
		if _, err := ymxr.Read(wrong); err == nil || err.Error() != one.line {
			t.Errorf("R of %d reads %v, and the line is %q", one.rows, err, one.line)
		}
	}
	columns := built.Unmapped()
	for c := range columns.Column {
		columns.Column[c] = make([]byte, ymxr.MostRows+1)
	}
	if _, err := ymxr.Pack(columns, &ymxr.Sources{}, 50, 1, 960, ymxr.Plain(), nil, ""); err == nil ||
		!strings.HasPrefix(err.Error(), "the table is 1048769 rows") {
		t.Errorf("the writer reports %v", err)
	}
}

// A source is a table in DTX1, and byte 3 of the table is its variant (SPEC.md
// 3.1.2).
func TestASourceInAnotherVariantIsAnError(t *testing.T) {
	file, err := os.ReadFile("../../../doc/conformance/tunes/voices.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	if got := reads(file); got != "" {
		t.Fatalf("the tune reads %q", got)
	}
	first := ymxr.GetLong(file, ymxr.IndexAt(ymxr.GetWord(file, 4))) &^ ymxr.Counted
	file[first+3] = dtx.DTX0
	if got := reads(file); got != "variant 0 is not DTX1" {
		t.Errorf("a source in DTX0 reads %q", got)
	}
}

// The player reaches the ring of each live column with a displacement of 16
// bits. For DTX3 to DTX6 the ring is therefore at most 32,767 / (L - 1) bytes
// for L live columns (SPEC.md 3.3.3), and DTX permits 32,768. The table of
// this tune has 22 live columns.
func TestARingOutsideTheReachOfThePlayerIsAnError(t *testing.T) {
	file, err := os.ReadFile("../../../doc/conformance/tunes/synergy.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	for _, one := range []struct {
		ring int
		line string
	}{
		{1560, ""},
		{1562, "the table has a ring of 1562 bytes for each of 22 live columns, and in a" +
			" tune's table it is 1560 at most (SPEC.md 3.3.3)"},
	} {
		three, err := dtx.WriteDtx3(tune.Table, ymxr.Plain(), 2, one.ring)
		if err != nil {
			t.Fatal(err)
		}
		four, err := dtx.WriteDtx4(tune.Table, 2, one.ring, 0)
		if err != nil {
			t.Fatal(err)
		}
		five, err := dtx.WriteDtx5(tune.Table, 2, one.ring, 0, dtx.DepthDtx5)
		if err != nil {
			t.Fatal(err)
		}
		for _, table := range [][]byte{three, four, five} {
			if got := reads(ymxr.WithTable(file, table)); got != one.line {
				t.Errorf("DTX%d with a ring of %d reads %q, and the line is %q", table[3],
					one.ring, got, one.line)
			}
		}
	}
}

func TestAVersion10TableOf30ColumnsIsAnError(t *testing.T) {
	nine, err := ymxr.Read(written(t, built.Unmapped(), ""))
	if err != nil {
		t.Fatal(err)
	}
	file := ymxr.WithTable(written(t, built.Mapped(), "fade"), nine.Packed)
	line := "the table is 30 columns of 1 bytes, and a tune's table is 34 of one" +
		" (SPEC.md 3.3.3)"
	if got := reads(file); got != line {
		t.Fatalf("a version 10 file of a 30-column table reads %q, and the line is %q",
			got, line)
	}
}

func TestTheRingsFollowThePeriod(t *testing.T) {
	for _, one := range []struct {
		columns, unit int
		rings         []int
	}{
		{ymxr.C, 2, []int{60, 120, 240, 480, 960, 1920}},
		{ymxr.Mapped, 2, []int{68, 136, 272, 544, 1088, 2176}},
		// with unit 2, an odd number of columns uses the next even period
		{33, 2, []int{68, 136, 272, 544, 1088, 2176}},
		{37, 2, []int{76, 152, 304, 608, 1216, 2432}},
		{41, 2, []int{84, 168, 336, 672, 1344, 2688}},
		{37, 1, []int{74, 148, 296, 592, 1184, 2368}},
		{ymxr.C, 4, []int{64, 128, 256, 512, 1024, 2048}},
	} {
		if got := ymxr.Rings(one.columns, one.unit); !slices.Equal(got, one.rings) {
			t.Errorf("the rings of %d columns at unit %d are %v, not %v", one.columns,
				one.unit, got, one.rings)
		}
	}
	for _, one := range []struct{ ring, columns, unit, at int }{
		{100, ymxr.Mapped, 2, 102},
		{100, ymxr.C, 2, 90},
		{100, 37, 2, 114},
		{100, ymxr.C, 4, 96},
	} {
		if at := ymxr.RingOf(one.ring, 2, one.columns, one.unit, 1); at != one.at {
			t.Errorf("a ring of %d at %d columns and unit %d is %d, and the multiple of"+
				" the period nearest is %d", one.ring, one.columns, one.unit, at, one.at)
		}
	}
}

// The packer of DTX must find a period for each ring that the writer tries,
// and it must be Period: the number of columns rounded up to a multiple of
// the unit, also for an odd number with unit 2.
func TestEveryRingPacksAtThePeriod(t *testing.T) {
	const rows = 64
	for _, columns := range []int{ymxr.C, 33, ymxr.Mapped, 37, 38, 41} {
		for _, unit := range []int{1, 2, 4} {
			column := make([][]byte, columns)
			for c := range column {
				column[c] = make([]byte, rows)
				for r := range column[c] {
					column[c][r] = byte(r * (c + 1) % 7)
				}
			}
			rings := ymxr.RingsOf(ymxr.Live(column), columns, unit, 1)
			said := report.Quiet()
			plain, err := ymxr.Candidates(column, rows, rows, nil, unit, 1, rings,
				st4.Packer{}, said)
			if err != nil {
				t.Fatal(err)
			}
			if notes := said.Notes(); len(notes) > 0 {
				t.Errorf("%d columns at unit %d: %v", columns, unit, notes)
			}
			for _, ring := range rings {
				table := plain[ring].Table
				header, err := dtx.ReadHeader(table)
				if err != nil {
					t.Fatal(err)
				}
				payload, err := pack.PayloadOf(table, header)
				if err != nil {
					t.Fatal(err)
				}
				period, err := pack.Period(header, payload)
				if err != nil {
					t.Fatal(err)
				}
				if want := ymxr.Period(columns, unit); period != want {
					t.Errorf("%d columns at unit %d through a ring of %d pack at a period"+
						" of %d, and Period is %d", columns, unit, ring, period, want)
				}
			}
		}
	}
}

// If a table cannot be packed with a ring, the note and the error have the
// message of DTX. With a cap of 1 this is so for each ring of this table,
// because the end of its loop needs a token too (tools.md 4.9).
func TestACapThatATableCannotKeepIsTheErrorOfDtx(t *testing.T) {
	column := make([][]byte, ymxr.C)
	for c := range column {
		column[c] = make([]byte, 6)
	}
	copy(column[0], []byte{11, 6, 6, 6, 6, 6})
	packer := ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX4, Cap: 1}, false, 0)[0]
	said := report.Quiet()
	_, err := ymxr.Candidates(column, 6, 4, nil, 2, 1, []int{60, 120}, packer, said)
	if err == nil || !strings.Contains(err.Error(), "keeps a cap of 1") {
		t.Fatalf("the error is %v", err)
	}
	for _, note := range said.Notes() {
		if !strings.Contains(note, "keeps a cap of 1") {
			t.Errorf("the note is %q", note)
		}
	}
	if len(said.Notes()) != 2 {
		t.Errorf("the notes are %q", said.Notes())
	}
}

func TestAMappingColumnIsNamedByItsEffect(t *testing.T) {
	for c, name := range map[int]string{29: "effect 3 timer count",
		30: "effect 0 mapping", 33: "effect 3 mapping"} {
		if got := ymxr.Name(c); got != name {
			t.Errorf("column %d is %q, not %q", c, got, name)
		}
	}
}

func TestWithTableKeepsTheTransformations(t *testing.T) {
	file := written(t, built.Mapped(), "fade")
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	longer := append(append([]byte(nil), read.Packed...), 0, 0, 0, 0, 0, 0, 0, 0)
	moved := ymxr.WithTable(file, longer)
	if got, want := ymxr.GetLong(moved, ymxr.IndexAt(10)),
		ymxr.GetLong(file, ymxr.IndexAt(10))+8; got != want {
		t.Fatalf("source 1 is at %d after a table 8 bytes longer, not %d", got, want)
	}
	index := ymxr.GetLong(file, ymxr.TransformationsAt)
	if !bytes.Equal(moved[:20], file[:20]) ||
		!bytes.Equal(moved[24:index+40], file[24:index+40]) {
		t.Fatal("the header, the name and the transformations moved")
	}
}

func TestAMultiFileIsVersion10WhereATuneIs(t *testing.T) {
	ten := written(t, built.Mapped(), "fade")
	nine := written(t, built.Unmapped(), "")
	for _, one := range []struct {
		tunes   [][]byte
		version int
	}{
		{[][]byte{nine, nine}, 9},
		{[][]byte{nine, ten}, 10},
	} {
		names := make([]string, len(one.tunes))
		multi, err := ymxr.Multi(one.tunes, names)
		if err != nil {
			t.Fatal(err)
		}
		if v := ymxr.GetWord(multi, 4); v != one.version {
			t.Fatalf("the multi file is version %d, not %d", v, one.version)
		}
		read, err := ymxr.ReadMulti(multi)
		if err != nil {
			t.Fatal(err)
		}
		if !bytes.Equal(read.Tunes[len(one.tunes)-1], one.tunes[len(one.tunes)-1]) {
			t.Fatal("the last tune reads otherwise")
		}
	}
}

func TestThePackingReportReadsTheColumnCount(t *testing.T) {
	var out bytes.Buffer
	_, err := ymxr.WriteNamed(built.Mapped(), built.Sources(), 50, 1, ymxr.Choose, ymxr.Plain(),
		report.To(true, &out), "fade")
	if err != nil {
		t.Fatal(err)
	}
	said := out.String()
	for _, line := range []string{"the table: 34 columns of 6 rows, 204 bytes,",
		"effect 0 mapping", "effect 3 mapping", "packed 204 bytes into"} {
		if !strings.Contains(said, line) {
			t.Errorf("the report has no %q:\n%s", line, said)
		}
	}
}

// The variant of the table (tools.md 4.9). The default is -dtx7. With -dtx4
// to -dtx7 the tool packs every column that changes as a MAAT stream, and
// ignores -copies. -capT sets the cap T in the payload of DTX4 and DTX5. In
// DTX5 and DTX6 the payload has a D from 1 to the 6 of the writer, and in DTX7
// from 0. DTX6 has a ring of 256 bytes, and DTX7 one that DTX chooses. Each
// table must have the same rows after unpacking (SPEC.md 3.3.3).
func TestTheVariantPacksTheTableAsDtx3ToDtx7(t *testing.T) {
	pack := func(packers []dtx.Packer) ymxr.File {
		t.Helper()
		out, err := ymxr.Pack(built.Unmapped(), built.Sources(), 50, 1, ymxr.Choose, packers,
			report.Quiet(), "fade")
		if err != nil {
			t.Fatal(err)
		}
		read, err := ymxr.Read(out.File)
		if err != nil {
			t.Fatal(err)
		}
		return read
	}
	dtx4 := ymxr.Variant{DTX: dtx.DTX4}
	dtx5 := ymxr.Variant{DTX: dtx.DTX5}
	dtx6 := ymxr.Variant{DTX: dtx.DTX6}
	dtx7 := ymxr.Variant{DTX: dtx.DTX7}
	three := pack(ymxr.PackersOf(ymxr.DTX3, false, 0))
	four := pack(ymxr.PackersOf(dtx4, false, 0))
	five := pack(ymxr.PackersOf(dtx5, false, 0))
	six := pack(ymxr.PackersOf(dtx6, false, 0))
	seven := pack(ymxr.PackersOf(dtx7, false, 0))
	for _, one := range []struct {
		file, copies ymxr.File
		variant      int
	}{{four, pack(ymxr.PackersOf(dtx4, true, 0)), dtx.DTX4},
		{five, pack(ymxr.PackersOf(dtx5, true, 0)), dtx.DTX5},
		{six, pack(ymxr.PackersOf(dtx6, true, 0)), dtx.DTX6},
		{seven, pack(ymxr.PackersOf(dtx7, true, 0)), dtx.DTX7}} {
		if int(one.file.Packed[3]) != one.variant {
			t.Fatalf("the table is DTX%d, not DTX%d", one.file.Packed[3], one.variant)
		}
		if !bytes.Equal(one.file.Packed, one.copies.Packed) {
			t.Fatalf("-copies is read under -dtx%d, where it is ignored", one.variant)
		}
	}
	if three.Packed[3] != dtx.DTX3 {
		t.Fatalf("the table is DTX%d, not DTX3", three.Packed[3])
	}
	for _, one := range []struct {
		file ymxr.File
		cap  int
	}{{four, 0}, {pack(ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX4, Cap: 40}, false, 0)), 40},
		{seven, 0}, {six, 0}, {five, 0}, {pack(ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX5, Cap: 40}, false, 0)), 40}} {
		payload, err := ymxr.PayloadOf(one.file.Packed)
		if err != nil {
			t.Fatal(err)
		}
		if payload.Cap != one.cap {
			t.Fatalf("the cap is %d, not %d", payload.Cap, one.cap)
		}
	}
	for _, one := range []ymxr.File{five, six, seven} {
		payload, err := ymxr.PayloadOf(one.Packed)
		if err != nil {
			t.Fatal(err)
		}
		if payload.Depth < 1 && payload.Variant != dtx.DTX7 ||
			payload.Depth > dtx.DepthDtx5 {
			t.Fatalf("DTX%d: D is %d, and at most %d", payload.Variant, payload.Depth,
				dtx.DepthDtx5)
		}
		if payload.Variant == dtx.DTX6 && payload.Ring != dtx.RingDtx6 {
			t.Fatalf("the ring is %d, not %d", payload.Ring, dtx.RingDtx6)
		}
		if payload.Variant == dtx.DTX7 && (payload.Ring%ymxr.Refill != 0 ||
			payload.Ring < 2*ymxr.Refill || payload.Ring > dtx.StrideDtx7) {
			t.Fatalf("the ring is %d, not a multiple of 32 from 64 to 256", payload.Ring)
		}
	}
	for c := 0; c < three.Table.Columns(); c++ {
		if !bytes.Equal(three.Table.Column(c), four.Table.Column(c)) ||
			!bytes.Equal(three.Table.Column(c), five.Table.Column(c)) ||
			!bytes.Equal(three.Table.Column(c), six.Table.Column(c)) ||
			!bytes.Equal(three.Table.Column(c), seven.Table.Column(c)) {
			t.Fatalf("column %d unpacks to other rows under DTX4 to DTX7", c)
		}
	}
}

// PackPeriod writes the multiple Q of the period into the payload in each
// variant, and uses a ring of at least two periods of Q C rows or more. When
// a set packs a file again, it must use the multiple in its payload. Every
// table must have the same rows after unpacking (tools.md 4.10).
func TestThePeriodMultipleIsInThePayload(t *testing.T) {
	for _, variant := range []ymxr.Variant{ymxr.DTX3, {DTX: dtx.DTX4}, {DTX: dtx.DTX5},
		{DTX: dtx.DTX6}} {
		var first ymxr.File
		for _, multiple := range ymxr.Multiples {
			out, err := ymxr.PackPeriod(built.Unmapped(), built.Sources(), 50, 1, multiple,
				ymxr.Choose, ymxr.PackersOf(variant, false, 0), report.Quiet(), "fade")
			if err != nil {
				t.Fatal(err)
			}
			read, err := ymxr.Read(out.File)
			if err != nil {
				t.Fatal(err)
			}
			payload, err := ymxr.PayloadOf(read.Packed)
			if err != nil {
				t.Fatal(err)
			}
			// in DTX6, a period must also be a divisor of 256: 32, 64 and 128
			period := ymxr.PeriodAt(ymxr.C, 1, multiple)
			if variant.DTX == dtx.DTX6 {
				period = 32 * multiple
			}
			if payload.Multiple != multiple || payload.Ring%period != 0 ||
				payload.Ring < 2*period {
				t.Fatalf("DTX%d -period%d: the multiple %d and the ring %d", variant.DTX,
					multiple, payload.Multiple, payload.Ring)
			}
			if multiple == 1 {
				first = read
			}
			for c := 0; c < first.Table.Columns(); c++ {
				if !bytes.Equal(first.Table.Column(c), read.Table.Column(c)) {
					t.Fatalf("DTX%d -period%d: column %d unpacks to other rows",
						variant.DTX, multiple, c)
				}
			}
			set, err := ymxr.OfFiles([][]byte{out.File}, ymxr.PackersOf(variant, false, 0),
				ymxr.Choose, report.Quiet())
			if err != nil {
				t.Fatal(err)
			}
			again, err := ymxr.PayloadOf(set[0].Table)
			if err != nil {
				t.Fatal(err)
			}
			if again.Multiple != multiple {
				t.Fatalf("DTX%d: a set packs -period%d again at %d", variant.DTX, multiple,
					again.Multiple)
			}
		}
	}
}

// dtx7Tune returns the tune of the kit in DTX7, packed at unit through ring.
func dtx7Tune(t *testing.T, unit, ring int) ymxr.Written {
	t.Helper()
	return dtx7TuneFor(t, unit, ring, false)
}

// dtx7TuneFor does the same, and with pairs for a player that plays only this
// tune.
func dtx7TuneFor(t *testing.T, unit, ring int, pairs bool) ymxr.Written {
	t.Helper()
	out, err := ymxr.Pack(built.Unmapped(), built.Sources(), 50, unit, ring,
		ymxr.PackersOf(ymxr.Variant{DTX: dtx.DTX7, Pairs: pairs}, false, 0), report.Quiet(),
		"fade")
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// DTX7 packs at unit 1, the default, and at 2, and through the multiple of 32
// bytes from 64 to 256 that is closest to -mN (tools.md 4.9). When a set
// packs a file of unit 4 again in DTX7, it uses unit 2.
func TestDtx7HasTwoUnitsAndSevenRings(t *testing.T) {
	dtx7 := ymxr.Variant{DTX: dtx.DTX7}
	if dtx7.Unit() != 1 || ymxr.DTX3.Unit() != 2 {
		t.Fatalf("the default unit is %d in DTX7 and %d in DTX3", dtx7.Unit(),
			ymxr.DTX3.Unit())
	}
	for _, unit := range []int{0, 1, 2, 3, 4, 8} {
		if err := dtx7.CheckUnit(unit); (err == nil) != (unit == 1 || unit == 2) {
			t.Fatalf("unit %d in DTX7: %v", unit, err)
		}
		if err := ymxr.DTX3.CheckUnit(unit); (err == nil) != ymxr.IsUnit(unit) {
			t.Fatalf("unit %d in DTX3: %v", unit, err)
		}
	}
	for ring, want := range map[int]int{1: 64, 79: 64, 80: 96, 200: 192, 256: 256,
		4096: 256} {
		for _, unit := range []int{1, 2} {
			payload, err := ymxr.PayloadOf(dtx7Tune(t, unit, ring).Table)
			if err != nil {
				t.Fatal(err)
			}
			if payload.Ring != want || payload.Unit != unit {
				t.Fatalf("-m%d -k%d packs at unit %d through a ring of %d, not %d", ring,
					unit, payload.Unit, payload.Ring, want)
			}
		}
	}
	columns := built.Unmapped()
	for c, column := range columns.Column {
		columns.Column[c] = append(append([]byte(nil), column...), column[:2]...)
	}
	columns.Repeat = 4
	four, err := ymxr.Pack(columns, built.Sources(), 50, 4, ymxr.Choose, ymxr.Plain(),
		report.Quiet(), "fade")
	if err != nil {
		t.Fatal(err)
	}
	if payload, err := ymxr.PayloadOf(four.Table); err != nil || payload.Unit != 4 {
		t.Fatalf("the table of 8 rows is at unit %d, not 4: %v", payload.Unit, err)
	}
	said := report.Of(false)
	set, err := ymxr.OfFiles([][]byte{four.File}, ymxr.PackersOf(dtx7, false, 0),
		ymxr.Choose, said)
	if err != nil {
		t.Fatal(err)
	}
	if payload, err := ymxr.PayloadOf(set[0].Table); err != nil || payload.Unit != 2 {
		t.Fatalf("a set packs a table of unit 4 at unit %d in DTX7: %v", payload.Unit, err)
	}
}

// A DTX7 table of a tune has refills of 32 bytes and a slot for each live
// column, and the size of a column in the report is that of its stream
// (SPEC.md 3.3.3).
func TestADtx7TableOfATuneHasOneRefillAndASlotForEachColumn(t *testing.T) {
	tune := dtx7Tune(t, 1, ymxr.Choose)
	read, err := ymxr.Read(tune.File)
	if err != nil {
		t.Fatal(err)
	}
	payload, err := ymxr.PayloadOf(tune.Table)
	if err != nil {
		t.Fatal(err)
	}
	header, err := dtx.ReadHeader(tune.Table)
	if err != nil {
		t.Fatal(err)
	}
	of, err := dtx.ReadPayload7(tune.Table, header)
	if err != nil {
		t.Fatal(err)
	}
	streams, live := 0, []int{}
	for c, size := range payload.Bytes {
		if payload.IsLive(c) {
			streams += size
			live = append(live, c)
		}
	}
	if want := len(of.Rows.Bytes()) - slices.Min(of.Rows.Starts); streams != want ||
		len(live) != of.Live() {
		t.Fatalf("%d live columns have streams of %d bytes, and the file has %d in %d slots",
			len(live), streams, want, of.Live())
	}
	for _, one := range []struct {
		refill int
		groups [][]int
		want   string
	}{
		{16, nil, "the table has refills of 16 bytes, and a tune's DTX7 table has refills" +
			" of 32 (SPEC.md 3.3.3)"},
		{32, [][]int{live[:2]}, "the table has columns in groups, and in a tune's DTX7 table" +
			" each live column has a slot (SPEC.md 3.3.3)"},
	} {
		options := dtx.DefaultDtx7()
		options.Refill, options.Groups = one.refill, one.groups
		table, err := dtx.WriteDtx7(read.Table, options)
		if err != nil {
			t.Fatal(err)
		}
		if _, err := ymxr.Read(ymxr.WithTable(tune.File, table)); err == nil ||
			err.Error() != one.want {
			t.Fatalf("a refill of %d and the groups %v read as %v", one.refill, one.groups, err)
		}
	}
}

// With Pairs, the table is the one that DTX packs with that option and with the
// bytes of the shorter reader, and the state block is that of the image for it. Up to a ring of 128 bytes that image
// has two rings in a page, and the state block is smaller (tools.md 4.2). The
// rows of the table are the same.
func TestPairsPacksForAReaderOfOneTune(t *testing.T) {
	for _, ring := range []int{ymxr.Choose, 64, 96, 128, 160, 256} {
		plain, paired := dtx7Tune(t, 1, ring), dtx7TuneFor(t, 1, ring, true)
		one, err := ymxr.Read(plain.File)
		if err != nil {
			t.Fatal(err)
		}
		other, err := ymxr.Read(paired.File)
		if err != nil {
			t.Fatal(err)
		}
		for c := 0; c < one.Table.Columns(); c++ {
			if !bytes.Equal(one.Table.Column(c), other.Table.Column(c)) {
				t.Fatalf("a ring of %d: column %d unpacks to other rows", ring, c)
			}
		}
		options := dtx.DefaultDtx7()
		options.Ring, options.Refill, options.Pairs = ring, ymxr.Refill, true
		if ring == ymxr.Choose {
			options.Ring = 0
		}
		if options.Shorter, err = pack.Shorter(1, ymxr.Refill); err != nil {
			t.Fatal(err)
		}
		want, err := dtx.WriteDtx7(one.Table, options)
		if err != nil {
			t.Fatal(err)
		}
		if !bytes.Equal(paired.Table, want) || !paired.Pairs || plain.Pairs {
			t.Fatalf("a ring of %d: the table is not the one of DTX with Pairs", ring)
		}
		image, err := pack.PairedImage(paired.Table)
		if err != nil {
			t.Fatal(err)
		}
		state, err := ymxr.State(paired.Table, true)
		if err != nil {
			t.Fatal(err)
		}
		if at := ymxr.GetLong(image, pack.FormatAt+pack.StateAt); state != at {
			t.Fatalf("a ring of %d: the state block has %d bytes, and that of the image %d",
				ring, state, at)
		}
		shared, err := ymxr.State(paired.Table, false)
		if err != nil {
			t.Fatal(err)
		}
		payload, err := ymxr.PayloadOf(paired.Table)
		if err != nil {
			t.Fatal(err)
		}
		if ring != ymxr.Choose && payload.Ring != ring || (state < shared) != (payload.Ring <= 128) {
			t.Fatalf("-m%d: a ring of %d has a state block of %d bytes, and %d with one ring"+
				" in a page", ring, payload.Ring, state, shared)
		}
	}
}

// The image for one tune has the shorter reader if its table is without the
// added match, and the full one otherwise. The choice of the packer does not
// make the image and the state block larger.
func TestOneTuneHasTheShorterReader(t *testing.T) {
	table := dtx7TuneFor(t, 1, 96, true).Table
	short, err := pack.Shorter(1, ymxr.Refill)
	if err != nil {
		t.Fatal(err)
	}
	full, err := pack.PairedImage(table)
	if err != nil {
		t.Fatal(err)
	}
	added, err := pack.Added([][]byte{table})
	if err != nil {
		t.Fatal(err)
	}
	one, _, err := ymxr.Alone([][]byte{table})
	if err != nil {
		t.Fatal(err)
	}
	if by := len(full) - len(one); added && by != 0 || !added && (by < short || by > short+8) {
		t.Fatalf("an added match is %v, and the image is %d bytes shorter", added, by)
	}
	options := dtx.DefaultDtx7()
	options.Refill, options.Pairs = ymxr.Refill, true
	read, err := dtx.Read(table)
	if err != nil {
		t.Fatal(err)
	}
	size := func(shorter int) int {
		options.Shorter = shorter
		other, err := dtx.WriteDtx7(read, options)
		if err != nil {
			t.Fatal(err)
		}
		image, _, err := ymxr.Alone([][]byte{other})
		if err != nil {
			t.Fatal(err)
		}
		state, err := ymxr.State(other, true)
		if err != nil {
			t.Fatal(err)
		}
		return len(image) + state
	}
	for _, options.Ring = range []int{0, 64, 96, 128, 256} {
		// 8 bytes: the difference is 8 more with two rings in a page
		if with, without := size(short), size(0); with > without+8 {
			t.Fatalf("a ring of %d: %d bytes, and %d without the choice", options.Ring, with, without)
		}
	}
}

func TestAVariantFlagOtherThanTheFiveIsAnError(t *testing.T) {
	for _, flag := range []string{"-dtx2", "-dtx3x", "-dtx440", "-dtx8", "-dtx7x", "-cap",
		"-capx", "-cap65536", "-cap-1", "-pairsx", "-d", "-dx", "-d0", "-d256", "-d-1",
		"-extra", "-extrax", "-extra-1", "-extra1001"} {
		if _, err := ymxr.VariantOf([]string{"-dtx4", flag}); err == nil {
			t.Fatalf("%s reads as a variant or a limit", flag)
		}
	}
	for _, one := range []struct {
		args []string
		want ymxr.Variant
	}{
		{nil, ymxr.Variant{DTX: dtx.DTX7, Extra: ymxr.Extra}},
		{[]string{"-dtx4", "-cap9", "-dtx3"}, ymxr.DTX3},
		{[]string{"-dtx4"}, ymxr.Variant{DTX: dtx.DTX4}},
		{[]string{"-cap65535", "-dtx4"}, ymxr.Variant{DTX: dtx.DTX4, Cap: 65535}},
		{[]string{"-dtx5"}, ymxr.Variant{DTX: dtx.DTX5}},
		{[]string{"-dtx5", "-cap9"}, ymxr.Variant{DTX: dtx.DTX5, Cap: 9}},
		{[]string{"-dtx5", "-dtx4"}, ymxr.Variant{DTX: dtx.DTX4}},
		{[]string{"-dtx6"}, ymxr.Variant{DTX: dtx.DTX6}},
		{[]string{"-dtx5", "-cap9", "-dtx6"}, ymxr.Variant{DTX: dtx.DTX6}},
		{[]string{"-dtx6", "-cap9", "-dtx5"}, ymxr.Variant{DTX: dtx.DTX5, Cap: 9}},
		{[]string{"-dtx7"}, ymxr.Variant{DTX: dtx.DTX7, Extra: ymxr.Extra}},
		{[]string{"-dtx7", "-cap9"}, ymxr.Variant{DTX: dtx.DTX7, Extra: ymxr.Extra}},
		{[]string{"-pairs", "-dtx7"},
			ymxr.Variant{DTX: dtx.DTX7, Pairs: true, Extra: ymxr.Extra}},
		{[]string{"-dtx7", "-pairs", "-dtx6"}, ymxr.Variant{DTX: dtx.DTX6}},
		{[]string{"-dtx3", "-pairs"}, ymxr.DTX3},
		{[]string{"-dtx5", "-cap9", "-d3"}, ymxr.Variant{DTX: dtx.DTX5, Cap: 9, Depth: 3}},
		{[]string{"-d255", "-dtx6"}, ymxr.Variant{DTX: dtx.DTX6, Depth: 255}},
		{[]string{"-d4", "-dtx7", "-d1"},
			ymxr.Variant{DTX: dtx.DTX7, Depth: 1, Extra: ymxr.Extra}},
		{[]string{"-extra1000", "-dtx7"}, ymxr.Variant{DTX: dtx.DTX7, Extra: 1000}},
		{[]string{"-extra5", "-extra0"}, ymxr.Variant{DTX: dtx.DTX7}},
		{[]string{"-dtx3", "-extra5"}, ymxr.DTX3},
		{[]string{"-dtx4", "-d3"}, ymxr.Variant{DTX: dtx.DTX4}},
		{[]string{"-dtx3", "-d3"}, ymxr.DTX3},
	} {
		if got, err := ymxr.VariantOf(one.args); err != nil || got != one.want {
			t.Fatalf("%v reads as %v, %v, not %v", one.args, got, err, one.want)
		}
	}
}
