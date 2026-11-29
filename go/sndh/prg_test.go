package sndh_test

import (
	"bytes"
	"os"
	"testing"

	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// tuneOf is a tune file of the conformance kit, at the rate named.
func tuneOf(t *testing.T, name string, rate int) []byte {
	t.Helper()
	file, err := os.ReadFile("../../doc/conformance/tunes/" + name + ".ymxr")
	if err != nil {
		t.Fatal(err)
	}
	ymxr.PutWord(file, ymxr.FrameRateAt, rate)
	return file
}

// sndhOf is the SNDH file around the tune files, the clock tag the one
// asked for.
func sndhOf(t *testing.T, asked sndh.Asked, tunes ...[]byte) []byte {
	t.Helper()
	file, err := sndh.Of(tunes, sndh.Options{Title: "Clock", Asked: asked})
	if err != nil {
		t.Fatal(err)
	}
	return file
}

// stubFlags is the stub's flags word in a program.
func stubFlags(prg []byte) int {
	return ymxr.GetWord(prg, sndh.Header+sndh.StubFlagsAt)
}

// -pal on a file that leaves the stub Timer C (BINARIES.md 4.3): bit 2 of
// the flags word set, and every other byte of the program as without it.
func TestTheClockLeftToTheDisplaySetsBitTwo(t *testing.T) {
	file := sndhOf(t, sndh.AskedChosen, tuneOf(t, "chambers", 50))
	plain, err := sndh.Program(file, 0, sndh.AskedChosen)
	if err != nil {
		t.Fatal(err)
	}
	pal, err := sndh.ProgramPAL(file, 0, sndh.AskedChosen, true)
	if err != nil {
		t.Fatal(err)
	}
	if stubFlags(plain) != 0 || stubFlags(pal) != sndh.FlagPAL {
		t.Fatalf("the flags read %d without -pal and %d with it", stubFlags(plain),
			stubFlags(pal))
	}
	ymxr.PutWord(pal, sndh.Header+sndh.StubFlagsAt, 0)
	if !bytes.Equal(plain, pal) {
		t.Fatal("-pal changes a byte other than the flags word")
	}
}

// -pal on a file whose set plays from the VBL leaves bit 1 the clock and
// the program as without it: a set that claims Timer C, and a clock tag of
// !V.
func TestTheClockLeftToTheDisplayKeepsTheVblAFileNames(t *testing.T) {
	claimed := sndhOf(t, sndh.AskedChosen, tuneOf(t, "four-timers", 50))
	tagged := sndhOf(t, sndh.AskedVBL, tuneOf(t, "chambers", 50))
	for _, file := range [][]byte{claimed, tagged} {
		plain, err := sndh.Program(file, 0, sndh.AskedChosen)
		if err != nil {
			t.Fatal(err)
		}
		pal, err := sndh.ProgramPAL(file, 0, sndh.AskedChosen, true)
		if err != nil {
			t.Fatal(err)
		}
		if stubFlags(pal) != sndh.FlagVBL || !bytes.Equal(plain, pal) {
			t.Fatalf("-pal writes the flags %d and a program other than without it",
				stubFlags(pal))
		}
	}
}

// -pal on a set with a subtune at another rate than 50 Hz, a single tune
// or a set of one rate or of two: the stub's VBL is a 50 Hz clock.
func TestTheClockLeftToTheDisplayRequiresFiftyHertz(t *testing.T) {
	fifty, sixty := tuneOf(t, "chambers", 50), tuneOf(t, "chambers", 60)
	for _, set := range [][][]byte{{sixty}, {sixty, sixty}, {fifty, sixty}} {
		file := sndhOf(t, sndh.AskedChosen, set...)
		_, err := sndh.ProgramPAL(file, 0, sndh.AskedChosen, true)
		if err == nil || err.Error() != "-pal requires every subtune to play at 50 Hz" {
			t.Fatalf("a set of %d with a subtune at 60 Hz reads %v", len(set), err)
		}
		if _, err := sndh.Program(file, 0, sndh.AskedChosen); err != nil {
			t.Fatal(err)
		}
	}
}
