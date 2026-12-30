package sndh_test

import (
	"bytes"
	"fmt"
	"os"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// tuneOf returns a tune file of the conformance kit with this rate.
func tuneOf(t *testing.T, name string, rate int) []byte {
	t.Helper()
	file, err := os.ReadFile("../../../doc/conformance/tunes/" + name + ".ymxr")
	if err != nil {
		t.Fatal(err)
	}
	ymxr.PutWord(file, ymxr.FrameRateAt, rate)
	return file
}

// sndhOf returns the SNDH file with these tune files and the clock tag that
// asked selects.
func sndhOf(t *testing.T, asked sndh.Asked, tunes ...[]byte) []byte {
	t.Helper()
	file, err := sndh.Of(tunes, sndh.Options{Title: "Clock", Asked: asked})
	if err != nil {
		t.Fatal(err)
	}
	return file
}

// stubFlags returns the flags of the stub in a program.
func stubFlags(prg []byte) int {
	return ymxr.GetWord(prg, sndh.Header+sndh.StubFlagsAt)
}

// A program has lean ticks without -lean if a tune has a source on a pitch
// target, or if a tune uses a timer and no tune uses two or more (tools.md
// 13.1).
func TestAProgramHasLeanTicksForOneTimerOrAPitchSource(t *testing.T) {
	timer, pitch := "a tune uses one timer at most", "a tune has a source on a pitch target"
	for _, one := range []struct {
		names, lean string
	}{
		{"plays-once", ""},
		{"envelope", timer},
		{"turrican", timer},
		{"synergy", ""},
		{"plays-once envelope turrican", timer},
		{"envelope synergy", ""},
		{"pitch", pitch},
		{"pitch-cut", pitch},
		{"synergy pitch-deferred", pitch},
	} {
		var tunes [][]byte
		for _, name := range strings.Fields(one.names) {
			tunes = append(tunes, tuneOf(t, name, 50))
		}
		if got := sndh.LeanBy(tunes); got != one.lean {
			t.Errorf("%s: lean ticks by %q, not %q", one.names, got, one.lean)
		}
	}
	if sndh.LeanBy([][]byte{make([]byte, 4)}) != "" {
		t.Error("lean ticks for a file that is not a tune file")
	}
}

// With -pal and a file that leaves Timer C to the stub (BINARIES.md 4.3), bit
// 2 of the flags must be set, and every other byte of the program must be the
// same as without it.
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

// If a set claims Timer C, the program uses Timer D for its frames, at 50 Hz
// only if the display is not 50 Hz colour, which has the VBL, and at another
// rate always. If the set claims both timers, the program needs the VBL, or
// is an error.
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

// flagged returns an SNDH file with this rate and these letters in FLAG. Its
// clock tag is !V if they include Timer C and TC otherwise, as the writer
// does it.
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

// A program with the core of -raster must use the same clock as with the
// plain core, at 50 Hz and at another rate, and with and without a claim of
// Timer C.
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

// With -pal and a file whose clock tag is !V and whose set does not use Timer
// C, the flag has priority over the tag, so bit 2 must be set and bit 1
// clear.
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

// -pal is an error if a subtune has another rate than 50 Hz, for a single
// tune and for a set with one or two rates. The VBL is only used as a clock
// of 50 Hz.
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

// placesOf returns where the core of an SNDH file, its subtune table and its
// bound tunes are.
func placesOf(file []byte) (core, table int, tunes []int) {
	core = sndh.CoreAt(file, ymxr.GetWord(file, 2)+2)
	table = core + ymxr.GetLong(file, core+28)
	for i := range ymxr.GetWord(file, table) {
		tunes = append(tunes, core+ymxr.GetLong(file, table+2+4*i))
	}
	return core, table, tunes
}

// An SNDH file with a part past its end is an error for a program and for the
// record: the subtune table, a bound tune, an image or the workspace. An
// offset does not have a sign, except that of an image. The slice of a file
// that is cut off still has the other bytes after its end.
func TestAPartPastTheEndIsAnError(t *testing.T) {
	past := fmt.Errorf("past")
	check := func(name string, file []byte) {
		err := sndh.Inside(past, func() error {
			_, err := sndh.Program(file, 0, sndh.AskedChosen)
			return err
		})
		if err != past {
			t.Errorf("%s: the program has the error %v", name, err)
		}
		_, err = sndh.Layout(file)
		if want := fmt.Sprintf("the record runs past the file's %d bytes",
			len(file)); err == nil || err.Error() != want {
			t.Errorf("%s: the record has the error %v", name, err)
		}
	}
	for _, rates := range [][]int{{50}, {50, 50}, {50, 60}} {
		var set [][]byte
		for _, rate := range rates {
			set = append(set, tuneOf(t, "chambers", rate))
		}
		file := sndhOf(t, sndh.AskedChosen, set...)
		core, table, tunes := placesOf(file)
		tune := tunes[len(tunes)-1]
		image := tune + ymxr.GetLong(file, tune+sndh.ImageAt)
		for _, one := range []struct {
			name      string
			at, value int
		}{
			{"the subtune table", core + 28, 0x00FFFFFE},
			{"the subtune table past 2^31", core + 28, 0xFFFFFFF0},
			{"the subtunes", table, 0xFFFF0000},
			{"a bound tune", table + 4*len(tunes) - 2, 0x00FFFFFE},
			{"a bound tune past 2^31", table + 4*len(tunes) - 2, 0xFFFFFFF4},
			{"an image", tune + sndh.ImageAt, 0x00FFFFFE},
			{"an image before the file", tune + sndh.ImageAt, 0x80000000},
			{"the table in an image", tune + sndh.BoundTableAt, 0x00FFFFFE},
			{"the workspace", core + 32, 0x00FFFFFE},
			{"the state block", tune + sndh.StateAt, 0x00FFFFFE},
		} {
			wrong := slices.Clone(file)
			ymxr.PutLong(wrong, one.at, one.value)
			check(fmt.Sprintf("%d Hz, %s", rates, one.name), wrong)
		}
		for _, end := range []int{table + 3, tune + 20, image + 4, core + ymxr.GetLong(file,
			core+32), len(file) - 1} {
			check(fmt.Sprintf("%d Hz, %d of %d bytes", rates, end, len(file)), file[:end])
		}
		prg, err := sndh.Program(file, 0, sndh.AskedChosen)
		if err != nil {
			t.Fatal(err)
		}
		// The file in a program ends before the data and the relocation table.
		ends := sndh.Header + ymxr.GetLong(prg, 2)
		if _, err := sndh.Layout(prg[:len(prg)-4]); err != nil {
			t.Errorf("%d Hz: a program without its relocation table: %v", rates, err)
		}
		if len(rates) == 1 || rates[0] == rates[1] {
			if _, err := sndh.Layout(prg[:ends-1]); err == nil {
				t.Errorf("%d Hz: the file in a program without its last byte has a record", rates)
			}
		}
		ymxr.PutLong(prg, 2, ymxr.GetLong(prg, 2)-1)
		if _, err := sndh.Layout(prg); err == nil {
			t.Errorf("%d Hz: a file in a program that is a byte too short has a record", rates)
		}
	}
}

// A bound tune at 0 Hz is an error, also in a file with one rate.
func TestABoundTuneAtZeroHertzIsAnError(t *testing.T) {
	for _, set := range [][][]byte{{tuneOf(t, "chambers", 50)},
		{tuneOf(t, "chambers", 50), tuneOf(t, "chambers", 50)},
		{tuneOf(t, "chambers", 50), tuneOf(t, "chambers", 60)}} {
		file := sndhOf(t, sndh.AskedChosen, set...)
		_, _, tunes := placesOf(file)
		for i, tune := range tunes {
			wrong := slices.Clone(file)
			ymxr.PutWord(wrong, tune+ymxr.FrameRateAt, 0)
			_, err := sndh.Program(wrong, 0, sndh.AskedChosen)
			if want := fmt.Sprintf("subtune %d plays at 0 Hz: an SNDH file records a rate of 1 Hz"+
				" or more", i+1); err == nil || err.Error() != want {
				t.Errorf("subtune %d of %d: %v", i+1, len(tunes), err)
			}
		}
	}
}

// The count in the tags is 1 to 99, and the rate of the clock tag 1 to 65,535,
// the highest that fits the word of the stub. The tag with a rate above 2^31
// goes on over the name of the tag FLAG.
func TestTheNumbersInTheTagsHaveLimits(t *testing.T) {
	file := sndhOf(t, sndh.AskedTimerC, tuneOf(t, "chambers", 65535))
	if tags, err := sndh.ReadTags(file); err != nil || tags.Rate != 65535 {
		t.Fatalf("a rate of 65,535 Hz reads as %d, %v", tags.Rate, err)
	}
	const above = "the SNDH file's clock tag has a rate above 65535 Hz"
	for _, one := range []struct{ tag, wrong, said string }{
		{"##01", "##00", "the SNDH file's tags have no '##' subtune count"},
		{"TC65535", "TC00000", "the SNDH file's tags have no TC or !V rate"},
		{"TC65535", "TC65536", above},
		{"TC65535\x00FLAG", "TC6553599999", above},
	} {
		wrong := bytes.Replace(file, []byte(one.tag), []byte(one.wrong), 1)
		if bytes.Equal(wrong, file) {
			t.Fatalf("the file does not have the tag %q", one.tag)
		}
		if _, err := sndh.ReadTags(wrong); err == nil || err.Error() != one.said {
			t.Errorf("%s: %v", one.wrong, err)
		}
	}
}

// For each rate from 1 to 400, the number of ticks per second must be a
// multiple of the rate and at most 400. The frame must be the one closest to
// that of the rate that the MFP can count in this way, and be within 0.41% of
// it. At 88 Hz it is 27,904 MFP cycles instead of 27,927.27.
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

// A program with a buffered core fills a ring 4 frames ahead, also without
// -fill. The stub must have five slots of the largest S of the subtunes
// (#473, decision 29), the BSS two bytes more after the zeros, and the data after
// the SNDH file a word with G for each subtune.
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
	core := sndh.SndhAt(plain, file) + ymxr.GetLong(plain, sndh.Header+sndh.StubCoreAt)
	zeros := ymxr.GetLong(plain, sndh.Header+sndh.StubZerosAt)
	slot := sndh.LargestSlot(plain, core, 2)
	if slot != sndh.SlotEnd {
		t.Fatalf("S of a tune without an effect at G 0 is %d bytes", slot)
	}
	if got := ymxr.GetLong(prg, sndh.Header+sndh.StubRingAt); got != 5*slot {
		t.Fatalf("the ring is %d bytes, and five slots of %d", got, slot)
	}
	if got := ymxr.GetLong(prg, sndh.PrgBssAt); got != zeros+5*slot+2 {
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
