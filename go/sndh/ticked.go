package sndh

// The warning of #473, decision 17: the reads of a select where the
// buffered core's model of the ticks answers otherwise than the timer.
//
// The buffered core prepares a frame ahead of its play call, and where the
// frame's code reads an effect's select it reads the model of the ticks,
// which follows the timer of each source that plays once from its start,
// and from each row after it that changes the timer, to its halt
// (buffered.md). This file plays a subtune twice without a 68000, frame by
// frame at L, the time from one play call to the next. The plain player's
// side is the timers as SPEC.md 4 and 5.1 define them, tick by tick, in
// the rig's model of the MFP: each timer counts in MFP cycles, the play
// calls are L apart, and a tick at the instant of a play call comes after
// it. The buffered core's side is the record of each effect as the core's
// advance computes it: the following of a source that plays once, the rows
// that change its timer without a start (pass 3b), the lists of the recuts
// and their resolves (decisions 18 and 19), the switch of a deferred
// start, at the tick of the plain player that performs it, and the test of
// copy from frame, which starts again in a frame where a start is pending
// in the player without the ring. A read counts as the rig's -ticked check
// counts it: the first access of a frame's code to the select of an effect
// the tune has claimed, before the frame's play call, where that access is
// a read; the model answers it otherwise where the select it reads and the
// timer's control register differ in whether the timer counts. A recut's
// read of a select other than 0 of a start the model has not read is left
// out, and the frame's next access is then its first: the recut joins the
// list, whose testing entry reads the timer at play, or the list resolves
// first (buffer.S, ymxr_bxhead).
//
// The model runs TickedFrames frames, or the first pass and one pass of
// the loop where those are more. A tool that writes a file of a buffered
// core names each subtune with such reads in a warning, and writes the
// file as it does without one (tools.md 7.2, 12.5, 13.1). The Java tree's
// Ticked is the same model.

import (
	"bytes"
	"fmt"
	"math"
	"math/bits"
	"sort"
	"strings"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// TickedFrames is the frames the model runs at least: those of the rig's
// run.
const TickedFrames = 3000

// tickedListed is the frames a warning lists before the count of the rest.
const tickedListed = 5

// VBLLength is the length of a frame of a PAL VBL, 49,100 and 15,729 /
// 65,536 MFP cycles, in 1 / 65,536 of an MFP cycle (BINARIES.md 4.11).
const VBLLength = 49100*65536 + 15729

// LengthOf is L0 of a rate, 2,457,600 MFP cycles over the rate, in 1 /
// 65,536 of an MFP cycle, rounded down.
func LengthOf(rate int) int64 {
	return int64(ymxr.MFP) * 65536 / int64(rate)
}

// timerOf is the timer each effect runs, A, D, B and C.
var timerOf = [4]string{"A", "D", "B", "C"}

// TickedCore is the core under the tunes: with the lookup (Mapped) and the
// deferred start (Defers), and three masks, bit i set where effect i has
// the paths of a mapping, of a cut and of a deferred start
// (doc/LINKER.md).
type TickedCore struct {
	Mapped, Defers  bool
	Map, Cut, Defer int
}

// CarriedCore is a core as carried, every path of each effect in.
func CarriedCore(mapped, defers bool) TickedCore {
	return TickedCore{Mapped: mapped, Defers: defers, Map: 0xF, Cut: 0xF, Defer: 0xF}
}

// LinkedCore is the core linked for tunes, its masks those of the blocks
// the link keeps (BlocksOf).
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
	return core
}

// TickedRead is a read the model answers otherwise: the frame, from 0,
// and the effect.
type TickedRead struct {
	Frame, Effect int
}

// TickedRun is a run of the model: the reads of a select it counts, and
// those it answers otherwise than the timer.
type TickedRun struct {
	Reads     int
	Otherwise []TickedRead
}

// TickedFramesOf is the frames the model runs of a tune: TickedFrames, or
// the first pass and one pass of the loop where those are more.
func TickedFramesOf(tune ymxr.File) int {
	pass := 2*tune.Table.Rows() - tune.Table.Repeat()
	if pass > TickedFrames {
		return pass
	}
	return TickedFrames
}

// Ticked is the model's run over the first frames frames of tune at a
// frame of length, in 1 / 65,536 of an MFP cycle, on core; and false where
// a row starts a source or selects a cut the file does not have, which the
// model does not read.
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

// TickedWarning is the warning's text for reads, or "" where there are
// none: each timer with such reads, its frames, the first five and a count
// of the rest.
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
		timers = append(timers, "Timer "+timerOf[e]+" in "+listed(frames))
	}
	return "the buffered core's model of the ticks answers reads of a select otherwise" +
		" than the timer: " + strings.Join(timers, "; ")
}

// listed is "frame F", or "frames F1, F2 and F3", the first five and then
// "and N more".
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

// TickedWarnings is the warnings of a file of a buffered core around
// tunes, the subtunes with their claims filled in, each frame of subtune i
// of one of the lengths lengths[i] lists: a line a subtune with reads the
// model answers otherwise at any of them, "tune N: " before it where there
// are several subtunes.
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

// Warnings is the warnings of file, an SNDH file; with prg the program
// around it, whose stub writes the frame's length: those of the load
// (LoadWarnings), and on a buffered core those of the ticks. The subtunes,
// their claims and the core's paths are read from the file. An error where
// a subtune does not read. A subtune of an SNDH file plays at L0 of its
// rate; in a program the stub writes L: the VBL's from the VBL, the field
// at 34 from Timer C on a stub of one rate, L0 on a stub of several rates,
// and both of the first two where -pal leaves the clock to the display
// (BINARIES.md 4.11).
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
	if flags&CoreBuffered == 0 {
		return LoadWarnings(tunes, lengths, flags), nil
	}
	core, err := coreOf(file, at, flags, tunes)
	if err != nil {
		return nil, err
	}
	return append(LoadWarnings(tunes, lengths, flags),
		TickedWarnings(tunes, lengths, core)...), nil
}

// coreOf is the core at at of file: as carried where its bytes past the
// descriptor are those of the carried core of its flags word, and otherwise
// linked for tunes. The SNDH writer fills in the descriptor's offsets.
func coreOf(file []byte, at, flags int, tunes []ymxr.File) (TickedCore, error) {
	mapped := flags&coreMap != 0
	defers := flags&coreDefer != 0
	carried, err := binaries.Read(binaries.Named(flags&coreMonitor != 0, flags&coreLean != 0,
		flags&corePcrel != 0, defers, mapped, flags&CoreCallbacks != 0, true))
	if err != nil {
		return TickedCore{}, err
	}
	from := CorePagesAt + 4
	if at+len(carried) <= len(file) &&
		bytes.Equal(file[at+from:at+len(carried)], carried[from:]) {
		return CarriedCore(mapped, defers), nil
	}
	return LinkedCore(mapped, defers, tunes), nil
}

// frameLengths is the lengths a frame of a subtune at rate may have, in
// prg or, where it is nil, in an SNDH file. The stub's field is 0 where
// its key loop leaves the rows to the play calls, and a frame from Timer C
// is then L0 on average.
func frameLengths(rate int, prg []byte) []int64 {
	if prg == nil || ymxr.GetWord(prg, Header+stubVersionAt) != stubVersion {
		return []int64{LengthOf(rate)}
	}
	flags := ymxr.GetWord(prg, Header+StubFlagsAt)
	timerC := int64(uint32(ymxr.GetLong(prg, Header+StubLengthAt))) * 65536
	if timerC == 0 {
		timerC = LengthOf(rate)
	}
	switch {
	case flags&FlagVBL != 0:
		return []int64{VBLLength}
	case flags&FlagPAL != 0:
		return []int64{VBLLength, timerC}
	}
	return []int64{timerC}
}

// ------------------------------------------------------------ the tune

// tickedMarker is the column of the marker of each target (SPEC.md 2.1),
// as the rig's model reads it.
var tickedMarker = [28]int{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
	1, 1, 1, 1, 1, 1, 1, 2, 0, 0, 0, 1, 1, 1}

// markerOf is the column of the marker of target t, 0 past the table.
func markerOf(t int) int {
	if t < len(tickedMarker) {
		return tickedMarker[t]
	}
	return 0
}

// tickedSource is a source: its rows, its repeat row and its columns, nil
// for copy from frame.
type tickedSource struct {
	rows, repeat int
	columns      [][]byte
	counted      bool
}

// song is the tune as the model reads it: the table's columns, its rows
// and repeat row, the effects byte, the columns of the mappings and the
// cuts, the sources from 1, the cuts from 1, copy from frame's source or
// -1, and the claim list.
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
}

// songOf is the tune, and false where a row starts a source or selects a
// cut the file does not have.
func songOf(tune ymxr.File) (*song, bool) {
	table := tune.Table
	s := &song{rows: table.Rows(), repeat: table.Repeat(), effects: tune.Effects & 0xFF,
		syncs: ymxr.HasSyncs(tune.Effects), mappingAt: tune.Mapping(0),
		cutAt: tune.CutColumn(0), copy: -1, claims: tune.Claims}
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

func sourceOf(table *dtx.Table, counted bool) *tickedSource {
	out := &tickedSource{rows: table.Rows(), repeat: table.Repeat(), counted: counted}
	for c := 0; c < table.Columns(); c++ {
		out.columns = append(out.columns, table.Column(c))
	}
	return out
}

// at is the value of column c of row r.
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

// cutRows is the first and the last row of cut c of a source of r rows.
func (s *song) cutRows(c, r int) [2]int64 {
	if c == 0 {
		return [2]int64{0, int64(r - 1)}
	}
	return s.cuts[c-1]
}

// owned is the effects whose timers the tune has at init (SPEC.md 3.6).
func (s *song) owned() int {
	explicit := 0
	for _, entry := range s.claims.Entries {
		explicit |= 1 << entry.Effect
	}
	return s.claims.Init | (s.effects & 0x0F &^ explicit)
}

// ------------------------------------------------------------ the plain player

// FloorDiv is the floor of x over y, as Python's operator // computes it
// for two floats, which the rig's model uses.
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

// timers is the rig's model of the MFP's four timers, one an effect: each
// timer's control value, its count, the count written while it counts or
// -1, and the cycles to its next tick from the current play call.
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

// pendingStart is a deferred start a row leaves pending on the plain
// player.
type pendingStart struct {
	source, using       int
	reset, timer        bool
	selects, count, cut int
}

// plainEffect is an effect of the plain player (SPEC.md 4).
type plainEffect struct {
	target, using, source int
	connected             bool
	place                 int64
	cut, crun             int
	pending               *pendingStart
	count                 int
}

// tickedSwitch is the switch of a deferred start, which a tick performs:
// the effect, the tick's cycles past its play call, and the row the next
// tick reads.
type tickedSwitch struct {
	effect int
	now    float64
	place  int64
}

// plain is the plain player of a tune, a frame at a time: its play call,
// then the ticks before the next.
type plain struct {
	song     *song
	clocks   float64
	timers   *timers
	fx       [4]plainEffect
	owned    int
	row      int
	ended    bool
	switches []tickedSwitch
	due      func(i int) // a tick of effect i is due, before it runs; or nil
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
		case k&0x80 != 0 && k&0x08 != 0 && fx.connected && p.counting(i):
			count := fx.count
			if n != 0 || k&0x10 != 0 {
				count = n
			}
			fx.count = count
			fx.pending = &pendingStart{source: source, using: fx.target, reset: k&0x20 != 0,
				timer: k&0x40 != 0, selects: k & 7, count: count, cut: fx.cut}
			return
		default:
			fx.pending = nil
			rr := s.rowsOf(source)
			fx.crun = fx.cut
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
		}
	} else if x&0x80 != 0 && counted && fx.connected && fx.source != 0 {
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
		}
		p.timers.control(i, k&7)
		if k&0x20 != 0 && (src&0x80 == 0 || src == 0x80) && fx.connected && fx.source != 0 {
			fx.place = s.cutRows(fx.crun, s.rowsOf(fx.source))[0]
		}
	} else if n != 0 {
		p.timers.data(i, n)
		fx.count = n
	}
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
	fl := s.cutRows(fx.crun, r)
	copying := s.copy > 0 && fx.source == s.copy
	var last bool
	if fx.crun != 0 || source == nil || source.counted || copying || source.columns == nil {
		last = fx.place == fl[1]
	} else {
		marker := min(markerOf(fx.using), len(source.columns)-1)
		last = source.columns[marker][fx.place]&0x80 != 0
	}
	if !last {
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
		fx.pending = nil
		p.switches = append(p.switches, tickedSwitch{effect: i, now: now, place: fx.place})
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

// step plays a frame: the play call's writes at its start, then the ticks
// due before the next play call.
func (p *plain) step() {
	p.switches = nil
	t := p.timers
	if !p.ended {
		r := p.row
		t.now = 0.0
		for i := 0; i < 4; i++ {
			if p.song.effects&(1<<i) != 0 {
				p.effect(i, r)
			}
		}
		p.claims(r)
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
	// markRecuts is the mark of a record whose start or recuts a list
	// records.
	markRecuts = 2
	// markSwitched is the mark of a source a switch follows.
	markSwitched = 4
	// markStop is the mark of a timer a row of pass 3b leaves stopped.
	markStop = 6
	// markRow is the mark of a row of pass 3b until the pass of the next
	// frame.
	markRow = 7
	// markLoop is the mark of a start of a source that loops whose row
	// resets the timer and the place.
	markLoop = 8
	// markLoopRow is the mark of the following of a source that loops,
	// from a row of pass 3b.
	markLoopRow = 9
	// markLoopSwitched is the mark of a source that loops after a deferred
	// start's switch, which the anchor follows.
	markLoopSwitched = 10
	// markDone is the bit of the mark of a following whose timer has
	// halted.
	markDone = 0x10
	// rowStart, rowCount and rowStop are the flags of a row of pass 3b: a
	// start of the gap, a count, a stop; bits 7 to 5 are those of the
	// control column, and bit 0 a timer that counts at the row.
	rowStart = 8
	rowCount = 0x10
	rowStop  = 2
	// far is the frames to a halt 2^32 cycles or more past its start.
	far = 0x7FFF0000
	// xnStart is the list's count of a start the model has not read.
	xnStart = -1
	// xnList is the bit of the list's count of a start's list.
	xnList = 0x40
	// xnMost is the most entries a list records.
	xnMost = 7
	// xcSelect is an entry of a select the row writes.
	xcSelect = 0xFF
	// shapeSquare is the square handler, a shape.
	shapeSquare = 0xFF
	// accessNone and accessWrite are the first access of a frame's code
	// to a select: none, or a write; a read is the select it reads, 0 or
	// above.
	accessNone  = -1
	accessWrite = -2
)

// armed is the armed start of a deferred start.
type armed struct {
	source, control, cut, mapping int
}

// record is an effect's record on the buffered core (buffer.S,
// equates.S).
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
	// The count of the pending start, once a row has written the running
	// timer's rate.
	acn int
	// Whose rate sel and count are: 0 the running timer's, 1 the pending
	// start's, and -1 from a row that writes the rate while the start is
	// pending, where acn is the start's count. At the switch it stays -1,
	// with count the count the row kept and key the running rate, until a
	// later row writes the count (equates.S, FX_ARATE).
	arate int
	// place is the row the first tick of a following from a row reads.
	place int64
}

// following is the buffered core's model of the ticks and its frame
// code's accesses to each select (buffer.S, effect.S, deferred.S).
type following struct {
	song   *song
	length int64
	// plain is the player without the ring, at the play call of the frame
	// being prepared.
	plain          *plain
	mapped, defers bool
	rec            [4]*record
	mapE, cutE     [4]bool
	// deferE is each effect that defers a start (FX_DEFERS): the model
	// follows each row of it on a source that loops.
	deferE    [4]bool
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
		// before its first start a timer is stopped at place 0, its
		// count unknown, fph 0 (ymxr_minit)
		f.rec[e] = &record{mark: markStop, fstop: -1, xr: 0xFF, key: -1}
		f.mapE[e] = f.mapped && s.effects&ymxr.Maps != 0 && core.Map&(1<<e) != 0
		f.cutE[e] = f.mapped && s.cutAt >= 0 && s.effects&ymxr.Cuts != 0 &&
			core.Cut&(1<<e) != 0
		f.deferE[e] = f.defers && s.effects&ymxr.Defers != 0 && core.Defer&(1<<e) != 0
	}
	f.early = earlyOf(s)
	f.claims = s.owned()
	return f
}

// earlyOf is WS_EARLY: a source that plays once has a marker before its
// last row in its last column (buffer.S, ymxr_minit).
func earlyOf(s *song) bool {
	for _, source := range s.sources[1:] {
		if source == nil || source.counted || source.columns == nil ||
			source.repeat != source.rows {
			continue
		}
		last := source.columns[len(source.columns)-1]
		for r := 0; r < source.rows-1; r++ {
			if last[r]&0x80 != 0 {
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

// qf is q of d cycles and the fraction fr / 65,536 after a row of pass 3b
// (ymxr_mqf): q of d, plus 1 where that frame's play call comes at most d
// cycles and the fraction on, and q + 1 is below 65,536.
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

// rowsTo is the first row with a marker before last in the column of the
// running handler (buffer.S, ymxr_mrows).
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

// stopFrom is the row that stops the timer of r from place, where
// WS_EARLY is set (buffer.S, ymxr_mstop): the first row from the place to
// the row before last whose marker is set in the column of the running
// handler, and otherwise last, also the row of a counted source and a
// square (rowsTo).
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

// one is the following of the start of r from frame n (ymxr_mone): q, or
// -1 where the following ends; a halt in frame n leaves the select 0 and
// the mark 1 with markDone.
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

// pass is the pass at the head of frame n's advance (ymxr_mfol), which
// follows the timer of a row of pass 3b in frame n - 1 from that row
// (ymxr_mnew).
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

// resolve is the resolve of the record of effect e at frame n (ymxr_bres).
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
		// the halt in frame n or before it clears the select: a write of
		// the frame's code, but in the resolve of the recuts of a start
		// the model has not read, which the reads leave out (ymxr_bstl)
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

// timerRow is a row of pass 3b on effect e at frame n, which changes a
// timer the model follows without a start (emits.S, ETAKE; buffer.S,
// ymxr_mtake): the timer at the row and flags, the row's, in the record.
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

// again is whether a count alone is the one the counting timer of effect e
// reloads already: the row changes no tick, and the record keeps its
// following (emits.S, ECOUNT).
func (f *following) again(e, count int) bool {
	r := f.rec[e]
	return r.count == count && r.sel != 0 && r.arate == 0
}

// controlRow is a row of pass 3b that sets the control column k: its bits
// 7 to 5 the flags (ETAKEK).
func (f *following) controlRow(e, k int, n int64) {
	if k&0x80 != 0 {
		f.timerRow(e, k&0xE0, n)
	}
}

// gapStart is a start of source s with the control byte k below 0xE0, the
// gap (ETAKES, ymxr_mtakes): a row of pass 3b where s plays once, where s
// is a square or a source of one row after a source that plays once, and on
// an effect that defers a start where s is any source. Another start after
// a source that loops makes the mark 0.
func (f *following) gapStart(e, s, k int, n int64) {
	source := f.song.sources[s]
	r := f.rec[e]
	if k >= 0xE0 || r.mark == 0 {
		return
	}
	if !f.deferE[e] && (source == nil || source.columns == nil ||
		source.repeat != source.rows && (loops(r) || !small(source))) {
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

// loops is whether the model counts the place of a source that loops.
func loops(r *record) bool {
	return r.mark == markLoop || r.mark == markLoopRow || r.mark == markLoopSwitched
}

// small is a square or a source of one row: one column, at most two rows,
// repeating to row 0 and not counted.
func small(source *tickedSource) bool {
	return len(source.columns) == 1 && !source.counted && source.repeat == 0 &&
		source.rows <= 2
}

// last is row F of the running cut and the row that stops the timer
// (ymxr_mlast): the cut's F and L under a cut 1 to 127 on shapes 4 to 10,
// and 0 and R - 1 otherwise.
func (f *following) last(r *record) [2]int64 {
	if f.mapped && r.crun != 0 && r.shape >= 4 && r.shape != shapeSquare {
		return f.song.cuts[r.crun-1]
	}
	return [2]int64{0, int64(f.song.rowsOf(r.first) - 1)}
}

// end is the row whose tick ends a pass of the running source, and its
// loop row, of a source that loops (ymxr_mend): rows 1 and 0 of a square,
// row 0 of a source of one row, under a running cut 1 to 127 its L and
// the cut's loop row (cut.S, ymxr_xpass), and R - 1 and RR otherwise.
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

// at is the timer of effect e at the play call of frame n, at a row of
// pass 3b (ymxr_mat): where it counts, the cycles to its next tick in fph
// and fphf, in 1 / 65,536 of a cycle, and the row that tick reads in
// fhalt; where it is stopped, the count in fph and the place in fhalt.
// The mark is then markRow until the pass of frame n + 1; another
// source's start leaves the mark 0. markLoop counts as mark 1 and
// markLoopRow as mark 3, the place folded into the loop past the first
// pass, at a start and on an effect that defers one at every row; another row
// leaves the mark 0. After a switch the timer counts from the anchor.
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
		if ra < 0 || ra > 65535 {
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

// firstRow is the row the first tick of the following of r reads, from a
// row or a resolve (ymxr_mrow1): on the counted shapes the row the cut or
// the source ends at less J, plus 1, and otherwise the row's, since a marker
// before the last row can stop the timer.
func (f *following) firstRow(r *record) int64 {
	if r.shape >= 4 && r.shape != shapeSquare {
		return f.last(r)[1] + r.fstop + 1
	}
	return r.place
}

// atRow is the record at a row of pass 3b, counting 1 where the timer
// counts.
func (f *following) atRow(r *record, counting int) {
	r.rowf = counting
	r.mark = markRow
	f.leftHi += 4
	if f.defers {
		r.aok = false
	}
}

// fresh is the following of the timer of r from a row of pass 3b in frame
// n - 1, at the pass of frame n (ymxr_mnew), in the order of SPEC.md 4.3:
// the stop, the reset or the select, the count, then the place. A
// counting timer has mark 3 from the row's frame, O = phi - T, J the rows
// from the place to the row that stops the timer, and the halt; on a
// source that loops it has markLoopRow, J the rows from the place to the
// end of the pass, and no halt; a stopped timer has markStop, the count in fph and the place in fhalt. Before the
// first start, source 0, the timer stays stopped at its place; a row that
// starts it there, or a select that starts a stopped timer at a count no
// row has written, fph 0, ends the following.
func (f *following) fresh(r *record, n int64) {
	switch {
	case r.arate == 0:
		f.following(r, n)
	case r.rowf&(0x40|rowCount) != 0:
		f.following(r, n)
		r.arate = 0
	default:
		// the record's count is another than the running timer's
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

// stopped is the count a stop leaves on a counting timer whose next tick
// is w and the fraction fr past the play call: phi over the prescaler,
// rounded up, at least 1.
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

// recutRead is a recut's read of the select where the record lists recuts
// (ymxr_bxsel): the select, or -1 or 7 where the recut joins the list.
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
	// the select of a start the model has not read (ymxr_bxhead): other
	// than 0, the recut joins the list, whose testing entry reads the
	// timer at play, or the list resolves first, so the read is left out
	// of the reads, and 0 is a read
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

// room is BXROOM: whether a list records the recut of r.
func room(r *record) bool {
	if r.cut == 0 && r.crun == 0 {
		return false
	}
	return r.shape >= 4 && r.shape != shapeSquare
}

// joins is JCLASS: -1 where the recut leaves the counted handler of one
// column, 7 otherwise.
func joins(r *record) int {
	if r.run == 0 && (r.shape == 4 || r.shape == 7) {
		return -1
	}
	return 7
}

// selectListed is a select the row writes where the record lists recuts
// (ymxr_bxrun).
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

// follow lists a recut of a source the model follows (ymxr_bfol); a
// recut of a source that loops is a row of pass 3b on an effect that defers
// a start, and makes the mark 0 on another.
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
		// from the anchor: frame AS + 1, AO, and AR complemented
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

// recutRunning is a recut of a running timer (ymxr_brecut).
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

// shapeOf is the handler a start of source s selects (lookup_kinds.S):
// under a cut 1 to 127 a counted one, for a square and a source of one row
// as well (cut.S, ymxr_kone).
func (f *following) shapeOf(r *record, s int) int {
	source := f.song.sources[s]
	if source == nil || source.columns == nil {
		return 0
	}
	columns := len(source.columns)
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

// start is a start of source s (emits.S, EMARK and EHEAD; buffer.S,
// ymxr_mlstart).
func (f *following) start(e, s, k int, n int64) {
	r := f.rec[e]
	r.first = s
	r.shape = f.shapeOf(r, s)
	if !f.song.playsOnce(s) {
		if one := f.song.sources[s]; k >= 0xE0 &&
			(f.deferE[e] || one != nil && one.columns != nil) {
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

// effect is the frame code of effect e in the row (effect.S, EFFECT).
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
		// the row's read of the record, where the switch has come, no
		// start is armed or the model does not predict the switch (BCSOME)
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
			} else if f.mapped && k&0x80 == 0 && r.mark == markRecuts {
				f.resolve(e, n)
			}
			if x&0x80 != 0 && f.cutE[e] {
				r.cut = x & 0x7F
			}
			if f.cutE[e] {
				r.crun = r.cut
			}
			if m&0x80 != 0 && f.mapE[e] {
				r.mapping = m & 0x7F
			}
			if f.mapE[e] {
				r.run = r.mapping
			}
			f.start(e, source, k, n)
		}
	} else {
		if f.cutE[e] && x&0x80 != 0 {
			f.recut(e, x, k, n)
		}
		if f.mapE[e] && m&0x80 != 0 {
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
			if count != 0 || k&0x10 != 0 {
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

// countRow is a count the row writes without a control byte, other than
// the one the counting timer reloads (emits.S, ECOUNT).
func (f *following) countRow(e int, n int64) {
	r := f.rec[e]
	if r.pending != 0 {
		r.pendRow()
		return
	}
	f.timerRow(e, rowCount, n)
	r.aok = false
}

// writeCount is the count the row writes: the running timer's where a start
// is pending.
func (r *record) writeCount(count int) {
	r.count = count
	if r.pending != 0 {
		r.acount = count
	}
}

// pendRow is a row that writes the running timer's rate while a start is
// pending, before its writes: the record keeps the count of the start
// (ymxr_mprow).
func (r *record) pendRow() {
	if r.arate >= 0 {
		r.acn = r.count
		r.arate = -1
	}
}

// anchor is the anchor of a start at the frame (ymxr_banchor).
func (f *following) anchor(e, k int, n int64) {
	r := f.rec[e]
	if k >= 0xE0 {
		r.aok = true
		return
	}
	r.aok = false
	if f.mapped && k&0x80 == 0 && r.mark == markRecuts {
		f.resolve(e, n)
	}
}

// pend is a row that acts on an effect with a start pending (ymxr_pend):
// the start dropped where drop is set, and the running timer followed from
// frame n's play call.
func (f *following) pend(e int, drop bool, n int64) {
	if drop {
		f.rec[e].arate = 0
		if f.rec[e].pending == 0xFF {
			f.dropped(e, n)
		}
		f.rec[e].pending = 0
		f.rec[e].armed = nil
		if f.mapped {
			f.xpend &^= 1 << e
		}
	}
}

// dropped is the running timer of effect e where frame n drops the start
// pending on it (ymxr_mdrop): the record as after a switch, the anchor at
// frame n's play call, tick 1 the timer's next tick, and the key the
// running rate, since the record's count is the start's.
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

// arm is a deferred start (ymxr_arm): whether it is armed; false where the
// timer is stopped and the start is at the frame.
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
			// the anchor out of the following (ymxr_manch)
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

// syncs is a sync's busy voices, where the row syncs one (sync.S, SBUSY).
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

// copyRead is copy from frame's read of the records (play.S, ymxr_cread).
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

// copyTest is the test of one effect a frame for its handler of copy from
// frame (buffer.S, ymxr_bcxon).
func (f *following) copyTest(n int64) {
	if f.song.copy < 0 || f.xnew == 0 {
		return
	}
	if f.xnew&0x80 != 0 {
		f.xnew &= 0x7F
		return
	}
	if f.defers && f.mapped && f.xpend != 0 {
		// a start pending in the player without the ring: the four
		// tested again, and no effect aimed in the frame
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
		if entry.Restore {
			f.claims &^= 1 << i
		} else {
			f.claims |= 1 << i
			if f.mapped && f.rec[i].mark == markRecuts {
				f.stop(i, n)
			}
			f.write(i, 0)
		}
	}
}

// switchTo is the switch of the start armed on effect e, which a tick made
// in frame n - 1, now cycles past its play call, the armed source's next
// tick at row place: the record the armed start's, and its source followed
// where it plays once (buffer.S, ymxr_mperf).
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
	r.shape = f.shapeOf(r, r.first)
	r.pending = 0
	r.armed = nil
	r.mark = 0
	f.dirty = true
	kept, rate := r.count, r.arate < 0
	r.arate = 0
	if rate {
		// a row wrote the rate while the start was pending, whose count
		// and select are the start's (ymxr_mperfr)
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

// frame is frame n: the switches the ticks of frame n - 1 made, the pass,
// then the frame code of row, -1 past the end of a tune that plays once;
// the first access of the frame's code to each select in first.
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
