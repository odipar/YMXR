package schema_test

import (
	"bytes"
	"fmt"
	"hash/crc32"
	"maps"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/check"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/ymxs"
)

// These tests play a tune with pitch targets and its file, each with a player
// for that alone, and compare the registers. The tunes are two of YMXS and
// random ones, which are the same as in the Java test.

// pitchTune is the tune of pitch.json in the conformance kit of YMXS. Timer A
// plays a tone at three levels, Timer B a chord and then the source of Timer A,
// and Timer C the buzzer.
const pitchTune = `{
  "format": "ymxs",
  "version": 16,
  "tunes": [
    {
      "title": "Pitch targets",
      "composer": "",
      "writer": "by hand",
      "rate": 50,
      "rows": 8,
      "repeat": 1,
      "sources": [
        {"name": "triangle", "repeat": 0, "values": [0,1,2,1]},
        {"name": "chord", "repeat": 0, "values": [0,1,2]},
        {"name": "buzzer", "repeat": 0, "values": [[0,8],[1,12]]}
      ],
      "transformations": [
        {"name": "half", "entries": [0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}
      ],
      "toneScale": {
        "period": 250478592,
        "octave": 512
      },
      "buzzerScale": {
        "period": 15654912,
        "octave": 1024
      },
      "detunes": [
        {"name": "around", "entries": [-14,0,14]},
        {"name": "major", "entries": [0,171,299]},
        {"name": "flat", "entries": [0,0,0]},
        {"name": "octave", "entries": [0,1024]}
      ],
      "registers": {
        "r7": [56,-7],
        "r8": [12,-7],
        "r9": [0,10,-6],
        "r10": [0,-1,16,-2,0,-2]
      },
      "timerA": {
        "source": [1,1,-6],
        "target": [31,-7],
        "prescaler": [200,-7],
        "count": [123,-7],
        "timerReset": [1,1,-6],
        "placeReset": [1,1,-6],
        "note": [1536,-1,1579,-1,1664,-1,1536,-1],
        "detune": [1,-2,3,1,-3]
      },
      "timerB": {
        "source": [-1,2,-2,1,-3],
        "target": [-1,32,-6],
        "prescaler": [-1,200,-6],
        "count": [-1,246,-6],
        "timerReset": [-1,1,-6],
        "placeReset": [-1,1,-1,1,-4],
        "mapping": {
          "r3": [1,-7]
        },
        "note": [2048,-4,2091,-1,2048],
        "detune": [2,-4,3,-1,2]
      },
      "timerC": {
        "source": [-2,3,-5],
        "target": [-2,34,-5],
        "prescaler": [-2,64,-5],
        "count": [-2,96,-1,90,-3],
        "timerReset": [-2,1,-5],
        "placeReset": [-2,1,-5],
        "note": [-2,1024,-1,1120,-3],
        "detune": [-2,4,-5],
        "stop": [-5,1,-2]
      }
    }
  ]
}`

// vibratoTune is the tune of vibrato.json, an example of YMXS. One start plays
// four notes, and two detunes one after the other.
const vibratoTune = `{
  "format": "ymxs",
  "version": 16,
  "tunes": [
    {
      "title": "Four notes with a vibrato",
      "composer": "",
      "writer": "by hand",
      "rate": 50,
      "rows": 64,
      "repeat": 0,
      "sources": [
        {"name": "sine", "repeat": 0, "values": [7,8,10,11,12,13,13,14,14,14,13,13,12,11,10,8,7,6,4,3,
            2,1,1,0,0,0,1,1,2,3,4,6]}
      ],
      "transformations": [],
      "toneScale": {
        "period": 250478592,
        "octave": 512
      },
      "detunes": [
        {"name": "narrow", "entries": [-14,-12,-10,-8,-6,-4,-2,0,2,4,6,8,10,12,14]},
        {"name": "wide", "entries": [-28,-24,-20,-16,-12,-8,-4,0,4,8,12,16,20,24,28]}
      ],
      "registers": {
        "r7": [62,-63],
        "r8": [12,-63]
      },
      "timerA": {
        "source": [1,-63],
        "target": [31,-63],
        "prescaler": [200,-63],
        "count": [64,-63],
        "timerReset": [1,-63],
        "placeReset": [1,-63],
        "first": [0,-63],
        "last": [31,-63],
        "note": [1536,-15,1707,-15,1835,-15,2048,-15],
        "detune": [1,-55,2,-7]
      }
    }
  ]
}`

// dice returns the numbers of a sequence that depends on its first value, the
// same as in the Java test.
type dice struct {
	state uint32
}

// below returns the next number, from 0 to most - 1.
func (d *dice) below(most int) int {
	d.state = d.state*1664525 + 1013904223
	return int(d.state>>16) % most
}

// one reports whether a throw with this number of faces is 0.
func (d *dice) one(faces int) bool {
	return d.below(faces) == 0
}

// randomTune returns a tune in which the timers start sources on pitch targets
// and on volumes, and copy from frame on the tones, and change them.
func randomTune(d *dice) ymxs.Tune {
	tune := ymxs.Tune{Metadata: ymxs.Metadata{Title: "random", Writer: "PitchTest"}, Rate: 50,
		Transformations: []ymxs.Transformation{half, third}}
	tune.ToneScale = &ymxs.Scale{Period: (1000+d.below(3000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	tune.BuzzerScale = &ymxs.Scale{Period: (100+d.below(32000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	order := randomDetunes(d, &tune)
	if d.one(3) {
		randomParts(d, &tune, order)
	}
	// A cut of a change must be inside each source of its timer, so it is in the
	// first rows, whose number is that of the shortest source. Copy from frame
	// has one row, and is in the tunes with one.
	least := []int{1, 1, 4}[d.below(3)]
	tones, buzzers, volumes := randomSources(d, &tune, least)
	// The targets of the timers A to D. A timer has two in the second and the
	// third set.
	targets := [][4][]ymxs.Target{
		{{toneA}, {toneB}, {ymxs.PitchTone{Voice: ymxs.VoiceC}}, {buzzer}},
		{{toneA, toneB}, {ymxs.PitchTone{Voice: ymxs.VoiceC}}, {buzzer}, nil},
		{{toneA, buzzer}, {toneB}, nil, {ymxs.PitchTone{Voice: ymxs.VoiceC}}},
	}[d.below(3)]
	size, seldom := 1+d.below(24), []int{3, 3, 8}[d.below(3)]
	repeat := size
	if !d.one(4) {
		repeat = d.below(size)
	}
	// Timer A can be one that the tune claims in row 0 and restores in the last
	// row.
	claims := (repeat == size || repeat == 0) && d.one(4)
	rows := make([]ymxs.Row, size)
	kept := [4]ymxs.Kept{}
	for f := range rows {
		row := &rows[f]
		row.Operations = map[ymxs.Timer]ymxs.Operation{}
		row.Registers = map[ymxs.Register]int{}
		for _, timer := range ymxs.Timers {
			if d.one(seldom) {
				operation := randomOperation(d, &tune, kept[timer], targets[timer], timer, tones,
					buzzers, volumes, least)
				row.Operations[timer] = operation
				kept[timer] = kept[timer].After(operation)
			}
		}
		for d.one(3) {
			register := ymxs.Registers[d.below(14)]
			if n := ymxs.Number(register); n < 6 || n >= 11 {
				row.Registers[register] = d.below(ymxs.Most(register) + 1)
			}
		}
		if d.one(12) {
			row.Syncs[d.below(3)] = true
		}
		row.Claims[ymxs.TimerA] = claims && f == 0
		row.Restores[ymxs.TimerA] = claims && f == size-1
	}
	if repeat < size {
		tune.Table = ymxs.Repeating(rows, repeat)
	} else {
		tune.Table = ymxs.Once(rows)
	}
	return tune
}

// randomDetunes adds 1 to 6 detunes of 16 levels. Most of them have the levels
// in one order, which it returns.
func randomDetunes(d *dice, tune *ymxs.Tune) []int {
	order := make([]int, 16)
	for level := range order {
		order[level] = level
	}
	if d.one(2) {
		for left := 15; left > 0; left-- {
			at := d.below(left + 1)
			order[left], order[at] = order[at], order[left]
		}
	}
	for number := range 1 + d.below(6) {
		entries, here, step := make([]int, 16), -d.below(1500), 1+d.below(100)
		for _, level := range order {
			entries[level] = here
			if !d.one(4) {
				here += d.below(step)
			}
		}
		if d.one(20) {
			entries[0], entries[1] = entries[1], entries[0]
		}
		tune.Detunes = append(tune.Detunes, ymxs.Detune{Name: fmt.Sprintf("detune %d", number+1),
			Entries: entries})
	}
	return order
}

// randomParts adds three transformations for the level parts and the shape
// parts. Most of them keep this order of the levels, and one in two leaves the
// ones in the middle as they are.
func randomParts(d *dice, tune *ymxs.Tune, order []int) {
	for number := range 3 {
		entries, first, last, steps := make([]int, 16), d.below(8), 15-d.below(8), d.one(2)
		for at, level := range order {
			if steps && at > 0 {
				first = min(15, first+d.below(3))
			}
			entries[level] = order[first]
			if !steps {
				entries[level] = order[min(max(at, first), last)]
			}
		}
		if d.one(20) {
			entries[0], entries[1] = entries[1], entries[0]
		}
		tune.Transformations = append(tune.Transformations, ymxs.Transformation{
			Name: fmt.Sprintf("part %d", number+1), Entries: entries})
	}
}

// randomSources adds sources with this number of rows or more, and returns the
// numbers of those for a tone, for the buzzer and for a volume.
func randomSources(d *dice, tune *ymxs.Tune, least int) (tones, buzzers, volumes []int) {
	add := func(rows [][]int, once bool) int {
		table := ymxs.Repeating(rows, 0)
		if once {
			table = ymxs.Once(rows)
		}
		tune.Sources = append(tune.Sources, ymxs.Source{
			Name: fmt.Sprintf("source %d", len(tune.Sources)+1), Table: table})
		return len(tune.Sources)
	}
	size := func() int {
		if d.one(5) {
			return least
		}
		return min(64, least+d.below([]int{4, 12, 64}[d.below(3)]))
	}
	for range 1 + d.below(3) {
		rows, most := make([][]int, size()), 1+d.below(16)
		for r := range rows {
			rows[r] = []int{d.below(most)}
		}
		tones = append(tones, add(rows, false))
	}
	for range 1 + d.below(2) {
		rows, most := make([][]int, size()), 1+d.below(8)
		for r := range rows {
			rows[r] = []int{d.below(most), 8 + d.below(8)}
		}
		buzzers = append(buzzers, add(rows, false))
	}
	for once := range 2 {
		rows := make([][]int, max(2, least)+d.below(6))
		for r := range rows {
			rows[r] = []int{d.below(16)}
		}
		volumes = append(volumes, add(rows, once == 1))
	}
	return tones, buzzers, volumes
}

// randomCut returns a cut of a source with this number of rows.
func randomCut(d *dice, rows int) *ymxs.Cut {
	first := d.below(rows)
	return &ymxs.Cut{First: first, Last: first + d.below(rows-first)}
}

// randomOperation returns an operation for a timer that keeps these values. A
// start has a value that the timer does not keep yet, and leaves out some of
// the others. A cut of a change is in the first rows, whose number is least.
// The parts of the levels and the shapes are the identity and the
// transformations of randomParts.
func randomOperation(d *dice, tune *ymxs.Tune, kept ymxs.Kept, targets []ymxs.Target,
	timer ymxs.Timer, tones, buzzers, volumes []int, least int) ymxs.Operation {
	note, detune := 1500+d.below(8000), 1+d.below(len(tune.Detunes))
	if kept.Note != nil && !d.one(3) {
		note = min(9500, max(1500, *kept.Note+d.below(41)-20))
	}
	count, divides := 50+d.below(100), prescaler([]int{10, 64, 200}[d.below(3)])
	var level, shape *int
	if len(tune.Transformations) > 2 {
		numbers := []int{0, 3, 4, 5}
		if d.one(3) {
			level = &numbers[d.below(4)]
		}
		if d.one(2) {
			shape = &numbers[d.below(4)]
		}
	}
	var change ymxs.Change
	throw := d.below(10)
	if throw < 5 {
		start := ymxs.Start{Target: ymxs.Setting(ymxs.Registers[8+int(timer)%3]),
			Source: volumes[d.below(2)]}
		if throw < 4 && len(targets) > 0 {
			start.Target = targets[d.below(len(targets))]
			start.Source = tones[d.below(len(tones))]
			if start.Target == ymxs.Target(buzzer) {
				start.Source = buzzers[d.below(len(buzzers))]
			}
			if kept.Note == nil || !d.one(5) {
				change.Note = &note
			}
			if kept.Detune == nil || !d.one(5) {
				change.Detune = &detune
			}
			if d.one(4) {
				change.Cut = randomCut(d, ymxs.SourceSize(tune.Sources[start.Source-1]))
			}
		} else if voice, tone := voiceOf(targets); tone && least == 1 && d.one(3) {
			start.Source, start.Target = ymxs.Frame, ymxs.SetTone{Voice: voice}
			change.Mapping = map[ymxs.Register]int{ymxs.Coarse(voice): ymxs.Identity}
		} else {
			if d.one(4) {
				change.Mapping = map[ymxs.Register]int{ymxs.Registers[8+int(timer)%3]: d.below(3)}
			}
			if d.one(4) {
				change.Cut = &ymxs.Cut{First: 0, Last: d.below(2)}
			}
		}
		if kept.Prescaler == nil || !d.one(3) {
			change.Prescaler, change.Count = &divides, &count
		}
		change.TimerReset, change.PlaceReset = d.one(2), !d.one(6)
		change.LevelPart, change.ShapePart = level, shape
		start.Deferred = d.one(3)
		start.Change = change
		if kept.Target != nil && kept.Target == start.Target && d.one(2) {
			start.Target = nil
		}
		return start
	}
	change.LevelPart, change.ShapePart = level, shape
	if (level != nil || shape != nil) && d.one(2) {
		return change
	}
	switch throw {
	case 5, 6:
		change.Note = &note
	case 7:
		change.Detune = &detune
	case 8:
		change.Note, change.Detune = &note, &detune
		change.PlaceReset = d.one(3)
	default:
		if d.one(3) {
			return ymxs.Stop{}
		}
		change.Count, change.PlaceReset = &count, d.one(3)
		if d.one(3) {
			change.Mapping = map[ymxs.Register]int{ymxs.R1: 1}
			if d.one(2) {
				change.Mapping = map[ymxs.Register]int{ymxs.Registers[8+int(timer)%3]: d.below(3)}
			}
		}
		if d.one(3) {
			change.Prescaler, change.TimerReset = &divides, d.one(2)
		}
	}
	if d.one(6) {
		change.Cut = randomCut(d, least)
	}
	return change
}

// voiceOf returns the voice of the first of these targets, and whether it is a
// tone.
func voiceOf(targets []ymxs.Target) (ymxs.Voice, bool) {
	if len(targets) == 0 {
		return ymxs.VoiceA, false
	}
	tone, is := targets[0].(ymxs.PitchTone)
	return tone.Voice, is
}

// frameTime is the time of a frame at 50 Hz, in cycles of the MFP.
const frameTime = ymxr.MFP / 50

// clock is the timer of an effect: the divisor and the count of its next
// periods, and the time of its next tick. The divisor of a stopped one is 0.
type clock struct {
	divisor, count, next int
}

// sets sets a rate at this time. A new divisor applies to the steps that are
// left of the period, and a new count is used from the next period on (YMXS,
// SPEC.md 3.3.5).
func (c *clock) sets(now, divisor, count int, resets bool) {
	if resets || c.divisor == 0 {
		c.next = now + divisor*count
	} else if divisor != c.divisor {
		c.next = now + (c.next-now+c.divisor-1)/c.divisor*divisor
	}
	c.divisor, c.count = divisor, count
}

// within returns the place, or the first row of the cut if the place is outside
// the cut, or if resets is true.
func within(place, first, last int, resets bool) int {
	if resets || place < first || place > last {
		return first
	}
	return place
}

// before returns the row that is back rows before the place in this cut.
func before(place, first, last, back int) int {
	rows := last - first + 1
	return first + (place-first+rows-back)%rows
}

// playing is a source of the tune that runs on a timer, or that waits for its
// switch. rows is empty for copy from frame. levels and shapes are the level
// part and the shape part. The rate is that of a running effect, and the
// resets are those of the start.
type playing struct {
	rows           [][]int
	repeats        bool
	target         ymxs.Target
	cut            ymxs.Cut
	note, detune   int
	parts          map[ymxs.Register]int
	levels, shapes int
	divisor, count int
	timer, place   bool

	// single marks a source of one row on a pitch target. It has two rows here,
	// as in the file, so its last row comes at the same tick in both.
	single bool
}

// tunePlayer plays a tune as YMXS defines it (YMXS, SPEC.md 3 to 5). last has
// the last source of each timer, also after a stop.
type tunePlayer struct {
	tune              ymxs.Tune
	rows              []ymxs.Row
	at                int
	kept              [4]ymxs.Kept
	runs, waits, last [4]*playing
	place             [4]int
	clocks            [4]clock
	registers, frame  [14]int
	periods           map[ymxs.Target][]int
}

func playerOf(tune ymxs.Tune) *tunePlayer {
	out := &tunePlayer{tune: tune, rows: ymxs.Rows(tune), periods: map[ymxs.Target][]int{}}
	for _, target := range []ymxs.Target{toneA, toneB, ymxs.PitchTone{Voice: ymxs.VoiceC},
		buzzer} {
		if scale := ymxs.ScaleOf(tune, target); scale != nil {
			out.periods[target] = ymxs.Periods(*scale, ymxs.LastNote+1)
		}
	}
	return out
}

// operations performs the operations of the next row at this time, and returns
// the row. It reports the timers whose source on a pitch target writes a period
// at the frame.
func (p *tunePlayer) operations(now int) (row ymxs.Row, writes [4]bool) {
	row = p.rows[p.at]
	for _, one := range ymxs.Operations(row) {
		x := one.Timer
		p.kept[x] = p.kept[x].After(one.Operation)
		switch o := one.Operation.(type) {
		case ymxs.Stop:
			p.stop(x)
		case ymxs.Start:
			next := p.playingOf(o, p.kept[x])
			if o.Deferred && p.runs[x] != nil {
				p.waits[x] = next
				continue
			}
			p.start(x, now, next, p.place[x])
			writes[x] = ymxs.IsPitch(next.target)
		case ymxs.Change:
			writes[x] = p.change(x, now, o)
		}
		if writes[x] {
			p.write(x, 1)
		}
	}
	if p.at++; p.at == len(p.rows) {
		if repeat, repeats := p.tune.Table.Repeat(); repeats {
			p.at = repeat
		}
	}
	return row, writes
}

// playingOf returns the source of a start with the values kept after its row.
func (p *tunePlayer) playingOf(start ymxs.Start, kept ymxs.Kept) *playing {
	out := &playing{repeats: ymxs.RepeatsOf(p.tune, start.Source), target: kept.Target,
		cut: ymxs.StartCut(p.tune, start), parts: maps.Clone(kept.Parts),
		levels: ymxs.PartOf(kept.LevelPart), shapes: ymxs.PartOf(kept.ShapePart),
		divisor: ymxs.Divides(*kept.Prescaler), count: ymxs.Ticks(*kept.Count),
		timer: start.Change.TimerReset, place: start.Change.PlaceReset}
	if out.parts == nil {
		out.parts = map[ymxs.Register]int{}
	}
	if start.Source != ymxs.Frame {
		out.rows = p.tune.Sources[start.Source-1].Table.Rows
	}
	if ymxs.IsPitch(out.target) {
		out.note, out.detune = *kept.Note, *kept.Detune
		if len(out.rows) == 1 {
			out.rows, out.cut = [][]int{out.rows[0], out.rows[0]}, ymxs.Cut{First: 0, Last: 1}
			out.single = true
		}
	}
	return out
}

// start connects a source, which goes on at this place without a reset. The
// place in a source of one row is 0.
func (p *tunePlayer) start(x ymxs.Timer, now int, next *playing, place int) {
	if last := p.last[x]; last != nil && last.single && p.runs[x] != next && !next.single &&
		p.waits[x] != next {
		place = 0
	}
	p.runs[x], p.last[x], p.waits[x] = next, next, nil
	p.place[x] = within(place%max(1, len(next.rows)), next.cut.First, next.cut.Last, next.place)
	p.clocks[x].sets(now, next.divisor, next.count, next.timer)
}

// stop ends the source of a timer and the start that waits.
func (p *tunePlayer) stop(x ymxs.Timer) {
	p.runs[x], p.waits[x], p.clocks[x].divisor = nil, nil, 0
}

// change performs a change, and reports whether the source writes a period.
func (p *tunePlayer) change(x ymxs.Timer, now int, change ymxs.Change) bool {
	runs := p.runs[x]
	if runs == nil {
		return false
	}
	if change.Prescaler != nil {
		runs.divisor = ymxs.Divides(*change.Prescaler)
	}
	if change.Count != nil {
		runs.count = ymxs.Ticks(*change.Count)
	}
	if change.Prescaler != nil || change.Count != nil || change.TimerReset {
		p.clocks[x].sets(now, runs.divisor, runs.count, change.TimerReset)
	}
	if change.Note != nil {
		runs.note = *change.Note
	}
	if change.Detune != nil {
		runs.detune = *change.Detune
	}
	if change.LevelPart != nil {
		runs.levels = *change.LevelPart
	}
	if change.ShapePart != nil {
		runs.shapes = *change.ShapePart
	}
	if change.Cut != nil && !runs.single {
		runs.cut = *change.Cut
	}
	maps.Copy(runs.parts, change.Mapping)
	p.place[x] = within(p.place[x], runs.cut.First, runs.cut.Last, change.PlaceReset)
	return change.PlaceReset && ymxs.IsPitch(runs.target)
}

// sets writes the registers of the row, and the periods of the voices that it
// syncs (YMXS, SPEC.md 3.9, 4.4). It reports these voices.
func (p *tunePlayer) sets(row ymxs.Row) (syncs [3]bool) {
	for _, one := range ymxs.Registered(row) {
		n := ymxs.Number(one.Register)
		p.frame[n] = one.Value
		if !p.writes(one.Register, true) {
			p.registers[n] = one.Value
		}
	}
	for v, voice := range ymxs.Voices {
		syncs[v] = row.Syncs[v] && !p.writes(ymxs.Fine(voice), false)
		if syncs[v] {
			copy(p.registers[2*v:], p.frame[2*v:2*v+2])
		}
	}
	return syncs
}

// writes reports whether a timer writes to this register, by copy from frame
// alone if copies is true.
func (p *tunePlayer) writes(register ymxs.Register, copies bool) bool {
	return slices.ContainsFunc(p.runs[:], func(runs *playing) bool {
		return runs != nil && (!copies || len(runs.rows) == 0) &&
			slices.Contains(ymxs.TargetRegisters(runs.target), register)
	})
}

// level returns the level and the shape of the row that is back rows before the
// place of the timer, each through its part (YMXS, SPEC.md 3.10.4).
func (p *tunePlayer) level(x ymxs.Timer, back int) (level, shape int) {
	runs := p.runs[x]
	row := runs.rows[before(p.place[x], runs.cut.First, runs.cut.Last, back)]
	through := func(part, value int) int {
		if part == ymxs.Identity {
			return value
		}
		return p.tune.Transformations[part-1].Entries[value]
	}
	if len(row) > 1 {
		shape = through(runs.shapes, row[1])
	}
	return through(runs.levels, row[0]), shape
}

// single reports whether the source of the timer has one level under its cut.
func (p *tunePlayer) single(x ymxs.Timer) bool {
	first, _ := p.level(x, 0)
	for back := range p.runs[x].cut.Last - p.runs[x].cut.First {
		if level, _ := p.level(x, back+1); level != first {
			return false
		}
	}
	return true
}

// period returns the period of that row.
func (p *tunePlayer) period(x ymxs.Timer, back int) int {
	runs := p.runs[x]
	level, _ := p.level(x, back)
	return p.periods[runs.target][runs.note+p.tune.Detunes[runs.detune-1].Entries[level]]
}

// write writes the period of that row, and returns the first register.
func (p *tunePlayer) write(x ymxs.Timer, back int) int {
	n, period := ymxs.Number(ymxs.TargetRegisters(p.runs[x].target)[0]), p.period(x, back)
	p.registers[n], p.registers[n+1] = period&0xFF, period>>8
	return n
}

// tick plays a tick of a timer (YMXS, SPEC.md 5.2).
func (p *tunePlayer) tick(x ymxs.Timer) {
	c, runs := &p.clocks[x], p.runs[x]
	now := c.next
	c.next += c.divisor * c.count
	if ymxs.IsPitch(runs.target) {
		if n := p.write(x, 0); n == 11 {
			_, p.registers[13] = p.level(x, 0)
		}
	} else {
		for at, register := range ymxs.TargetRegisters(runs.target) {
			value := p.frame[ymxs.Number(register)]
			if len(runs.rows) > 0 {
				value = runs.rows[p.place[x]][at]
			}
			if part := runs.parts[register]; part != ymxs.Identity {
				value = p.tune.Transformations[part-1].Entries[value]
			}
			p.registers[ymxs.Number(register)] = value
		}
	}
	switch next := p.waits[x]; {
	case p.place[x] != runs.cut.Last:
		p.place[x]++
	case next != nil:
		ends := runs.cut.Last + 1
		if runs.single {
			ends = 1
		}
		p.start(x, now, next, ends)
	case runs.repeats:
		p.place[x] = runs.cut.First
	default:
		p.stop(x)
	}
}

// filePlays is a source of the file that runs on an effect, or that waits for
// its switch. It has the number of the source, the target, the mapping, the cut
// and the pair, and the periods of the levels for a pitch source, whose high
// bytes stay as they are in a row without the coarse bit. whole reports that the
// next tick writes both halves, after a switch to the source or a cut with other
// rows. The rate and the resets are those of the start.
type filePlays struct {
	source, target, mapping, pair int
	cut                           ymxr.Cut
	low, high                     []int
	whole                         bool
	divisor, count                int
	timer, place                  bool
}

// filePlayer plays a tune file as the player does (SPEC.md 1.9 to 1.14, 3.7,
// 4.3, 4.8). It reads the pitch block from the bytes of the file. The arrays of
// numbers have the kept values of each effect. last has the source of each effect
// that ran last, also after a stop.
type filePlayer struct {
	t                                    *testing.T
	file                                 []byte
	read                                 ymxr.File
	pitch                                int
	at                                   int
	target, mapping, cut, divisor, count [4]int
	runs, waits, last                    [4]*filePlays
	place                                [4]int
	clocks                               [4]clock

	// registers has the registers of the chip, and frame the values that the
	// rows last set (SPEC.md 3.1.7).
	registers, frame [14]int

	// pitches has the registers as the pitch sources of each effect alone write
	// them.
	pitches [4][14]int
}

func readerOf(t *testing.T, file []byte) *filePlayer {
	t.Helper()
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	return &filePlayer{t: t, file: file, read: read, pitch: ymxr.GetLong(file, 28)}
}

// column returns the value of a column in the row that is next, or 0 if the
// table does not have it.
func (p *filePlayer) column(c int) int {
	if c < 0 {
		return 0
	}
	return int(p.read.Table.Column(c)[p.at])
}

// level returns the level and the shape of the row that is back rows before the
// place of effect i.
func (p *filePlayer) level(i, back int) (int, int) {
	runs := p.runs[i]
	values := p.read.Sources[runs.source-1].Column(0)
	value := int(values[before(p.place[i], runs.cut.First, runs.cut.Last, back)]) & 0x7F
	if runs.target == 34 {
		return value >> 4, value & 15
	}
	return value, 0
}

// write writes the period of the row that is back rows before the place. If
// all is false, it is a tick: it leaves out a level equal to the one before it,
// and a high byte equal to that of the level before it.
func (p *filePlayer) write(i, back int, all bool) {
	runs := p.runs[i]
	level, shape := p.level(i, back)
	last, _ := p.level(i, back+1)
	register := [4]int{0, 2, 4, 11}[runs.target-31]
	set := func(n, value int) { p.registers[n], p.pitches[i][n] = value, value }
	if all || level != last {
		set(register, runs.low[level])
	}
	if all || runs.high[level] != runs.high[last] {
		set(register+1, runs.high[level])
	}
	if back == 0 && runs.target == 34 {
		set(13, shape)
	}
}

// playsOf returns the source of a start on effect i with the kept values.
func (p *filePlayer) playsOf(i, source int) *filePlays {
	out := &filePlays{source: source, target: p.target[i], mapping: p.mapping[i],
		divisor: p.divisor[i], count: p.count[i]}
	p.cuts(out, p.cut[i])
	if out.target < 31 {
		return out
	}
	for n := range ymxr.GetWord(p.file, p.pitch+16) {
		pair := p.pitch + ymxr.PitchHead + ymxr.PitchPairBytes*n
		if int(p.file[pair]) == i && int(p.file[pair+1]) == source &&
			int(p.file[pair+2]) == out.target-31 {
			out.pair = pair
		}
	}
	if out.pair == 0 {
		p.t.Fatalf("row %d starts source %d on target %d, which is no pair of effect %d", p.at,
			source, out.target, i)
	}
	return out
}

// cuts sets the cut of a source by its number. Cut 0 is the whole source.
func (p *filePlayer) cuts(runs *filePlays, number int) {
	rows := 1
	if runs.source <= len(p.read.Sources) {
		rows = p.read.Sources[runs.source-1].Rows()
	}
	runs.cut = ymxr.Cut{First: 0, Last: rows - 1}
	if number > 0 {
		runs.cut = p.read.Cuts[number-1]
	}
	if runs.cut.Last >= rows {
		p.t.Fatalf("row %d: cut %d ends at row %d of source %d", p.at, number, runs.cut.Last,
			runs.source)
	}
}

// flag fails if a pitch source does not have a flag of version 18 in its pair.
func (p *filePlayer) flag(runs *filePlays, flag int) {
	if runs.target >= 31 && (p.read.Version < ymxr.VersionPitchCut ||
		ymxr.GetWord(p.file, runs.pair+6)&flag != flag) {
		p.t.Fatalf("row %d: the pair of source %d does not have the flag %#x", p.at, runs.source,
			flag)
	}
}

// fill reads the note and the detune of the row, and sets the periods of the
// levels.
func (p *filePlayer) fill(i int, runs *filePlays) {
	pitches := ymxr.PitchColumnOf(p.read.Effects)
	number, high := p.column(pitches+i), p.column(pitches+4+i)
	note, coarse := high&0x3F<<8|p.column(pitches+8+i), high&0x40 != 0
	scale := p.pitch
	if runs.target == 34 {
		scale += 8
	}
	periods := ymxs.Periods(ymxs.Scale{Period: ymxr.GetLong(p.file, scale),
		Octave: ymxr.GetWord(p.file, scale+6)}, ymxr.GetWord(p.file, scale+4))
	list := p.pitch + ymxr.GetWord(p.file, runs.pair+4)
	if count := ymxr.GetWord(p.file, runs.pair+6) & 0x3FFF; number >= count {
		p.t.Fatalf("row %d selects detune %d of effect %d, and its list has %d", p.at, number,
			i, count)
	}
	here, detune := 2*note, list+ymxr.GetWord(p.file, list+2*number)
	levels := int(p.file[runs.pair+3])
	lows, highs := make([]int, levels), make([]int, levels)
	for level := levels - 1; level >= 0; level-- {
		here = (here + ymxr.GetWord(p.file, detune)) & 0xFFFF
		detune += 2
		period := periods[here/2]
		lows[level], highs[level] = period&0xFF, period>>8
		if !coarse && runs.high[level] != period>>8 {
			p.t.Fatalf("row %d changes the high byte of level %d on effect %d without the"+
				" coarse bit", p.at, level, i)
		}
	}
	runs.low, runs.high = lows, highs
}

// operations performs the columns of the effects in the next row at this time.
// It reports the effects that write a period.
func (p *filePlayer) operations(now int) (writes [4]bool) {
	effects := p.read.Effects
	for i := range 4 {
		target, source := p.column(14+4*i), p.column(15+4*i)
		control, count := p.column(16+4*i), p.column(17+4*i)
		mapping := p.column(ymxr.MappingColumnOf(effects, i))
		cut := p.column(ymxr.CutColumnOf(effects, i))
		high := p.column(ymxr.PitchColumnOf(effects) + 4 + i)
		starts, noted, coarse := source > 0x80, high >= 0x80, high&0x40 != 0
		if source == 0x80 {
			if mapping|cut|high != 0 {
				p.t.Fatalf("row %d stops effect %d and sets another column", p.at, i)
			}
			p.runs[i], p.waits[i], p.clocks[i].divisor = nil, nil, 0
			continue
		}
		if target >= 0x80 {
			p.target[i] = target & 0x7F
		}
		if mapping >= 0x80 {
			p.mapping[i] = mapping & 0x7F
		}
		if cut >= 0x80 {
			p.cut[i] = cut & 0x7F
		}
		counts := count != 0 || control&0x90 == 0x90
		if count != 0 {
			p.count[i] = count
		} else if counts {
			p.count[i] = 256
		}
		if control >= 0x80 {
			p.divisor[i] = ymxr.Prescaler[control&7]
		}
		runs, c := p.runs[i], &p.clocks[i]
		counting := runs != nil && c.divisor != 0
		timer, place := control&0xC0 == 0xC0, control&0xA0 == 0xA0
		if starts {
			next := p.playsOf(i, source&0x7F)
			next.timer, next.place = timer, place
			if pitch := next.target >= 31; noted != pitch || pitch && !coarse {
				p.t.Fatalf("row %d starts source %d on effect %d, and the note column is %#x",
					p.at, next.source, i, high)
			}
			if noted {
				p.fill(i, next)
			}
			if next.target >= 31 && p.cut[i] > 0 {
				p.flag(next, 0x8000)
			}
			if control&0x88 == 0x88 {
				if next.target >= 31 {
					p.flag(next, 0x8000)
				}
				if counting {
					p.flag(runs, 0xC000)
					p.waits[i] = next
					continue
				}
			}
			p.start(i, next, p.place[i])
		} else {
			waits := p.waits[i]
			pitch := counting && runs.target >= 31
			if (cut >= 0x80 || noted) && waits != nil && (pitch || waits.target >= 31) {
				p.t.Fatalf("row %d changes effect %d while a deferred start waits", p.at, i)
			}
			if noted && !pitch || pitch && cut >= 0x80 && !coarse {
				p.t.Fatalf("row %d: the note column of effect %d is %#x", p.at, i, high)
			}
			if cut >= 0x80 && counting {
				p.flag(runs, 0x8000)
				was := runs.cut
				p.cuts(runs, p.cut[i])
				p.place[i] = within(p.place[i], runs.cut.First, runs.cut.Last, false)
				runs.whole = runs.whole || pitch && runs.cut != was
			}
			if mapping >= 0x80 && counting {
				runs.mapping = p.mapping[i]
			}
			if noted {
				p.fill(i, runs)
			}
		}
		// A timer without a new count in the row goes on with the one in its data
		// register, and a stopped one starts with the kept count.
		ticks := c.count
		if counts || timer || c.divisor == 0 {
			ticks = p.count[i]
		}
		if control >= 0x80 {
			c.sets(now, p.divisor[i], ticks, timer)
		} else {
			c.count = ticks
		}
		if runs = p.runs[i]; runs == nil {
			continue
		}
		if place {
			p.place[i] = runs.cut.First
		}
		writes[i] = runs.target >= 31 && (starts || place || coarse && !runs.whole)
		if writes[i] {
			p.write(i, 1, true)
			runs.whole = false
		}
	}
	return writes
}

// start connects a source, which goes on at this place without a reset. The
// player has the place of a pitch source apart from that of another source, and
// both at a switch.
func (p *filePlayer) start(i int, next *filePlays, place int) {
	rows := 1
	if next.source <= len(p.read.Sources) {
		rows = p.read.Sources[next.source-1].Rows()
	}
	if last := p.last[i]; last != nil && !next.place && p.waits[i] != next &&
		(last.target >= 31) != (next.target >= 31) {
		p.t.Fatalf("row %d starts source %d on effect %d at the place of source %d", p.at,
			next.source, i, last.source)
	}
	p.runs[i], p.last[i], p.waits[i] = next, next, nil
	p.place[i] = within(place%rows, next.cut.First, next.cut.Last, next.place)
}

// sets writes the registers that the row sets, and the periods of the voices
// that it syncs (SPEC.md 1.12, 4.4). It performs the restores, and reports the
// registers and the voices.
func (p *filePlayer) sets() (sets [14]bool, syncs [3]bool) {
	for c := range 14 {
		value := p.column(c)
		if c < 13 && ymxr.BesideColumn[c] >= 0 {
			sets[c] = value != 0 || p.column(ymxr.BesideColumn[c])&ymxr.BesideBit[c] != 0
		} else {
			value, sets[c] = value&ymxs.Most(ymxs.Registers[c]), value >= 0x80
		}
		if sets[c] {
			p.frame[c] = value
			if !p.writing(c, true) {
				p.registers[c] = value
			}
		}
	}
	for v := range 3 {
		syncs[v] = p.column(1+2*v)&ymxr.Sync != 0 && !p.writing(2*v, false)
		if syncs[v] {
			copy(p.registers[2*v:], p.frame[2*v:2*v+2])
		}
	}
	for _, one := range p.read.Claims.Entries {
		if one.Row == p.at && one.Restore {
			p.runs[one.Effect], p.waits[one.Effect] = nil, nil
			p.clocks[one.Effect].divisor = 0
		}
	}
	if p.at++; p.at == p.read.Table.Rows() {
		p.at = p.read.Table.Repeat()
	}
	return sets, syncs
}

// writing reports whether an effect whose timer counts writes to register n, by
// copy from frame alone if copies is true.
func (p *filePlayer) writing(n int, copies bool) bool {
	for i, runs := range p.runs {
		if runs == nil || p.clocks[i].divisor == 0 ||
			copies && runs.source <= len(p.read.Sources) {
			continue
		}
		target, err := ymxs.TargetAt(runs.target)
		if err != nil {
			p.t.Fatal(err)
		}
		if slices.Contains(ymxs.TargetRegisters(target), ymxs.Registers[n]) {
			return true
		}
	}
	return false
}

// tick plays a tick of effect i (SPEC.md 5.1).
func (p *filePlayer) tick(i int) {
	c, runs := &p.clocks[i], p.runs[i]
	now := c.next
	c.next += c.divisor * c.count
	if runs.target >= 31 {
		p.write(i, 0, runs.whole)
		runs.whole = false
	} else {
		target, err := ymxs.TargetAt(runs.target)
		if err != nil {
			p.t.Fatal(err)
		}
		registers := ymxs.TargetRegisters(target)
		for at, register := range registers {
			value := p.frame[ymxs.Number(register)]
			if runs.source <= len(p.read.Sources) {
				value = int(p.read.Sources[runs.source-1].Column(at)[p.place[i]]) & 0x7F
			}
			if at == len(registers)-1 && runs.mapping > 0 {
				value = int(p.read.Transformations[runs.mapping-1][value])
			}
			p.registers[ymxs.Number(register)] = value
		}
	}
	switch next := p.waits[i]; {
	case p.place[i] != runs.cut.Last:
		p.place[i]++
	case next != nil:
		next.whole = next.target >= 31
		p.start(i, next, runs.cut.Last+1)
		c.sets(now, next.divisor, next.count, next.timer)
	case runs.source > len(p.read.Sources) ||
		p.read.Sources[runs.source-1].Repeat() < p.read.Sources[runs.source-1].Rows():
		p.place[i] = runs.cut.First
	default:
		c.divisor = 0
	}
}

// comparison has both players of a tune, and what a file can have otherwise
// than its tune. known has the registers that are the same in both. After a
// note change without the coarse bit a register is late: it has the period of
// the tune from the first tick on whose row has another level than the row
// before it, each through the level part. If all rows of the cut have one
// level, it is not late (YMXS, SPEC.md 3.10.6). A register is mixed if a row
// of the file sets it while a pitch source runs, up to the switch to a
// deferred start: a tick then leaves out the byte that is the same as in the
// row before it. lost has the effects whose timer a row of the file starts
// again after a source that played once, for which the converter has a
// warning.
type comparison struct {
	t                  *testing.T
	want               *tunePlayer
	got                *filePlayer
	at                 int
	known, late, mixed [14]bool
	lost               [4]bool

	// since has the frame of the last start of each timer, and later is the
	// number of deferred starts, from or to a source on a pitch target, that a
	// tick performed after the frame of the start. shapes is the number of
	// changes that start a source in the file, which has other shapes.
	since         [4]int
	later, shapes int
}

// playsThePitches plays the tune and its file in the first pass and in two more
// of the loop, tick by tick, and compares the effects and the registers. A row
// comes up to a sixteenth of a frame later than the frame. It returns the
// comparison.
//
// The file must also follow the rules of ymxr-check (SPEC.md 6.2).
func playsThePitches(t *testing.T, d *dice, tune ymxs.Tune, file []byte) *comparison {
	t.Helper()
	c := &comparison{t: t, want: playerOf(tune), got: readerOf(t, file)}
	if lines := check.Places(c.got.read); len(lines) > 0 {
		t.Fatalf("the check of the file: %s", strings.Join(lines, "\n"))
	}
	for n := range c.known {
		c.known[n] = true
	}
	frames := len(c.want.rows)
	if repeat, repeats := tune.Table.Repeat(); repeats {
		frames += 2 * (frames - repeat)
	}
	next := 0
	for c.at = range frames {
		now := next
		next = (c.at+1)*frameTime + d.below(frameTime/16)
		if !c.row(now) {
			break
		}
		for c.tick(next) {
		}
	}
	return c
}

// row plays a row in both. It returns false if a deferred start comes on a lost
// effect, which waits in the file alone.
func (c *comparison) row(now int) bool {
	was, ran := c.want.runs, c.got.runs
	row, writes := c.want.operations(now)
	fills := c.got.operations(now)
	for _, x := range ymxs.Timers {
		i := effectOf(x)
		switch o := row.Operations[x].(type) {
		case ymxs.Start:
			if c.lost[i] && o.Deferred {
				return false
			}
			c.lost[i], c.since[x] = false, c.at
		case ymxs.Stop:
			c.lost[i] = false
		case ymxs.Change:
			if c.got.runs[i] != ran[i] {
				c.shapes++
			}
			c.lost[i] = c.want.runs[x] == nil && c.got.clocks[i].divisor != 0
			if runs := c.want.runs[x]; runs != nil && ymxs.IsPitch(runs.target) {
				n := ymxs.Number(ymxs.TargetRegisters(runs.target)[0])
				c.late[n] = (c.late[n] || was[x] == runs && (o.Note != nil || o.Detune != nil ||
					o.LevelPart != nil)) && !c.want.single(x)
			}
		}
		c.places(x)
		if fills[i] {
			n := c.want.write(x, 1)
			c.known[n], c.known[n+1], c.late[n] = true, true, false
			c.mixed[n], c.mixed[n+1] = false, false
		} else if writes[x] {
			c.t.Fatalf("frame %d: the row leaves out the period of Timer %s", c.at, x)
		}
	}
	synced := c.want.sets(row)
	sets, syncs := c.got.sets()
	for _, one := range ymxs.Registered(row) {
		n := ymxs.Number(one.Register)
		if c.known[n] = c.known[n] || sets[n]; !sets[n] {
			c.known[n] = false
			if n < 6 && !c.newest(one.Register) {
				c.t.Fatalf("frame %d: the file leaves out %s", c.at, one.Register)
			}
		}
		for i, runs := range c.got.runs {
			if sets[n] && runs != nil && runs.target >= 31 && n != 13 &&
				slices.Contains(ymxs.TargetRegisters(c.want.runs[schema.Timer(i)].target),
					one.Register) {
				if c.mixed[n] = true; c.got.waits[i] == nil {
					c.t.Fatalf("frame %d: the file sets %s under effect %d", c.at, one.Register, i)
				}
			}
		}
	}
	for v := range synced {
		if synced[v] && !syncs[v] {
			c.known[2*v], c.known[2*v+1] = false, false
			if !c.newest(ymxs.Registers[2*v]) {
				c.t.Fatalf("frame %d: the file leaves out the sync of voice %d", c.at, v)
			}
		}
	}
	for _, x := range ymxs.Timers {
		if row.Restores[x] {
			c.want.stop(x)
		}
	}
	c.same("the row")
	return true
}

// places sets the cut and the place of a source of one row to those of the file.
// The file has this row twice, and each cut of it plays the same.
func (c *comparison) places(x ymxs.Timer) {
	i := effectOf(x)
	if one, other := c.want.runs[x], c.got.runs[i]; one != nil && one.single && other != nil {
		one.cut, c.want.place[x] = ymxs.Cut(other.cut), c.got.place[i]
	}
}

// newest reports whether the last start of a timer is on a pitch target with
// this register, or a source before it that still runs.
func (c *comparison) newest(register ymxs.Register) bool {
	for x := range c.want.runs {
		for _, one := range []*playing{c.want.runs[x], c.want.waits[x]} {
			if one != nil && ymxs.IsPitch(one.target) &&
				slices.Contains(ymxs.TargetRegisters(one.target), register) {
				return true
			}
		}
	}
	return false
}

// tick plays the next tick before this time in both, or returns false.
func (c *comparison) tick(end int) bool {
	x, now := ymxs.TimerA, end
	for _, timer := range ymxs.Timers {
		for _, one := range []clock{c.want.clocks[timer], c.got.clocks[effectOf(timer)]} {
			if one.divisor != 0 && one.next < now {
				x, now = timer, one.next
			}
		}
	}
	if now == end {
		return false
	}
	i := effectOf(x)
	if c.lost[i] {
		target, err := ymxs.TargetAt(c.got.runs[i].target)
		if err != nil {
			c.t.Fatal(err)
		}
		c.got.tick(i)
		for _, register := range ymxs.TargetRegisters(target) {
			c.known[ymxs.Number(register)] = false
		}
		return true
	}
	runs, waits := c.want.runs[x], c.want.waits[x]
	if runs == nil || c.want.clocks[x].next != now || c.got.clocks[i].next != now ||
		c.got.clocks[i].divisor == 0 {
		c.t.Fatalf("frame %d: a tick of Timer %s comes in one of the two", c.at, x)
	}
	pitch := ymxs.IsPitch(runs.target)
	level, before := 0, 0
	if pitch {
		level, _ = c.want.level(x, 0)
		before, _ = c.want.level(x, 1)
	}
	c.want.tick(x)
	c.got.tick(i)
	c.places(x)
	if waits != nil && c.want.waits[x] == nil && c.since[x] < c.at &&
		(pitch || ymxs.IsPitch(waits.target)) {
		c.later++
	}
	for _, register := range ymxs.TargetRegisters(runs.target) {
		n := ymxs.Number(register)
		same := c.got.registers[n] == c.want.registers[n]
		c.known[n] = same
		if pitch && n != 13 {
			first := ymxs.Number(ymxs.TargetRegisters(runs.target)[0])
			if !same && !c.mixed[n] && !(c.late[first] && level == before) {
				c.t.Fatalf("frame %d: a tick of Timer %s writes %d to %s, and it is %d", c.at, x,
					c.got.registers[n], register, c.want.registers[n])
			}
			c.mixed[n] = c.mixed[n] && !same
			if n == first+1 && c.known[first] && c.known[n] {
				c.late[first] = false
			}
		} else if !same && !(len(runs.rows) == 0 && waits != nil && ymxs.IsPitch(waits.target)) {
			c.t.Fatalf("frame %d: a tick of Timer %s writes %d to %s, and it is %d", c.at, x,
				c.got.registers[n], register, c.want.registers[n])
		}
	}
	c.same("a tick of Timer " + x.String())
	return true
}

// same fails if an effect or a known register of the two is another one.
func (c *comparison) same(what string) {
	c.t.Helper()
	state := func(runs bool, target, place, first, last, next int) string {
		if !runs {
			return "no source"
		}
		return fmt.Sprintf("target %d at row %d of %d to %d, tick at %d", target, place, first,
			last, next)
	}
	for _, x := range ymxs.Timers {
		i := effectOf(x)
		if c.lost[i] {
			continue
		}
		want, got := "no source", "no source"
		if runs := c.want.runs[x]; runs != nil {
			want = state(true, ymxs.TargetNumber(runs.target), c.want.place[x], runs.cut.First,
				runs.cut.Last, c.want.clocks[x].next)
		}
		if runs := c.got.runs[i]; runs != nil && c.got.clocks[i].divisor != 0 {
			got = state(true, runs.target, c.got.place[i], runs.cut.First, runs.cut.Last,
				c.got.clocks[i].next)
		}
		if want != got || (c.want.waits[x] != nil) != (c.got.waits[i] != nil) {
			c.t.Fatalf("frame %d: after %s Timer %s has %s, waiting %v, and it is %s, waiting %v",
				c.at, what, x, got, c.got.waits[i] != nil, want, c.want.waits[x] != nil)
		}
	}
	for n, value := range c.want.registers {
		if c.known[n] && c.got.registers[n] != value {
			c.t.Fatalf("frame %d: after %s R%d is %d, and it is %d in the tune", c.at, what, n,
				c.got.registers[n], value)
		}
	}
}

// madeBytes returns what the converter makes of a tune: its error, or the
// columns, the sources, the pitch block and the warnings.
func madeBytes(made schema.Made, err error) []byte {
	if err != nil {
		return []byte(err.Error())
	}
	out := bytes.Join(made.Columns.Column, nil)
	for _, source := range made.Sources.All() {
		out = append(out, source.Columns[0]...)
	}
	if made.Columns.Effects&ymxr.Pitches != 0 {
		out = append(out, made.Columns.Pitch.Bytes()...)
	}
	return append(out, strings.Join(made.Warnings, "\n")...)
}

// randomSum is the sum of madeBytes for the random tunes 0 to 2,999. The Java
// test has the same one, so both converters make the same file of each tune.
const randomSum = 0xbc9690c8

// The files of random tunes play the periods of the tunes.
func TestTheFileOfARandomTuneHasItsPeriods(t *testing.T) {
	sum, plays, cuts, parts, later, shapes := crc32.NewIEEE(), 0, 0, 0, 0, 0
	for seed := range 3000 {
		d := &dice{state: uint32(seed)}
		tune := randomTune(d)
		made, err := schema.Of(tune)
		sum.Write(madeBytes(made, err))
		if err != nil {
			if strings.Contains(err.Error(), "play other periods") {
				t.Fatalf("tune %d: %v", seed, err)
			}
			continue
		}
		if made.Columns.Effects&ymxr.Pitches != 0 {
			plays++
			if made.Columns.Effects&ymxr.PitchCuts != 0 {
				cuts++
			}
			if ymxs.MapsPitches(tune) {
				parts++
			}
			played := playsThePitches(t, d, tune, file(t, made))
			later, shapes = later+played.later, shapes+played.shapes
		}
	}
	if plays < 1000 || cuts < 500 || parts < 300 || later < 80 || shapes < 80 {
		t.Fatalf("%d of the tunes have a pitch source, %d a cut or a deferred start on one, and"+
			" %d a level part or a shape part. %d such starts are performed in a later frame, and"+
			" %d changes start a source in the file. The test is for 1000, 500, 300, 80 and 80 or"+
			" more", plays, cuts, parts, later, shapes)
	}
	if got := sum.Sum32(); got != randomSum {
		t.Fatalf("the sum of the tunes is %#x, and it is %#x in Java", got, uint32(randomSum))
	}
}

// The model of ymxr-sndh for the ticks of a tune writes the same periods as the
// player of these tests, at the same times. The tunes have one prescaler,
// because the two round the rest of a period in another way at a new one.
func TestTheModelPlaysThePitchesOfARandomTune(t *testing.T) {
	plays, parts := 0, 0
	for seed := range 1500 {
		tune := randomTune(&dice{state: uint32(seed)})
		divides := prescaler([]int{10, 64, 200}[seed%3])
		for _, row := range ymxs.Rows(tune) {
			for timer, one := range row.Operations {
				switch o := one.(type) {
				case ymxs.Start:
					if o.Change.Prescaler != nil {
						o.Change.Prescaler = &divides
					}
					row.Operations[timer] = o
				case ymxs.Change:
					if o.Prescaler != nil {
						o.Prescaler = &divides
					}
					row.Operations[timer] = o
				}
			}
		}
		made, err := schema.Of(tune)
		if err != nil || made.Columns.Effects&ymxr.Pitches == 0 {
			continue
		}
		plays++
		if made.Columns.Effects&ymxr.PitchCuts != 0 {
			parts++
		}
		player := readerOf(t, file(t, made))
		rows := player.read.Table.Rows()
		frames := rows + 2*(rows-player.read.Table.Repeat())
		writes, ok := sndh.PitchWrites(player.read, sndh.LengthOf(50), frames)
		if !ok {
			t.Fatalf("tune %d: the model does not read the file", seed)
		}
		chip := [4][14]int{}
		for frame := range frames {
			start := frame * frameTime
			player.operations(start)
			player.sets()
			for now := start; now < start+frameTime; {
				next := start + frameTime
				for i := range player.clocks {
					c := &player.clocks[i]
					if c.divisor != 0 && c.next == now {
						player.tick(i)
					}
					if c.divisor != 0 {
						next = min(next, c.next)
					}
				}
				for ; len(writes) > 0 && writes[0].Frame == frame &&
					writes[0].Time == float64(now-start); writes = writes[1:] {
					chip[writes[0].Effect][writes[0].Register] = writes[0].Value
				}
				if chip != player.pitches {
					t.Fatalf("tune %d, frame %d, cycle %d: the model writes\n%v, not\n%v", seed,
						frame, now-start, chip, player.pitches)
				}
				now = next
			}
		}
		if len(writes) > 0 {
			t.Fatalf("tune %d: the model has the write %v without a tick", seed, writes[0])
		}
	}
	if plays < 500 || parts < 250 {
		t.Errorf("%d of the tunes have a pitch source, and %d a cut or a deferred start on one",
			plays, parts)
	}
}

// The pitch tune of the kit must play the two tables of YMXS, SPEC.md 3.10.8:
// the registers of Timer A at frame 0 and at the four ticks after it, and those
// of Timer C at frame 2 and at two ticks.
func TestThePitchTuneOfTheKitPlaysItsTables(t *testing.T) {
	player := readerOf(t, file(t, madeOf(t, readTune(t, pitchTune))))
	row := func(frame int) {
		player.operations(frame * frameTime)
		player.sets()
	}
	row(0)
	expectSame(t, "R0 and R1 at frame 0", player.registers[:2], []int{222, 1})
	for tick, low := range []int{231, 222, 213, 222} {
		player.tick(effectOf(ymxs.TimerA))
		expectSame(t, fmt.Sprintf("R0 and R1 at tick %d", tick+1), player.registers[:2],
			[]int{low, 1})
	}
	row(1)
	row(2)
	expectSame(t, "R11 and R12 at frame 2", player.registers[11:13], []int{60, 0})
	for tick, want := range [][]int{{119, 0, 8}, {60, 0, 12}} {
		player.tick(effectOf(ymxs.TimerC))
		expectSame(t, fmt.Sprintf("R11 to R13 at tick %d", tick+1), player.registers[11:], want)
	}
}

// readTune returns the first tune of a YMXS structure.
func readTune(t *testing.T, structure string) ymxs.Tune {
	t.Helper()
	multi, err := text.Read(structure)
	if err != nil {
		t.Fatal(err)
	}
	return multi.Tunes[0]
}

// The columns of a tune with pitch targets go through the packers of the tools,
// with the rows that DTX3 needs, and come back. The tunes are two of YMXS and
// random ones.
func TestAFileOfEachFormatHasThePitches(t *testing.T) {
	plays := 0
	for seed := range 60 {
		d := &dice{state: uint32(seed)}
		tune := randomTune(d)
		if seed < 2 {
			tune = readTune(t, []string{pitchTune, vibratoTune}[seed])
		}
		for _, format := range []string{"-dtx3", "-dtx7"} {
			variant, err := ymxr.VariantOf([]string{format})
			if err != nil {
				t.Fatal(err)
			}
			padded, frames := ymxr.PadToUnit(tune, variant.Unit(), report.Quiet())
			made, err := schema.Padded(padded, frames)
			if seed < 2 && err != nil {
				t.Fatal(err)
			}
			if err != nil || made.Columns.Effects&ymxr.Pitches == 0 {
				continue
			}
			written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate,
				variant.Unit(), 1, ymxr.Choose, ymxr.PackersOf(variant, false, 0),
				report.Quiet(), tune.Metadata.Title)
			if err != nil {
				t.Fatal(err)
			}
			read, err := ymxr.Read(written.File)
			if err != nil {
				t.Fatal(err)
			}
			expectSame(t, "the version", read.Version, ymxr.VersionOf(made.Columns.Effects))
			expectSame(t, "the block", read.Pitch, made.Columns.Pitch)
			playsThePitches(t, d, padded, written.File)
			plays++
		}
	}
	if plays < 30 {
		t.Fatalf("%d files, and the test is for 30 or more", plays)
	}
}
