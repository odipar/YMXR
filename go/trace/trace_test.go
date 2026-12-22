package trace_test

import (
	"bytes"
	"errors"
	"os"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ymxr"
)

func record(t *testing.T, columns ymxr.Columns) []string {
	t.Helper()
	file, err := built.File(columns, "")
	if err != nil {
		t.Fatal(err)
	}
	rows := trace.Record(file, -1)
	if len(rows) == 0 {
		t.Fatal("no record")
	}
	return strings.Split(strings.TrimSuffix(string(rows), "\n"), "\n")
}

// blocks keeps what is written to it, and the largest number of bytes in one
// write. After last writes it returns an error.
type blocks struct {
	bytes.Buffer
	writes, largest, last int
}

var errFull = errors.New("full")

func (b *blocks) Write(rows []byte) (int, error) {
	if b.writes++; b.writes > b.last {
		return 0, errFull
	}
	b.largest = max(b.largest, len(rows))
	return b.Buffer.Write(rows)
}

// A record is written in blocks while it is made, and a write that fails is
// the last one.
func TestARecordIsWrittenInBlocks(t *testing.T) {
	file, err := os.ReadFile("../../doc/conformance/tunes/circus.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	const calls = 5000
	all := blocks{last: 1000}
	if err := trace.Trace(&all, tune, calls); err != nil {
		t.Fatal(err)
	}
	if !bytes.Equal(all.Bytes(), trace.Record(file, calls)) {
		t.Error("the blocks are not the record")
	}
	if all.writes < 3 || all.largest > 64<<10 {
		t.Errorf("%d bytes are %d writes, the largest of %d bytes", all.Len(), all.writes,
			all.largest)
	}
	one := blocks{last: 1}
	if err := trace.Trace(&one, tune, calls); err != errFull || one.writes != 2 {
		t.Errorf("a failed write returns %v after %d writes", err, one.writes)
	}
}

// effect returns the entry of effect 0 in a record of the rows of
// built.Mapped.
func effect(source, selects int, reset bool, mapping string) string {
	b := "false"
	if reset {
		b = "true"
	}
	return `{"result":0,"w":{},"e":{"0":{"target":8,"source":` + string(rune('0'+source)) +
		`,"select":` + string(rune('0'+selects)) + `,"count":100,"timer":` + b +
		`,"place":` + b + `,"deferred":false` + mapping + `}}}`
}

func TestAVersion10RecordHasTheTransformationsAndTheMappings(t *testing.T) {
	lines := record(t, built.Mapped())
	want := []string{
		`{"rate":50,"effects":33,"sources":[{"rows":[12,128],"repeat":0}],` +
			`"transformations":[[15,14,13,12,11,10,9,8,7,6,5,4,3,2,1,0],[0,0,1]]}`,
		effect(1, 1, true, `,"mapping":1`),
		// a remap leaves the source as it is and selects mapping 2
		effect(1, 1, false, `,"mapping":2`),
		// a start with an unset mapping column uses the kept mapping
		effect(1, 1, false, `,"mapping":2`),
		// a stop does not use its mapping column, and leaves the kept mapping
		// as it is
		effect(0, 1, false, `,"mapping":2`),
		// a remap on the stopped timer
		effect(0, 1, false, `,"mapping":0`),
		`{"result":0,"w":{},"e":{}}`,
		`{"result":-1}`,
	}
	if len(lines) != len(want) {
		t.Fatalf("the record is %d lines, not %d:\n%s", len(lines), len(want),
			strings.Join(lines, "\n"))
	}
	for i := range want {
		if lines[i] != want[i] {
			t.Errorf("line %d is\n%s\nnot\n%s", i, lines[i], want[i])
		}
	}
}

func TestAVersion9RecordIsAsBefore(t *testing.T) {
	lines := record(t, built.Unmapped())
	want := []string{
		`{"rate":50,"effects":1,"sources":[{"rows":[12,128],"repeat":0}]}`,
		effect(1, 1, true, ""),
		`{"result":0,"w":{},"e":{}}`,
		effect(1, 1, false, ""),
		effect(0, 1, false, ""),
		`{"result":0,"w":{},"e":{}}`,
		`{"result":0,"w":{},"e":{}}`,
		`{"result":-1}`,
	}
	if strings.Join(lines, "\n") != strings.Join(want, "\n") {
		t.Fatalf("the record is\n%s\nnot\n%s", strings.Join(lines, "\n"),
			strings.Join(want, "\n"))
	}
}
