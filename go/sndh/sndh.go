package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"math/bits"
	"strings"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// An SNDH file from tune files (doc/BINARIES.md 3): the entry triple, the
// tag block, the core with its two offsets patched, the subtune table,
// each tune bound on an even address, and the workspace, two bytes more
// than the state needs, since init rounds its address up to a long. Any
// SNDH host plays it, and the prg package puts a program around it.
//
// The core's descriptor, from the core's first byte:
//
//	offset  bytes  what it is
//	0       12     three bra.w, to init, exit and play
//	12      4      YMXS
//	16      2      the descriptor's version, 1
//	18      2      the bound tune's version the core reads
//	20      2      YMXR_FIXED, the workspace's bytes before the state block
//	22      2      flags: bit 0 the raster monitor, bit 1 the lean tick,
//	               bit 2 the row read through the program counter, bit 3
//	               the deferred start, bit 4 the lookup
//	24      2      where the core's state byte is
//	26      2      where the handlers begin, the reach measured from there
//	28      4      the subtune table's offset, patched here
//	32      4      the workspace's offset, patched here
//	36      4      with the lookup in, the page area's offset, patched
//	               here

// MaxSubtunes is the most the '##' tag's two digits number.
const MaxSubtunes = ymxr.MaxSubtunes

// MaxSeconds is the most seconds a TIME word reaches.
const MaxSeconds = 65535

// The core's descriptor.
var coreMagic = []byte{'Y', 'M', 'X', 'S'}

const (
	coreMagicAt   = 12
	coreVersion   = 1
	coreVersionAt = 16
	coreReadsAt   = 18
	CoreFixedAt   = 20
	CoreFlagsAt   = 22
	coreStateAt   = 24
	coreHandlers  = 26
	coreTableAt   = 28
	coreWorkAt    = 32
	coreLength    = 36
	// CorePagesAt is the page area's offset in a core with the lookup in
	// (BINARIES.md 2.2, 3.1), 0 where the file has none.
	CorePagesAt = 36
)

// coreMonitor is the core's flag bit 0: the player's raster monitor
// assembled in (doc/performance.md).
const coreMonitor = 1

// coreLean is the core's flag bit 1: a tick neither drops the interrupt
// level nor writes an end of interrupt (doc/performance.md).
const coreLean = 2

// corePcrel is the core's flag bit 2: a tick reads its row through a
// displacement from the instruction that reads it (the player's
// YMXR_PCREL=1, doc/performance.md), which reaches 32,767 bytes, so the
// file's tunes are within that of the core (BINARIES.md 5.5).
const corePcrel = 4

// coreDefer is the core's flag bit 3: the deferred start assembled in (the
// player's YMXR_DEFER=1, doc/performance.md), which a tune whose effects
// byte sets bit 4 requires (SPEC.md 3.3).
const coreDefer = 8

// coreMap is core flag bit 4, transformation support (YMXR_MAP=1).
// Effects byte bit 5 and bit 6 require this core, which reads bound
// versions 7 to 11 (SPEC.md 1.10, 1.11, 3.3).
const coreMap = 16

// CoreLazy is the core's flag bit 5: lazy claims, in a core of release
// 0.26.0 (doc/lazy.md). A core of a later release has bit 5 at 0, and every
// core reads the claim list (doc/claims.md 4.4).
const CoreLazy = 32

// CoreCallbacks is the core's flag bit 6: callbacks (the player's
// YMXR_CALLBACKS=1), the room for a jmp after each handler's rte
// (BINARIES.md 2.11).
const CoreCallbacks = 64

// CoreBuffered is the core's flag bit 7: the ring of slots (the
// player's YMXR_BUFFERED=1), filled ahead of play by the advance whose
// address init returns (BINARIES.md 2.12).
const CoreBuffered = 128

// CoreFrameAt is where a buffered core records its largest frame in
// bytes, a word, in a core without the lookup; past the page area's
// offset, at 40, in a core with it.
const CoreFrameAt = 36

// FrameAt is where a buffered core of the flags word records its largest
// frame.
func FrameAt(flags int) int {
	if flags&16 != 0 {
		return CoreFrameAt + 4
	}
	return CoreFrameAt
}

// GEffects is G of a subtune that runs an effect, in MFP cycles: the most
// the play call's start moved over four frames of a VBL or Timer C host,
// measured (#473, decision 12). GSyncs is G of a subtune that runs an
// effect and syncs a voice, measured as GEffects on a tune whose handler
// syncs a voice.
const (
	GEffects = 102
	GSyncs   = 506
)

// G is G of subtune subtune, from 0, of the file whose core begins at core
// in bytes (#473, decision 12): 0 where its bound tune starts no effect,
// bits 0 to 3 of byte 8 clear, since it arms no timer; GSyncs where it
// starts one and bit 7 of byte 10 is set, a tune that syncs a voice;
// GEffects otherwise. The warning of a subtune whose reads of a select the
// model of the ticks answers otherwise is TickedWarnings' (#473, decision
// 17).
func G(bytes []byte, core, subtune int) int {
	table := core + ymxr.GetLong(bytes, core+coreTableAt)
	tune := core + ymxr.GetLong(bytes, table+2+4*subtune)
	if bytes[tune+8]&0x0F == 0 {
		return 0
	}
	if bytes[tune+10]&0x80 != 0 {
		return GSyncs
	}
	return GEffects
}

// The terms of S, the bytes of a slot of a subtune (#473, decision 29),
// the core's equates of the same names (equates.S): SlotFrame, SB_FRAME,
// the slot's head and the frame's last instruction; SlotEnd, SB_END, the
// least S, the frame of the end of the tune; SlotSync, SB_SYNC, the writes
// of a frame's sync, where the subtune syncs a voice; SlotClaims,
// SB_CLAIMS, the call of the register block and eight of its entries,
// where the subtune has a claim list; SlotCopy, FX_COPY, the writes of
// copy from frame, where the subtune copies from frame on a core with the
// lookup; SlotNear, FX_NEAR, the tests of the events near a frame's start,
// where G is other than 0.
const (
	SlotFrame  = 40
	SlotEnd    = 42
	SlotSync   = 78
	SlotClaims = 52
	SlotCopy   = 244
	SlotNear   = 48
)

// An effect's longest path on the buffered cores without the lookup, then
// with it and ticks through the program counter, then with it and ticks
// through an absolute address: each without the deferred start, then with
// it.
var (
	longest            = [16]int{86, 86, 86, 86, 86, 86, 86, 86, 96, 96, 96, 96, 96, 96, 96, 96}
	longestDefer       = [16]int{86, 98, 86, 98, 86, 98, 86, 98, 96, 104, 96, 104, 96, 104, 96, 104}
	longestMap         = [16]int{98, 98, 98, 98, 156, 156, 156, 156, 108, 108, 108, 108, 166, 166, 166, 166}
	longestDeferMap    = [16]int{98, 106, 98, 188, 156, 206, 156, 230, 108, 116, 108, 188, 166, 216, 166, 240}
	longestAbsMap      = [16]int{104, 104, 104, 104, 174, 174, 174, 174, 114, 114, 114, 114, 184, 184, 184, 184}
	longestAbsDeferMap = [16]int{104, 112, 104, 206, 174, 230, 174, 254, 114, 122, 114, 206, 184, 240, 184, 264}
)

// Longest is an effect's longest path on the buffered core of the flags
// word flags, the 16 words of the core's ymxr_sbe: word i where bit 0 of i
// is the deferred start, bit 1 the lookup and bit 2 the cut, bits 4 to 6
// of the bound tune's effects byte, and bit 3 a sync of a voice, bit 7 of
// its byte 10. The words follow the ticks, the deferred start and the
// lookup of the core; the raster monitor and callbacks leave them as they
// are, and so do the ticks of a core without the lookup.
func Longest(flags int) [16]int {
	deferred, pcrel := flags&coreDefer != 0, flags&corePcrel != 0
	switch {
	case flags&coreMap == 0 && deferred:
		return longestDefer
	case flags&coreMap == 0:
		return longest
	case pcrel && deferred:
		return longestDeferMap
	case pcrel:
		return longestMap
	case deferred:
		return longestAbsDeferMap
	}
	return longestAbsMap
}

// Slot is S, the bytes of a slot of a subtune on the buffered core of the
// flags word flags (#473, decision 29; BINARIES.md 2.12), as the core's
// init computes it (buffer.S, ymxr_bslot): SlotFrame; an effect's longest
// path (Longest) for each effect the subtune runs, bits 0 to 3 of effects,
// the bound tune's byte 8; SlotSync and SlotClaims where bits 7 and 5 of
// sync, its byte 10, are set; SlotCopy where bit 7 of effects is set on a
// core with the lookup; SlotNear where g is other than 0; and SlotEnd
// where the sum is less.
func Slot(flags, effects, sync, g int) int {
	i := effects >> 4 & 7
	if sync&0x80 != 0 {
		i += 8
	}
	size := SlotFrame + bits.OnesCount(uint(effects&0x0F))*Longest(flags)[i]
	if sync&0x80 != 0 {
		size += SlotSync
	}
	if sync&0x20 != 0 {
		size += SlotClaims
	}
	if flags&coreMap != 0 && effects&0x80 != 0 {
		size += SlotCopy
	}
	if g != 0 {
		size += SlotNear
	}
	return max(size, SlotEnd)
}

// SlotOf is S of subtune subtune, from 0, of the file whose buffered core
// begins at core in bytes, at the G a program writes for it (G).
func SlotOf(bytes []byte, core, subtune int) int {
	table := core + ymxr.GetLong(bytes, core+coreTableAt)
	tune := core + ymxr.GetLong(bytes, table+2+4*subtune)
	return Slot(ymxr.GetWord(bytes, core+CoreFlagsAt), int(bytes[tune+8]),
		int(bytes[tune+10]), G(bytes, core, subtune))
}

// LargestSlot is the largest S of the subtunes subtunes of that file, the
// slot a program sizes its ring by (BINARIES.md 4.11).
func LargestSlot(bytes []byte, core, subtunes int) int {
	largest := 0
	for i := 0; i < subtunes; i++ {
		largest = max(largest, SlotOf(bytes, core, i))
	}
	return largest
}

// pcrelReach is the bytes from the core's first byte plus its field at 26
// a bound tune of a file built on the core above ends within, which a
// displacement reaches.
const pcrelReach = 32767

// braW is the word of a bra.w, before its displacement.
const braW = 0x6000

// WorkRounding is the workspace's bytes past what the state needs: the
// player uses its workspace on a long, an SNDH host loads the file on an
// even address, and init rounds the workspace's address up to a long.
const WorkRounding = 2

// Converter is the CONV tag's text where the caller names no converter:
// the player, and the converter that writes its tune files.
const Converter = "YMXR (ym-to-ymxr)"

// timerOfEffect is the timer each of the four effects runs, a bit a timer,
// A to D: effects 0 to 3 run Timers A, D, B and C.
var timerOfEffect = [4]int{0, 3, 1, 2}

// TimerC is Timer C's bit in a claims byte, the third of A to D.
const TimerC = 1 << 2

// ClockTimerC and ClockVBL are the clock tag's two names: Timer C, and
// the VBL.
const (
	ClockTimerC = "TC"
	ClockVBL    = "!V"
)

// Ticks names the ticks the file's core reads a row with (BINARIES.md
// 2.1). A tool writes Chosen unasked: it puts the core that reads a row
// through the program counter under a file whose tunes end within the
// reach (5.5), and the one that reads an absolute address under a file
// whose tunes end further off. Pcrel reports such a file rather than putting the other
// core under it, and Absolute writes the core that reads an address at
// any length of file.
type Ticks int

// The three.
const (
	Chosen Ticks = iota
	Pcrel
	Absolute
)

// Asked is the clock the caller asks the tag block to name: the one the
// set and the core select, the VBL, or Timer C (tools.md 12.1).
type Asked int

// The three.
const (
	AskedChosen Asked = iota
	AskedVBL
	AskedTimerC
)

// Options is the tag block's text: the title, the composer where there is
// one, a name a subtune where the caller names them, and the converter,
// Converter where it is blank; the core the file uses, which Monitor and
// Lean select a switch of and Ticks the third; and the claims Fill writes
// for the implicit timers (doc/claims.md 4.3).
type Options struct {
	Title     string
	Composer  string
	Converter string
	Names     []string
	Monitor   bool
	Lean      bool
	Ticks     Ticks
	Asked     Asked
	// Link links the core for the set, its blocks the subtunes need
	// (doc/LINKER.md).
	Link bool
	Fill ymxr.Fill
	// Callbacks selects the core with callbacks (BINARIES.md 2.11).
	Callbacks bool
	// Buffered selects the core with the ring of slots
	// (BINARIES.md 2.12).
	Buffered bool
	// Bank is the resident bank of a host player, nil without one.
	Bank *Bank
}

// Of builds an SNDH file from tune files in subtune order. Options
// select raster monitoring, lean ticks and source addressing. Any
// subtune with deferred starts enables that support; any subtune using
// a transformation enables lookups.
func Of(tuneFiles [][]byte, options Options) ([]byte, error) {
	return around(nil, tuneFiles, options)
}

// With is the same, around the core named.
func With(core []byte, tuneFiles [][]byte, options Options) ([]byte, error) {
	return around(core, tuneFiles, options)
}

func around(named []byte, tuneFiles [][]byte, options Options) ([]byte, error) {
	n := len(tuneFiles)
	if n == 0 {
		return nil, errors.New("no tune files: an SNDH file has one subtune at least")
	}
	if n > MaxSubtunes {
		return nil, fmt.Errorf("%d tune files: the '##' tag's two digits count at most %d"+
			" subtunes", n, MaxSubtunes)
	}
	if options.Names != nil && len(options.Names) != n {
		return nil, fmt.Errorf("%d names for %d subtunes", len(options.Names), n)
	}
	frames := make([]int, n)
	rates := make([]int, n)
	mixed := false
	claimed := 0
	defers := false
	maps := false
	var read []ymxr.File
	var lists []ymxr.Claims
	for i, file := range tuneFiles {
		tune, err := ymxr.Read(file)
		if err == nil {
			tune, err = ymxr.Filled(tune, options.Fill)
		}
		if err != nil {
			return nil, fmt.Errorf("subtune %d: %w", i+1, err)
		}
		read = append(read, tune)
		lists = append(lists, tune.Claims)
		rates[i] = tune.FrameRate
		if rates[i] == 0 {
			return nil, fmt.Errorf("subtune %d plays at 0 Hz: an SNDH file records a rate of 1 Hz or more", i+1)
		}
		mixed = mixed || rates[i] != rates[0]
		if tune.Table.Repeat() >= tune.Table.Rows() {
			frames[i] = tune.Table.Rows()
		}
		claimed |= Claims(tune.Effects)
		defers = defers || needsDefer(tune)
		maps = maps || needsMap(tune)
	}
	if options.Buffered && options.Lean {
		return nil, errBufferedLean
	}
	if err := checkVbl(options.Asked, n, rates[0], mixed); err != nil {
		return nil, err
	}
	if n > 1 && (mixed || rates[0] != 50) {
		if claimed&TimerC != 0 {
			return nil, errors.New("a set with a non-50 Hz subtune needs Timer C" +
				" for playback and a subtune claims it for an effect")
		}
	}
	// The tunes are bound as a set, so those that agree on what an image
	// fixes once share one and the reader's code appears once for them
	// (DTX abi.md 1, doc/BINARIES.md 2).
	set, err := BindClaims(tuneFiles, lists)
	if err != nil {
		return nil, err
	}
	state := 0
	for _, one := range set.Tunes {
		if at := ymxr.GetLong(one, StateAt); at > state {
			state = at
		}
	}
	rate := rates[0]
	var nativeRates []int
	if mixed {
		rate, err = mixedRate(rates)
		if err != nil {
			return nil, err
		}
		nativeRates = rates
	}
	tags, err := tagsOf(options, rate, n, frames, claimed, nativeRates)
	if err != nil {
		return nil, err
	}
	// Which core is under the tunes: the one the caller named, or the
	// one the switches select, which reads a row through the program
	// counter unless the file's tunes end past the reach (BINARIES.md
	// 5.5).
	pcrel := options.Ticks != Absolute
	core := named
	if core != nil && options.Ticks == Chosen {
		// the caller chose by handing a core over: its flags word says
		// which ticks it has
		pcrel = ymxr.GetWord(core, CoreFlagsAt)&corePcrel != 0
	}
	if core == nil {
		core, err = chosen(options, pcrel, defers, maps, read)
		if err != nil {
			return nil, err
		}
	}
	front, err := binaries.Read(binaries.Front)
	if err != nil {
		return nil, err
	}
	one, err := set.OneReader(tuneFiles)
	if err != nil {
		return nil, err
	}
	// A front writes the period of the subtune into the one reader of its
	// variant and unit, so the set of several periods has fewer readers.
	parts, fronts := place(core, set, one, len(front))
	if pcrel && parts.after(core, fronts) > pcrelReach {
		if near, fits := roomed(core, one, len(front)); fits {
			parts, fronts = near, len(front)
		} else if named == nil && options.Ticks == Chosen {
			pcrel = false
			core, err = chosen(options, false, defers, maps, read)
			if err != nil {
				return nil, err
			}
			parts, fronts = place(core, set, one, len(front))
		}
	}
	if fronts > 0 {
		set = one
	}
	if err := checkCore(core, options.Monitor, options.Lean, pcrel, defers, maps,
		Binds(tuneFiles)); err != nil {
		return nil, err
	}
	if flags := ymxr.GetWord(core, CoreFlagsAt); options.Callbacks && flags&CoreCallbacks == 0 {
		return nil, fmt.Errorf("the core's flags at %d read %d, and the callbacks asked for"+
			" need bit 6 set", CoreFlagsAt, flags)
	}
	if flags := ymxr.GetWord(core, CoreFlagsAt); options.Buffered && flags&CoreBuffered == 0 {
		return nil, fmt.Errorf("the core's flags at %d read %d, and the ring asked for needs"+
			" bit 7 set", CoreFlagsAt, flags)
	}
	if pcrel {
		// A tick of this core reads its row through a displacement from
		// the instruction that reads it, which reaches pcrelReach bytes,
		// so every row of every subtune is within that of the
		// handlers (BINARIES.md 5.5).
		last := parts.after(core, fronts)
		handlers := ymxr.GetWord(core, coreHandlers)
		if last > pcrelReach && handlers == 0 {
			return nil, fmt.Errorf("the tunes end %d bytes past the core's first byte,"+
				" and a tick that reads a row through the program counter reaches %d",
				last, pcrelReach)
		}
		if last > pcrelReach {
			return nil, fmt.Errorf("the tunes end %d bytes past the core's first handler,"+
				" at %d, and a tick that reads a row through the program counter"+
				" reaches %d", last, handlers, pcrelReach)
		}
	}
	if err := checkArea(core, set); err != nil {
		return nil, err
	}
	workspace := ymxr.Align(ymxr.GetWord(core, CoreFixedAt)+state) + WorkRounding
	var clock []byte
	if mixed {
		clock, err = binaries.Read(binaries.Clock)
		if err != nil {
			return nil, err
		}
		ymxr.PutWord(clock, clockRateAt, rate)
	}
	return combine(core, set, tags, workspace, clock, parts, fronts)
}

// place is the arrangement of a set whose subtunes stay where the file has
// them, and the bytes of the front, 0 for a set whose tunes need one period
// of each reader.
func place(core []byte, set, one Set, front int) (arrangement, int) {
	if len(one.Images) < len(set.Images) {
		return arrange(core, one, front, inOrder(one), len(one.Tunes), 0), front
	}
	return arrange(core, set, 0, inOrder(set), len(set.Tunes), 0), 0
}

// errBufferedLean is the error of a call with -buffered and -lean.
var errBufferedLean = errors.New("-buffered is built without the lean ticks: -lean" +
	" names another core")

// needsDefer is whether the tune needs the core with the deferred start.
func needsDefer(tune ymxr.File) bool {
	return tune.Effects&ymxr.Defers != 0
}

// needsMap is whether the tune needs the core with the lookup, which reads
// cuts and copy from frame too.
func needsMap(tune ymxr.File) bool {
	return tune.Effects&(ymxr.Maps|ymxr.Cuts|ymxr.Copies) != 0
}

// checkArea is an error where the fallback pages of a subtune of the set
// end past the reach of a page read.
func checkArea(core []byte, set Set) error {
	if Area(core, set) < 0 {
		handlers := ymxr.GetWord(core, coreHandlers)
		least := 0
		for _, block := range set.Blocks {
			if len(block) > 0 {
				if n := LeastOf(block, Fallback(core)); n > least {
					least = n
				}
			}
		}
		return fmt.Errorf("the page area ends %d bytes past the core's first handler,"+
			" at %d, and a tick's page read reaches %d", even(len(core))+least-handlers,
			handlers, PageReach)
	}
	return nil
}

// The page area's bytes for a list of P pages besides its tables: 256
// bytes a page, and the 255 bytes over which each effect's pages begin at
// its offset modulo 256 (BINARIES.md 3.1). PageReach is the reach of a
// page read, whose displacement is a signed word from the instruction
// that reads it (68k/player/lookup_ticks.S, LKEY).
const (
	PageBytes = 256
	PageSpan  = 255
	PageReach = 32767
)

// Area is the page area's bytes (BINARIES.md 3.1, 5.6): for a core with
// the lookup in, the largest area a subtune's list needs within the reach
// of the core's first handler, from the area's offset right after the
// core (AreaOf); -1 where a list's fallback pages do not fit, and 0 for a
// core without the lookup.
func Area(core []byte, set Set) int {
	if len(core) < CorePagesAt+4 || ymxr.GetWord(core, CoreFlagsAt)&coreMap == 0 {
		return 0
	}
	most := 0
	for _, block := range set.Blocks {
		if len(block) > 0 {
			n := AreaOf(block, Reach(core), Fallback(core))
			if n < 0 {
				return -1
			}
			if n > most {
				most = n
			}
		}
	}
	return most
}

// Reach is the bytes past the page area's offset that the core's first
// handler reaches (BINARIES.md 5.6).
func Reach(core []byte) int {
	return PageReach - (even(len(core)) - ymxr.GetWord(core, coreHandlers))
}

// Fallback is the fallback pages of an effect, two a bank of handlers
// (BINARIES.md 5.6).
func Fallback(core []byte) int {
	if ymxr.GetWord(core, CoreFlagsAt)&coreDefer != 0 {
		return 4
	}
	return 2
}

// TunesEnd returns the end of the bound tunes and their sources relative
// to the first handler, at the core's field 26 (BINARIES.md 2.1, 3.1).
// Program-counter displacements are measured from there. Cores without
// the lookup or the ring have field 26 set to 0, so their reach is
// measured from the core's first byte.
func TunesEnd(core []byte, set Set, tags []byte) int {
	return arrange(core, set, 0, inOrder(set), len(set.Tunes), 0).after(core, 0)
}

// Binds is the version the tune files bind at: 10 where one of them is
// version 10, and 9 otherwise (SPEC.md 3.3.5).
func Binds(tuneFiles [][]byte) int {
	return ymxr.BindsAt(tuneFiles)
}

// CheckCore reads the core's descriptor against what this writes, and its
// flags against the switches requested: the flags word records whether the
// raster monitor is in and whether the ticks are the lean ones, and the
// file the core was read from does not.
func CheckCore(core []byte, monitor, lean bool, binds int) error {
	return checkCore(core, monitor, lean, false, false, false, binds)
}

func checkCore(core []byte, monitor, lean, pcrel, defers, maps bool, binds int) error {
	if len(core) < coreLength ||
		!bytes.Equal(coreMagic, core[coreMagicAt:coreMagicAt+4]) {
		return fmt.Errorf("not an SNDH core: no YMXS at %d", coreMagicAt)
	}
	version := ymxr.GetWord(core, coreVersionAt)
	if version != coreVersion {
		return fmt.Errorf("the core's descriptor is version %d, and this writes %d",
			version, coreVersion)
	}
	reads := ymxr.GetWord(core, coreReadsAt)
	if reads < binds {
		return fmt.Errorf("the core reads bound tunes to version %d, and this binds at %d",
			reads, binds)
	}
	flags := ymxr.GetWord(core, CoreFlagsAt)
	if monitor && flags&coreMonitor == 0 {
		return fmt.Errorf("the core's flags at %d read %d, and the raster monitor asked"+
			" for needs bit 0 set", CoreFlagsAt, flags)
	}
	if lean && flags&coreLean == 0 {
		return fmt.Errorf("the core's flags at %d read %d, and the lean tick asked for"+
			" needs bit 1 set", CoreFlagsAt, flags)
	}
	if pcrel && flags&corePcrel == 0 {
		return fmt.Errorf("the core's flags at %d read %d, and the row read through the"+
			" program counter asked for needs bit 2 set", CoreFlagsAt, flags)
	}
	if defers && flags&coreDefer == 0 {
		return fmt.Errorf("the core's flags at %d read %d, and a subtune that defers a"+
			" start needs bit 3 set", CoreFlagsAt, flags)
	}
	if maps && flags&coreMap == 0 {
		return fmt.Errorf("the core's flags at %d read %d, and a subtune that maps a"+
			" value, cuts a source or copies from frame needs bit 4 set", CoreFlagsAt, flags)
	}
	return nil
}

// Claims is the timers a tune's effects claim, a bit a timer, A to D.
func Claims(effects int) int {
	claimed := 0
	for i, timer := range timerOfEffect {
		if effects&(1<<i) != 0 {
			claimed |= 1 << timer
		}
	}
	return claimed
}

// Flag is the FLAG tag's text: '~', a letter for each timer claimed, a to
// d, and y for the YM2149.
func Flag(claimed int) string {
	text := "~"
	for timer := 0; timer < 4; timer++ {
		if claimed&(1<<timer) != 0 {
			text += string(rune('a' + timer))
		}
	}
	return text + "y"
}

// Clock is the clock tag: '!V' and the rate, the VBL, where the claims
// byte has Timer C, since the player's handler then has that timer, or
// where the VBL is asked for; 'TC' and the rate, Timer C, otherwise. A
// host calls play from that clock (BINARIES.md 5.4).
func Clock(claimed, rate int, asked Asked) (string, error) {
	if claimed&TimerC != 0 {
		if asked == AskedTimerC {
			return "", fmt.Errorf("the set claims Timer C and the clock asked for is" +
				" Timer C: the player's handler has that timer")
		}
		return ClockVBL + fmt.Sprintf("%d", rate), nil
	}
	if asked == AskedVBL {
		return ClockVBL + fmt.Sprintf("%d", rate), nil
	}
	return ClockTimerC + fmt.Sprintf("%d", rate), nil
}

const (
	clockMagic   = 0x594D5843 // YMXC
	clockMagicAt = 12
	clockCoreAt  = 16
	clockRateAt  = 18
)

// Mixed reports whether the file has mixed-rate entries at at.
func Mixed(file []byte, at int) bool {
	return at >= 0 && at <= len(file)-clockRateAt-2 && ymxr.GetLong(file, at+clockMagicAt) == clockMagic
}

// CoreAt is the core's start after the entries at at.
func CoreAt(file []byte, at int) int {
	if Mixed(file, at) {
		return at + ymxr.GetWord(file, at+clockCoreAt)
	}
	return at
}

func checkVbl(asked Asked, subtunes, rate int, mixed bool) error {
	if asked == AskedVBL && (mixed || (subtunes > 1 && rate != 50)) {
		return errors.New("-vbl requires every subtune in a set to play at 50 Hz")
	}
	return nil
}

// mixedRate is the Timer C callback rate shared by the subtunes.
func mixedRate(rates []int) (int, error) {
	fastest := 0
	for _, rate := range rates {
		fastest = max(fastest, rate)
	}
	if fastest > mostTicks {
		return 0, fmt.Errorf("mixed-rate subtunes need rates at or below %d Hz", mostTicks)
	}
	for rate := fastest; rate <= mostTicks; rate++ {
		common := true
		for _, one := range rates {
			common = common && rate%one == 0
		}
		if timer := TimerFor(rate); common && timer.Ticks == rate && exact(timer) {
			return rate, nil
		}
	}
	if fastest <= OSClock.Ticks {
		return OSClock.Ticks, nil
	}
	return mostTicks, nil
}

// Conv is the CONV tag's text before cleaning: the converter named, or
// Converter where it is blank.
func Conv(options Options) string {
	if strings.TrimSpace(options.Converter) == "" {
		return Converter
	}
	return options.Converter
}

// Tags is the tag block, 'SNDH' through 'HDNS': TITL, COMM where there is
// a composer, CONV, '##' and two digits, the clock tag and the rate, FLAG,
// each text ended by a zero byte, a pad to an even length, FRMS with a
// long a subtune, '!#SN' where the caller names them with a word a
// subtune, the name's offset from the tag's first byte, then the names
// each ended by a zero byte, a pad to an even length, TIME with a word a
// subtune, and HDNS. The '##' count is before FRMS, the names and
// TIME, since a reader sizes each by it.
func Tags(options Options, rate, n int, frames []int, claimed int) ([]byte, error) {
	return tagsOf(options, rate, n, frames, claimed, nil)
}

func tagsOf(options Options, rate, n int, frames []int, claimed int, rates []int) ([]byte, error) {
	var out bytes.Buffer
	text(&out, "SNDH")
	tag(&out, "TITL", Clean(options.Title))
	if options.Composer != "" {
		tag(&out, "COMM", Clean(options.Composer))
	}
	tag(&out, "CONV", Clean(Conv(options)))
	tag(&out, fmt.Sprintf("##%02d", n), "")
	asked := options.Asked
	if rates != nil {
		asked = AskedTimerC
	}
	clock, err := Clock(claimed, rate, asked)
	if err != nil {
		return nil, err
	}
	tag(&out, clock, "")
	tag(&out, "FLAG", Flag(claimed))
	pad(&out)
	text(&out, "FRMS")
	for i, f := range frames {
		calls := int64(f)
		if rates != nil {
			calls = (calls*int64(rate) + int64(rates[i]) - 1) / int64(rates[i])
		}
		if calls > 0xFFFFFFFF {
			return nil, fmt.Errorf("subtune %d exceeds the FRMS callback count", i+1)
		}
		out.Write([]byte{byte(calls >> 24), byte(calls >> 16), byte(calls >> 8), byte(calls)})
	}
	if options.Names != nil {
		text(&out, "!#SN")
		at := 4 + 2*n
		for _, name := range options.Names {
			out.Write([]byte{byte(at >> 8), byte(at)})
			at += len(Clean(name)) + 1
		}
		for _, name := range options.Names {
			text(&out, Clean(name))
			out.WriteByte(0)
		}
	}
	pad(&out)
	text(&out, "TIME")
	for i, f := range frames {
		native := rate
		if rates != nil {
			native = rates[i]
		}
		s := seconds(f, native)
		out.Write([]byte{byte(s >> 8), byte(s)})
	}
	text(&out, "HDNS")
	return out.Bytes(), nil
}

// seconds is the seconds that many frames last at rate frames a second,
// rounded up and at most MaxSeconds: 0 frames, a tune that repeats, is 0
// seconds, and a tune that plays once for under a second is 1.
func seconds(frames, rate int) int {
	s := (int64(frames) + int64(rate) - 1) / int64(rate)
	if s > MaxSeconds {
		return MaxSeconds
	}
	return int(s)
}

// Combine writes entries, tags, patched core, page area, subtune table,
// bound tunes and workspace. Each entry branches to the corresponding core
// entry. Bound tunes start at even addresses.
//
// Shared source tables follow the tunes, then the images. The transformation
// blocks follow the images, each distinct transformation once
// (Transformations). Patch each tune's ImageAt and BoundTransformationsAt
// relative to that tune (doc/BINARIES.md 3.1).
func Combine(core []byte, set Set, tags []byte, workspace int) ([]byte, error) {
	return combine(core, set, tags, workspace, nil,
		arrange(core, set, 0, inOrder(set), len(set.Tunes), 0), 0)
}

func combine(core []byte, set Set, tags []byte, workspace int, clock []byte, parts arrangement,
	front int) ([]byte, error) {
	tunes := set.Tunes
	entries := even(12 + len(tags))
	header := entries + len(clock)
	if entries-2 > 32767 {
		return nil, fmt.Errorf("the tag block is %d bytes, and a bra.w reaches %d",
			len(tags), 32767)
	}
	n := len(tunes)
	// The page area right after the core, within reach of the lookup
	// handlers, the core's last bytes, then the bound tunes, each on an
	// even address (5.1), and the shared sources: a player whose ticks read
	// a row through a displacement reaches 32,767 bytes
	// (68k/player/switches.S, YMXR_PCREL), and an image between them
	// would be in the way (BINARIES.md 3.1).
	at := parts.end
	// Then the images, each on a long: the reader's code appears once a
	// set of tunes that agree on what an image fixes once (DTX abi.md 1),
	// and every bound tune of that set reaches it.
	imageAt := make([]int, len(set.Images))
	for i := range imageAt {
		at = ymxr.Align(at)
		imageAt[i] = at
		at += len(set.Images[i])
	}
	// Then the transformation blocks, which frames read, each distinct
	// transformation once (Transformations).
	blockAt := make([]int, n)
	transformations, within := Transformations(set.Blocks)
	transformationsAt := 0
	if len(transformations) > 0 {
		transformationsAt = ymxr.Align(at)
		for i, one := range within {
			if one >= 0 {
				blockAt[i] = transformationsAt + one
			}
		}
		at = transformationsAt + len(transformations)
	}
	workAt := even(at)
	file := make([]byte, header+workAt+workspace)
	for entry := 0; entry < 12; entry += 4 {
		ymxr.PutWord(file, entry, braW)
		ymxr.PutWord(file, entry+2, entries-2)
	}
	copy(file[12:], tags)
	copy(file[entries:], clock)
	if front > 0 {
		behind, err := fronted(core)
		if err != nil {
			return nil, err
		}
		copy(file[header:], behind)
		// The core's table of one subtune is in the front, and init
		// writes its entry.
		ymxr.PutLong(file, header+front+coreTableAt, frontTableAt-front)
		ymxr.PutLong(file, header+front+coreWorkAt, workAt-front)
		if parts.area > 0 {
			ymxr.PutLong(file, header+front+CorePagesAt, parts.pages-front)
		}
		ymxr.PutLong(file, header+frontRoomAt, parts.room)
		// The play entry, the file's or the clock's, branches past the
		// front to the core's, so a call costs what it costs without one.
		play := 8
		if len(clock) > 0 {
			for play = entries + clockRateAt + 2; ymxr.GetWord(file, play) != braW ||
				play+2+ymxr.GetWord(file, play+2) != header+8; {
				play += 2
			}
		}
		ymxr.PutWord(file, play+2, header+front+8-play-2)
	} else {
		copy(file[header:], core)
	}
	ymxr.PutLong(file, header+coreTableAt, parts.table)
	ymxr.PutLong(file, header+coreWorkAt, workAt)
	if parts.area > 0 {
		ymxr.PutLong(file, header+CorePagesAt, parts.pages)
	}
	ymxr.PutWord(file, header+parts.table, n)
	for i, table := range set.sources.tables {
		copy(file[header+parts.tables[i]:], table)
	}
	copy(file[header+transformationsAt:], transformations)
	for i := range imageAt {
		copy(file[header+imageAt[i]:], set.Images[i])
	}
	for i, offset := range parts.tunes {
		ymxr.PutLong(file, header+parts.table+2+4*i, offset)
		tune := file[header+offset:]
		copy(tune, tunes[i][:set.TuneBytes(i)])
		index := BoundIndex(ymxr.GetWord(tune, 4))
		for j, table := range set.sources.of(i) {
			entry := index + 4*j
			counted := ymxr.GetLong(tune, entry) & ymxr.Counted
			ymxr.PutLong(tune, entry, (parts.tables[table]-offset)|counted)
		}
		if len(imageAt) > 0 {
			// The bound tune reaches its image from its first byte, and
			// the images are after it.
			ymxr.PutLong(tune, ImageAt, imageAt[set.Image[i]]-offset)
		}
		if blockAt[i] > 0 {
			ymxr.PutLong(tune, BoundTransformationsAt, blockAt[i]-offset)
		}
		if front > 0 {
			words := file[header+offset-frontWords:]
			ymxr.PutWord(words, 0, set.Periods[i])
			if parts.copied[i] {
				ymxr.PutWord(words, 2, ymxr.Align(set.TuneBytes(i))/4)
			}
		}
	}
	return file, nil
}

func even(at int) int {
	return at + (at & 1)
}

// tag writes one text tag: the name, the text, a zero byte.
func tag(out *bytes.Buffer, name, said string) {
	text(out, name)
	text(out, said)
	out.WriteByte(0)
}

// text writes a text one byte a character, as the tags have them.
func text(out *bytes.Buffer, said string) {
	for _, r := range said {
		out.WriteByte(byte(r))
	}
}

// pad writes a zero byte where the block's length is odd.
func pad(out *bytes.Buffer) {
	if out.Len()&1 != 0 {
		out.WriteByte(0)
	}
}

// Clean is the printable ASCII of a text: a title comes out of a dump's
// header, which accepts any bytes.
func Clean(said string) string {
	out := make([]rune, 0, len(said))
	for _, c := range said {
		if c >= 0x20 && c < 0x7F {
			out = append(out, c)
		}
	}
	return string(out)
}

// chosen is the core the switches select, and with Link that core linked
// for the blocks the set needs (doc/LINKER.md).
func chosen(options Options, pcrel, defers, maps bool, tunes []ymxr.File) ([]byte, error) {
	name := binaries.Named(options.Monitor, options.Lean, pcrel, defers, maps, options.Callbacks,
		options.Buffered)
	core, err := binaries.Read(name)
	if err != nil || !options.Link || !Links(defers, maps) {
		return core, err
	}
	table, err := CarriedPieces(name)
	if err != nil {
		return nil, err
	}
	return Link(core, table, BlocksOf(tunes))
}
