package sndh_test

import (
	"bytes"
	"os"
	"strings"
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

// The frame timer of a set that claims Timer C is Timer D, at 50 Hz beside
// the VBL of a colour display and at another rate alone; and a set that
// claims the two plays from the VBL alone, or is an error.
func TestTheFrameTimerIsOneTheSetLeavesFree(t *testing.T) {
	for _, one := range []struct {
		flag string
		rate int
		want int
	}{
		{"y", 50, 0}, {"abdy", 50, 0}, {"y", 60, 0}, {"abdy", 60, 0},
		{"cy", 50, sndh.FlagPAL | sndh.FlagTimerD}, {"cy", 60, sndh.FlagTimerD},
		{"abcy", 50, sndh.FlagPAL | sndh.FlagTimerD}, {"abcy", 60, sndh.FlagTimerD},
		{"cdy", 50, sndh.FlagVBL}, {"abcdy", 50, sndh.FlagVBL},
	} {
		prg, err := sndh.Program(flagged(t, one.flag, one.rate), 0, sndh.AskedChosen)
		if err != nil {
			t.Fatal(err)
		}
		if got := stubFlags(prg); got != one.want {
			t.Fatalf("%s at %d Hz: the flags read %d, and not %d", one.flag, one.rate, got,
				one.want)
		}
	}
	for _, asked := range []sndh.Asked{sndh.AskedChosen, sndh.AskedVBL} {
		if _, err := sndh.Program(flagged(t, "cdy", 60), 0, asked); err == nil {
			t.Fatal("Timers C and D claimed at 60 Hz make a program")
		}
	}
}

// flagged is an SNDH file at a rate with the FLAG letters named, its clock
// tag !V where they claim Timer C and TC otherwise, as the writer sets it.
func flagged(t *testing.T, letters string, rate int) []byte {
	t.Helper()
	file := sndhOf(t, sndh.AskedChosen, tuneOf(t, "four-timers", rate))
	at := bytes.Index(file, []byte("~abcdy"))
	if at < 0 {
		t.Fatal("no FLAG of four timers")
	}
	for i := range 6 {
		file[at+1+i] = 0
	}
	copy(file[at+1:], letters)
	if !strings.Contains(letters, "c") {
		copy(file[bytes.Index(file, []byte("!V")):], "TC")
	}
	return file
}

// The program of a -raster core plays from the clock of the plain core's
// program, at 50 Hz and at another rate, with Timer C claimed and with it
// free.
func TestTheRasterCorePlaysFromThePlainCoresClock(t *testing.T) {
	flagsOf := func(monitor bool, rate int, letters string) int {
		file, err := sndh.Of([][]byte{tuneOf(t, "four-timers", rate)},
			sndh.Options{Title: "Clock", Monitor: monitor})
		if err != nil {
			t.Fatal(err)
		}
		at := bytes.Index(file, []byte("~abcdy"))
		for i := range 6 {
			file[at+1+i] = 0
		}
		copy(file[at+1:], letters)
		if !strings.Contains(letters, "c") {
			copy(file[bytes.Index(file, []byte("!V")):], "TC")
		}
		prg, err := sndh.Program(file, 0, sndh.AskedChosen)
		if err != nil {
			t.Fatal(err)
		}
		return stubFlags(prg)
	}
	for _, rate := range []int{50, 60} {
		for _, letters := range []string{"cy", "y"} {
			plain, raster := flagsOf(false, rate, letters), flagsOf(true, rate, letters)
			if plain != raster {
				t.Fatalf("%d Hz, %s: the plain core's flags read %d, and the -raster core's %d",
					rate, letters, plain, raster)
			}
		}
	}
	if got := flagsOf(true, 60, "cy"); got != sndh.FlagTimerD {
		t.Fatalf("60 Hz, Timer C claimed: the flags read %d, and not %d", got, sndh.FlagTimerD)
	}
}

// -pal on a file whose clock tag is !V and whose set leaves Timer C free:
// the caller's clock is over the tag's, so bit 2 is set and bit 1 clear.
func TestTheClockLeftToTheDisplayIsOverTheClockTag(t *testing.T) {
	file := sndhOf(t, sndh.AskedVBL, tuneOf(t, "chambers", 50))
	for pal, want := range map[bool]int{false: sndh.FlagVBL, true: sndh.FlagPAL} {
		prg, err := sndh.ProgramPAL(file, 0, sndh.AskedChosen, pal)
		if err != nil {
			t.Fatal(err)
		}
		if got := stubFlags(prg); got != want {
			t.Fatalf("-pal %v: the flags read %d, and not %d", pal, got, want)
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

// The frame timer of each rate of 1 to 400: the ticks are a multiple of
// the rate, and the frame is the nearest to the rate's that the MFP counts
// at 400 ticks a second or fewer, within 0.41% of it. At 88 Hz it is 27,904
// MFP cycles, against 27,927.27.
func TestTheFrameTimerTicksEvenlyAtEachRate(t *testing.T) {
	for rate, want := range map[int]sndh.Timer{
		50:  {Prescaler: 5, Count: 256, Ticks: 150},
		56:  {Prescaler: 5, Count: 98, Ticks: 392},
		60:  {Prescaler: 5, Count: 160, Ticks: 240},
		88:  {Prescaler: 5, Count: 218, Ticks: 176},
		200: {Prescaler: 5, Count: 192, Ticks: 200},
		600: {Prescaler: 3, Count: 256, Ticks: 600},
	} {
		if got := sndh.TimerFor(rate); got != want {
			t.Fatalf("at %d Hz the timer is %+v, and not %+v", rate, got, want)
		}
	}
	if got := sndh.FrameLength(sndh.TimerFor(88), 88); got != 27904 {
		t.Fatalf("at 88 Hz a frame is %d MFP cycles", got)
	}
	for rate := 1; rate <= 400; rate++ {
		timer := sndh.TimerFor(rate)
		if timer.Ticks%rate != 0 || timer.Ticks > 400 || timer.Count < 1 || timer.Count > 256 {
			t.Fatalf("at %d Hz the timer is %+v", rate, timer)
		}
		length := sndh.FrameLength(timer, rate)
		if off := length*rate - sndh.MfpClock; max(off, -off)*10000 > 41*sndh.MfpClock {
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
