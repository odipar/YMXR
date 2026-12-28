package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"math/bits"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// An SNDH file made from tune files (doc/BINARIES.md 3). Any SNDH host can
// play it, and Program makes a program of it. The file has, in this
// order: the three entries of an SNDH file, the tags, the player core, the
// subtune table, the bound tunes, each at an even address, and the workspace.
// The workspace is two bytes larger than needed, because init rounds its
// address up to a multiple of four.
//
// This is the descriptor of the core, with offsets from the first byte of the
// core:
//
//	offset  bytes  what it is
//	0       12     three bra.w, to init, exit and play
//	12      4      YMXS
//	16      2      the version of the descriptor, 1
//	18      2      the version of the bound tunes that the core reads
//	20      2      YMXR_FIXED, the bytes of the workspace before the
//	               state block
//	22      2      flags: the features of the core, below
//	24      2      the offset of the core's state byte
//	26      2      the offset of the first handler, from which the reach
//	               is measured
//	28      4      the offset of the subtune table, written here
//	32      4      the offset of the workspace, written here
//	36      4      only with the lookup: the offset of the page area,
//	               written here

// MaxSubtunes is the highest number of subtunes, since the '##' tag has two
// digits.
const MaxSubtunes = ymxr.MaxSubtunes

// MaxSeconds is the longest length in a TIME tag, which has a word for it.
const MaxSeconds = 65535

// The fields of the core's descriptor.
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
	// CorePagesAt is the offset of the page area, in the descriptor of a core
	// with the lookup (BINARIES.md 2.2, 3.1). It is 0 if the file does not
	// have such an area.
	CorePagesAt = 36
)

// coreMonitor is bit 0 of the flags: the core has the raster monitor
// (doc/performance.md).
const coreMonitor = 1

// coreLean is bit 1 of the flags: a tick does not lower the interrupt level
// and does not write an end of interrupt (doc/performance.md).
const coreLean = 2

// corePcrel is bit 2 of the flags: a tick reads its row relative to the
// program counter (YMXR_PCREL=1, doc/performance.md). This only reaches
// 32,767 bytes, so all tunes of the file must be within that distance
// (BINARIES.md 5.5).
const corePcrel = 4

// coreDefer is bit 3 of the flags: the core has the deferred start
// (YMXR_DEFER=1, doc/performance.md). A tune needs it if bit 4 of its effects
// used is set (SPEC.md 3.3).
const coreDefer = 8

// coreMap is bit 4 of the flags: the core has the lookup (YMXR_MAP=1), for
// transformations, cuts and copy from frame. It reads bound tunes of versions
// 7 to 11 (SPEC.md 1.10, 1.11, 3.3).
const coreMap = 16

// CoreLazy is bit 5 of the flags, which was only set in release 0.26.0, in a
// core that claims timers late (doc/lazy.md). In later releases it is 0, and
// every core reads the claim list (doc/claims.md 4.4).
const CoreLazy = 32

// CoreCallbacks is bit 6 of the flags: the core has callbacks
// (YMXR_CALLBACKS=1), with space for a jmp after the rte of each handler
// (BINARIES.md 2.11).
const CoreCallbacks = 64

// CoreBuffered is bit 7 of the flags: the core prepares frames in a ring of
// slots (YMXR_BUFFERED=1). The host calls advance for this, and init returns
// its address (BINARIES.md 2.12).
const CoreBuffered = 128

// CoreFrameAt is where a buffered core records the size of its largest frame,
// a word. In a core with the lookup the offset of the page area is here, so
// there it is at 40.
const CoreFrameAt = 36

// FrameAt returns that place for a core with these flags.
func FrameAt(flags int) int {
	if flags&16 != 0 {
		return CoreFrameAt + 4
	}
	return CoreFrameAt
}

// The values of G, the time in MFP cycles by which the start of play can
// move, for a subtune with effects and for one that also syncs a voice. They
// were measured over four frames with a host on the VBL or on Timer C (#473,
// decision 12).
const (
	GEffects = 102
	GSyncs   = 506
)

// G returns the value of G for a subtune, counted from 0, of the file whose
// core begins at core (#473, decision 12). It is 0 without effects, since the
// subtune then does not use a timer. The effects are bits 0 to 3 of byte 8 of
// the bound tune, and the sync is bit 7 of byte 10.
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

// The parts of S, the size of a slot of a subtune (#473, decision 29). They
// have the values of equates.S: SB_FRAME, for the start and the end of every
// slot; SB_END, the smallest size, which is that of the frame that ends a
// tune; SB_SYNC, for the writes of a sync; SB_CLAIMS, for a claim list, with
// eight entries; FX_COPY, for the writes of copy from frame, on a core with
// the lookup; and FX_NEAR, for the tests of events near the start of a frame,
// if G is not 0.
const (
	SlotFrame  = 40
	SlotEnd    = 42
	SlotSync   = 78
	SlotClaims = 52
	SlotCopy   = 244
	SlotNear   = 48
)

// The longest code of an effect in a slot, for the buffered cores: without
// the lookup, with it and ticks relative to the program counter, and with it
// and ticks with an absolute address. Each comes without the deferred start
// and with it.
var (
	longest            = [16]int{86, 86, 86, 86, 86, 86, 86, 86, 96, 96, 96, 96, 96, 96, 96, 96}
	longestDefer       = [16]int{86, 98, 86, 98, 86, 98, 86, 98, 96, 104, 96, 104, 96, 104, 96, 104}
	longestMap         = [16]int{98, 98, 98, 98, 156, 156, 156, 156, 108, 108, 108, 108, 166, 166, 166, 166}
	longestDeferMap    = [16]int{98, 106, 98, 188, 156, 206, 156, 230, 108, 116, 108, 188, 166, 216, 166, 240}
	longestAbsMap      = [16]int{104, 104, 104, 104, 174, 174, 174, 174, 114, 114, 114, 114, 184, 184, 184, 184}
	longestAbsDeferMap = [16]int{104, 112, 104, 206, 174, 230, 174, 254, 114, 122, 114, 206, 184, 240, 184, 264}
)

// Longest returns the longest code of an effect in a slot, for a buffered
// core with these flags. It is the table ymxr_sbe of the core, with 16 words.
// The index has bit 0 for the deferred start, bit 1 for the lookup and bit 2
// for cuts, which are bits 4 to 6 of the effects used, and bit 3 for a sync,
// which is bit 7 of byte 10. The raster monitor and callbacks do not change
// the lengths.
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

// Slot returns S, the size of a slot of a subtune, for a buffered core with
// these flags (#473, decision 29; BINARIES.md 2.12). effects is byte 8 of the
// bound tune, and sync is byte 10. It is the sum of the parts above that the
// subtune needs, with the longest code for each of its effects, and at least
// the size of the last frame. Init of the core calculates the same (buffer.S,
// ymxr_bslot).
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

// SlotOf returns S of a subtune, counted from 0, of the file whose core
// begins at core, with the value of G that a program uses for it.
func SlotOf(bytes []byte, core, subtune int) int {
	table := core + ymxr.GetLong(bytes, core+coreTableAt)
	tune := core + ymxr.GetLong(bytes, table+2+4*subtune)
	return Slot(ymxr.GetWord(bytes, core+CoreFlagsAt), int(bytes[tune+8]),
		int(bytes[tune+10]), G(bytes, core, subtune))
}

// LargestSlot returns the largest S of the subtunes of a file, from which a
// program calculates the size of its ring (BINARIES.md 4.11).
func LargestSlot(bytes []byte, core, subtunes int) int {
	largest := 0
	for i := 0; i < subtunes; i++ {
		largest = max(largest, SlotOf(bytes, core, i))
	}
	return largest
}

// pcrelReach is how far from the first handler a bound tune can end, if the
// ticks read relative to the program counter.
const pcrelReach = 32767

// braW is the first word of a bra.w.
const braW = 0x6000

// WorkRounding is the number of bytes that the workspace has more than the
// player needs. The player uses it at a multiple of four, but an SNDH host
// only loads the file at an even address, so init can round the address up by
// two.
const WorkRounding = 2

// Converter is the text of the CONV tag if the caller does not select one:
// the player, and the tool that writes its tune files.
const Converter = "YMXR (ym-to-ymxr)"

// timerOfEffect has the timer of each effect, 0 to 3 for A to D. Effects 0 to
// 3 use Timers A, D, B and C.
var timerOfEffect = [4]int{0, 3, 1, 2}

// TimerC is the bit of Timer C in the byte of claimed timers, which has a bit
// for each of A to D.
const TimerC = 1 << 2

// ClockTimerC and ClockVBL are the two names of the clock tag, for Timer C
// and the VBL.
const (
	ClockTimerC = "TC"
	ClockVBL    = "!V"
)

// Ticks selects how the ticks of the core read a row (BINARIES.md 2.1). With
// Chosen, a tool uses the program counter if all tunes are within reach
// (BINARIES.md 5.5), and an absolute address if not. With Pcrel, tunes out of
// reach are an error. With Absolute, it is always an absolute address.
type Ticks int

// The three choices.
const (
	Chosen Ticks = iota
	Pcrel
	Absolute
)

// Asked is the clock that the caller selects for the tags: the one that
// follows from the tunes and the core, the VBL, or Timer C (tools.md 12.1).
type Asked int

// The three choices.
const (
	AskedChosen Asked = iota
	AskedVBL
	AskedTimerC
)

// Options has the texts of the tags and the choice of the core. Composer can
// be empty, and so can Names, which has a name for each subtune. If Converter
// is blank, the CONV tag has the default text. Monitor, Lean and Ticks select
// the core. Fill selects the claims for the implicit timers (doc/claims.md
// 4.3).
type Options struct {
	Title     string
	Composer  string
	Converter string
	Names     []string
	Monitor   bool
	Lean      bool
	Ticks     Ticks
	Asked     Asked
	// Link links the core with only the blocks that the set needs
	// (doc/LINKER.md).
	Link bool
	Fill ymxr.Fill
	// Callbacks selects a core with callbacks (BINARIES.md 2.11).
	Callbacks bool
	// Buffered selects a core with the ring of slots (BINARIES.md 2.12).
	Buffered bool
	// Bank is the resident bank for a host player, or nil.
	Bank *Bank
	// Program selects an SNDH file for inside a program. That has a clock for
	// each subtune (BINARIES.md 4.15), so subtunes with different rates can
	// use Timer C for an effect.
	Program bool
}

// Of returns an SNDH file with these tune files as its subtunes, in this
// order. The core has the deferred start or the lookup if a subtune needs it.
func Of(tuneFiles [][]byte, options Options) ([]byte, error) {
	return around(nil, tuneFiles, options)
}

// With does the same with this core.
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
			return nil, errNoRate(i)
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
	if n > 1 && (mixed || rates[0] != 50) && !options.Program {
		if claimed&TimerC != 0 {
			return nil, errors.New("a set with a non-50 Hz subtune needs Timer C" +
				" for playback and a subtune claims it for an effect")
		}
	}
	// The tunes are bound as a set, so tunes with the same kind of table
	// share one image, and the code of its reader is in the file once (DTX
	// abi.md 1, doc/BINARIES.md 1.4).
	loops := 0
	if named == nil {
		loops = ChosenLoops(options, defers, read)
	}
	set, err := BindClaims(tuneFiles, lists, loops)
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
	// The core is that of the caller, or the one that the options select. The
	// latter reads relative to the program counter, unless a tune is out of
	// reach (BINARIES.md 5.5).
	pcrel := options.Ticks != Absolute
	core := named
	if core != nil && options.Ticks == Chosen {
		// with a core of the caller, its flags mark the ticks that it has
		pcrel = ymxr.GetWord(core, CoreFlagsAt)&corePcrel != 0
	}
	if core == nil {
		core, err = chosen(options, pcrel, defers, maps, read, loops)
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
	// A front writes the period of the subtune into the reader. Tunes with
	// different periods can then share one reader for each variant and unit.
	parts, fronts := place(core, set, one, len(front))
	if pcrel && parts.after(core, fronts) > pcrelReach {
		if near, fits := roomed(core, one, len(front)); fits {
			parts, fronts = near, len(front)
		} else if named == nil && options.Ticks == Chosen {
			pcrel = false
			core, err = chosen(options, false, defers, maps, read, loops)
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
		// This core reads the rows of a source relative to the program
		// counter, so every source must end within reach of the handlers
		// (BINARIES.md 5.5).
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

// errNoRate is the error for a subtune, counted from 0, with a rate of 0.
func errNoRate(subtune int) error {
	return fmt.Errorf("subtune %d plays at 0 Hz: an SNDH file records a rate of 1 Hz or more",
		subtune+1)
}

// place returns the layout of a set in which the subtunes stay where the file
// has them, and the size of the front. A front is only used if with it the
// set needs fewer readers, and otherwise the size is 0.
func place(core []byte, set, one Set, front int) (arrangement, int) {
	if len(one.Images) < len(set.Images) {
		return arrange(core, one, front, inOrder(one), len(one.Tunes), 0), front
	}
	return arrange(core, set, 0, inOrder(set), len(set.Tunes), 0), 0
}

// errBufferedLean is the error for -buffered together with -lean.
var errBufferedLean = errors.New("-buffered is built without the lean ticks: -lean" +
	" names another core")

// errPitch is the error for a feature that the core with the pitch table does
// not have.
var errPitch = errors.New("a tune with pitch tables plays only on the plain core: its" +
	" subtunes and the options cannot have mappings, cuts, copy from frame, deferred" +
	" starts, lean ticks, the monitor, callbacks or the ring")

// errPitchSet is the error for a set in which only some tunes have pitch
// tables. The core with the pitch table reads one version of the bound tune.
var errPitchSet = errors.New("a file with pitch tables has them in every subtune, and one" +
	" of these tunes has none")

// errPitchHost is the error for a host player or a host tune with pitch tables.
// The memory that a host reserves for a tune does not include the pitch area.
var errPitchHost = errors.New("a tune with pitch tables does not play on a host player")

// needsPitch reports whether one of the tunes has pitch tables (SPEC.md 9).
// The core for these plays every subtune of the file.
func needsPitch(tunes []ymxr.File) bool {
	for _, tune := range tunes {
		if ymxr.HasPitch(tune.Effects) {
			return true
		}
	}
	return false
}

// needsDefer reports whether the tune needs a core with the deferred start.
func needsDefer(tune ymxr.File) bool {
	return tune.Effects&ymxr.Defers != 0
}

// needsMap reports whether the tune needs a core with the lookup, which is
// also for cuts and copy from frame.
func needsMap(tune ymxr.File) bool {
	return tune.Effects&(ymxr.Maps|ymxr.Cuts|ymxr.Copies) != 0
}

// checkArea returns an error if the page area of the set does not fit within
// the reach of a page read, even with only the fallback pages.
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

// The size of a page, and what the page area has more than its pages and
// tables: the pages of an effect begin at a fixed offset from a multiple of
// 256, for which up to 255 bytes are skipped (BINARIES.md 3.1). PageReach is
// how far a tick can read a page, with a displacement of a signed word
// (68k/player/lookup_ticks.S, LKEY).
const (
	PageBytes = 256
	PageSpan  = 255
	PageReach = 32767
)

// Area returns the size of the page area: the largest that a subtune needs,
// as far as it fits within reach of the first handler (AreaOf; BINARIES.md
// 3.1, 5.6). It is 0 for a core without the lookup, and -1 if not even the
// fallback pages of a subtune fit.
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

// Reach returns how many bytes of the page area are within reach of the first
// handler of the core (BINARIES.md 5.6).
func Reach(core []byte) int {
	return PageReach - (even(len(core)) - ymxr.GetWord(core, coreHandlers))
}

// Fallback returns the number of fallback pages for an effect: two for each
// bank of handlers (BINARIES.md 5.6).
func Fallback(core []byte) int {
	if ymxr.GetWord(core, CoreFlagsAt)&coreDefer != 0 {
		return 4
	}
	return 2
}

// TunesEnd returns the end of the bound tunes with their sources, as the
// distance from the first handler, which is the field at 26 of the core
// (BINARIES.md 2.1, 3.1). The program counter of a tick is there or further
// on. In a core without the lookup and without the ring this field is 0, and
// the distance is from the first byte of the core.
func TunesEnd(core []byte, set Set, tags []byte) int {
	return arrange(core, set, 0, inOrder(set), len(set.Tunes), 0).after(core, 0)
}

// Binds returns the version of these tune files as a set: 11 if a tune has
// cuts, otherwise 10 if a tune has transformations, and otherwise 9. For a
// tune of version 12 or higher, the effects used mark this (tools.md 11.1).
func Binds(tuneFiles [][]byte) int {
	return ymxr.BindsAt(tuneFiles)
}

// CheckCore checks the descriptor of a core, that it can read tunes of this
// version, and that it has the raster monitor and lean ticks if these are
// selected. What it has is in the flags of the core, and not in the name of
// the file.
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

// OneTimer reports whether a program plays these tunes with lean ticks
// without -lean: one of them uses a timer, and none uses two or more
// (tools.md 13.1). A lean tick cannot be interrupted, so with several timers
// the ticks of the others would wait for it. For tunes without effects the
// lean core is a little larger. An error in a tune file is for Of, which
// reads all of it.
func OneTimer(tuneFiles [][]byte) bool {
	most := 0
	for _, tune := range tuneFiles {
		if len(tune) > ymxr.EffectsAt {
			most = max(most, bits.OnesCount8(tune[ymxr.EffectsAt]&0x0F))
		}
	}
	return most == 1
}

// Claims returns the timers of a tune with these effects, a bit for each of A
// to D.
func Claims(effects int) int {
	claimed := 0
	for i, timer := range timerOfEffect {
		if effects&(1<<i) != 0 {
			claimed |= 1 << timer
		}
	}
	return claimed
}

// Flag returns the text of the FLAG tag: '~', a letter a to d for each timer,
// and y for the YM2149.
func Flag(claimed int) string {
	text := "~"
	for timer := 0; timer < 4; timer++ {
		if claimed&(1<<timer) != 0 {
			text += string(rune('a' + timer))
		}
	}
	return text + "y"
}

// Clock returns the clock tag, which sets when the host calls play
// (BINARIES.md 5.4). It is Timer C, 'TC' and the rate, unless the tunes use
// Timer C or the caller selects the VBL. Then it is the VBL, '!V' and the
// rate.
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

// Mixed reports whether the file has, at at, the entries for subtunes with
// different rates.
func Mixed(file []byte, at int) bool {
	return at >= 0 && at <= len(file)-clockRateAt-2 && ymxr.GetLong(file, at+clockMagicAt) == clockMagic
}

// CoreAt returns the start of the core, after the entries at at.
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

// mixedRate returns the rate at which Timer C calls the clock entry for
// subtunes with different rates. If Timer C can exactly make a rate that is a
// multiple of all of them, it is that. Otherwise it is 200 or 400 calls a
// second, and the clock entry counts when each frame is due.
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

// Conv returns the text of the CONV tag before cleaning: that of the options,
// or Converter if it is blank after cleaning.
func Conv(options Options) string {
	if blank(options.Converter) {
		return Converter
	}
	return options.Converter
}

// Comm returns the text of the COMM tag before cleaning: that of the options.
// It is empty for a file without this tag, if that text is blank after
// cleaning.
func Comm(options Options) string {
	if blank(options.Composer) {
		return ""
	}
	return options.Composer
}

// Named returns the title or the name of a subtune in a tag, before cleaning:
// this text, or (untitled) if it is blank after cleaning (doc/BINARIES.md
// 3.2).
func Named(said string) string {
	if blank(said) {
		return "(untitled)"
	}
	return said
}

// blank reports whether a tag with this text would be empty or have only
// spaces.
func blank(said string) bool {
	return ymxr.Strip(Clean(said)) == ""
}

// Tags returns the tags, from 'SNDH' to 'HDNS'. They are TITL, COMM if there
// is a composer, CONV, '##' with two digits, the clock tag with the rate,
// FLAG, FRMS with a long for each subtune, '!#SN' if the subtunes have names,
// and TIME with a word for each subtune. '!#SN' has a word for each subtune,
// the offset of its name from the start of the tag, and then the names. A text
// ends with a zero byte, and FRMS, TIME and HDNS are at even addresses. '##'
// comes before FRMS, the names and TIME, because a reader needs the number of
// subtunes to find the length of these.
func Tags(options Options, rate, n int, frames []int, claimed int) ([]byte, error) {
	return tagsOf(options, rate, n, frames, claimed, nil)
}

func tagsOf(options Options, rate, n int, frames []int, claimed int, rates []int) ([]byte, error) {
	var out bytes.Buffer
	text(&out, "SNDH")
	tag(&out, "TITL", Clean(Named(options.Title)))
	if composer := Comm(options); composer != "" {
		tag(&out, "COMM", Clean(composer))
	}
	tag(&out, "CONV", Clean(Conv(options)))
	tag(&out, fmt.Sprintf("##%02d", n), "")
	asked := options.Asked
	if rates != nil && claimed&TimerC == 0 {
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
			at += len(Clean(Named(name))) + 1
		}
		for _, name := range options.Names {
			text(&out, Clean(Named(name)))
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

// seconds returns the length of this many frames in seconds, rounded up, and
// at most MaxSeconds. A tune that repeats has 0 frames here, and so 0
// seconds. A tune that plays once has at least 1.
func seconds(frames, rate int) int {
	s := (int64(frames) + int64(rate) - 1) / int64(rate)
	if s > MaxSeconds {
		return MaxSeconds
	}
	return int(s)
}

// Combine returns the complete file from its parts: the entries, the tags,
// the core with its offsets, the page area, the subtune table, the bound
// tunes, each at an even address, the shared sources, the images, the
// transformation blocks, and the workspace. An entry branches to the same
// entry of the core. The offsets of the image and the transformation block in
// each bound tune are written here, relative to that tune (doc/BINARIES.md
// 3.1).
func Combine(core []byte, set Set, tags []byte, workspace int) ([]byte, error) {
	return combine(core, set, tags, workspace, nil,
		arrange(core, set, 0, inOrder(set), len(set.Tunes), 0), 0)
}

func combine(core []byte, set Set, tags []byte, workspace int, clock []byte, parts arrangement,
	front int) ([]byte, error) {
	tunes := set.Tunes
	entries := even(12 + len(tags))
	header := entries + len(clock)
	farthest := entries - 2
	if len(clock) == 0 {
		farthest += front // the play entry branches over the front (below)
	}
	if farthest > 32767 {
		if entries-2 <= 32767 {
			return nil, fmt.Errorf("the play entry branches %d bytes, over the tag block and"+
				" the front, and a bra.w reaches %d", farthest, 32767)
		}
		return nil, fmt.Errorf("the tag block is %d bytes, and a bra.w reaches %d",
			len(tags), 32767)
	}
	n := len(tunes)
	// The page area is directly after the core, within reach of the lookup
	// handlers, which are the last part of the core. After it come the bound
	// tunes, each at an even address (BINARIES.md 5.1), and the shared
	// sources. The images are not between them, because ticks that read
	// relative to the program counter only reach 32,767 bytes
	// (68k/player/switches.S, YMXR_PCREL; BINARIES.md 3.1).
	at := parts.end
	// Then the images, each at a multiple of four. All tunes with the same
	// kind of table use the same image, so the code of its reader is there
	// once (DTX abi.md 1).
	imageAt := make([]int, len(set.Images))
	for i := range imageAt {
		at = ymxr.Align(at)
		imageAt[i] = at
		at += len(set.Images[i])
	}
	// Then the transformation blocks, which only frames read. Each different
	// transformation is there once.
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
		// The core only sees a table of one subtune. This table is in the
		// front, and init writes its entry.
		ymxr.PutLong(file, header+front+coreTableAt, frontTableAt-front)
		ymxr.PutLong(file, header+front+coreWorkAt, workAt-front)
		if parts.area > 0 {
			ymxr.PutLong(file, header+front+CorePagesAt, parts.pages-front)
		}
		ymxr.PutLong(file, header+frontRoomAt, parts.room)
		// The play entry of the file branches directly to that of the core,
		// past the front, so a call costs the same as without one.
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
			// the offset of the image, from the first byte of the bound tune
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

// tag writes a tag with a text: the name, the text and a zero byte.
func tag(out *bytes.Buffer, name, said string) {
	text(out, name)
	text(out, said)
	out.WriteByte(0)
}

// text writes a text with one byte for each character, as in the tags.
func text(out *bytes.Buffer, said string) {
	for _, r := range said {
		out.WriteByte(byte(r))
	}
}

// pad writes a zero byte if the length is odd.
func pad(out *bytes.Buffer) {
	if out.Len()&1 != 0 {
		out.WriteByte(0)
	}
}

// Clean returns only the printable ASCII characters of a text. A title can
// come from the header of a dump, which can have any bytes.
func Clean(said string) string {
	out := make([]rune, 0, len(said))
	for _, c := range said {
		if c >= 0x20 && c < 0x7F {
			out = append(out, c)
		}
	}
	return string(out)
}

// ChosenLoops returns the effects with a handler for each row of a short loop
// in the core that chosen returns for these tunes (LoopsOf). It is 0 for a
// complete core, and for one with deferred starts or with the ring, which does
// not have these handlers.
func ChosenLoops(options Options, defers bool, tunes []ymxr.File) int {
	if !options.Link || defers || options.Buffered {
		return 0
	}
	return LoopsOf(tunes)
}

// chosen returns the core that the options select, and with Link the same
// core with only the blocks that the set needs (doc/LINKER.md). loops is the
// result of ChosenLoops.
func chosen(options Options, pcrel, defers, maps bool, tunes []ymxr.File,
	loops int) ([]byte, error) {
	if needsPitch(tunes) {
		if options.Monitor || options.Lean || !pcrel || defers || maps || options.Callbacks ||
			options.Buffered {
			return nil, errPitch
		}
		for _, tune := range tunes {
			if !ymxr.HasPitch(tune.Effects) {
				return nil, errPitchSet
			}
		}
		return binaries.Read(binaries.Pitch)
	}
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
	return Link(core, table, BlocksOf(tunes, loops, options.Buffered))
}
