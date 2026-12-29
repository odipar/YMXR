package sndh

// Finds the frames in which a buffered core is wrong about a timer, so that a
// tool can warn about them (#473, decision 17).
//
// A buffered core prepares a frame before it is played. If the code of the
// frame depends on whether a timer runs, it cannot read the timer, because
// that only shows the state now. It reads a model instead, which calculates
// when a source that plays once will stop its timer (buffered.md). The model
// follows a source from its start, and again from every row that changes the
// timer.
//
// This program plays a subtune twice without a 68000, frame by frame:
//
// - The plain player has the timers as SPEC.md 4 and 5.1 define them, tick by
//   tick, with the MFP model of the rig. The calls of play are L MFP cycles
//   apart. A tick at the same time as a call comes after it.
// - The buffered player has the record of each effect, as advance of the core
//   calculates it. The routines of the core have their names in the comments
//   below.
//
// A read counts in the same way as in the -ticked check of the rig. For each
// effect whose timer the tune has claimed, it is the first access of a
// frame's code to the prescaler select, if that access is a read. It is wrong
// if one of the two players has a running timer and the other does not.
//
// One read is not counted. When a row changes the cut of a source that was
// just started, the core can postpone the decision until play, which looks at
// the real timer (buffer.S, ymxr_bxhead). The next access of the frame is
// then its first.
//
// The run has at least 3,000 frames, and at least the first pass and one pass
// of the loop. A tool that writes a file with a buffered core prints a
// warning for each subtune with wrong reads. The file is the same as without
// the warning (tools.md 7.2, 12.5, 13.1).

import (
	"bytes"
	"fmt"
	"math"
	"math/bits"
	"slices"
	"sort"
	"strings"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// TickedFrames is the least number of frames of a run, as in the rig.
const TickedFrames = 3000

// tickedListed is how many frames a warning lists. After these it only has
// the number of the others.
const tickedListed = 5

// VBLLength is the time between two VBLs of a PAL display, in units of
// 1/65,536 MFP cycle: 49,100 and 15,729/65,536 cycles (BINARIES.md 4.11).
const VBLLength = 49100*65536 + 15729

// LengthOf returns the default length of a frame at this rate, L0, in units
// of 1/65,536 MFP cycle: 2,457,600 cycles divided by the rate, rounded down.
func LengthOf(rate int) int64 {
	return int64(ymxr.MFP) * 65536 / int64(rate)
}

// EffectTimers has the letter of the timer of each effect.
var EffectTimers = [4]string{"A", "D", "B", "C"}

// TickedCore has the features of the core that matter here: the lookup
// (Mapped), the deferred start (Defers), and for each effect, as bit i of a
// mask, whether the core has its code for mappings, cuts and deferred starts,
// and the test of the timer in a row that sets a count and a prescaler (Rate,
// the blocks ratesync0 to ratesync3 of doc/LINKER.md).
type TickedCore struct {
	Mapped, Defers        bool
	Map, Cut, Defer, Rate int
}

// CarriedCore returns a complete core, with the code of every effect.
func CarriedCore(mapped, defers bool) TickedCore {
	return TickedCore{Mapped: mapped, Defers: defers, Map: 0xF, Cut: 0xF, Defer: 0xF,
		Rate: 0xF}
}

// LinkedCore returns the core that is linked for these tunes, with only the
// code that they need (BlocksOf).
func LinkedCore(mapped, defers bool, tunes []ymxr.File) TickedCore {
	core := TickedCore{Mapped: mapped, Defers: defers}
	for _, tune := range tunes {
		for i := 0; i < 4; i++ {
			if tune.Effects&(1<<i) == 0 {
				continue
			}
			if CutsOf(tune, i) {
				core.Cut |= 1 << i
				core.Map |= 1 << i
			}
			if ymxr.HasMapping(tune.Effects) && tune.Mapping(i) >= 0 &&
				sets(tune, tune.Mapping(i), 0) {
				core.Map |= 1 << i
			}
			if tune.Effects&ymxr.Defers != 0 && sets(tune, ymxr.Effect+4*i+2, ymxr.Deferred) {
				core.Defer |= 1 << i
			}
		}
	}
	blocks := BlocksOf(tunes, 0, true)
	for i := 0; i < 4; i++ {
		if slices.Contains(blocks, fmt.Sprintf("ratesync%d", i)) {
			core.Rate |= 1 << i
		}
	}
	return core
}

// TickedRead is a wrong read: the frame, from 0, and the effect.
type TickedRead struct {
	Frame, Effect int
}

// TickedRun is the result of a run: the number of reads, and the wrong ones.
type TickedRun struct {
	Reads     int
	Otherwise []TickedRead
}

// TickedFramesOf returns the number of frames to run for a tune: at least
// TickedFrames, and at least the first pass and one pass of the loop.
func TickedFramesOf(tune ymxr.File) int {
	pass := 2*tune.Table.Rows() - tune.Table.Repeat()
	if pass > TickedFrames {
		return pass
	}
	return TickedFrames
}

// Ticked runs the first frames of a tune on this core. length is the length
// of a frame in units of 1/65,536 MFP cycle. It returns false if a row starts
// a source or selects a cut that the file does not have, or has a reserved
// target (SPEC.md 2.1).
func Ticked(tune ymxr.File, length int64, core TickedCore, frames int) (TickedRun, bool) {
	song, ok := songOf(tune)
	if !ok {
		return TickedRun{}, false
	}
	plain := newPlain(song, length)
	model := newFollowing(song, length, core, plain)
	var run TickedRun
	for f := 0; f < frames; f++ {
		row := -1
		if !(f >= song.rows && song.rows == song.repeat) {
			if f < song.rows {
				row = f
			} else {
				row = song.repeat + (f-song.rows)%(song.rows-song.repeat)
			}
		}
		model.frame(int64(f), row, plain.switches)
		for e := 0; e < 4; e++ {
			first := model.first[e]
			if !plain.claimed(e) || first < 0 {
				continue
			}
			run.Reads++
			if (first&7 != 0) != (plain.timers.mode[e] != 0) {
				run.Otherwise = append(run.Otherwise, TickedRead{Frame: f, Effect: e})
			}
		}
		plain.step()
	}
	return run, true
}

// TickedWarning returns the text of the warning for these reads, or ""
// without any. It has each timer with wrong reads and their frames.
func TickedWarning(reads []TickedRead) string {
	if len(reads) == 0 {
		return ""
	}
	var timers []string
	for e := 0; e < 4; e++ {
		var frames []int
		for _, read := range reads {
			if read.Effect == e && (len(frames) == 0 || frames[len(frames)-1] != read.Frame) {
				frames = append(frames, read.Frame)
			}
		}
		if len(frames) == 0 {
			continue
		}
		timers = append(timers, "Timer "+EffectTimers[e]+" in "+listed(frames))
	}
	return "the buffered core's model of the ticks answers reads of a select otherwise" +
		" than the timer: " + strings.Join(timers, "; ")
}

// listed returns "frame F" or "frames F1, F2 and F3". It has the first five,
// and then "and N more".
func listed(frames []int) string {
	if len(frames) == 1 {
		return fmt.Sprintf("frame %d", frames[0])
	}
	var out strings.Builder
	out.WriteString("frames ")
	shown := min(len(frames), tickedListed)
	for i := 0; i < shown; i++ {
		if i > 0 {
			if i == shown-1 && shown == len(frames) {
				out.WriteString(" and ")
			} else {
				out.WriteString(", ")
			}
		}
		fmt.Fprintf(&out, "%d", frames[i])
	}
	if shown < len(frames) {
		fmt.Fprintf(&out, " and %d more", len(frames)-shown)
	}
	return out.String()
}

// TickedWarnings returns the warnings for these subtunes, whose claims are
// already filled in, on a buffered core. lengths[i] has the lengths that a
// frame of subtune i can have. There is a line for each subtune with a wrong
// read at any of these. If there are several subtunes, the line begins with
// "tune N: ".
func TickedWarnings(tunes []ymxr.File, lengths [][]int64, core TickedCore) []string {
	var out []string
	for i, tune := range tunes {
		var all []TickedRead
		for _, length := range lengths[i] {
			if run, ok := Ticked(tune, length, core, TickedFramesOf(tune)); ok {
				all = append(all, run.Otherwise...)
			}
		}
		sort.SliceStable(all, func(a, b int) bool {
			if all[a].Frame != all[b].Frame {
				return all[a].Frame < all[b].Frame
			}
			return all[a].Effect < all[b].Effect
		})
		said := TickedWarning(all)
		if said == "" {
			continue
		}
		if len(tunes) > 1 {
			said = fmt.Sprintf("tune %d: %s", i+1, said)
		}
		out = append(out, said)
	}
	return out
}

// Warnings returns the warnings for an SNDH file, or for a program with that
// file in it if prg is not nil: those of the load (LoadWarnings), and with a
// buffered core those of the ticks. It is an error if a subtune cannot be
// read.
//
// The length of a frame depends on the clock (BINARIES.md 4.11). In an SNDH
// file it is L0 for the rate. A program sets it: to that of the VBL or of the
// frame timer, or both are tried if the display selects the clock. With
// different rates it is that of the frame timer of each subtune (4.15).
func Warnings(file, prg []byte) ([]string, error) {
	at := CoreAt(file, even(ymxr.GetWord(file, 2)+2))
	flags := ymxr.GetWord(file, at+CoreFlagsAt)
	table := at + ymxr.GetLong(file, at+coreTableAt)
	if table+2 > len(file) || table+2+4*ymxr.GetWord(file, table) > len(file) {
		return nil, fmt.Errorf("the subtune table at %d is outside the file", table)
	}
	tunes := make([]ymxr.File, ymxr.GetWord(file, table))
	lengths := make([][]int64, len(tunes))
	for i := range tunes {
		tune, err := ReadBound(file, at+ymxr.GetLong(file, table+2+4*i))
		if err != nil {
			return nil, err
		}
		tunes[i] = tune
		lengths[i] = frameLengths(tune.FrameRate, prg)
	}
	loops, err := loopsIn(file, at, flags, tunes)
	if err != nil {
		return nil, err
	}
	// with deferred starts the ring has rows, and play reads the timers
	if flags&CoreBuffered == 0 || flags&coreDefer != 0 {
		return LoadWarnings(tunes, lengths, flags, loops, nil), nil
	}
	core, err := coreOf(file, at, flags, tunes)
	if err != nil {
		return nil, err
	}
	return append(LoadWarnings(tunes, lengths, flags, loops, &core),
		TickedWarnings(tunes, lengths, core)...), nil
}

// coreOf returns the features of the core at at in the file. The flags mark
// the kind of the core. If its bytes after the descriptor are those of the
// complete core of that kind, it is that one, and otherwise it was linked for
// these tunes.
func coreOf(file []byte, at, flags int, tunes []ymxr.File) (TickedCore, error) {
	mapped := flags&coreMap != 0
	defers := flags&coreDefer != 0
	carried, err := binaries.Read(coreNamed(flags))
	if err != nil {
		return TickedCore{}, err
	}
	if hasCore(file, at, carried) {
		return CarriedCore(mapped, defers), nil
	}
	return LinkedCore(mapped, defers, tunes), nil
}

// loopsIn returns the effects with a handler for each row of a short loop in
// the core at at in the file (LoopsOf). It is 0 if the core is not the one
// that the linker makes with these handlers for the tunes.
func loopsIn(file []byte, at, flags int, tunes []ymxr.File) (int, error) {
	name := coreNamed(flags)
	table, err := CarriedPieces(name)
	if err != nil || !HasLoops(table) {
		return 0, err
	}
	loops := LoopsOf(tunes)
	if loops == 0 {
		return 0, nil
	}
	carried, err := binaries.Read(name)
	if err != nil {
		return 0, err
	}
	linked, err := Link(carried, table, BlocksOf(tunes, loops, false))
	if err != nil || !hasCore(file, at, linked) {
		return 0, err
	}
	return loops, nil
}

// coreNamed returns the name of the complete core with these flags.
func coreNamed(flags int) string {
	return binaries.Named(flags&coreMonitor != 0, flags&coreLean != 0, flags&corePcrel != 0,
		flags&coreDefer != 0, flags&coreMap != 0, flags&CoreCallbacks != 0,
		flags&CoreBuffered != 0)
}

// hasCore returns whether the core at at in the file is this one. The
// descriptor is not compared, because the SNDH writer fills in some of its
// fields.
func hasCore(file []byte, at int, core []byte) bool {
	at = InnerCore(file, at)
	from := CorePagesAt + 4
	return at+len(core) <= len(file) && bytes.Equal(file[at+from:at+len(core)], core[from:])
}

// frameLengths returns the lengths that a frame of a subtune at this rate can
// have, in a program, or in an SNDH file if prg is nil.
func frameLengths(rate int, prg []byte) []int64 {
	if prg == nil || ymxr.GetWord(prg, Header+stubVersionAt) != stubVersion {
		return []int64{LengthOf(rate)}
	}
	flags := ymxr.GetWord(prg, Header+StubFlagsAt)
	timer := int64(FrameLength(TimerFor(rate), rate)) * 65536
	switch {
	case flags&FlagVBL != 0:
		return []int64{VBLLength}
	case flags&FlagPAL != 0:
		return []int64{VBLLength, timer}
	}
	return []int64{timer}
}

// ------------------------------------------------------------ the tune

// tickedMarker has the column of the marker for each target (SPEC.md 2.1), as
// the model of the rig reads it.
var tickedMarker = [28]int{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
	1, 1, 1, 1, 1, 1, 1, 2, 0, 0, 0, 1, 1, 1}

// markerOf returns the column of the marker for target t. It is 0 for a pitch
// target, and for a number that is not a target.
func markerOf(t int) int {
	if t < len(tickedMarker) {
		return tickedMarker[t]
	}
	return 0
}

// tickedSource is a source: the number of rows, the repeat row, and the
// columns, which are nil for copy from frame.
type tickedSource struct {
	rows, repeat int
	columns      [][]byte
	counted      bool
}

// song is a tune in the form that is used here. Sources and cuts have numbers
// from 1, and copy is the number of copy from frame, or -1.
type song struct {
	columns          [][]byte
	rows, repeat     int
	effects          int
	syncs            bool
	mappingAt, cutAt int
	sources          []*tickedSource
	cuts             [][2]int64
	copy             int
	claims           ymxr.Claims
	pitch            tickedPitch
}

// songOf returns the tune, or false if a row starts a source or selects a cut
// that the file does not have, or has a reserved target.
func songOf(tune ymxr.File) (*song, bool) {
	table := tune.Table
	s := &song{rows: table.Rows(), repeat: table.Repeat(), effects: tune.Effects & 0xFF,
		syncs: ymxr.HasSyncs(tune.Effects), mappingAt: tune.Mapping(0),
		cutAt: tune.CutColumn(0), copy: -1, claims: tune.Claims, pitch: pitchOf(tune)}
	for c := 0; c < table.Columns(); c++ {
		s.columns = append(s.columns, table.Column(c))
	}
	tables := len(tune.Sources)
	count := tables + 1
	if tune.Copies() {
		s.copy = tables + 1
		count++
	}
	s.sources = make([]*tickedSource, count)
	for i, one := range tune.Sources {
		s.sources[i+1] = sourceOf(one, tune.Counted[i])
	}
	if s.copy > 0 {
		s.sources[s.copy] = &tickedSource{rows: 1}
	}
	for _, cut := range tune.Cuts {
		s.cuts = append(s.cuts, [2]int64{int64(cut.First), int64(cut.Last)})
	}
	for r := 0; r < s.rows; r++ {
		for e := 0; e < 4; e++ {
			if v := s.at(r, ymxr.Effect+4*e); v&0x80 != 0 && s.reserved(v&0x7F) {
				return nil, false
			}
			if v := s.at(r, ymxr.Effect+4*e+1); v&0x80 != 0 && v&0x7F >= len(s.sources) {
				return nil, false
			}
			if s.cutAt >= 0 {
				if x := s.at(r, s.cutAt+e); x&0x80 != 0 && x&0x7F > len(s.cuts) {
					return nil, false
				}
			}
		}
	}
	return s, true
}

// reserved reports whether a target is one that this version leaves to a later
// one. A pitch target is reserved in a file without the pitch columns.
func (s *song) reserved(target int) bool {
	return target >= len(tickedMarker) && (s.pitch.at < 0 || !ymxr.IsPitch(target))
}

func sourceOf(table *dtx.Table, counted bool) *tickedSource {
	out := &tickedSource{rows: table.Rows(), repeat: table.Repeat(), counted: counted}
	for c := 0; c < table.Columns(); c++ {
		out.columns = append(out.columns, table.Column(c))
	}
	return out
}

// at returns the value of column c in row r.
func (s *song) at(r, c int) int {
	return int(s.columns[c][r])
}

func (s *song) rowsOf(source int) int {
	if one := s.sources[source]; one != nil {
		return one.rows
	}
	return 1
}

func (s *song) playsOnce(source int) bool {
	one := s.sources[source]
	return one != nil && one.repeat == one.rows
}

// cutRows returns the first and the last row of cut c, for a source of r
// rows.
func (s *song) cutRows(c, r int) [2]int64 {
	if c == 0 {
		return [2]int64{0, int64(r - 1)}
	}
	return s.cuts[c-1]
}

// owned returns the effects whose timers the tune has after init (SPEC.md
// 3.6).
func (s *song) owned() int {
	explicit := 0
	for _, entry := range s.claims.Entries {
		explicit |= 1 << entry.Effect
	}
	return s.claims.Init | (s.effects & 0x0F &^ explicit)
}

// ------------------------------------------------------------ the plain player

// FloorDiv returns x divided by y, rounded down, exactly as Python's operator
// // does it for floats. The model of the rig uses that operator.
func FloorDiv(x, y float64) float64 {
	mod := math.Mod(x, y)
	div := (x - mod) / y
	if mod != 0 && (y < 0) != (mod < 0) {
		div -= 1.0
	}
	if div != 0 {
		floor := math.Floor(div)
		if div-floor > 0.5 {
			floor += 1.0
		}
		return floor
	}
	return math.Copysign(0.0, x/y)
}

// timers is the rig's model of the four timers of the MFP, one for each
// effect: the control value, the count, a count that was written while the
// timer runs, or -1, and the cycles from the current call of play to the next
// tick.
type timers struct {
	mode    [4]int
	count   [4]int
	pending [4]int
	phase   [4]float64
	left    [4]int
	now     float64
}

func newTimers() *timers {
	return &timers{count: [4]int{256, 256, 256, 256}, pending: [4]int{-1, -1, -1, -1},
		left: [4]int{-1, -1, -1, -1}}
}

func (t *timers) control(i, value int) {
	was := t.mode[i]
	if was != 0 && value == 0 {
		t.left[i] = t.counter(i)
	}
	if value != 0 && was != 0 && value != was {
		t.phase[i] = t.now + (t.phase[i]-t.now)*float64(ymxr.Prescaler[value&7])/
			float64(ymxr.Prescaler[was&7])
	}
	t.mode[i] = value
	if value != 0 && was == 0 {
		from := t.count[i]
		if t.left[i] >= 0 {
			from = t.left[i]
		}
		t.phase[i] = t.now + float64(ymxr.Prescaler[value&7]*from)
		t.left[i] = -1
	}
}

func (t *timers) data(i, value int) {
	if value == 0 {
		value = 256
	}
	if t.mode[i] == 0 {
		t.count[i] = value
		t.pending[i] = -1
		t.left[i] = -1
	} else {
		t.pending[i] = value
	}
}

func (t *timers) counter(i int) int {
	if t.mode[i] != 0 {
		prescaler := float64(ymxr.Prescaler[t.mode[i]&7])
		up := int64(-FloorDiv(-(t.phase[i] - t.now), prescaler))
		if up < 1 {
			up = 1
		}
		return int(up)
	}
	if t.left[i] >= 0 {
		return t.left[i]
	}
	return t.count[i]
}

func (t *timers) period(i int) float64 {
	return float64(ymxr.Prescaler[t.mode[i]&7] * t.count[i])
}

// pendingStart is a deferred start in the plain player that has not happened
// yet.
type pendingStart struct {
	source, using       int
	reset, timer        bool
	selects, count, cut int
	plays               pitchNote
}

// plainEffect is an effect of the plain player (SPEC.md 4).
type plainEffect struct {
	target, using, source int
	connected             bool
	place                 int64
	cut, crun             int
	pending               *pendingStart
	count                 int
	// kept has the kept note and detune (SPEC.md 1.14), and plays those of the
	// source that runs. These are others while a start waits for its switch.
	kept, plays pitchNote
	// whole is true if the next tick of a pitch source writes the complete
	// period (pitchTick).
	whole bool
}

// tickedSwitch is a switch: the tick in which a deferred start happens. It
// has the effect, the time of the tick in cycles after the call of play, and
// the row for the next tick.
type tickedSwitch struct {
	effect int
	now    float64
	place  int64
}

// plain is the plain player of a tune. It plays one frame at a time: the call
// of play, and then the ticks before the next call.
type plain struct {
	song     *song
	clocks   float64
	timers   *timers
	fx       [4]plainEffect
	owned    int
	row      int
	ended    bool
	switches []tickedSwitch
	due      func(i int) // called just before a tick of effect i, or nil
	// played is called when the steps of row r are done, before the ticks of
	// the frame, and switched when a tick of effect i has made its deferred
	// start. Both are for load, and nil without it.
	played   func(r int)
	switched func(i int)
	// wrote is called for each write of a pitch source on effect i, or nil.
	wrote func(i int, one pitchByte)
}

func newPlain(s *song, length int64) *plain {
	return &plain{song: s, clocks: float64(length) / 65536.0, timers: newTimers(),
		owned: s.owned()}
}

func (p *plain) claimed(i int) bool {
	return p.owned&(1<<i) != 0
}

func (p *plain) live(i int) bool {
	return p.song.effects&(1<<i) != 0 && p.claimed(i) && p.timers.mode[i] != 0
}

func (p *plain) counting(i int) bool {
	return p.claimed(i) && p.timers.mode[i]&7 != 0
}

func (p *plain) stop(i int) {
	p.timers.control(i, 0)
}

// defers reports whether row r has a start for effect i that waits for its
// switch, because it is deferred and the timer runs with a source (SPEC.md
// 4.8).
func (p *plain) defers(i, r int) bool {
	t := ymxr.Effect + 4*i
	src, k := p.song.at(r, t+1), p.song.at(r, t+2)
	return src > 0x80 && k&0x80 != 0 && k&0x08 != 0 && p.fx[i].connected && p.counting(i)
}

func (p *plain) effect(i, r int) {
	fx := &p.fx[i]
	s := p.song
	t := ymxr.Effect + 4*i
	tc, src, k, n := s.at(r, t), s.at(r, t+1), s.at(r, t+2), s.at(r, t+3)
	x := 0
	if s.cutAt >= 0 {
		x = s.at(r, s.cutAt+i)
	}
	counted := p.counting(i)
	if k&0x80 != 0 && k&0x40 != 0 && k&0x08 == 0 {
		p.stop(i)
	}
	if tc&0x80 != 0 {
		fx.target = tc & 0x7F
	}
	if x&0x80 != 0 && (src&0x80 == 0 || src&0x7F != 0) {
		fx.cut = x & 0x7F
	}
	if src&0x80 != 0 {
		source := src & 0x7F
		switch {
		case source == 0:
			fx.pending = nil
			p.stop(i)
		case p.defers(i, r):
			count := fx.count
			if n != 0 || k&0x10 != 0 {
				count = n
			}
			fx.count = count
			fx.pending = &pendingStart{source: source, using: fx.target, reset: k&0x20 != 0,
				timer: k&0x40 != 0, selects: k & 7, count: count, cut: fx.cut, plays: fx.kept}
			return
		default:
			fx.pending = nil
			rr := s.rowsOf(source)
			fx.crun = fx.cut
			if ymxr.IsPitch(fx.target) && !s.pitch.cuts {
				fx.crun = 0 // it plays every row (SPEC.md 1.11.1)
			}
			fl := s.cutRows(fx.crun, rr)
			if k&0x80 != 0 && k&0x20 != 0 {
				fx.place = fl[0]
			} else {
				fx.place %= int64(rr)
				if !(fl[0] <= fx.place && fx.place <= fl[1]) {
					fx.place = fl[0]
				}
			}
			fx.source = source
			fx.using = fx.target
			fx.connected = true
			fx.plays, fx.whole = fx.kept, false
			p.pitchFrame(i)
		}
	} else if x&0x80 != 0 && counted && fx.connected && fx.source != 0 &&
		!ymxr.IsPitch(fx.using) { // that of a pitch source comes with the note (pitchCut)
		fx.crun = fx.cut
		fl := s.cutRows(fx.crun, s.rowsOf(fx.source))
		if !(fl[0] <= fx.place && fx.place <= fl[1]) {
			fx.place = fl[0]
		}
	}
	if k&0x80 != 0 {
		if k&0x40 != 0 {
			c := fx.count
			if n != 0 || k&0x10 != 0 {
				c = n
			}
			p.timers.data(i, c)
			fx.count = c
		} else if n != 0 || k&0x10 != 0 {
			p.timers.data(i, n)
			fx.count = n
		} else if p.timers.mode[i] == 0 {
			// a stopped timer gets the kept count again
			p.timers.data(i, fx.count)
		}
		p.timers.control(i, k&7)
		if k&0x20 != 0 && (src&0x80 == 0 || src == 0x80) && fx.connected && fx.source != 0 {
			fx.place = s.cutRows(fx.crun, s.rowsOf(fx.source))[0]
			if p.counting(i) {
				fx.whole = false
				p.pitchFrame(i)
			}
		}
	} else if n != 0 {
		p.timers.data(i, n)
		fx.count = n
	}
}

// last returns whether the next tick of effect i ends a pass. The effect has a
// source.
func (p *plain) last(i int) bool {
	fx := &p.fx[i]
	source := p.song.sources[fx.source]
	r := 1
	if source != nil {
		r = source.rows
	}
	end := p.song.cutRows(fx.crun, r)[1]
	if fx.place == end || fx.crun != 0 || source == nil || source.counted ||
		source.columns == nil {
		return fx.place == end
	}
	marker := min(markerOf(fx.using), len(source.columns)-1)
	// a source without a marker is damaged, and ends at its last row here
	return source.columns[marker][fx.place]&0x80 != 0
}

func (p *plain) tick(i int) {
	fx := &p.fx[i]
	s := p.song
	if !fx.connected {
		p.stop(i)
		return
	}
	source := s.sources[fx.source]
	r := 1
	if source != nil {
		r = source.rows
	}
	for _, one := range p.pitchTick(i) {
		p.write(i, one)
	}
	fx.whole = false
	fl := s.cutRows(fx.crun, r)
	if !p.last(i) {
		fx.place++
		return
	}
	if pend := fx.pending; pend != nil {
		now := p.timers.now
		if pend.timer {
			p.stop(i)
		}
		p.timers.data(i, pend.count)
		p.timers.control(i, pend.selects)
		r2 := s.rowsOf(pend.source)
		fl2 := s.cutRows(pend.cut, r2)
		place := (fl[1] + 1) % int64(r2)
		if pend.reset {
			place = fl2[0]
		}
		fx.source = pend.source
		fx.using = pend.using
		if fl2[0] <= place && place <= fl2[1] {
			fx.place = place
		} else {
			fx.place = fl2[0]
		}
		fx.crun = pend.cut
		fx.plays, fx.whole = pend.plays, s.pitch.cuts && ymxr.IsPitch(pend.using)
		fx.pending = nil
		p.switches = append(p.switches, tickedSwitch{effect: i, now: now, place: fx.place})
		if p.switched != nil {
			p.switched(i)
		}
		return
	}
	rr := 0
	if source != nil {
		rr = source.repeat
	}
	if rr < r {
		if fl[0] <= int64(rr) && int64(rr) <= fl[1] {
			fx.place = int64(rr)
		} else {
			fx.place = fl[0]
		}
		return
	}
	p.stop(i)
}

func (p *plain) claims(r int) {
	for _, entry := range p.song.claims.Entries {
		if entry.Row != r {
			continue
		}
		i := entry.Effect
		p.stop(i)
		if entry.Restore {
			p.fx[i].pending = nil
			p.owned &^= 1 << i
		} else {
			p.owned |= 1 << i
		}
	}
}

// step plays a frame: first the writes of play, all at the start of the
// frame, and then the ticks before the next call.
func (p *plain) step() {
	p.switches = nil
	t := p.timers
	if !p.ended {
		r := p.row
		t.now = 0.0
		for i := 0; i < 4; i++ {
			if p.song.effects&(1<<i) != 0 {
				p.pitchChange(i, r)
			}
		}
		for i := 0; i < 4; i++ {
			if p.song.effects&(1<<i) != 0 {
				p.effect(i, r)
			}
		}
		p.claims(r)
		if p.played != nil {
			p.played(r)
		}
		p.row++
		if p.row == p.song.rows {
			if p.song.repeat == p.song.rows {
				p.ended = true
			}
			p.row = p.song.repeat
		}
	}
	for {
		soonest := -1
		for i := 0; i < 4; i++ {
			if p.live(i) && t.phase[i] < p.clocks &&
				(soonest < 0 || t.phase[i] < t.phase[soonest]) {
				soonest = i
			}
		}
		if soonest < 0 {
			break
		}
		i := soonest
		if t.pending[i] >= 0 {
			t.count[i] = t.pending[i]
			t.pending[i] = -1
		}
		t.now = t.phase[i]
		t.phase[i] += t.period(i)
		if p.due != nil {
			p.due(i)
		}
		p.tick(i)
		t.now = 0.0
	}
	for i := 0; i < 4; i++ {
		if t.mode[i] != 0 && p.claimed(i) {
			t.phase[i] -= p.clocks
		}
	}
}

// ------------------------------------------------------------ the buffered core

const (
	// The values of mark in a record, which mark what the model follows. With 0
	// it does not follow the effect. 1 is a source that plays once, from its
	// start. 3 is one from a row that changed its timer. markRecuts means that
	// the record has a list of cut changes, for which the time of the end is not
	// calculated yet.
	markRecuts = 2
	// markSwitched is for a source that plays once, from the switch of a
	// deferred start.
	markSwitched = 4
	// markStop is for a timer that a row has stopped.
	markStop = 6
	// markRow is for a timer that a row of this frame changes without a new
	// start of its period and its place, called a timer change below. The
	// model follows it again from the pass at the next frame.
	markRow = 7
	// markLoop is for a source that repeats, from a start that resets its
	// period and its place.
	markLoop = 8
	// markLoopRow is for a source that repeats, from a row that changed its
	// timer.
	markLoopRow = 9
	// markLoopSwitched is for a source that repeats, from the switch of a
	// deferred start.
	markLoopSwitched = 10
	// markDone is a bit that is added when the timer has reached its end.
	markDone = 0x10
	// rowStart, rowCount and rowStop are flags for what a row changes of a
	// timer: it starts a source, writes the count, or stops the timer. Bits 7
	// to 5 are those of the control column, and bit 0 is set if the timer
	// runs.
	rowStart = 8
	rowCount = 0x10
	rowStop  = 2
	// far is the number of frames to an end that is 2^32 cycles or more away.
	far = 0x7FFF0000
	// xnStart is the length of the list if the record has a start that no
	// frame has read yet.
	xnStart = -1
	// xnList is a bit in the length of the list, for a list that begins at a
	// start.
	xnList = 0x40
	// xnMost is the highest number of entries in a list.
	xnMost = 7
	// xcSelect is an entry for a row that writes the prescaler select, where
	// others have the number of a cut.
	xcSelect = 0xFF
	// shapeSquare is the handler for a square, and shapePitch is for those of a
	// pitch source. The numbers of the others are in shapeOf.
	shapeSquare = 0xFF
	shapePitch  = 11
	// accessNone and accessWrite are for the first access of a frame's code
	// to a select: there was none, or it was a write. For a read it is the
	// value, which is 0 or higher.
	accessNone  = -1
	accessWrite = -2
)

// armed has the values of a deferred start until its switch.
type armed struct {
	source, control, cut, mapping int
}

// record has the values that the buffered core keeps for an effect (buffer.S,
// equates.S). The names of the fields are those of equates.S.
type record struct {
	sel, count, target, mark, xn, first, from, xd int
	fstart, fhalt, fstop                          int64
	fph                                           int64
	fphf, rowf                                    int
	xr                                            int
	entries                                       [][2]int64
	cut, crun, mapping, run, shape, period        int
	key                                           int64
	pending                                       int
	armed                                         *armed
	aok                                           bool
	as, ar                                        int64
	ao                                            float64
	acount                                        int
	// The count of the deferred start, if a row has changed the rate of the
	// running timer after it.
	acn int
	// Tells what sel and count belong to while a start is deferred. 0 is the
	// running timer, and 1 is the deferred start. It becomes -1 when a row
	// changes the rate of the running timer in that time. The count of the
	// deferred start is then in acn. After the switch it stays -1 until a row
	// writes the count. In that time count is the one that the row wrote, and
	// key has the rate of the timer (equates.S, FX_ARATE).
	arate int
	// place is the row of the first tick after a timer change.
	place int64
}

// following is the buffered player: its model of the timers, and for each
// effect the first access of a frame's code to the select (buffer.S,
// effect.S, deferred.S).
type following struct {
	song   *song
	length int64
	// plain is the plain player, at the call of play for the frame that is
	// prepared.
	plain          *plain
	mapped, defers bool
	rec            [4]*record
	mapE, cutE     [4]bool
	// deferE marks the effects that have deferred starts (FX_DEFERS). On these
	// the model also follows a source that repeats through every row that changes
	// its timer.
	deferE    [4]bool
	rateE     [4]bool // Rate of TickedCore
	early     bool
	next      int64
	leftHi    int
	claims    int
	first     [4]int
	dirty     bool
	xnew, xon int
	xpend     int
	some      [4]bool
	d3        int
}

func newFollowing(s *song, length int64, core TickedCore, plain *plain) *following {
	f := &following{song: s, length: length, plain: plain, mapped: core.Mapped,
		defers: core.Defers, next: 65535, dirty: true, first: [4]int{accessNone, accessNone, accessNone, accessNone}}
	for e := 0; e < 4; e++ {
		// before its first start a timer is stopped at row 0, and its count
		// is not known, for which fph is 0 (ymxr_minit)
		f.rec[e] = &record{mark: markStop, fstop: -1, xr: 0xFF, key: -1}
		f.mapE[e] = f.mapped && s.effects&ymxr.Maps != 0 && core.Map&(1<<e) != 0
		f.cutE[e] = f.mapped && s.cutAt >= 0 && s.effects&ymxr.Cuts != 0 &&
			core.Cut&(1<<e) != 0
		f.deferE[e] = f.defers && s.effects&ymxr.Defers != 0 && core.Defer&(1<<e) != 0
		f.rateE[e] = core.Rate&(1<<e) != 0
	}
	f.early = earlyOf(s)
	f.claims = s.owned()
	return f
}

// earlyOf reports whether a source that plays once has a marker before its
// last row, in the column of the marker (WS_EARLY; buffer.S, ymxr_minit). That
// is the last column whose last row has bit 7 set.
func earlyOf(s *song) bool {
	for _, source := range s.sources[1:] {
		if source == nil || source.counted || source.columns == nil ||
			source.repeat != source.rows {
			continue
		}
		n := len(source.columns)
		marked := source.columns[n-1]
		if n > 1 && marked[source.rows-1]&0x80 == 0 {
			marked = source.columns[n-2]
		}
		for r := 0; r < source.rows-1; r++ {
			if marked[r]&0x80 != 0 {
				return true
			}
		}
	}
	return false
}

func (f *following) access(e int, write bool) {
	if f.first[e] == accessNone {
		if write {
			f.first[e] = accessWrite
		} else {
			f.first[e] = f.rec[e].sel
		}
	}
}

func (f *following) read(e int) int {
	f.access(e, false)
	return f.rec[e].sel
}

func (f *following) write(e, value int) {
	f.access(e, true)
	f.rec[e].sel = value
}

func periodOf(r *record) int {
	count := r.count
	if count == 0 {
		count = 256
	}
	return ymxr.Prescaler[r.sel&7] * count
}

func (f *following) q(d int64) int64 {
	return d * 65536 / f.length
}

// qf returns how many calls of play there are within d cycles and the
// fraction fr/65,536 (ymxr_mqf). It is q of d, plus 1 if the fraction reaches
// one more, up to 65,535.
func (f *following) qf(d int64, fr int) int64 {
	q := f.q(d)
	if fr != 0 && q+1 <= 65535 && (q+1)*f.length <= d*65536+int64(fr) {
		q++
	}
	return q
}

func (f *following) stopRows(r *record) int {
	rows := f.song.rowsOf(r.first)
	if f.mapped && r.shape >= 4 && r.shape != shapeSquare && r.crun != 0 {
		fl := f.song.cuts[r.crun-1]
		r.fstop = -1
		return int(fl[1] - fl[0] + 1)
	}
	if f.early {
		stop := f.rowsTo(r, rows-1)
		r.fstop = int64(stop)
		r.from = r.first
		return stop + 1
	}
	return rows
}

// rowsTo returns the first row with a marker in the column that the handler
// tests, or last if there is none before it (buffer.S, ymxr_mrows).
func (f *following) rowsTo(r *record, last int) int {
	if r.shape > 3 || r.shape < 0 {
		return last
	}
	source := f.song.sources[r.first]
	if source == nil || source.columns == nil {
		return last
	}
	column := source.columns[0]
	if r.shape > 0 && len(source.columns) > 1 {
		column = source.columns[min(markerOf(r.target), len(source.columns)-1)]
	}
	for row := 0; row < last; row++ {
		if column[row]&0x80 != 0 {
			return row
		}
	}
	return last
}

// stopFrom returns the row at which the source stops its timer when it
// continues from place, for a tune with early markers (buffer.S, ymxr_mstop).
// It is the first row with a marker, or last. For a counted source and a
// square it is always last.
func (f *following) stopFrom(r *record, place, last int64) int64 {
	if r.shape > 3 || r.shape < 0 {
		return last
	}
	source := f.song.sources[r.first]
	if source == nil || source.columns == nil {
		return last
	}
	column := source.columns[0]
	if r.shape > 0 && len(source.columns) > 1 {
		column = source.columns[min(markerOf(r.target), len(source.columns)-1)]
	}
	for row := place; row < last; row++ {
		if column[row]&0x80 != 0 {
			return row
		}
	}
	return last
}

// one returns after how many frames the source ends that is started in frame
// n, or -1 if the model does not have to follow it (ymxr_mone). If it ends
// within that frame, the select is 0 from there on, and the mark is that of a
// source that is done.
func (f *following) one(r *record, n int64) int64 {
	key := int64(r.sel)<<16 | int64(r.count)
	if key != r.key {
		if r.sel&7 == 0 {
			r.mark = 0
			return -1
		}
		r.key = key
		r.period = periodOf(r)
	}
	rows := f.stopRows(r)
	r.from = r.first
	d := int64(rows) * int64(r.period)
	if d >= 1<<32 {
		return far
	}
	q := f.q(d)
	if q == 0 {
		r.sel = 0
		r.mark = markDone | 1
		return -1
	}
	return q
}

// pass is the first part of advance for frame n (ymxr_mfol). It sets the
// select to 0 for each source that has ended, calculates when the next one
// ends, and follows the timers again that a row of the frame before has
// changed (ymxr_mnew).
func (f *following) pass(n int64, switched bool) {
	hi := f.leftHi
	f.leftHi = 0
	due := n >= f.next || switched
	if !due && hi == 0 {
		return
	}
	if !f.mapped && !due && hi == 2 {
		for _, r := range f.rec {
			if r.mark < 0 {
				r.fstart = n
				if q := f.one(r, n); q >= 0 {
					r.fhalt = n + q
					r.mark = 1
					if n+q < f.next {
						f.next = n + q
					}
				}
				break
			}
		}
		return
	}
	least := int64(-1)
	for _, r := range f.rec {
		if r.mark == markRow {
			f.fresh(r, n)
		}
		if r.mark == 0 {
			continue
		}
		if f.mapped && r.mark == markRecuts {
			continue
		}
		if !f.mapped && r.mark < 0 {
			r.fstart = n
			if q := f.one(r, n); q >= 0 {
				r.fhalt = n + q
				r.mark = 1
				if least < 0 || q < least {
					least = q
				}
			}
			continue
		}
		if r.mark&0xFF >= markStop {
			continue
		}
		if r.first != r.from {
			r.mark = 0
			continue
		}
		d := r.fhalt - n
		if d <= 0 {
			r.sel = 0
			r.mark |= markDone
			continue
		}
		if least < 0 || d < least {
			least = d
		}
	}
	if least < 0 || least > 65535 {
		least = 65535
	}
	f.next = n + least
}

// resolve calculates when a source ends whose cut has changed, from the list
// in the record of effect e (ymxr_bres). It goes through the list, and
// calculates for each change at which row the source was.
func (f *following) resolve(e int, n int64) {
	r := f.rec[e]
	if r.xn == xnStart {
		if r.first != r.xd {
			r.mark = 0
			return
		}
		s1 := r.fstart + 1
		if s1 > n {
			return
		}
		r.fstart = s1
		r.mark = 0
		q := f.one(r, s1)
		if q < 0 {
			return
		}
		r.fhalt = s1 + q
		r.mark = 1
		f.event(r, n)
		return
	}
	if r.first != r.from {
		r.mark = 0
		return
	}
	listed := r.xn >= xnList
	if listed {
		if key := int64(r.sel)<<16 | int64(r.count); key != r.key {
			r.key = key
			r.period = periodOf(r)
		}
		r.fph = 0
		r.fphf = 0
	}
	t := int64(r.period)
	o := int64(0)
	if r.fph > 0 {
		o = r.fph * 65536
	} else if r.fph < 0 {
		o = r.fph*65536 + int64(r.fphf)
	}
	entries := append([][2]int64(nil), r.entries...)
	var p, j int64
	known := false
	if r.xr != 0xFF {
		r.crun = r.xr
		if r.xn >= xnList {
			known = true
			if r.xr == 0 {
				j = int64(f.song.rowsOf(r.first))
				p = 0
			} else {
				fl := f.song.cuts[r.xr-1]
				p = fl[0]
				j = fl[1] - fl[0] + 1
			}
		} else if r.xr != 0 {
			p = f.song.cuts[r.xr-1][0]
		}
	} else {
		p = ^r.fstop
	}
	for _, entry := range entries {
		d, c := entry[0], int(entry[1])
		y := d*f.length - o
		k := int64(0)
		if y > 0 && t > 0 {
			k = (y+t*65536-1)/(t*65536) - 1
		}
		if known && k >= j {
			if c == xcSelect {
				j = 0
				index := 0
				for entries[index] != entry {
					index++
				}
				for _, rest := range entries[index+1:] {
					if int(rest[1]) != xcSelect {
						r.crun = int(rest[1])
					}
				}
				break
			}
			continue
		}
		if c == xcSelect {
			continue
		}
		r.crun = c
		fl := f.song.cutRows(c, f.song.rowsOf(r.first))
		place := p + k
		if !(fl[0] <= place && place <= fl[1]) {
			place = fl[0]
		}
		j = fl[1] - place + k + 1
		known = true
		p = place - k
	}
	r.entries = nil
	r.xn = 0
	if known && j == 0 {
		r.mark = 0
		r.fstop = -1
		return
	}
	if known {
		r.fstop = -j
	} else {
		j = 0
	}
	d := j * t
	q := int64(far)
	if d < 1<<32 {
		d += r.fph
		switch {
		case d >= 1<<32:
		case d < 0:
			q = 0
		default:
			q = f.qf(d, r.fphf)
		}
	}
	r.fhalt = r.fstart + q
	r.mark = 3
	if r.fhalt <= n {
		// The source has ended, so the select is set to 0. This is a write of
		// the frame's code, except for a list that begins at a start, since
		// those reads are not counted (ymxr_bstl).
		if listed {
			r.sel = 0
		} else {
			f.write(e, 0)
		}
		r.mark |= markDone
		return
	}
	f.event(r, n)
}

func (f *following) event(r *record, n int64) {
	if r.fhalt <= n {
		r.sel = 0
		r.mark |= markDone
		return
	}
	if r.fhalt < f.next {
		f.next = r.fhalt
	}
}

func day(r *record, n int64) int64 {
	return n - r.fstart + 1
}

// timerRow is for a timer change by a row of frame n on effect e (emits.S,
// ETAKEK and ECOUNT; buffer.S, ymxr_mtake). At the first change in the frame
// it calculates where the timer is. flags has what the row changes, and is
// added to the record.
func (f *following) timerRow(e, flags int, n int64) {
	r := f.rec[e]
	if r.mark == 0 {
		return
	}
	if r.mark != markRow {
		f.at(e, flags, n)
		if r.mark != markRow {
			return
		}
	}
	r.rowf |= flags
}

// again reports whether a row writes the count that the running timer already
// has. This does not change a tick, so the model continues as before
// (emits.S, ECOUNT).
func (f *following) again(e, count int) bool {
	r := f.rec[e]
	return r.count == count && r.sel != 0 && r.arate == 0
}

// controlRow is for a row that sets the control column to k (ETAKEK).
func (f *following) controlRow(e, k int, n int64) {
	if k&0x80 != 0 {
		f.timerRow(e, k&0xE0, n)
	}
}

// gapStart is for a start of source s that does not reset both the period and
// the place, so with a control value k below $E0 (ETAKES, ymxr_mtakes). The
// source then continues with the timer of the one before. The model follows
// this for a source that plays once, for a square or a source of one row
// after one that plays once, and for any source on an effect with deferred
// starts. Otherwise, after a source that repeats, it stops following.
func (f *following) gapStart(e, s, k int, n int64) {
	source := f.song.sources[s]
	r := f.rec[e]
	if k >= 0xE0 || r.mark == 0 {
		return
	}
	if !f.deferE[e] && (source == nil || source.columns == nil ||
		source.repeat != source.rows &&
			(loops(r) || !small(source) || ymxr.IsPitch(r.target))) {
		if loops(r) {
			r.mark = 0
		}
		return
	}
	flags := rowStart
	if k&0x80 != 0 {
		flags |= k & 0xE0
	}
	f.timerRow(e, flags, n)
}

// loops reports whether the model follows a source that repeats.
func loops(r *record) bool {
	return r.mark == markLoop || r.mark == markLoopRow || r.mark == markLoopSwitched
}

// small reports whether the source is a square or has one row: one column
// with at most two rows, which repeats from row 0 and is not counted.
func small(source *tickedSource) bool {
	return len(source.columns) == 1 && !source.counted && source.repeat == 0 &&
		source.rows <= 2
}

// last returns the first row that the source plays, and the one at which it
// stops its timer (ymxr_mlast). These are the rows of the cut with a counted
// handler, shapes 4 to 10, and otherwise 0 and the last row.
func (f *following) last(r *record) [2]int64 {
	if f.mapped && r.crun != 0 && r.shape >= 4 && r.shape != shapeSquare {
		return f.song.cuts[r.crun-1]
	}
	return [2]int64{0, int64(f.song.rowsOf(r.first) - 1)}
}

// end returns, for a source that repeats, the last row of a pass and the row
// to which it returns (ymxr_mend). For a square these are 1 and 0, and for a
// source of one row 0 and 0. With a cut they are its last row, and the repeat
// row if that is in the cut, or else the first row of the cut (cut.S,
// ymxr_xpass).
func (f *following) end(r *record) [2]int64 {
	switch r.shape {
	case shapeSquare:
		return [2]int64{1, 0}
	case 1:
		return [2]int64{0, 0}
	}
	rr := int64(f.song.sources[r.first].repeat)
	if f.mapped && r.crun != 0 {
		fl := f.song.cuts[r.crun-1]
		if fl[0] <= rr && rr <= fl[1] {
			return [2]int64{fl[1], rr}
		}
		return [2]int64{fl[1], fl[0]}
	}
	return [2]int64{int64(f.song.rowsOf(r.first) - 1), rr}
}

// at calculates where the timer of effect e is at the call of play of frame
// n, when a row of that frame changes it (ymxr_mat). For a running timer, fph
// and fphf get the cycles to its next tick, and fhalt the row for that tick.
// For a stopped timer, fph gets the count, and fhalt the row. The mark
// becomes markRow, until the pass of the next frame.
//
// If the place of the timer is uncertain, the mark becomes 0. It then does not
// follow the effect until its next start. That is so when the source is not
// the one that it followed. It is also so for a source that repeats, on an
// effect without deferred starts, if the row does not start another one.
func (f *following) at(e, flags int, n int64) {
	r := f.rec[e]
	m := r.mark & 0xFF
	if m == 0 {
		return
	}
	if f.mapped && m == markRecuts {
		f.resolve(e, n)
		if m = r.mark & 0xFF; m == 0 {
			return
		}
	}
	if r.first != r.from {
		r.mark = 0
		return
	}
	if m == markStop {
		if flags != rowStop {
			f.atRow(r, 0)
		}
		return
	}
	if m&markDone != 0 {
		m &^= markDone
		if flags == rowStop {
			return
		}
	}
	var p, j, o int64
	var loop [2]int64
	looped := loops(r)
	after := m == markSwitched || m == markLoopSwitched
	if looped && !after && flags&rowStart == 0 && !f.deferE[e] {
		r.mark = 0
		return
	}
	if r.arate == 0 && (looped || after && r.mark&markDone == 0) {
		if r.sel&7 == 0 {
			r.mark = 0
			return
		}
		if key := int64(r.sel)<<16 | int64(r.count); key != r.key {
			r.key = key
			r.period = periodOf(r)
		}
	}
	if looped {
		loop = f.end(r)
	}
	switch m {
	case markSwitched, markLoopSwitched:
		if r.mark&markDone != 0 && r.arate == 0 {
			r.key = int64(r.count)
		}
		r.fstart = r.as + 1
		p = r.ar
		ends := loop[0]
		if !looped {
			if ends = f.last(r)[1]; f.early {
				ends = f.stopFrom(r, p, ends)
			}
		}
		j = ends - p + 1
		o = int64(math.Floor(r.ao*65536 + 0.5))
	case markLoop:
		if r.shape >= 4 && r.shape != shapeSquare {
			p = f.last(r)[0]
		}
		j = loop[0] - p + 1
	case 1:
		var fl [2]int64
		if r.shape >= 4 && r.shape != shapeSquare {
			fl = f.last(r)
		} else {
			fl = [2]int64{0, int64(f.song.rowsOf(r.first) - 1)}
			if f.early && r.fstop >= 0 {
				fl[1] = r.fstop
			}
		}
		p = fl[0]
		j = fl[1] - p + 1
	case 3, markLoopRow:
		j = -r.fstop
		p = f.firstRow(r)
		o = r.fph*65536 + int64(r.fphf)
	default:
		r.mark = 0
		return
	}
	if r.mark&markDone == 0 {
		ra := n - r.fstart + 1
		if ra < 0 || !looped && ra > 65535 {
			r.mark = 0
			return
		}
		t := int64(r.period) * 65536
		y := ra*f.length - o
		k := int64(0)
		if y > 0 && t != 0 {
			k = (y - 1) / t
		}
		if y <= 0 || k < j || looped {
			phi := (k+1)*t - y
			r.fph = phi >> 16
			r.fphf = int(phi & 0xFFFF)
			r.fhalt = p + k
			if y > 0 && k >= j {
				r.fhalt = loop[1] + (p+k-loop[1])%(loop[0]+1-loop[1])
			}
			f.atRow(r, 1)
			return
		}
	}
	r.fhalt = p + j - 1
	r.fph = r.key & 0xFF
	if r.fph == 0 {
		r.fph = 256
	}
	f.atRow(r, 0)
}

// firstRow returns the row of the first tick from which the model follows
// (ymxr_mrow1). For a counted handler this follows from the number of rows to
// the end. For others it is the stored row, since a marker can end the source
// before its last row.
func (f *following) firstRow(r *record) int64 {
	if r.shape >= 4 && r.shape != shapeSquare {
		return f.last(r)[1] + r.fstop + 1
	}
	return r.place
}

// unticked is for a restore in frame n of effect e. If the same row starts the
// effect and resets the timer and the place, the source is still at its first
// row. The model then stops it as one that repeats (play.S, ymxr_clentry).
func (f *following) unticked(e int, n int64) {
	r := f.rec[e]
	if r.mark < 0 || r.mark == markRecuts && r.xn == xnStart && r.fstart == n {
		r.mark = markLoop
		r.fstart = n + 1
		r.from = r.first
	}
}

// atRow marks the record as changed by a row. counting is 1 if the timer
// runs.
func (f *following) atRow(r *record, counting int) {
	r.rowf = counting
	r.mark = markRow
	f.leftHi += 4
	if f.defers {
		r.aok = false
	}
}

// fresh follows a timer again after a row of frame n - 1 has changed it, in
// the pass of frame n (ymxr_mnew). The changes are applied in the order of
// SPEC.md 4.3: the stop, the reset or the select, the count, and then the
// row.
//
// A source that plays once gets mark 3, with the frame of its end. A source
// that repeats gets the mark for that, and does not have an end. A timer that
// is stopped now gets the mark for that, with its count and its row. The
// model stops following if the timer starts to run without a source, or with
// a count that no row has written yet.
func (f *following) fresh(r *record, n int64) {
	switch {
	case r.arate == 0:
		f.following(r, n)
	case r.rowf&(0x40|rowCount) != 0:
		f.following(r, n)
		r.arate = 0
	default:
		// here the count in the record is not that of the running timer
		// (ymxr_mnewr)
		kept := r.count
		r.count = int(r.key & 0xFF)
		f.following(r, n)
		r.count = kept
	}
}

func (f *following) following(r *record, n int64) {
	flags := r.rowf
	r.mark = 0
	if r.first != r.from && flags&rowStart == 0 {
		return
	}
	was := int(r.key>>16) & 7
	old := ymxr.Prescaler[was]
	w, fr, place := r.fph, r.fphf, r.fhalt
	counting := flags&1 != 0 && old != 0
	count := r.count
	if count == 0 {
		count = 256
	}
	sel := r.sel & 7
	if flags&rowStop != 0 && counting {
		w, fr, counting = stopped(w, fr, old), 0, false
	}
	switch {
	case flags&0x80 != 0 && flags&0x40 != 0:
		if sel != 0 {
			w, fr, counting = int64(ymxr.Prescaler[sel]*count), 0, true
		} else {
			w, counting = int64(count), false
		}
	case flags&0x80 != 0 && counting:
		if sel == 0 {
			w, fr, counting = stopped(w, fr, old), 0, false
		} else if sel != was {
			phi := (w<<16 + int64(fr)) * int64(ymxr.Prescaler[sel]) / int64(old)
			w, fr = phi>>16, int(phi&0xFFFF)
		}
	case flags&0x80 != 0:
		if flags&rowCount != 0 {
			w = int64(count)
		}
		if sel != 0 {
			if w == 0 {
				return
			}
			w, fr, counting = int64(ymxr.Prescaler[sel])*(w&0xFFFF), 0, true
		}
	case flags&rowCount != 0 && !counting:
		w = int64(count)
	}
	if flags&rowStart != 0 {
		rows := int64(f.song.rowsOf(r.first))
		if place < 0 || place >= rows {
			if rows > 0xFFFF {
				return
			}
			place = int64(uint64(uint32(place)) % uint64(rows))
		}
	}
	if r.first == 0 {
		if !counting {
			r.mark = markStop
			r.fph = w
			r.fhalt = place
		}
		return
	}
	fl := f.last(r)
	if flags&0x20 != 0 || place < fl[0] || place > fl[1] {
		place = fl[0]
	}
	r.from = r.first
	if !counting {
		r.mark = markStop
		r.fph = w
		r.fhalt = place
		return
	}
	stop, once := fl[1], f.song.playsOnce(r.first)
	if f.early && once {
		stop = f.stopFrom(r, place, fl[1])
	}
	j := stop - place + 1
	r.place = place
	t := ymxr.Prescaler[sel] * count
	r.period = t
	r.fph = w - int64(t)
	r.fphf = fr
	r.fstart = n
	r.key = int64(r.sel)<<16 | int64(r.count)
	r.fstop = -j
	if !once {
		r.mark = markLoopRow
		return
	}
	q := int64(far)
	if d := (j - 1) * int64(t); d < 1<<32 {
		if d += w; d < 1<<32 {
			q = f.qf(d, fr)
		}
	}
	r.fhalt = n + q
	r.mark = 3
}

// stopped returns the count that remains in a timer when it is stopped, if
// its next tick was w cycles and the fraction fr later: that time divided by
// the prescaler, rounded up, and at least 1.
func stopped(w int64, fr, prescaler int) int64 {
	if fr != 0 {
		w++
	}
	c := (w + int64(prescaler) - 1) / int64(prescaler) & 0xFFFF
	if c == 0 {
		return 1
	}
	return c
}

// recutRead is the read of the select by a row that changes the cut, when the
// record has a list or a start that is not read yet (ymxr_bxsel). It returns
// the select, or, if the change is added to the list, the value of joins.
func (f *following) recutRead(e, k int, n int64) int {
	r := f.rec[e]
	reset := k&0xC0 == 0xC0
	if r.first == r.from && r.xn != xnStart {
		if reset || r.xn&(xnList-1) >= xnMost || !room(r) || len(r.entries) == 0 {
			return f.resolved(e, k, n)
		}
		d := day(r, n)
		if d > 65535 || d-r.entries[len(r.entries)-1][0] > 15 {
			return f.resolved(e, k, n)
		}
		r.entries = append(r.entries, [2]int64{d, int64(r.cut)})
		r.xn++
		return joins(r)
	}
	if r.first == r.from && r.xn == xnStart {
		if reset || r.xd != r.first {
			return f.resolved(e, k, n)
		}
	} else {
		if r.xn != xnStart || r.xd != r.first || reset {
			return f.resolved(e, k, n)
		}
		r.from = r.first
		r.fstop = -1
	}
	// The select of a start that no frame has read yet (ymxr_bxhead). If it
	// is not 0, this read is not counted: either the change goes in the list,
	// and play tests the real timer, or the list is resolved first. If it is
	// 0, it is a normal read.
	v := r.sel
	if v&7 == 0 {
		v = f.read(e)
	}
	if v&7 == 0 || !room(r) {
		return f.resolved(e, k, n)
	}
	s1 := r.fstart + 1
	d := n - s1 + 1
	if d > 65535 {
		return f.resolved(e, k, n)
	}
	r.fstart = s1
	r.xr = r.crun
	r.entries = [][2]int64{{d, int64(r.cut)}}
	r.xn = xnList + 1
	return joins(r)
}

func (f *following) resolved(e, k int, n int64) int {
	f.resolve(e, n)
	v := f.read(e)
	if k&0xC0 == 0xC0 {
		f.d3 = v
	}
	return v
}

// room reports whether the change of the cut can go in a list (BXROOM).
func room(r *record) bool {
	if r.cut == 0 && r.crun == 0 {
		return false
	}
	return r.shape >= 4 && r.shape != shapeSquare
}

// joins returns -1 if the source is already on the counted handler for one
// column, so that the handler does not change, and otherwise 7, which is the
// same as a running timer (JCLASS).
func joins(r *record) int {
	if r.run == 0 && (r.shape == 4 || r.shape == 7) {
		return -1
	}
	return 7
}

// selectListed adds a write of the select to the list of cut changes, or
// resolves the list if it cannot be added (ymxr_bxrun).
func (f *following) selectListed(e, sel int, n int64) {
	r := f.rec[e]
	if r.first != r.from || sel == 0 || r.xn&(xnList-1) >= xnMost || len(r.entries) == 0 {
		f.resolve(e, n)
		return
	}
	d := day(r, n)
	if d > 65535 || d-r.entries[len(r.entries)-1][0] > 15 {
		f.resolve(e, n)
		return
	}
	r.entries = append(r.entries, [2]int64{d, xcSelect})
	r.xn++
}

func (f *following) stop(e int, n int64) {
	if f.rec[e].xn == xnStart {
		f.rec[e].mark = 0
	} else {
		f.resolve(e, n)
	}
}

// follow begins a list when the cut of a source changes that the model
// follows (ymxr_bfol). For a source that repeats this is a timer change on an
// effect with deferred starts. On others the model stops following.
func (f *following) follow(e int, n int64) {
	r := f.rec[e]
	if loops(r) {
		if f.deferE[e] {
			if f.timerRow(e, 0, n); r.mark == markRow {
				return
			}
		}
		r.mark = 0
		r.fstop = -1
		r.aok = false
		return
	}
	if (r.mark != 1 && r.mark != 3 && r.mark != markSwitched) || r.first != r.from {
		return
	}
	if r.mark == markSwitched {
		// begin from the switch: the frame after as, the time ao, and the
		// complement of the row ar
		o := int64(math.Floor(r.ao*65536 + 0.5))
		r.fstart = r.as + 1
		r.fph = o >> 16
		r.fphf = int(o & 0xFFFF)
		r.fstop = ^r.ar
		r.xr = 0xFF
	}
	d := day(r, n)
	if d > 65535 {
		r.mark = 0
		r.fstop = -1
		r.aok = false
		return
	}
	switch r.mark {
	case 1:
		r.xr = 0
		if r.shape >= 4 && r.shape != shapeSquare {
			r.xr = r.crun
		}
		r.fph = 0
		r.fphf = 0
	case 3:
		r.fstop = ^f.firstRow(r)
		r.xr = 0xFF
	}
	r.mark = markRecuts
	r.entries = [][2]int64{{d, int64(r.cut)}}
	r.xn = 1
}

// recutRunning changes the cut of a source on a running timer (ymxr_brecut).
func (f *following) recutRunning(e int, n int64) {
	r := f.rec[e]
	if r.mark == markRecuts && r.xn != xnStart {
		return
	}
	if r.first == 0 || (r.cut == 0 && r.crun == 0) {
		return
	}
	if r.shape == 1 {
		r.crun = r.cut
		return
	}
	if r.shape == shapeSquare {
		fl := [2]int64{0, 1}
		if r.cut != 0 {
			fl = f.song.cuts[r.cut-1]
		}
		if r.cut == 0 || (fl[0] == 0 && fl[1] == 1) {
			r.crun = r.cut
			return
		}
	}
	if r.mark != 0 {
		f.follow(e, n)
	}
	if r.shape == 0 || r.shape == shapeSquare {
		r.shape = 7
	} else if r.shape == 2 || r.shape == 3 {
		r.shape += 6
	}
	r.crun = r.cut
}

// shapeOf returns the number of the handler with which source s starts
// (lookup_kinds.S). With a cut it is always a counted one, also for a square
// and a source of one row (cut.S, ymxr_kone).
func (f *following) shapeOf(r *record, s int) int {
	source := f.song.sources[s]
	if source == nil || source.columns == nil {
		return 0
	}
	columns := len(source.columns)
	if ymxr.IsPitch(r.target) {
		return shapePitch
	}
	if r.target >= ymxr.SyncTarget && f.song.syncs {
		return 10
	}
	if r.crun == 0 && columns == 1 && !source.counted && source.repeat == 0 &&
		source.rows <= 2 {
		if source.rows == 2 {
			return shapeSquare
		}
		return 1
	}
	if r.crun != 0 {
		if source.counted {
			return 4 + columns - 1
		}
		return 7 + columns - 1
	}
	if source.counted {
		return 4 + columns - 1
	}
	if f.mapped && f.song.cutAt >= 0 && !f.early && columns == 1 &&
		source.repeat == source.rows && r.run == 0 {
		return 7
	}
	if columns > 1 {
		return columns
	}
	return 0
}

// start starts source s (emits.S, EMARK and EHEAD; buffer.S,
// ymxr_bcopystart). The model also follows copy from frame, on an effect with
// deferred starts or through a transformation.
func (f *following) start(e, s, k int, n int64) {
	r := f.rec[e]
	r.first = s
	r.shape = f.shapeOf(r, s)
	if !f.song.playsOnce(s) {
		if one := f.song.sources[s]; k >= 0xE0 &&
			(f.deferE[e] || r.run != 0 || one != nil && one.columns != nil) {
			r.mark = markLoop
			r.fstart = n + 1
			r.from = s
		}
		return
	}
	switch {
	case k < 0xE0:
		if r.mark != markRow {
			r.mark = 0
		}
	case f.mapped:
		r.mark = markRecuts
		r.xn = xnStart
		r.fstart = n
		r.xd = s
	default:
		r.mark = k - 256
		f.leftHi += 2
	}
}

// effect does the work of the frame for effect e in this row (effect.S,
// EFFECT).
func (f *following) effect(e, row int, n int64) {
	r := f.rec[e]
	s := f.song
	c := ymxr.Effect + 4*e
	tc, src, k, count := s.at(row, c), s.at(row, c+1), s.at(row, c+2), s.at(row, c+3)
	x, m := 0, 0
	if s.cutAt >= 0 {
		x = s.at(row, s.cutAt+e)
	}
	if s.mappingAt >= 0 {
		m = s.at(row, s.mappingAt+e)
	}
	if (tc|src|k|m|x)&0x80 == 0 {
		if count != 0 {
			if !f.again(e, count) {
				f.ecount(e, n)
				f.countRow(e, n)
			}
			r.writeCount(count)
		}
		return
	}
	f.some[e] = true
	f.d3 = 0
	if f.defers && f.mapped && (r.pending == 0 || r.pending == 0xFE) {
		// The row reads the record here. This is noted if a switch has
		// happened, if no start is deferred, or if the model cannot predict
		// the switch (BCSOME).
		f.xpend &^= 1 << e
	}
	deferred := f.deferE[e]
	if k&0xC0 == 0xC0 {
		if (f.mapE[e] || f.cutE[e]) && r.mark != markRecuts {
			f.d3 = f.read(e)
		}
		if !(deferred && k&0x08 != 0) {
			r.aok = false
		}
	}
	if tc&0x80 != 0 {
		r.target = tc & 0x7F
	}
	if src&0x80 != 0 {
		source := src & 0x7F
		if deferred && f.cutE[e] && source != 0 && x&0x80 != 0 {
			r.cut = x & 0x7F
		}
		if source == 0 {
			if deferred && r.pending != 0 {
				f.pend(e, true, n)
			}
			f.timerRow(e, rowStop, n)
			if f.mapped && r.mark == markRecuts {
				f.stop(e, n)
			}
			f.write(e, 0)
			f.ecount(e, n)
			f.controlRow(e, k, n)
		} else {
			if deferred {
				if r.pending != 0 {
					f.pend(e, k&0x88 != 0x88, n)
				}
				if k&0x88 == 0x88 {
					if m&0x80 != 0 && f.mapE[e] {
						r.mapping = m & 0x7F
					}
					if f.arm(e, source, k, count, n) {
						return
					}
					k &^= 0x08
				}
			}
			f.gapStart(e, source, k, n)
			if f.defers {
				f.anchor(e, k, n)
			} else if f.mapped && k < 0xE0 && r.mark == markRecuts {
				f.resolve(e, n)
			}
			// the start of a pitch source reads the cut itself
			cuts := f.cutE[e] || s.pitch.cuts && ymxr.IsPitch(r.target)
			if cuts && x&0x80 != 0 {
				r.cut = x & 0x7F
			}
			if cuts {
				r.crun = r.cut
			}
			if m&0x80 != 0 && f.mapE[e] {
				r.mapping = m & 0x7F
			}
			if f.mapE[e] {
				r.run = r.mapping
			}
			if ymxr.IsPitch(r.target) {
				if r.run = 0; !s.pitch.cuts {
					r.crun = 0
				}
			}
			f.start(e, source, k, n)
		}
	} else {
		// A pitch source does not use the mapping, and its cut comes with the note
		// (pitchCut), so the row only keeps them here.
		pitched := r.shape == shapePitch
		if f.cutE[e] && x&0x80 != 0 {
			if pitched {
				r.cut = x & 0x7F
			} else {
				f.recut(e, x, k, n)
			}
		}
		if pitched && m&0x80 != 0 {
			r.mapping = m & 0x7F
		} else if f.mapE[e] && m&0x80 != 0 {
			r.mapping = m & 0x7F
			if r.mark == markRecuts {
				f.resolve(e, n)
				if k&0xC0 == 0xC0 {
					f.d3 = r.sel
				}
			}
			f.read(e)
		}
		if deferred && r.pending != 0 && k&0x80 != 0 {
			r.pendRow()
			if k&7 == 0 {
				r.pending = 0xFE
			}
		}
		f.ecount(e, n)
		f.controlRow(e, k, n)
	}
	if k&0x80 != 0 {
		if k&0x40 != 0 {
			if count != 0 || k&0x10 != 0 {
				r.writeCount(count)
			} else {
				r.writeCount(r.count)
			}
		} else {
			if f.defers {
				r.aok = false
			}
			// Without a count, the frame reads the select, and writes the
			// kept count again on a stopped timer.
			// With one, it can test whether the timer runs (effect.S, .both).
			counts := count != 0 || k&0x10 != 0
			if !counts {
				count = r.count
			} else if f.rateE[e] {
				f.read(e)
			}
			if counts || f.read(e)&7 == 0 {
				if r.mark == markRow {
					r.rowf |= rowCount
				}
				r.writeCount(count)
			}
		}
		f.selects(e, k&7, k, n)
	} else if count != 0 {
		if !f.again(e, count) {
			f.countRow(e, n)
		}
		r.writeCount(count)
	}
}

// countRow is for a row that writes a new count without a control value
// (emits.S, ECOUNT).
func (f *following) countRow(e int, n int64) {
	r := f.rec[e]
	if r.pending != 0 {
		r.pendRow()
		return
	}
	f.timerRow(e, rowCount, n)
	r.aok = false
}

// writeCount stores the count of a row. While a start is deferred, it is that
// of the running timer.
func (r *record) writeCount(count int) {
	r.count = count
	if r.pending != 0 {
		r.acount = count
	}
}

// pendRow is called before a row changes the rate of the running timer while
// a start is deferred. It saves the count of that start (ymxr_mprow).
func (r *record) pendRow() {
	if r.arate >= 0 {
		r.acn = r.count
		r.arate = -1
	}
}

// anchor notes whether the start in this frame can be the anchor from which a
// later switch is predicted (ymxr_banchor).
func (f *following) anchor(e, k int, n int64) {
	r := f.rec[e]
	if k >= 0xE0 {
		r.aok = true
		return
	}
	r.aok = false
	if f.mapped && r.mark == markRecuts {
		f.resolve(e, n)
	}
}

// pend is for a row that uses an effect with a deferred start (ymxr_pend). If
// drop is set, that start is dropped, and the model follows the running timer
// from the call of play of frame n.
func (f *following) pend(e int, drop bool, n int64) {
	if drop {
		f.rec[e].arate = 0
		// 0x80 is a start in this row, which also restores the timer
		if r := f.rec[e]; r.pending == 0xFF || r.pending == 0x80 && r.aok {
			f.dropped(e, n)
		}
		f.rec[e].pending = 0
		f.rec[e].armed = nil
		if f.mapped {
			f.xpend &^= 1 << e
		}
	}
}

// dropped sets the record for the running timer when frame n drops the
// deferred start (ymxr_mdrop). It is as after a switch, with the call of play
// of this frame as the anchor and the next tick as the first. The rate is in
// key, since count is still that of the dropped start.
func (f *following) dropped(e int, n int64) {
	r, timers := f.rec[e], f.plain.timers
	count := timers.pending[e]
	if count < 0 {
		count = timers.count[e]
	}
	sel := timers.mode[e] & 7
	r.period = ymxr.Prescaler[sel] * count
	r.key = int64(sel)<<16 | int64(count&0xFF)
	r.arate = -1
	r.as = n
	r.ao = timers.phase[e] - float64(r.period)
	r.ar = f.plain.fx[e].place
	r.mark = markLoopSwitched
	if f.song.playsOnce(r.first) {
		r.mark = markSwitched
	}
}

// arm is for a deferred start (ymxr_arm). It returns false if the timer is
// stopped, because the start then happens in the frame.
func (f *following) arm(e, s, k, count int, n int64) bool {
	r := f.rec[e]
	if r.pending == 0 {
		if r.first == 0 {
			return false
		}
		if f.mapped && r.mark == markRecuts {
			f.resolve(e, n)
		}
		if f.read(e)&7 == 0 {
			return false
		}
		if (r.mark == 3 || r.mark == markLoopRow) && r.first == r.from {
			// the anchor follows from what the model follows (ymxr_manch)
			r.aok = true
		}
		if r.acount = r.count; r.arate != 0 {
			r.acount = int(r.key & 0xFF)
		}
	}
	r.arate = 1
	if count != 0 || k&0x10 != 0 {
		r.count = count
	}
	f.write(e, k&7)
	if f.mapped {
		f.xpend |= 1 << e
	}
	r.armed = &armed{source: s, control: k, cut: r.cut, mapping: r.mapping}
	if r.pending == 0 {
		r.pending = 0x80
		r.as = n
		f.leftHi += 4
		r.mark = 0
	}
	return true
}

func (f *following) ecount(e int, n int64) {
	r := f.rec[e]
	if f.mapped && r.mark == markRecuts && r.xn == xnStart {
		f.resolve(e, n)
	}
}

func (f *following) recut(e, x, k int, n int64) {
	r := f.rec[e]
	r.cut = x & 0x7F
	var v int
	if r.mark == markRecuts {
		v = f.recutRead(e, k, n)
		if v < 0 {
			return
		}
	} else {
		v = f.read(e)
	}
	if k&0xC0 == 0xC0 {
		v = f.d3
	}
	if v&7 == 0 {
		return
	}
	f.recutRunning(e, n)
}

func (f *following) selects(e, value, k int, n int64) {
	r := f.rec[e]
	if f.song.syncs && r.shape == 10 {
		if f.mapped && r.mark == markRecuts {
			f.resolve(e, n)
		}
		if k&0x40 != 0 || f.claims&(1<<e) == 0 || f.read(e) == 0 {
			f.write(e, value)
			return
		}
	}
	if f.mapped && r.mark == markRecuts && r.xn != xnStart {
		f.selectListed(e, value, n)
	}
	f.write(e, value)
}

// syncs is for a row with a sync, which reads the select of each effect to
// find the voices that are in use (sync.S, SBUSY).
func (f *following) syncs(row int, n int64) {
	s := f.song
	if !s.syncs || (s.at(row, 1)|s.at(row, 3)|s.at(row, 5))&0x20 == 0 {
		return
	}
	for e := 0; e < 4; e++ {
		if s.effects&(1<<e) != 0 {
			if f.mapped && f.rec[e].mark == markRecuts {
				f.resolve(e, n)
			}
			f.read(e)
		}
	}
}

// copyRead reads the selects of all effects for copy from frame, after a row
// has changed one (play.S, ymxr_cread).
func (f *following) copyRead(n int64) {
	if f.song.copy < 0 || !f.dirty {
		return
	}
	f.dirty = false
	for e := 3; e >= 0; e-- {
		if f.song.effects&(1<<e) != 0 {
			if f.mapped && f.rec[e].mark == markRecuts {
				f.resolve(e, n)
			}
			f.read(e)
		}
	}
	f.xnew = 0x8F
}

// copyTest tests one effect in each frame, for whether it still runs copy
// from frame (buffer.S, ymxr_bcxon).
func (f *following) copyTest(n int64) {
	if f.song.copy < 0 || f.xnew == 0 {
		return
	}
	if f.xnew&0x80 != 0 {
		f.xnew &= 0x7F
		return
	}
	if f.defers && f.mapped && f.xpend != 0 {
		// while a start is deferred, no effect is tested, and all four are
		// tested again later
		f.xnew = 0x0F
		return
	}
	e := bits.Len(uint(f.xnew&0x0F)) - 1
	f.xnew &^= 1 << e
	if f.xon&(1<<e) != 0 || f.song.effects&(1<<e) == 0 {
		return
	}
	if f.mapped && f.rec[e].mark == markRecuts {
		f.resolve(e, n)
	}
	f.read(e)
}

func (f *following) claimRows(row int, n int64) {
	for _, entry := range f.song.claims.Entries {
		if entry.Row != row {
			continue
		}
		i := entry.Effect
		// the next frame reads the records again (play.S, ymxr_clmasks)
		f.dirty = true
		if entry.Restore {
			// stops the effect, as a row with a stop does
			f.claims &^= 1 << i
			if f.defers && f.rec[i].pending != 0 {
				f.pend(i, true, n)
			} else {
				f.unticked(i, n)
			}
			f.timerRow(i, rowStop, n)
			if f.mapped && f.rec[i].mark == markRecuts {
				f.stop(i, n)
			}
			f.write(i, 0)
		} else {
			f.claims |= 1 << i
			if f.mapped && f.rec[i].mark == markRecuts {
				f.stop(i, n)
			}
			f.write(i, 0)
		}
	}
}

// switchTo is for the switch of effect e in a tick of frame n - 1 (buffer.S,
// ymxr_mperf). The tick was now cycles after the call of play, and the next
// one is for row place of the new source. The record gets the values of the
// deferred start, and the model follows its source.
func (f *following) switchTo(e int, n int64, now float64, place int64) {
	r := f.rec[e]
	a := r.armed
	if r.pending != 0xFF || a == nil {
		return
	}
	r.first = a.source
	r.crun = 0
	if f.cutE[e] {
		r.crun = a.cut
	}
	if f.mapE[e] {
		r.run = a.mapping
	}
	if ymxr.IsPitch(r.target) {
		r.run = 0
	}
	r.shape = f.shapeOf(r, r.first)
	r.pending = 0
	r.armed = nil
	r.mark = 0
	f.dirty = true
	kept, rate := r.count, r.arate < 0
	r.arate = 0
	if rate {
		// a row changed the rate while the start was deferred, so the count
		// and the select of the start come from where they were saved
		// (ymxr_mperfr)
		r.count = r.acn
		r.sel = a.control & 7
	}
	if r.sel&7 == 0 {
		r.aok = false
		return
	}
	prescaler := ymxr.Prescaler[r.sel&7]
	count := r.count
	if count == 0 {
		count = 256
	}
	pd := float64((n-1-r.as)*f.length)/65536.0 + now
	ao := pd
	if a.control&0x40 == 0 {
		acount := r.acount
		if acount == 0 {
			acount = 256
		}
		ao = pd + float64((acount-count)*prescaler)
	}
	r.aok = true
	t := prescaler * count
	if f.mapped && t != r.period {
		r.period = t
		r.key = -1
	}
	if rate {
		r.period = t
		r.key = int64(r.sel)<<16 | int64(r.count)
		r.count = kept
		r.arate = -1
	}
	r.ao = ao
	r.ar = place
	if !f.song.playsOnce(r.first) {
		r.from = r.first
		r.mark = markLoopSwitched
		return
	}
	end := f.last(r)[1]
	if f.early {
		end = f.stopFrom(r, place, end)
	}
	if place > end {
		return
	}
	d := float64(end-place+1)*float64(t) + ao
	r.fhalt = r.as + 1 + int64(FloorDiv(d*65536, float64(f.length)))
	r.from = r.first
	r.mark = markSwitched
	if r.fhalt < f.next {
		f.next = r.fhalt
	}
}

// notePeriod has the two bits of a note after which a row writes a period: the
// set bit and the coarse bit.
const notePeriod = ymxr.NoteSet | ymxr.NoteCoarse

// notes is for the notes of a row. A note with the coarse bit under a running
// pitch source reads the select, because the period is not written if the timer
// is stopped (pitch.S, PITCHROW). Such a row can also set the cut.
func (f *following) notes(row int, n int64) {
	s := f.song
	if s.pitch.at < 0 {
		return
	}
	for e := 0; e < 4; e++ {
		if s.effects&(1<<e) != 0 && f.rec[e].shape == shapePitch &&
			s.at(row, ymxr.Effect+4*e+1)&0x80 == 0 &&
			s.at(row, s.pitch.at+4+e)&notePeriod == notePeriod && f.read(e)&7 != 0 {
			f.pitchCut(e, row, n)
		}
	}
}

// pitchCut changes the cut of a running pitch source to that of a row
// (pitch_cut.S, PCUTROW). For the model it is a change of the cut of a source
// that repeats (follow).
func (f *following) pitchCut(e, row int, n int64) {
	r, s := f.rec[e], f.song
	if !s.pitch.cuts || s.cutAt < 0 {
		return
	}
	if x := s.at(row, s.cutAt+e); x&0x80 != 0 {
		r.cut = x & 0x7F
	}
	if r.cut == r.crun {
		return
	}
	if r.mark != 0 {
		f.follow(e, n)
	}
	r.crun = r.cut
}

// frame prepares frame n: first the switches in the ticks of the frame
// before, then the pass, and then the work for the row. row is -1 after the
// end of a tune that plays once. The first access to each select goes in
// first.
func (f *following) frame(n int64, row int, switches []tickedSwitch) {
	for _, r := range f.rec {
		if r.pending == 0x80 {
			r.pending = 0xFE
			if r.aok {
				r.pending = 0xFF
			}
		}
	}
	switched := false
	for _, one := range switches {
		if f.rec[one.effect].pending == 0xFF {
			f.switchTo(one.effect, n, one.now, one.place)
			switched = true
		}
	}
	f.pass(n, switched)
	f.first = [4]int{accessNone, accessNone, accessNone, accessNone}
	f.some = [4]bool{}
	if row < 0 {
		return
	}
	f.notes(row, n)
	for e := 0; e < 4; e++ {
		if f.song.effects&(1<<e) != 0 {
			f.effect(e, row, n)
		}
	}
	for _, one := range f.some {
		f.dirty = f.dirty || one
	}
	f.copyRead(n)
	f.syncs(row, n)
	f.copyTest(n)
	f.claimRows(row, n)
}
