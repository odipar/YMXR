package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"strings"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// A TOS program around an SNDH file (doc/BINARIES.md 4): the PRG header,
// the stub with its descriptor patched, the SNDH file, and the relocation
// table, one zero long.
//
// The stub's descriptor, from the stub's first byte:
//
//	offset  bytes  what it is
//	0       4      bra.w to the program
//	4       4      YMXT
//	8       2      the descriptor's version, 6, or 5 for a mixed-rate file
//	10      2      the subtunes, patched here from the '##' tag
//	12      2      flags, patched here
//	14      2      the rate, rows a second, patched here from the clock tag
//	16      4      the rows to play, patched here; 0 plays on until a key stops it
//	20      4      the core's offset from the SNDH file's first byte, patched here
//	24      2      the frame timer's prescaler, 1 to 7, patched here
//	26      2      the timer's count, 1 to 255 or 0 for 256, patched here
//	28      2      the timer's rate, the ticks a row is counted against
//	30      4      the ring's bytes where flag bit 3 is set, patched here
//	34      4      the frame's length from the frame timer in MFP cycles
//	               where flag bit 3 is set, patched here
//
// Where flag bit 3 is set, the program's data begins with a word a subtune,
// its G (BINARIES.md 4.11), and where flag bit 6 is set, it ends with the
// details of each subtune (details.go).

var stubMagic = []byte{'Y', 'M', 'X', 'T'}

const (
	stubMagicAt      = 4
	stubVersion      = 6
	mixedStubVersion = 5
	stubVersionAt    = 8
	stubSubtunesAt   = 10
	StubFlagsAt      = 12
	stubRateAt       = 14
	stubRowsAt       = 16
	stubCoreAt       = 20
	stubPrescalerAt  = 24
	stubCountAt      = 26
	stubTicksAt      = 28
	StubRingAt       = 30
	StubLengthAt     = 34
	stubLength       = 38
)

// Timer is the timer the stub arms for a rate (BINARIES.md 4.10): the
// prescaler, 1 to 7; the count, 1 to 256; and the ticks a second, a
// multiple of the rate, which a row is counted against.
type Timer struct {
	Prescaler int
	Count     int
	Ticks     int
}

// MfpClock is the MFP's clock, and divisors are the seven the nibbles
// select (SPEC.md 1.9.2).
const MfpClock = 2457600

var divisors = [8]int{0, 4, 10, 16, 50, 64, 100, 200}

// mostTicks is the ticks a second the timer is armed at, at most: twice
// the operating system's clock.
const mostTicks = 400

// OSClock is the operating system's clock, 2,457,600 / 64 / 192: the
// callbacks of a set of mixed rates where the MFP counts no common
// multiple.
var OSClock = Timer{Prescaler: 5, Count: 192, Ticks: 200}

// TimerFor is the timer for a rate: of the multiples of the rate up to
// mostTicks, or of the rate alone where it is above that, the prescaler and
// the count whose ticks a row are nearest 2,457,600 over the rate. A row
// lands every few ticks, the same number each time. Among equals the lowest
// multiple is first, then the lowest prescaler, then the lower count. A
// tune at 50 Hz is 150 ticks a second and a row every third, one at 60 Hz
// is 240 and a row every fourth; at 88 Hz, which the MFP counts no multiple
// of, a row is two ticks of 64 times 218 cycles, 88.07 rows a second.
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

// exact is whether the MFP counts the ticks of a timer exactly.
func exact(timer Timer) bool {
	return divisors[timer.Prescaler]*timer.Count*timer.Ticks == MfpClock
}

// FrameLength is the MFP cycles of a frame of a timer at a rate: the
// prescaler's divisor, the count and the ticks a row.
func FrameLength(timer Timer, rate int) int {
	return divisors[timer.Prescaler] * timer.Count * (timer.Ticks / rate)
}

// FlagVBL is flag bit 1: play from the VBL alone. On another display than
// colour at 50 Hz the program prints the display it needs and ends. Set
// where the VBL is asked for, where the clock tag names the VBL and Timer C
// is free, and where the set claims Timers C and D; the set plays at 50 Hz.
const FlagVBL = 2

// FlagPAL is flag bit 2: play from the VBL on a colour display at 50 Hz
// and from the frame timer on another, read as the stub starts a subtune.
// Set where -pal is passed or the set claims Timer C, and FlagVBL is clear;
// the set plays at 50 Hz.
const FlagPAL = 4

// FlagTimerD is flag bit 4: the frame timer is Timer D, and Timer C where it
// is clear. Set where the set claims Timer C. Timer D ranks below every
// timer of the MFP, so a row comes after a tick of an effect; from Timer A
// or B it can come inside one of Timer C, whose in-service bit play clears
// (BINARIES.md 4.3).
const FlagTimerD = 16

// TimerOf is the letter of the frame timer of a flags word.
func TimerOf(flags int) string {
	if flags&FlagTimerD != 0 {
		return "D"
	}
	return "C"
}

// Free is whether the FLAG letters leave the program a timer for its rows:
// Timer C or Timer D.
func Free(flag string) bool {
	return !strings.Contains(flag, "c") || !strings.Contains(flag, "d")
}

// FlagFill is flag bit 3: the program's key loop fills a ring through
// the advance of a buffered core (BINARIES.md 2.12, 4.11), of the bytes at
// StubRingAt. Set on a file of a buffered core.
const FlagFill = 8

// FlagBands is flag bit 5: the program paints the background red for the
// play call and yellow after it for the lines of the row's bar column
// (SPEC.md 1.13), counted by the HBL, and 0 lines for a subtune without the
// column. Set under -perf, with FlagVBL; every subtune plays at 50 Hz.
const FlagBands = 32

// BarShift is, under FlagBands on a buffered core, the power of 2 of the
// ring's bytes the BSS has a byte for after the ring: the bar value of the
// frame of the slot at that offset. A slot is 42 bytes or more, so each
// slot has a separate byte.
const BarShift = 5

// Bands is the flag of the two bands, FlagBands.
var Bands = []string{"-perf"}

// FillFrames is the frames ahead where -fill names none, and on a file of
// a buffered core without -fill: the ring of the rig's checks (#473,
// decision 5). MostRing is the most bytes of a ring the core divides into
// slots, since its indices are words.
const (
	FillFrames = 4
	MostRing   = 32766
)

// PrgDataAt is where the PRG header records the data's bytes, a word a
// subtune.
const PrgDataAt = 6

// VBLFrame is a PAL VBL in MFP cycles, as a report lists it.
const VBLFrame = "49,100.24 MFP cycles"

// PrgBssAt is where the PRG header records the BSS's bytes, which the
// program stub's ring is, two bytes more so that it begins on an even
// address.
const PrgBssAt = 10

// Filled is the program around file with its key loop filling a ring
// through the advance of the file's buffered core (BINARIES.md 4.11): of
// ring bytes, or where ring is -N, N frames ahead, N + 1 slots of the
// largest S of the subtunes (#473, decision 29; LargestSlot), and where
// ring is 0, FillFrames frames ahead at that slot.
// The program's data is a word a subtune, its G (#473, decision 12), and
// on a stub of one rate the frame's length at 34 is the MFP cycles of the
// frame timer's. On a core without the ring and
// ring 0 it is the program as it is. It is an error where ring is not 0
// and the core under the file is not buffered, or the ring is under two
// slots or over MostRing bytes.
func Filled(prg, file []byte, ring int) ([]byte, error) {
	core := len(prg) - 4 - len(file) + ymxr.GetLong(prg, Header+stubCoreAt)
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
		return nil, fmt.Errorf("the SNDH file is %d bytes, odd: the program's data, G a"+
			" subtune, would begin on an odd address", len(file))
	}
	out := make([]byte, len(prg)+2*subtunes)
	copy(out, prg[:len(prg)-4])
	copy(out[len(out)-4:], prg[len(prg)-4:])
	for i := 0; i < subtunes; i++ {
		ymxr.PutWord(out, len(prg)-4+2*i, G(prg, core, i))
	}
	ymxr.PutWord(out, Header+StubFlagsAt, ymxr.GetWord(out, Header+StubFlagsAt)|FlagFill)
	ymxr.PutLong(out, Header+StubRingAt, bytes)
	ymxr.PutLong(out, PrgDataAt, 2*subtunes)
	table := 0
	if ymxr.GetWord(out, Header+StubFlagsAt)&FlagBands != 0 {
		table = bytes>>BarShift + 1
	}
	ymxr.PutLong(out, PrgBssAt, bytes+2+table)
	if ymxr.GetWord(out, Header+stubVersionAt) == stubVersion {
		rate := ymxr.GetWord(out, Header+stubRateAt)
		ymxr.PutLong(out, Header+StubLengthAt, FrameLength(TimerFor(rate), rate))
	}
	return out, nil
}

// StubCoreAt and StubTicksAt are where the stub's descriptor records the
// core's offset from the SNDH file's first byte, and the timer's rate,
// the ticks a row is counted against.
const (
	StubCoreAt  = stubCoreAt
	StubTicksAt = stubTicksAt
)

// The PRG header's bytes, and its magic.
const (
	Header   = 28
	PrgMagic = 0x601A
)

// tagsAt is where the tag block begins in an SNDH file, past the entry
// triple: its SNDH, then the tags.
const tagsAt = 12

// Tagged is the tag block read out: the subtunes, the clock tag and its
// rate, the FLAG letters and where the block ends.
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

// Program is the program around an SNDH file, playing that many rows, or
// playing on where rows is 0, from the clock the file names. A clock
// asked for is over that one, at the file's rate.
func Program(sndh []byte, rows int64, asked Asked) ([]byte, error) {
	return ProgramWith(nil, sndh, rows, asked)
}

// ProgramPAL is the same, with pal the clock left to the display: the VBL
// on a colour display at 50 Hz, and on another a timer the set leaves free
// (BINARIES.md 4.3). With pal set, a subtune at a rate other than 50 Hz is
// an error.
func ProgramPAL(sndh []byte, rows int64, asked Asked, pal bool) ([]byte, error) {
	return program(nil, sndh, rows, asked, pal, false)
}

// ProgramBands is the same as ProgramPAL, with bands the red band of each
// play call and the yellow bar of the cycles of its ticks painted
// (FlagBands). With bands set, a subtune at a rate other than 50 Hz, or a
// clock other than the VBL asked for, is an error.
func ProgramBands(sndh []byte, rows int64, asked Asked, pal, bands bool) ([]byte, error) {
	return program(nil, sndh, rows, asked, pal, bands)
}

// ProgramWith is the same as Program, from the stub named.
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
		name := binaries.Stub
		if mixed {
			name = binaries.MixedStub
		}
		stub, err = binaries.Read(name)
		if err != nil {
			return nil, err
		}
		if err := CheckStub(stub); err != nil {
			return nil, err
		}
	}
	if mixed != (ymxr.GetWord(stub, stubVersionAt) == mixedStubVersion) {
		return nil, fmt.Errorf("the program stub and SNDH file use different clocks")
	}
	fifty := !mixed && tags.Rate == 50
	if (pal || asked == AskedVBL) && !fifty {
		flag := "-vbl"
		if pal {
			flag = "-pal"
		}
		return nil, fmt.Errorf("%s requires every subtune to play at 50 Hz", flag)
	}
	if mixed && (tags.Clock != ClockTimerC || strings.ContainsRune(tags.Flag, 'c')) {
		return nil, fmt.Errorf("mixed-rate subtunes need Timer C for playback")
	}
	if mixed && tags.Rate != ymxr.GetWord(sndh, entries+clockRateAt) {
		return nil, fmt.Errorf("the SNDH callback rate differs from the clock tag")
	}
	if strings.ContainsRune(tags.Flag, 'c') && asked == AskedTimerC {
		return nil, fmt.Errorf("the set claims Timer C and the clock asked for is Timer" +
			" C: the player's handler has that timer")
	}
	if !Free(tags.Flag) && !fifty {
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
	flagsWord := clockFlags(tags, asked, pal)
	if bands {
		flagsWord = FlagVBL | FlagBands
	}
	prg := make([]byte, Header+len(stub)+len(sndh)+4)
	ymxr.PutWord(prg, 0, PrgMagic)
	ymxr.PutLong(prg, 2, len(stub)+len(sndh))
	copy(prg[Header:], stub)
	ymxr.PutWord(prg, Header+stubSubtunesAt, tags.Subtunes)
	ymxr.PutWord(prg, Header+StubFlagsAt, flagsWord)
	ymxr.PutWord(prg, Header+stubRateAt, tags.Rate)
	ymxr.PutLong(prg, Header+stubRowsAt, int(rows))
	ymxr.PutLong(prg, Header+stubCoreAt, core)
	timer := TimerFor(tags.Rate)
	ymxr.PutWord(prg, Header+stubPrescalerAt, timer.Prescaler)
	ymxr.PutWord(prg, Header+stubCountAt, timer.Count&0xFF)
	ymxr.PutWord(prg, Header+stubTicksAt, timer.Ticks)
	copy(prg[Header+len(stub):], sndh)
	return prg, nil
}

// clockFlags is the clock's bits of the flags word (BINARIES.md 4.3): the
// VBL alone, the VBL or the free timer as the display is, or the free
// timer. A set at another rate than 50 Hz plays from the timer on every
// display.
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

// CheckStub reads the stub's descriptor against what this patches.
func CheckStub(stub []byte) error {
	if len(stub) < stubLength ||
		!bytes.Equal(stubMagic, stub[stubMagicAt:stubMagicAt+4]) {
		return fmt.Errorf("not a program stub: no YMXT at %d", stubMagicAt)
	}
	version := ymxr.GetWord(stub, stubVersionAt)
	if version != stubVersion && version != mixedStubVersion {
		return fmt.Errorf("the stub's descriptor is version %d, and this writes %d or %d",
			version, stubVersion, mixedStubVersion)
	}
	if len(stub)&1 != 0 {
		return fmt.Errorf("the stub is %d bytes, odd: the SNDH file after it would load"+
			" on an odd address", len(stub))
	}
	return nil
}

// ReadTags walks the tag block from its first tag to HDNS. A zero byte
// where a tag name would begin is a pad, one byte. '##' is four bytes, its
// two digits the subtunes; the clock tag, 'TC' or '!V', and each text tag,
// TITL, COMM, CONV and FLAG, run to their zero byte and one past; FRMS is
// 4 + 4 bytes a subtune, TIME 4 + 2 bytes a subtune, and '!#SN' 4 + 2
// bytes a subtune, then a name a subtune, each to its zero byte and one
// past. The subtunes, the rate and the FLAG letters come from those tags
// alone, so a title or a composer that reads like a tag patches no field.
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
			if !digit(sndh[at+2]) || !digit(sndh[at+3]) {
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
				rate = rate*10 + int(sndh[i]-'0')
			}
			if rate == 0 {
				return Tagged{}, fmt.Errorf("the SNDH file's tags have no TC or" +
					" !V rate")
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

// zero is where the next zero byte from there is.
func zero(sndh []byte, from int) (int, error) {
	for at := from; at < len(sndh); at++ {
		if sndh[at] == 0 {
			return at, nil
		}
	}
	return 0, noEnd()
}

// sized is the subtunes a tag sized by '##' runs over: '##' is before
// it.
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

// latin is the text of a tag's bytes, a character a byte.
func latin(bytes []byte) string {
	text := make([]rune, len(bytes))
	for i, b := range bytes {
		text[i] = rune(b)
	}
	return string(text)
}

// Core is where the core begins: its YMXS, past the tags, less the magic's
// offset. The first entry must reach the core or the mixed-rate clock
// immediately before it. The core's descriptor fits in the file.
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

// find is where a text first is in [from, end), or -1.
func find(said []byte, text string, from, end int) int {
	wanted := []byte(text)
	for at := from; at+len(wanted) <= end; at++ {
		if bytes.Equal(wanted, said[at:at+len(wanted)]) {
			return at
		}
	}
	return -1
}
