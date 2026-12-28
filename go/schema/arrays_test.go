package schema_test

import (
	"bytes"
	"fmt"
	"testing"

	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// arrayTune returns a tune that starts another source in each row, on a tone,
// the envelope with its shape, and the noise with a volume in turn. It also
// returns the columns of each source in the order in which a tick writes them,
// with the marker in the last one (SPEC.md 9.1.1).
func arrayTune(t *testing.T, count int) (Tune, [][][]byte) {
	t.Helper()
	var rows []Row
	var want [][][]byte
	for f := 0; f < count; f++ {
		var target ymxs.Target
		var source Source
		columns := make([][]byte, 2)
		name := fmt.Sprintf("source %d", f)
		switch f % 3 {
		case 0, 2:
			// a tone writes its first value first, and a noise its second
			target = ymxs.SetTone{Voice: ymxs.VoiceA}
			first, second := 0, 1
			if f%3 == 2 {
				target = ymxs.SetNoise{Voice: ymxs.VoiceA}
				first, second = 1, 0
			}
			var table []Two
			for r := 0; r < 8; r++ {
				row := []int{(f + r) & 31, f / 32}
				table = append(table, Two{First: row[0], Second: row[1]})
				columns[0] = append(columns[0], byte(row[first]))
				columns[1] = append(columns[1], byte(row[second]))
			}
			source = Pair{Name: name, Table: ymxs.Repeating(table, 0)}
		case 1:
			target = ymxs.SetBuzzer{}
			columns = append(columns, nil)
			var table []Three
			for r := 0; r < 4; r++ {
				table = append(table, Three{First: f & 255, Second: f >> 8, Third: 8 + 2*r})
				columns[0] = append(columns[0], byte(f))
				columns[1] = append(columns[1], byte(f>>8))
				columns[2] = append(columns[2], byte(8+2*r))
			}
			source = Triple{Name: name, Table: ymxs.Repeating(table, 0)}
		}
		last := columns[len(columns)-1]
		last[len(last)-1] |= ymxr.Mark
		want = append(want, columns)
		rows = append(rows, on(ymxs.TimerA, started(t, target, source, false, Mapping{})))
	}
	return tune(rows, 0), want
}

// members compares the source that each row starts with the ones in want.
func members(t *testing.T, one schema.Made, want [][][]byte) ymxr.File {
	t.Helper()
	read, err := ymxr.Read(file(t, one))
	if err != nil {
		t.Fatal(err)
	}
	if read.Version != ymxr.VersionArray {
		t.Fatalf("the version is %d", read.Version)
	}
	for f, columns := range want {
		number := int(read.Table.Column(15)[f] & 0x7F)
		member := int(read.Table.Column(ymxr.MemberColumnOf(read.Effects, 0))[f])
		array := read.Arrays[number-1]
		if array == nil || member >= len(array.First) {
			t.Fatalf("row %d starts member %d of source %d, which has no such member", f,
				member, number)
		}
		got := array.Member(member)
		if len(got) != len(columns) {
			t.Fatalf("row %d starts a member of %d columns", f, len(got))
		}
		for c := range columns {
			if !bytes.Equal(got[c], columns[c]) {
				t.Fatalf("row %d, column %d: %v in place of %v", f, c, got[c], columns[c])
			}
		}
	}
	return read
}

// A tune with more sources than the source column has numbers must have them
// as members of arrays, each with the rows of its source.
func TestMoreThan127SourcesAreMembersOfArrays(t *testing.T) {
	tune, want := arrayTune(t, 300)
	read := members(t, made(t, tune), want)
	// 256 members at most, so the 200 sources of two columns and 8 rows and
	// the 100 of three columns are two arrays
	if len(read.Arrays) != 2 {
		t.Fatalf("the source index has %d entries", len(read.Arrays))
	}
	// f >> 8 is 0 or 1, and the shapes are always the same
	for _, array := range read.Arrays {
		if array.Columns() == 3 && len(array.Pool.Blocks) != 2 {
			t.Fatalf("the pool has %d blocks", len(array.Pool.Blocks))
		}
	}
}

// A tune with at most 127 sources only has arrays if the caller requests them.
func TestATuneOf127SourcesHasArraysOnRequest(t *testing.T) {
	tune, want := arrayTune(t, 127)
	if one := made(t, tune); ymxr.HasArrays(one.Columns.Effects) {
		t.Fatal("a tune of 127 sources has arrays")
	}
	frames := make([]int, 127)
	for f := range frames {
		frames[f] = f
	}
	one, err := schema.Arrayed(Read(tune), frames, true)
	if err != nil {
		t.Fatal(err)
	}
	members(t, one, want)
}

// A reader reports an array whose block number is above its pool.
func TestABlockAboveThePoolIsReported(t *testing.T) {
	tune, _ := arrayTune(t, 300)
	bad := file(t, made(t, tune))
	at := bytes.Index(bad, ymxr.ArrayMagic)
	ymxr.PutWord(bad, at+12, 0xFFFF)
	if _, err := ymxr.Read(bad); err == nil {
		t.Fatal("the reader accepts block 65,535")
	}
}
