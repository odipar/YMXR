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

// The timer of a buffered core (#473, decision 16): the timer of TimerFor
// where its ticks are a multiple of the rate, and otherwise the count
// nearest the rate's frame, within 0.5% of it at each rate of 1 to 400. At
// 88 Hz the frame is 28,000 MFP cycles, against 27,927.27.
func TestTheTimerOfABufferedCoreIsTheWholeFrameNearest(t *testing.T) {
	for _, rate := range []int{50, 60, 100, 200} {
		if got, want := sndh.NearestTimer(rate), sndh.TimerFor(rate); got != want {
			t.Fatalf("at %d Hz the timer is %+v, and TimerFor's %+v", rate, got, want)
		}
		if got := sndh.FrameLength(sndh.NearestTimer(rate), rate); got*rate != sndh.MfpClock {
			t.Fatalf("at %d Hz a frame is %d MFP cycles", rate, got)
		}
	}
	timer := sndh.NearestTimer(88)
	if timer != (sndh.Timer{Prescaler: 7, Count: 140, Ticks: 88}) {
		t.Fatalf("at 88 Hz the timer is %+v", timer)
	}
	if got := sndh.FrameLength(timer, 88); got != 28000 {
		t.Fatalf("at 88 Hz a frame is %d MFP cycles", got)
	}
	for rate := 1; rate <= 400; rate++ {
		timer := sndh.NearestTimer(rate)
		if timer.Ticks%rate != 0 || timer.Count < 1 || timer.Count > 256 {
			t.Fatalf("at %d Hz the timer is %+v", rate, timer)
		}
		length := sndh.FrameLength(timer, rate)
		if off := length*rate - sndh.MfpClock; off*off > sndh.MfpClock*sndh.MfpClock/40000 {
			t.Fatalf("at %d Hz a frame is %d MFP cycles", rate, length)
		}
	}
}

// A program on a buffered core fills a ring 4 frames ahead without -fill:
// five slots of the largest S of the subtunes in the stub (#473, decision
// 29), two bytes more in the BSS, and the data a word a subtune, G, after
// the SNDH file.
func TestAProgramOnABufferedCoreFillsARing(t *testing.T) {
	file, err := sndh.Of([][]byte{tuneOf(t, "chambers", 50), tuneOf(t, "chambers", 50)},
		sndh.Options{Title: "Ring", Buffered: true, Link: true})
	if err != nil {
		t.Fatal(err)
	}
	plain, err := sndh.Program(file, 0, sndh.AskedChosen)
	if err != nil {
		t.Fatal(err)
	}
	prg, err := sndh.Filled(plain, file, 0)
	if err != nil {
		t.Fatal(err)
	}
	core := len(plain) - 4 - len(file) + ymxr.GetLong(plain, sndh.Header+sndh.StubCoreAt)
	slot := sndh.LargestSlot(plain, core, 2)
	if slot != sndh.SlotEnd {
		t.Fatalf("S of a tune without an effect at G 0 is %d bytes", slot)
	}
	if got := ymxr.GetLong(prg, sndh.Header+sndh.StubRingAt); got != 5*slot {
		t.Fatalf("the ring is %d bytes, and five slots of %d", got, slot)
	}
	if got := ymxr.GetLong(prg, sndh.PrgBssAt); got != 5*slot+2 {
		t.Fatalf("the BSS is %d bytes", got)
	}
	if got := ymxr.GetLong(prg, sndh.PrgDataAt); got != 4 {
		t.Fatalf("the data is %d bytes, and two subtunes", got)
	}
	if stubFlags(prg)&sndh.FlagFill == 0 {
		t.Fatal("flag bit 3 clear")
	}
	if got := ymxr.GetLong(prg, sndh.Header+sndh.StubLengthAt); got != sndh.MfpClock/50 {
		t.Fatalf("the frame is %d MFP cycles at 50 Hz", got)
	}
	for i := 0; i < 2; i++ {
		if got, want := ymxr.GetWord(prg, len(prg)-8+2*i), sndh.G(plain, core, i); got != want {
			t.Fatalf("G of subtune %d is %d, and %d", i+1, got, want)
		}
	}
	again, err := sndh.Filled(plain, file, -sndh.FillFrames)
	if err != nil || !bytes.Equal(prg, again) {
		t.Fatalf("-fill4f is another program: %v", err)
	}
	if _, err := sndh.Filled(plain, file, 2*slot-1); err == nil {
		t.Fatal("a ring under two slots is not an error")
	}
}
