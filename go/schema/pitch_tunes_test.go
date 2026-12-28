package schema_test

import (
	"bytes"
	"fmt"
	"hash/crc32"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/check"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ymxr"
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
	tune := ymxs.Tune{Title: "random", Writer: "PitchTest", Rate: 50,
		Transformations: []ymxs.Transformation{half, third}}
	tune.ToneScale = &ymxs.Scale{Period: (1000+d.below(3000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	tune.BuzzerScale = &ymxs.Scale{Period: (100+d.below(32000))<<16 + d.below(65536),
		Octave: 128 << d.below(8)}
	randomDetunes(d, &tune)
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
	size := 1 + d.below(24)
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
			if d.one(3) {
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
// in one order.
func randomDetunes(d *dice, tune *ymxs.Tune) {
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

// randomPart returns a cut of a source with this number of rows.
func randomPart(d *dice, rows int) *ymxs.Cut {
	first := d.below(rows)
	return &ymxs.Cut{First: first, Last: first + d.below(rows-first)}
}

// randomOperation returns an operation for a timer that keeps these values. A
// start has a value that the timer does not keep yet, and leaves out some of
// the others. A cut of a change is in the first rows, whose number is least.
func randomOperation(d *dice, tune *ymxs.Tune, kept ymxs.Kept, targets []ymxs.Target,
	timer ymxs.Timer, tones, buzzers, volumes []int, least int) ymxs.Operation {
	note, detune := 1500+d.below(8000), 1+d.below(len(tune.Detunes))
	if kept.Note != nil && !d.one(3) {
		note = min(9500, max(1500, *kept.Note+d.below(41)-20))
	}
	count := 50 + d.below(100)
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
				change.Cut = randomPart(d, ymxs.SourceSize(tune.Sources[start.Source-1]))
			}
		} else if voice, tone := voiceOf(targets); tone && least == 1 && d.one(3) {
			start.Source, start.Target = ymxs.Frame, ymxs.SetTone{Voice: voice}
			change.Mapping = map[ymxs.Register]int{ymxs.Coarse(voice): ymxs.Identity}
		} else {
			start.Deferred = d.one(6)
			if d.one(4) {
				change.Mapping = map[ymxs.Register]int{ymxs.Registers[8+int(timer)%3]: d.below(3)}
			}
			if d.one(4) {
				change.Cut = &ymxs.Cut{First: 0, Last: d.below(2)}
			}
		}
		if kept.Prescaler == nil || !d.one(3) {
			change.Prescaler, change.Count = &by10, &count
		}
		change.TimerReset, change.PlaceReset = d.one(2), !d.one(4)
		start.Change = change
		if kept.Target != nil && kept.Target == start.Target && d.one(2) {
			start.Target = nil
		}
		return start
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
		if d.one(4) {
			change.Mapping = map[ymxs.Register]int{ymxs.R1: 1}
		}
	}
	if d.one(6) {
		change.Cut = randomPart(d, least)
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

// tunePlayer has the effects of a tune on the pitch targets as YMXS defines
// them (YMXS, SPEC.md 3.10): for each timer the source that runs, or nil, its
// cut and place, and the kept values. copies has the first register of a tone
// that copy from frame writes, or -1.
type tunePlayer struct {
	tune    ymxs.Tune
	rows    []ymxs.Row
	at      int
	kept    [4]ymxs.Kept
	source  [4]*ymxs.Source
	cut     [4]ymxs.Cut
	place   [4]int
	copies  [4]int
	periods map[ymxs.Target][]int
}

func playerOf(tune ymxs.Tune) *tunePlayer {
	out := &tunePlayer{tune: tune, rows: ymxs.Rows(tune), copies: [4]int{-1, -1, -1, -1},
		periods: map[ymxs.Target][]int{}}
	for _, target := range []ymxs.Target{toneA, toneB, ymxs.PitchTone{Voice: ymxs.VoiceC},
		buzzer} {
		if scale := ymxs.ScaleOf(tune, target); scale != nil {
			out.periods[target] = ymxs.Periods(*scale, ymxs.LastNote+1)
		}
	}
	return out
}

// row plays the operations of the next row, and returns it. If the row starts a
// pitch source or resets its place, the effect writes a period at the frame.
func (p *tunePlayer) row() (row ymxs.Row, writes [4]bool) {
	row = p.rows[p.at]
	for _, one := range ymxs.Operations(row) {
		x := one.Timer
		p.kept[x] = p.kept[x].After(one.Operation)
		switch o := one.Operation.(type) {
		case ymxs.Stop:
			p.source[x], p.copies[x] = nil, -1
		case ymxs.Start:
			p.source[x], p.copies[x] = nil, -1
			if o.Source == ymxs.Frame {
				p.copies[x] = ymxs.Number(ymxs.TargetRegisters(p.kept[x].Target)[0])
			}
			if ymxs.IsPitch(p.kept[x].Target) {
				source := p.tune.Sources[o.Source-1]
				p.source[x], p.cut[x], writes[x] = &source, ymxs.StartCut(p.tune, o), true
				p.place[x] %= ymxs.SourceSize(source)
				p.within(x, o.Change.PlaceReset)
			} else if o.Change.PlaceReset {
				p.place[x] = 0
			}
		case ymxs.Change:
			if p.source[x] != nil {
				if o.Cut != nil {
					p.cut[x] = *o.Cut
				}
				p.within(x, o.PlaceReset)
				writes[x] = o.PlaceReset
			}
		}
	}
	if p.at++; p.at == len(p.rows) {
		if repeat, repeats := p.tune.Table.Repeat(); repeats {
			p.at = repeat
		}
	}
	return row, writes
}

// within moves the place of a timer to the first row of its cut if it is
// outside the cut, or if resets is true.
func (p *tunePlayer) within(x ymxs.Timer, resets bool) {
	if cut := p.cut[x]; resets || p.place[x] < cut.First || p.place[x] > cut.Last {
		p.place[x] = cut.First
	}
}

// tick moves the place of a timer to the next row of its cut.
func (p *tunePlayer) tick(x ymxs.Timer) {
	p.place[x]++
	p.within(x, false)
}

// before returns the row that is back rows before the place in this cut.
func before(place, first, last, back int) int {
	rows := last - first + 1
	return first + (place-first+rows-back)%rows
}

// level returns the level and the shape of the row that is back rows before the
// place of the timer. The shape of a tone is its level.
func (p *tunePlayer) level(x ymxs.Timer, back int) (int, int) {
	row := p.source[x].Table.Rows[before(p.place[x], p.cut[x].First, p.cut[x].Last, back)]
	return row[0], row[len(row)-1]
}

// period returns the period of that row.
func (p *tunePlayer) period(x ymxs.Timer, back int) int {
	level, _ := p.level(x, back)
	entry := *p.kept[x].Note + p.tune.Detunes[*p.kept[x].Detune-1].Entries[level]
	return p.periods[p.kept[x].Target][entry]
}

// filePlayer reads a tune file as the player does (SPEC.md 1.14, 3.7, 4.3). It
// reads the pitch block from the bytes of the file. For each effect it has the
// target, the source, or 0, the kept cut and the rows of the one that runs, the
// place and the periods of the levels, whose high bytes stay as they are in a
// row without the coarse bit.
type filePlayer struct {
	t         *testing.T
	file      []byte
	read      ymxr.File
	pitch     int
	at        int
	target    [4]int
	source    [4]int
	kept      [4]int
	cut       [4]ymxr.Cut
	place     [4]int
	pair      [4]int
	low, high [4][]int

	// registers has the registers of the chip, and frame the values that the
	// rows last set (SPEC.md 3.1.7).
	registers, frame [14]int
}

func readerOf(t *testing.T, file []byte) *filePlayer {
	t.Helper()
	read, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	return &filePlayer{t: t, file: file, read: read, pitch: ymxr.GetLong(file, 28)}
}

// column returns the value of a column in the row that is next.
func (p *filePlayer) column(c int) int {
	return int(p.read.Table.Column(c)[p.at])
}

// sets reports whether the table has this column and the row sets it.
func (p *filePlayer) sets(c int) bool {
	return c >= 0 && p.column(c) >= 0x80
}

// copies reports whether effect i is copy from frame on register n of a tone.
func (p *filePlayer) copies(i, n int) bool {
	return p.read.Effects&ymxr.Copies != 0 && p.source[i] == len(p.read.Sources)+1 && n < 6 &&
		p.target[i] == ymxs.TargetNumber(ymxs.SetTone{Voice: ymxs.Voice(n / 2)})
}

// level returns the level and the shape of the row that is back rows before the
// place of effect i.
func (p *filePlayer) level(i, back int) (int, int) {
	values := p.read.Sources[p.source[i]-1].Column(0)
	value := int(values[before(p.place[i], p.cut[i].First, p.cut[i].Last, back)]) & 0x7F
	if p.target[i] == 34 {
		return value >> 4, value & 15
	}
	return value, 0
}

// write writes the period of the row that is back rows before the place. If
// all is false, it is a tick: it leaves out a level equal to the one before it,
// and a high byte equal to that of the level before it.
func (p *filePlayer) write(i, back int, all bool) {
	level, shape := p.level(i, back)
	last, _ := p.level(i, back+1)
	register := [4]int{0, 2, 4, 11}[p.target[i]-31]
	if all || level != last || p.target[i] == 34 {
		p.registers[register] = p.low[i][level]
	}
	if all || p.high[i][level] != p.high[i][last] {
		p.registers[register+1] = p.high[i][level]
	}
	if !all && p.target[i] == 34 {
		p.registers[13] = shape
	}
}

// within moves the place of an effect to the first row of its cut if it is
// outside the cut, or if resets is true.
func (p *filePlayer) within(i int, resets bool) {
	if cut := p.cut[i]; resets || p.place[i] < cut.First || p.place[i] > cut.Last {
		p.place[i] = cut.First
	}
}

// recut makes the kept cut of effect i the one that runs. Cut 0 is the whole
// source.
func (p *filePlayer) recut(i int) {
	p.cut[i] = ymxr.Cut{First: 0, Last: len(p.read.Sources[p.source[i]-1].Column(0)) - 1}
	if n := p.kept[i]; n > 0 {
		p.cut[i] = p.read.Cuts[n-1]
	}
	if last := p.cut[i].Last; last >= len(p.read.Sources[p.source[i]-1].Column(0)) {
		p.t.Fatalf("row %d: cut %d of effect %d ends at row %d of source %d", p.at, p.kept[i], i,
			last, p.source[i])
	}
}

// fill reads the note and the detune of the row, and sets the periods of the
// levels.
func (p *filePlayer) fill(i, number, note int, coarse bool) {
	pair := p.pair[i]
	scale := p.pitch
	if p.target[i] == 34 {
		scale += 8
	}
	periods := ymxs.Periods(ymxs.Scale{Period: ymxr.GetLong(p.file, scale),
		Octave: ymxr.GetWord(p.file, scale+6)}, ymxr.GetWord(p.file, scale+4))
	list := p.pitch + ymxr.GetWord(p.file, pair+4)
	if count := ymxr.GetWord(p.file, pair+6) & 0x3FFF; number >= count {
		p.t.Fatalf("row %d selects detune %d of effect %d, and its list has %d", p.at, number,
			i, count)
	}
	here, detune := 2*note, list+ymxr.GetWord(p.file, list+2*number)
	levels := int(p.file[pair+3])
	low, high := make([]int, levels), make([]int, levels)
	for level := levels - 1; level >= 0; level-- {
		here = (here + ymxr.GetWord(p.file, detune)) & 0xFFFF
		detune += 2
		period := periods[here/2]
		low[level], high[level] = period&0xFF, period>>8
		if !coarse && p.high[i][level] != period>>8 {
			p.t.Fatalf("row %d changes the high byte of level %d on effect %d without the"+
				" coarse bit", p.at, level, i)
		}
	}
	p.low[i], p.high[i] = low, high
}

// row plays the next row of the file: the effects, the registers and the
// restores of the claim list. It reports the effects that write a period.
func (p *filePlayer) row() (writes [4]bool) {
	effects := p.read.Effects
	pitches := ymxr.PitchColumnOf(effects)
	for i := range 4 {
		target, source := p.column(14+4*i), p.column(15+4*i)
		control := p.column(16 + 4*i)
		if target >= 0x80 {
			p.target[i] = target & 0x7F
		}
		if source == 0x80 {
			p.source[i] = 0
		}
		starts := source > 0x80
		high := p.column(pitches + 4 + i)
		if starts {
			p.source[i], p.pair[i] = source&0x7F, 0
		} else if p.target[i] >= 31 && p.sets(ymxr.MappingColumnOf(effects, i)) {
			p.t.Fatalf("row %d sets the mapping of effect %d, whose last source is on a pitch"+
				" target", p.at, i)
		}
		runs := p.source[i] != 0 && p.target[i] >= 31
		recuts := false
		if cut := ymxr.CutColumnOf(effects, i); p.sets(cut) {
			p.kept[i], recuts = p.column(cut)&0x7F, !starts
			if recuts && p.target[i] >= 31 && (!runs || high&0x40 == 0) {
				p.t.Fatalf("row %d sets the cut of effect %d without a source that runs, or"+
					" without the coarse bit", p.at, i)
			}
		}
		if set := high >= 0x80; set && !runs || !set && starts && runs {
			p.t.Fatalf("row %d: the set bit of effect %d is %v", p.at, i, set)
		}
		if !runs {
			continue
		}
		if starts {
			for n := range ymxr.GetWord(p.file, p.pitch+16) {
				pair := p.pitch + ymxr.PitchHead + ymxr.PitchPairBytes*n
				if int(p.file[pair]) == i && int(p.file[pair+1]) == p.source[i] &&
					int(p.file[pair+2]) == p.target[i]-31 {
					p.pair[i] = pair
				}
			}
			if p.pair[i] == 0 {
				p.t.Fatalf("row %d starts source %d on target %d, which is no pair of effect %d",
					p.at, p.source[i], p.target[i], i)
			}
			p.place[i] %= len(p.read.Sources[p.source[i]-1].Column(0))
			if p.recut(i); p.kept[i] > 0 && p.flags(i)&0x8000 == 0 {
				p.t.Fatalf("row %d starts source %d under cut %d, and its pair has no flag", p.at,
					p.source[i], p.kept[i])
			}
			p.within(i, false)
		} else if recuts {
			if p.recut(i); p.flags(i)&0x8000 == 0 {
				p.t.Fatalf("row %d sets the cut of source %d, and its pair has no flag", p.at,
					p.source[i])
			}
			p.within(i, false)
		}
		if control >= 0x80 && control&ymxr.PlaceReset != 0 {
			p.within(i, true)
			writes[i] = true
		}
		if high >= 0x80 {
			coarse := high&0x40 != 0
			if starts && !coarse {
				p.t.Fatalf("row %d starts a source on effect %d without the coarse bit", p.at, i)
			}
			p.fill(i, p.column(pitches+i), high&0x3F<<8|p.column(pitches+8+i), coarse)
			writes[i] = writes[i] || coarse
		}
		if writes[i] {
			p.write(i, 1, true)
		}
	}
	p.rowRegisters()
	for _, one := range p.read.Claims.Entries {
		if one.Row == p.at && one.Restore {
			p.source[one.Effect] = 0
		}
	}
	if p.at++; p.at == p.read.Table.Rows() {
		p.at = p.read.Table.Repeat()
	}
	return writes
}

// flags returns the flags of the pair that runs on effect i, which a file of
// version 18 has.
func (p *filePlayer) flags(i int) int {
	if p.read.Version < ymxr.VersionPitchCut {
		return 0
	}
	return ymxr.GetWord(p.file, p.pair[i]+6) & 0xC000
}

// rowRegisters writes the registers that the row sets, and the periods of the
// voices that it syncs (SPEC.md 1.12).
func (p *filePlayer) rowRegisters() {
	for c := range 14 {
		value, sets := p.column(c), false
		if c < 13 && ymxr.BesideColumn[c] >= 0 {
			sets = value != 0 || p.column(ymxr.BesideColumn[c])&ymxr.BesideBit[c] != 0
		} else {
			value, sets = value&ymxs.Most(ymxs.Registers[c]), value >= 0x80
		}
		if !sets {
			continue
		}
		p.frame[c] = value
		if !p.copies(0, c) && !p.copies(1, c) && !p.copies(2, c) && !p.copies(3, c) {
			p.registers[c] = value
		}
	}
	for v := range 3 {
		syncs := p.column(1+2*v)&ymxr.Sync != 0
		for i := range 4 {
			if syncs && p.source[i] != 0 && p.target[i] == 31+v {
				p.t.Fatalf("row %d syncs voice %d, whose period effect %d writes", p.at, v, i)
			}
			syncs = syncs && !p.copies(i, 2*v)
		}
		if syncs {
			copy(p.registers[2*v:], p.frame[2*v:2*v+2])
		}
	}
}

// tick plays a tick of effect i.
func (p *filePlayer) tick(i int) {
	for n := 0; n < 6; n += 2 {
		if p.copies(i, n) {
			copy(p.registers[n:], p.frame[n:n+2])
			return
		}
	}
	p.write(i, 0, false)
	p.place[i]++
	p.within(i, false)
}

// playsThePitches plays the tune and its file in the first pass and in two
// more, with a random number of ticks after each row. After each tick the
// registers have the period of the tune. After a change without the coarse bit
// that is from the first tick on whose row has another level than the row
// before it (YMXS, SPEC.md 3.10.6).
//
// A register that no source writes has the value of the last row or tick. That
// is not compared after a row that sets it while a source runs, because the
// file leaves the register out.
//
// The file must also follow the rules of ymxr-check (SPEC.md 6.2).
func playsThePitches(t *testing.T, d *dice, tune ymxs.Tune, file []byte) {
	t.Helper()
	want, got := playerOf(tune), readerOf(t, file)
	if lines := check.Places(got.read); len(lines) > 0 {
		t.Fatalf("the check of the file: %s", strings.Join(lines, "\n"))
	}
	size := len(want.rows)
	frames := size
	if repeat, repeats := tune.Table.Repeat(); repeats {
		frames += 2 * (size - repeat)
	}
	var registers, last [14]int
	var known, late [14]bool
	for frame := range frames {
		row, writes := want.row()
		fills := got.row()
		for _, x := range ymxs.Timers {
			i := effectOf(x)
			if (want.source[x] != nil) != (got.source[i] != 0 && got.target[i] >= 31) &&
				!row.Restores[x] {
				t.Fatalf("frame %d: the pitch source of Timer %s runs in one of the two", frame,
					x)
			}
			if want.source[x] == nil {
				continue
			}
			n := ymxs.Number(ymxs.TargetRegisters(want.kept[x].Target)[0])
			period := want.period(x, 1)
			if writes[x] || fills[i] {
				registers[n], registers[n+1] = period&0xFF, period>>8
				known[n], known[n+1], late[n] = true, true, false
			} else if registers[n] != period&0xFF {
				late[n], known[n], known[n+1] = true, false, false
			}
		}
		for _, one := range ymxs.Registered(row) {
			n := ymxs.Number(one.Register)
			last[n] = one.Value
			if n < 6 && slices.Contains(want.copies[:], n&^1) {
				continue
			}
			registers[n], known[n] = one.Value, true
			for _, x := range ymxs.Timers {
				if want.source[x] != nil && !row.Restores[x] && slices.Contains(
					ymxs.TargetRegisters(want.kept[x].Target), one.Register) {
					known[n] = n == 13
				}
			}
		}
		for v, voice := range ymxs.Voices {
			if row.Syncs[v] && !slices.ContainsFunc(ymxs.Timers[:], func(x ymxs.Timer) bool {
				return want.copies[x] == 2*v || want.source[x] != nil &&
					want.kept[x].Target == ymxs.Target(ymxs.PitchTone{Voice: voice})
			}) {
				copy(registers[2*v:], last[2*v:2*v+2])
				known[2*v], known[2*v+1] = true, true
			}
		}
		for n, value := range registers {
			if known[n] && got.registers[n] != value {
				t.Fatalf("frame %d: R%d is %d, and it is %d in the tune", frame, n,
					got.registers[n], value)
			}
		}
		for _, x := range ymxs.Timers {
			if row.Restores[x] {
				want.source[x], want.copies[x] = nil, -1
			}
		}
		for range d.below(4) * d.below(20) {
			x := ymxs.Timers[d.below(4)]
			if n := want.copies[x]; n >= 0 {
				got.tick(effectOf(x))
				copy(registers[n:], last[n:n+2])
				known[n], known[n+1] = true, true
				if got.registers[n] != last[n] || got.registers[n+1] != last[n+1] {
					t.Fatalf("frame %d: copy from frame writes %d and %d, and it is %d and %d",
						frame, got.registers[n], got.registers[n+1], last[n], last[n+1])
				}
			}
			if want.source[x] == nil {
				continue
			}
			period := want.period(x, 0)
			level, shape := want.level(x, 0)
			before, _ := want.level(x, 1)
			got.tick(effectOf(x))
			want.tick(x)
			n := ymxs.Number(ymxs.TargetRegisters(want.kept[x].Target)[0])
			registers[n], registers[n+1] = period&0xFF, period>>8
			known[n], known[n+1] = true, true
			if now := got.registers[n] | got.registers[n+1]<<8; now != period {
				if !late[n] || level != before {
					t.Fatalf("frame %d: a tick of Timer %s writes the period %d, and it is %d",
						frame, x, now, period)
				}
				known[n], known[n+1] = false, false
			} else {
				late[n] = false
			}
			if n == 11 {
				registers[13], known[13] = shape, true
				if got.registers[13] != shape {
					t.Fatalf("frame %d: a tick writes the shape %d, and it is %d", frame,
						got.registers[13], shape)
				}
			}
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
const randomSum = 0xcf0a7f7d

// The files of random tunes play the periods of the tunes.
func TestTheFileOfARandomTuneHasItsPeriods(t *testing.T) {
	sum, plays, parts := crc32.NewIEEE(), 0, 0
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
				parts++
			}
			playsThePitches(t, d, tune, file(t, made))
		}
	}
	if plays < 1000 || parts < 200 {
		t.Fatalf("%d of the tunes have a pitch source, and %d a cut of one, and the test is for"+
			" 1000 and 200 or more", plays, parts)
	}
	if got := sum.Sum32(); got != randomSum {
		t.Fatalf("the sum of the tunes is %#x, and it is %#x in Java", got, uint32(randomSum))
	}
}

// The pitch tune of the kit must play the two tables of YMXS, SPEC.md 3.10.8:
// the registers of Timer A at frame 0 and at the four ticks after it, and those
// of Timer C at frame 2 and at two ticks.
func TestThePitchTuneOfTheKitPlaysItsTables(t *testing.T) {
	player := readerOf(t, file(t, madeOf(t, readTune(t, pitchTune))))
	player.row()
	expectSame(t, "R0 and R1 at frame 0", player.registers[:2], []int{222, 1})
	for tick, low := range []int{231, 222, 213, 222} {
		player.tick(effectOf(ymxs.TimerA))
		expectSame(t, fmt.Sprintf("R0 and R1 at tick %d", tick+1), player.registers[:2],
			[]int{low, 1})
	}
	player.row()
	player.row()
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
				report.Quiet(), tune.Title)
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
