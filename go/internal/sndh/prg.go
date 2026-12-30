package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"strings"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// A TOS program made from an SNDH file (doc/BINARIES.md 4). It has the PRG
// header, the stub with its descriptor filled in, the SNDH file without the
// zero bytes at its end, the data, and an empty relocation table, which is one
// long of 0. The BSS has these zero bytes.
//
// This is the descriptor of the stub, with offsets from the first byte of the
// stub. The fields from 10 on are written here:
//
//	offset  bytes  what it is
//	0       4      bra.w to the program
//	4       4      YMXT
//	8       2      the version of the descriptor, 8
//	10      2      the number of subtunes, from the '##' tag
//	12      2      flags, below
//	14      2      the rate in rows a second
//	16      4      the number of rows to play, or 0 to play until a key is
//	               pressed
//	20      4      the offset of the core in the SNDH file
//	24      2      the prescaler of the frame timer, 1 to 7
//	26      2      the count of the frame timer, 1 to 255, or 0 for 256
//	28      2      the ticks a second of the frame timer
//	30      4      with flag bit 3: the size of the ring
//	34      4      with flag bit 3: the length of a frame of the frame
//	               timer, in MFP cycles
//	38      4      the zero bytes of the SNDH file that the BSS has
//
// After the SNDH file come the data of the program, in this order: with flag
// bit 7 the clock of each subtune (BINARIES.md 4.15), with flag bit 3 a word
// for each subtune, its G (BINARIES.md 4.11), and with flag bit 6 the details
// of each subtune (details.go).

var stubMagic = []byte{'Y', 'M', 'X', 'T'}

const (
	stubMagicAt     = 4
	stubVersion     = 8
	stubVersionAt   = 8
	stubSubtunesAt  = 10
	StubFlagsAt     = 12
	stubRateAt      = 14
	stubRowsAt      = 16
	stubCoreAt      = 20
	stubPrescalerAt = 24
	stubCountAt     = 26
	stubTicksAt     = 28
	StubRingAt      = 30
	StubLengthAt    = 34
	StubZerosAt     = 38
	stubLength      = 42
)

// Timer is a setting of the frame timer for a rate (BINARIES.md 4.10): the
// prescaler, 1 to 7, the count, 1 to 256, and the ticks a second, which is a
// multiple of the rate. The program adds the rate at each of these ticks, and
// a row is due when the sum reaches this number.
type Timer struct {
	Prescaler int
	Count     int
	Ticks     int
}

// MfpClock is the clock of the MFP, and divisors has the division of that
// clock for each prescaler (SPEC.md 1.9.2).
const MfpClock = 2457600

var divisors = [8]int{0, 4, 10, 16, 50, 64, 100, 200}

// mostTicks is the highest number of ticks a second for the frame timer,
// twice that of the clock of the operating system.
const mostTicks = 400

// OSClock is the clock of the operating system, 2,457,600 / 64 / 192. It is
// used for an SNDH file with mixed rates if the MFP cannot make a common
// multiple of these.
var OSClock = Timer{Prescaler: 5, Count: 192, Ticks: 200}

// TimerFor returns the setting for a rate that is nearest to it. It tries the
// multiples of the rate up to mostTicks, or only the rate itself if that is
// higher. Of two settings that are equally near it uses the lower multiple,
// then the lower prescaler, and then the lower count.
//
// At 50 Hz the result is 150 ticks a second with a row at every third tick,
// and at 60 Hz it is 240 with a row at every fourth. The MFP cannot make a
// multiple of 88 Hz. There a row is two ticks of 64 times 218 cycles, which
// is 88.07 rows a second.
func TimerFor(rate int) Timer {
	best, off := OSClock, -1
	for k := 1; k == 1 || k*rate <= mostTicks; k++ {
		for nibble := 1; nibble <= 7; nibble++ {
			per := k * divisors[nibble] * rate
			for count := MfpClock / per; count <= MfpClock/per+1; count++ {
				apart := count*per - MfpClock
				if apart < 0 {
					apart = -apart
				}
				if count >= 1 && count <= 256 && (off < 0 || apart < off) {
					best = Timer{Prescaler: nibble, Count: count, Ticks: k * rate}
					off = apart
				}
			}
		}
	}
	return best
}

// exact reports whether the MFP can make this number of ticks exactly.
func exact(timer Timer) bool {
	return divisors[timer.Prescaler]*timer.Count*timer.Ticks == MfpClock
}

// FrameLength returns the length of a frame in MFP cycles, for this timer and
// rate.
func FrameLength(timer Timer, rate int) int {
	return divisors[timer.Prescaler] * timer.Count * (timer.Ticks / rate)
}

// FlagVBL is flag bit 1: play only from the VBL. The tunes have 50 Hz. On a
// display other than colour at 50 Hz, the program prints which display it
// needs, and ends. The bit is set if the caller selects the VBL, if the clock
// tag is that of the VBL and Timer C is free, and if the set uses both Timers
// C and D.
const FlagVBL = 2

// FlagPAL is flag bit 2: play from the VBL on a colour display at 50 Hz, and
// from the frame timer on any other. The tunes have 50 Hz, and the program
// looks at the display when it starts a subtune. The bit is set with -pal, or
// if the set uses Timer C, but not together with bit 1.
const FlagPAL = 4

// FlagTimerD is flag bit 4: the frame timer is Timer D and not Timer C,
// because the set uses Timer C. Timer D has the lowest priority of all timers
// of the MFP, so a row never interrupts a tick of an effect. A row on Timer A
// or B could interrupt one of Timer C, and play clears the in-service bit of
// that timer (BINARIES.md 4.3). With FlagClocks, each subtune has its bit.
const FlagTimerD = 16

// FlagClocks is flag bit 7: the subtunes have different rates, and the data of
// the program begin with the clock of each of them, ClockBytes for one
// (BINARIES.md 4.15).
const FlagClocks = 128

// ClockBytes is the size of the clock of a subtune in the data of a program:
// words for the rate, for bit 4 of the flags, for the prescaler, the count and
// the ticks, and a long for the length of a frame.
const ClockBytes = 14

// SubtuneClock is the clock from which a program plays a subtune: its rate,
// whether the frame timer is Timer D, and the setting of that timer.
type SubtuneClock struct {
	Rate   int
	TimerD bool
	Timer  Timer
}

// Letter returns the letter of the frame timer.
func (clock SubtuneClock) Letter() string {
	if clock.TimerD {
		return TimerOf(FlagTimerD)
	}
	return TimerOf(0)
}

// subtuneClocks returns the clock of each subtune of the core at core. That is
// the clock of a program with this subtune alone and -tc: the timer setting
// for its rate, on Timer C, or on Timer D if an effect of the subtune uses
// Timer C. It is an error if its effects use both.
func subtuneClocks(sndh []byte, core, subtunes int) ([]SubtuneClock, error) {
	table := core + ymxr.GetLong(sndh, core+coreTableAt)
	clocks := make([]SubtuneClock, subtunes)
	for i := range clocks {
		tune := core + ymxr.GetLong(sndh, table+2+4*i)
		rate := ymxr.GetWord(sndh, tune+ymxr.FrameRateAt)
		if rate == 0 {
			return nil, errNoRate(i)
		}
		flag := Flag(Claims(int(sndh[tune+ymxr.EffectsAt] & 0x0F)))
		if !Free(flag) {
			return nil, fmt.Errorf("subtune %d claims Timers C and D, and a set with different"+
				" rates plays each subtune from one of these", i+1)
		}
		clocks[i] = SubtuneClock{Rate: rate, TimerD: strings.ContainsRune(flag, 'c'),
			Timer: TimerFor(rate)}
	}
	return clocks, nil
}

// putClock writes a clock as the data of a program have it (ClockBytes).
func putClock(out []byte, at int, clock SubtuneClock) {
	flags := 0
	if clock.TimerD {
		flags = FlagTimerD
	}
	ymxr.PutWord(out, at, clock.Rate)
	ymxr.PutWord(out, at+2, flags)
	ymxr.PutWord(out, at+4, clock.Timer.Prescaler)
	ymxr.PutWord(out, at+6, clock.Timer.Count&0xFF)
	ymxr.PutWord(out, at+8, clock.Timer.Ticks)
	ymxr.PutLong(out, at+10, FrameLength(clock.Timer, clock.Rate))
}

// ClocksOf returns the clock of each subtune from the data of a program, or nil
// if the program does not have FlagClocks.
func ClocksOf(prg []byte) []SubtuneClock {
	if ymxr.GetWord(prg, Header+StubFlagsAt)&FlagClocks == 0 {
		return nil
	}
	clocks := make([]SubtuneClock, ymxr.GetWord(prg, Header+stubSubtunesAt))
	for i := range clocks {
		at := Header + ymxr.GetLong(prg, 2) + ClockBytes*i
		clocks[i] = SubtuneClock{Rate: ymxr.GetWord(prg, at),
			TimerD: ymxr.GetWord(prg, at+2)&FlagTimerD != 0,
			Timer: Timer{Prescaler: ymxr.GetWord(prg, at+4),
				Count: (ymxr.GetWord(prg, at+6)+255)&255 + 1, Ticks: ymxr.GetWord(prg, at+8)}}
	}
	return clocks
}

// GsAt returns the offset in a program of the G of its first subtune, for a
// program with FlagFill: the first word of the data, or with FlagClocks the
// first one after the clocks.
func GsAt(prg []byte) int {
	at := Header + ymxr.GetLong(prg, 2)
	if ymxr.GetWord(prg, Header+StubFlagsAt)&FlagClocks != 0 {
		at += ClockBytes * ymxr.GetWord(prg, Header+stubSubtunesAt)
	}
	return at
}

// TimerOf returns the letter of the frame timer for these flags.
func TimerOf(flags int) string {
	if flags&FlagTimerD != 0 {
		return "D"
	}
	return "C"
}

// Free reports whether the set leaves Timer C or Timer D free for the rows.
// flag has the letters of the FLAG tag.
func Free(flag string) bool {
	return !strings.Contains(flag, "c") || !strings.Contains(flag, "d")
}

// FlagFill is flag bit 3, for a buffered core: while the program waits for a
// key, it calls advance to fill the ring (BINARIES.md 2.12, 4.11). StubRingAt
// has the size of the ring.
const FlagFill = 8

// FlagBands is flag bit 5, for -perf: the program shows the load of the
// processor in the background colour. It is red during play, and then yellow
// for as many lines as the bar column of the row has (SPEC.md 1.13). The HBL
// counts these lines. A subtune without that column does not have a yellow
// part. The bit is only used together with that for the VBL, and all subtunes
// must have 50 Hz.
const FlagBands = 32

// BarShift is for FlagBands with a buffered core. After the ring there is a
// table with the bar value of each slot. A slot at offset n has the byte n >>
// BarShift. Since a slot has at least 42 bytes, two slots never have the same
// byte.
const BarShift = 5

// Bands is the flag for the colours of FlagBands.
var Bands = []string{"-perf"}

// FillFrames is the number of frames ahead for -fill without a number, and
// for a buffered core without -fill. The rig tests with the same ring (#473,
// decision 5). MostRing is the largest ring that the core can use, because
// its indexes are words.
const (
	FillFrames = 4
	MostRing   = 32766
)

// PrgDataAt is the offset of the size of the data in the PRG header.
const PrgDataAt = 6

// VBLFrame is the time between two VBLs of a PAL display, as a report shows
// it.
const VBLFrame = "49,100.24 MFP cycles"

// PrgBssAt is the offset of the size of the BSS in the PRG header. The BSS has
// the zero bytes at the end of the SNDH file (StubZerosAt), and then the ring,
// with two bytes more so that it can begin at an even address.
const PrgBssAt = 10

// zerosOf returns the number of zero bytes at the end of an SNDH file that a
// program leaves out. Most of them are the workspace of the core (BINARIES.md
// 2.6). The stub clears them as longs, so their number is a multiple of 4, and
// 0 for a file of an odd length.
func zerosOf(sndh []byte) int {
	if len(sndh)%2 != 0 {
		return 0
	}
	return (len(sndh) - len(bytes.TrimRight(sndh, "\x00"))) &^ 3
}

// SndhAt returns the offset of the SNDH file in a program with this file.
func SndhAt(prg, file []byte) int {
	return Header + ymxr.GetLong(prg, 2) + ymxr.GetLong(prg, Header+StubZerosAt) - len(file)
}

// Filled returns the program with a ring for its buffered core, which it
// fills while it waits for a key (BINARIES.md 4.11). ring is the size in
// bytes, or -N for N frames ahead, or 0 for FillFrames frames ahead. For N
// frames the ring has N + 1 slots of the largest size that a subtune needs
// (#473, decision 29). The data of the program get the value of G for each
// subtune (#473, decision 12), and the descriptor gets the length of a frame
// of the frame timer. A program without a buffered core is returned as it is
// if ring is 0, and is otherwise an error, and so is a ring of less than two
// slots or one that is too large.
func Filled(prg, file []byte, ring int) ([]byte, error) {
	core := SndhAt(prg, file) + ymxr.GetLong(prg, Header+stubCoreAt)
	flags := ymxr.GetWord(prg, core+CoreFlagsAt)
	if flags&CoreBuffered == 0 {
		if ring == 0 {
			return prg, nil
		}
		return nil, fmt.Errorf("-fill needs an SNDH file on a buffered core, and the"+
			" core's flags read %d: -buffered writes one", flags)
	}
	if ring == 0 {
		ring = -FillFrames
	}
	subtunes := ymxr.GetWord(prg, Header+stubSubtunesAt)
	slot := LargestSlot(prg, core, subtunes)
	bytes := ring
	if ring < 0 {
		bytes = (1 - ring) * slot
		if bytes > MostRing {
			return nil, fmt.Errorf("-fill%df: %d frames ahead are %d slots of %d bytes,"+
				" %d bytes, and a ring is %d at most: %d frames", -ring, -ring, 1-ring,
				slot, bytes, MostRing, MostRing/slot-1)
		}
	}
	if bytes < 2*slot || bytes > MostRing {
		return nil, fmt.Errorf("-fill%d: the ring is %d to %d bytes, two slots at least",
			bytes, 2*slot, MostRing)
	}
	if len(file)&1 != 0 {
		return nil, oddData(len(file), "G")
	}
	out := make([]byte, len(prg)+2*subtunes)
	copy(out, prg[:len(prg)-4])
	copy(out[len(out)-4:], prg[len(prg)-4:])
	for i := 0; i < subtunes; i++ {
		ymxr.PutWord(out, len(prg)-4+2*i, G(prg, core, i))
	}
	ymxr.PutWord(out, Header+StubFlagsAt, ymxr.GetWord(out, Header+StubFlagsAt)|FlagFill)
	ymxr.PutLong(out, Header+StubRingAt, bytes)
	ymxr.PutLong(out, PrgDataAt, ymxr.GetLong(prg, PrgDataAt)+2*subtunes)
	table := 0
	if ymxr.GetWord(out, Header+StubFlagsAt)&FlagBands != 0 {
		table = bytes>>BarShift + 1
	}
	ymxr.PutLong(out, PrgBssAt, ymxr.GetLong(prg, Header+StubZerosAt)+bytes+2+table)
	rate := ymxr.GetWord(out, Header+stubRateAt)
	ymxr.PutLong(out, Header+StubLengthAt, FrameLength(TimerFor(rate), rate))
	return out, nil
}

// The offsets in the descriptor of the stub of the offset of the core, and of
// the ticks a second of the frame timer.
const (
	StubCoreAt  = stubCoreAt
	StubTicksAt = stubTicksAt
)

// The size of the PRG header, and its first word.
const (
	Header   = 28
	PrgMagic = 0x601A
)

// tagsAt is the offset of the tags in an SNDH file, after the three entries.
const tagsAt = 12

// Tagged has what the tags of a file contain: the number of subtunes, the
// clock and its rate, the letters of FLAG, and the offset of their end.
type Tagged struct {
	Subtunes int
	Clock    string
	Rate     int
	Flag     string
	End      int
	// the texts of COMM and CONV, for the details
	Composer  string
	Converter string
}

// Program returns the program for an SNDH file. rows is the number of rows to
// play, or 0 to play until a key is pressed. The clock is that of the file,
// unless the caller selects one. If a part of the file is past its end, this
// is a read after the end of the slice, for which Inside returns an error.
func Program(sndh []byte, rows int64, asked Asked) ([]byte, error) {
	return ProgramWith(nil, sndh, rows, asked)
}

// ProgramPAL does the same. With pal the display selects the clock: the VBL on
// a colour display at 50 Hz, and otherwise a timer that the set does not use
// (BINARIES.md 4.3). A subtune with a rate other than 50 Hz is then an error.
func ProgramPAL(sndh []byte, rows int64, asked Asked, pal bool) ([]byte, error) {
	return program(nil, sndh, rows, asked, pal, false)
}

// ProgramBands does the same as ProgramPAL. With bands the program shows the
// load of the processor in colours (FlagBands). A subtune with a rate other
// than 50 Hz, or a clock other than the VBL, is then an error.
func ProgramBands(sndh []byte, rows int64, asked Asked, pal, bands bool) ([]byte, error) {
	return program(nil, sndh, rows, asked, pal, bands)
}

// ProgramWith does the same as Program with this stub.
func ProgramWith(stub, sndh []byte, rows int64, asked Asked) ([]byte, error) {
	return program(stub, sndh, rows, asked, false, false)
}

func program(stub, sndh []byte, rows int64, asked Asked, pal, bands bool) ([]byte, error) {
	if stub != nil {
		if err := CheckStub(stub); err != nil {
			return nil, err
		}
	}
	if rows < 0 || rows > 0xFFFFFFFF {
		return nil, fmt.Errorf("rows %d does not fit a long", rows)
	}
	tags, err := ReadTags(sndh)
	if err != nil {
		return nil, err
	}
	entries := even(tags.End + 4)
	mixed := Mixed(sndh, entries)
	if stub == nil {
		stub, err = binaries.Read(binaries.Stub)
		if err != nil {
			return nil, err
		}
		if err := CheckStub(stub); err != nil {
			return nil, err
		}
	}
	fifty := !mixed && tags.Rate == 50
	if (pal || asked == AskedVBL) && !fifty {
		flag := "-vbl"
		if pal {
			flag = "-pal"
		}
		return nil, fmt.Errorf("%s requires every subtune to play at 50 Hz", flag)
	}
	if mixed && tags.Rate != ymxr.GetWord(sndh, entries+clockRateAt) {
		return nil, fmt.Errorf("the SNDH callback rate differs from the clock tag")
	}
	if strings.ContainsRune(tags.Flag, 'c') && asked == AskedTimerC {
		return nil, fmt.Errorf("the set claims Timer C and the clock asked for is Timer" +
			" C: the player's handler has that timer")
	}
	if !Free(tags.Flag) && !fifty && !mixed {
		return nil, fmt.Errorf("the set claims Timers C and D at %d Hz: the program's VBL"+
			" is a 50 Hz clock, so this set needs a separate host", tags.Rate)
	}
	core, err := Core(sndh, tags.End+4)
	if err != nil {
		return nil, err
	}
	if bands && (!fifty || pal || asked == AskedTimerC) {
		if !fifty {
			return nil, fmt.Errorf("-perf paints the play call from the VBL, and every" +
				" subtune plays at 50 Hz there")
		}
		flag := "-tc"
		if pal {
			flag = "-pal"
		}
		return nil, fmt.Errorf("-perf paints the play call from the VBL, and %s names"+
			" another clock", flag)
	}
	inside(sndh, core)
	table := core + ymxr.GetLong(sndh, core+coreTableAt)
	for i := range ymxr.GetWord(sndh, table) {
		tune := core + ymxr.GetLong(sndh, table+2+4*i)
		if ymxr.GetWord(sndh, tune+ymxr.FrameRateAt) == 0 {
			return nil, errNoRate(i)
		}
	}
	flagsWord := clockFlags(tags, asked, pal)
	if bands {
		flagsWord = FlagVBL | FlagBands
	}
	rate, timer := tags.Rate, TimerFor(tags.Rate)
	var clocks []SubtuneClock
	if mixed {
		// The descriptor has the clock of the first subtune. The data have
		// that of every one, and the program copies one at each start.
		if clocks, err = subtuneClocks(sndh, core, tags.Subtunes); err != nil {
			return nil, err
		}
		if len(sndh)&1 != 0 {
			return nil, oddData(len(sndh), "a clock")
		}
		rate, timer = clocks[0].Rate, clocks[0].Timer
		flagsWord = FlagClocks
		if clocks[0].TimerD {
			flagsWord |= FlagTimerD
		}
	}
	zeros := zerosOf(sndh)
	text := len(stub) + len(sndh) - zeros
	prg := make([]byte, Header+text+ClockBytes*len(clocks)+4)
	ymxr.PutWord(prg, 0, PrgMagic)
	ymxr.PutLong(prg, 2, text)
	ymxr.PutLong(prg, PrgDataAt, ClockBytes*len(clocks))
	ymxr.PutLong(prg, PrgBssAt, zeros)
	copy(prg[Header:], stub)
	ymxr.PutWord(prg, Header+stubSubtunesAt, tags.Subtunes)
	ymxr.PutWord(prg, Header+StubFlagsAt, flagsWord)
	ymxr.PutWord(prg, Header+stubRateAt, rate)
	ymxr.PutLong(prg, Header+stubRowsAt, int(rows))
	ymxr.PutLong(prg, Header+stubCoreAt, core)
	ymxr.PutWord(prg, Header+stubPrescalerAt, timer.Prescaler)
	ymxr.PutWord(prg, Header+stubCountAt, timer.Count&0xFF)
	ymxr.PutWord(prg, Header+stubTicksAt, timer.Ticks)
	ymxr.PutLong(prg, Header+StubZerosAt, zeros)
	copy(prg[Header+len(stub):], sndh[:len(sndh)-zeros])
	for i, clock := range clocks {
		putClock(prg, Header+text+ClockBytes*i, clock)
	}
	return prg, nil
}

// oddData is the error for an SNDH file with an odd size, if data with words
// come after it. what names these words, which the data have for each subtune.
func oddData(bytes int, what string) error {
	return fmt.Errorf("the SNDH file is %d bytes, odd: the program's data, %s a subtune,"+
		" would begin on an odd address", bytes, what)
}

// clockFlags returns the flags for the clock (BINARIES.md 4.3): only the VBL,
// the VBL or a timer depending on the display, or only a timer. A set with a
// rate other than 50 Hz always uses a timer.
func clockFlags(tags Tagged, asked Asked, pal bool) int {
	timer := 0
	if strings.ContainsRune(tags.Flag, 'c') {
		timer = FlagTimerD
	}
	switch {
	case tags.Rate != 50 || asked == AskedTimerC:
		return timer
	case asked == AskedVBL || !Free(tags.Flag):
		return FlagVBL
	case pal || timer != 0:
		return FlagPAL | timer
	case tags.Clock == ClockVBL:
		return FlagVBL
	}
	return 0
}

// CheckStub checks the descriptor of a stub.
func CheckStub(stub []byte) error {
	if len(stub) < stubLength ||
		!bytes.Equal(stubMagic, stub[stubMagicAt:stubMagicAt+4]) {
		return fmt.Errorf("not a program stub: no YMXT at %d", stubMagicAt)
	}
	version := ymxr.GetWord(stub, stubVersionAt)
	if version != stubVersion {
		return fmt.Errorf("the stub's descriptor is version %d, and this writes %d", version,
			stubVersion)
	}
	if len(stub)&1 != 0 {
		return fmt.Errorf("the stub is %d bytes, odd: the SNDH file after it would load"+
			" on an odd address", len(stub))
	}
	return nil
}

// ReadTags reads the tags of an SNDH file, from the first to HDNS. It goes
// from tag to tag, and does not search for their names. A title that looks
// like a tag is therefore not mistaken for one. The size of a tag follows
// from its name:
//
//   - '##' is four bytes, with the number of subtunes in two digits, 01 to
//     99.
//   - A text, TITL, COMM, CONV, FLAG or the clock, 'TC' or '!V', ends with a
//     zero byte.
//   - FRMS has a long for each subtune, and TIME a word.
//   - '!#SN' has a word for each subtune, and then the names, each with a zero
//     byte at its end.
//   - A zero byte before a tag is padding.
func ReadTags(sndh []byte) (Tagged, error) {
	if len(sndh) < tagsAt+4 || string(sndh[tagsAt:tagsAt+4]) != "SNDH" {
		return Tagged{}, fmt.Errorf("not an SNDH file: no SNDH at %d", tagsAt)
	}
	subtunes := -1
	clock := ""
	rate := -1
	flag := ""
	composer := ""
	converter := ""
	at := tagsAt + 4
	for {
		if at < len(sndh) && sndh[at] == 0 {
			at++
			continue
		}
		if at+4 > len(sndh) {
			return Tagged{}, noEnd()
		}
		name := latin(sndh[at : at+4])
		if name == "HDNS" {
			break
		}
		switch {
		case strings.HasPrefix(name, "##"):
			if !digit(sndh[at+2]) || !digit(sndh[at+3]) || string(sndh[at+2:at+4]) == "00" {
				return Tagged{}, fmt.Errorf("the SNDH file's tags have no '##' subtune" +
					" count")
			}
			subtunes = int(sndh[at+2]-'0')*10 + int(sndh[at+3]-'0')
			at += 4
		case strings.HasPrefix(name, ClockTimerC) || strings.HasPrefix(name, ClockVBL):
			clock = name[:2]
			to, err := zero(sndh, at+2)
			if err != nil {
				return Tagged{}, err
			}
			rate = 0
			for i := at + 2; i < to && digit(sndh[i]); i++ {
				rate = min(rate*10+int(sndh[i]-'0'), ymxr.MostRate+1)
			}
			if rate == 0 {
				return Tagged{}, fmt.Errorf("the SNDH file's tags have no TC or" +
					" !V rate")
			}
			if rate > ymxr.MostRate {
				return Tagged{}, fmt.Errorf("the SNDH file's clock tag has a rate above %d"+
					" Hz", ymxr.MostRate)
			}
			at = to + 1
		case name == "FRMS":
			n, err := sized(subtunes, name, at)
			if err != nil {
				return Tagged{}, err
			}
			at += 4 + 4*n
		case name == "TIME":
			n, err := sized(subtunes, name, at)
			if err != nil {
				return Tagged{}, err
			}
			at += 4 + 2*n
		case name == "!#SN":
			names, err := sized(subtunes, name, at)
			if err != nil {
				return Tagged{}, err
			}
			at += 4 + 2*names
			for i := 0; i < names; i++ {
				to, err := zero(sndh, at)
				if err != nil {
					return Tagged{}, err
				}
				at = to + 1
			}
		case name == "TITL" || name == "COMM" || name == "CONV" || name == "FLAG":
			to, err := zero(sndh, at+4)
			if err != nil {
				return Tagged{}, err
			}
			said := latin(sndh[at+4 : to])
			switch name {
			case "FLAG":
				flag = said[strings.Index(said, "~")+1:]
			case "COMM":
				composer = said
			case "CONV":
				converter = said
			}
			at = to + 1
		default:
			return Tagged{}, fmt.Errorf("the SNDH file's tag %s at %d is not one this"+
				" reads", name, at)
		}
	}
	if subtunes < 0 {
		return Tagged{}, fmt.Errorf("the SNDH file's tags have no '##' subtune count")
	}
	if rate < 0 {
		return Tagged{}, fmt.Errorf("the SNDH file's tags have no TC or !V rate")
	}
	return Tagged{Subtunes: subtunes, Clock: clock, Rate: rate, Flag: flag,
		End: at, Composer: composer, Converter: converter}, nil
}

// zero returns the offset of the next zero byte.
func zero(sndh []byte, from int) (int, error) {
	for at := from; at < len(sndh); at++ {
		if sndh[at] == 0 {
			return at, nil
		}
	}
	return 0, noEnd()
}

// sized returns the number of subtunes for a tag whose size depends on it,
// and an error if '##' did not come before that tag.
func sized(subtunes int, name string, at int) (int, error) {
	if subtunes < 0 {
		return 0, fmt.Errorf("the SNDH file's %s tag at %d comes before the '##' count"+
			" that sizes it", name, at)
	}
	return subtunes, nil
}

var errNoEnd = errors.New("not an SNDH file: no HDNS ends its tags")

func noEnd() error {
	return errNoEnd
}

// latin returns the text of these bytes, with one character for each.
func latin(bytes []byte) string {
	text := make([]rune, len(bytes))
	for i, b := range bytes {
		text[i] = rune(b)
	}
	return string(text)
}

// Core returns the offset of the core, which it finds by its YMXS after the
// tags. The first entry of the file must branch to the core, or to the clock
// for mixed rates directly before it, and the descriptor of the core must be
// inside the file.
func Core(sndh []byte, from int) (int, error) {
	at := find(sndh, string(coreMagic), from, len(sndh))
	if at < 0 {
		return 0, fmt.Errorf("the SNDH file has no core: no YMXS past its tags")
	}
	core := at - coreMagicAt
	reached := -1
	if ymxr.GetWord(sndh, 0) == braW {
		reached = 2 + int(int16(ymxr.GetWord(sndh, 2)))
	}
	if reached < from || CoreAt(sndh, reached) != core {
		return 0, fmt.Errorf("the core begins at %d, and the entry triple reaches %d",
			core, reached)
	}
	if core+coreLength > len(sndh) {
		return 0, fmt.Errorf("the core begins at %d and the file ends %d bytes on, short"+
			" of the core's descriptor, %d bytes", core, len(sndh)-core, coreLength)
	}
	return core, nil
}

func digit(b byte) bool {
	return b >= '0' && b <= '9'
}

// find returns the first offset of a text in [from, end), or -1.
func find(said []byte, text string, from, end int) int {
	wanted := []byte(text)
	for at := from; at+len(wanted) <= end; at++ {
		if bytes.Equal(wanted, said[at:at+len(wanted)]) {
			return at
		}
	}
	return -1
}
