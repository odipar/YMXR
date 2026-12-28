package pitch

import (
	"encoding/binary"
	"errors"
	"fmt"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// The new parts of the format (SPEC.md 9, BINARIES.md 8, both proposals).
const (
	TuneVersion  = 17 // a tune file with pitch tables
	BoundVersion = 12 // a bound tune with a pitch block
	Target       = 28 // the target for voice A; 29 is voice B and 30 voice C
	ShapeTarget  = 31 // the target of an envelope table
	Columns      = 33 // the 30 columns of every tune, and a depth for each voice
	DepthColumn  = 30 // the depth of voice A

	marksNote  = 0x20 // of a coarse column: the two columns have a note
	marksSet   = 0x80 // the row changes the note or the depth
	marksWhole = 0x40 // the coarse half of a level changes as well

	blockAt = 24 // in a bound tune: the offset of the pitch block
	indexAt = 28
)

// Song is a tune with a pitch table on each voice. It is a test tune: the
// voices have a constant volume, and the mixer has the three tones.
type Song struct {
	Rate   int     `json:"rate"`
	Tables [][]int `json:"tables"`
	Voices []Voice `json:"voices"`
	Joined bool    `json:"joined"` // rows with one level become one longer row

	Shapes   [][]ShapeRow `json:"shapes"`   // the envelope tables
	Envelope *Envelope    `json:"envelope"` // and the voice that plays them

	Plain []Plain `json:"plain"` // sources as every tune has them

	forms  []form
	shaped []shaped
}

// Plain is a source of one column for a register, on an effect without a pitch
// table. Its rows are 1 to start it, 2 to stop it, and 0 otherwise.
type Plain struct {
	Effect    int   `json:"effect"`
	Target    int   `json:"target"`
	Values    []int `json:"values"`
	Prescaler int   `json:"prescaler"`
	Count     int   `json:"count"`
	Frames    []int `json:"frames"`
}

// Envelope is the voice with the envelope. A frame has the numbers of Voice.
type Envelope struct {
	Voice  int      `json:"voice"`
	Effect int      `json:"effect"`
	Frames [][6]int `json:"frames"`
}

// shaped is an envelope table with or without the high byte of the period.
type shaped struct {
	table int
	wide  bool
}

// form is a table as its notes play it, on one voice and one effect: each row has
// times periods of the timer in it, and up to longest rows of one level are one
// row.
type form struct {
	table, times, longest int
	voice, effect         int
	rows                  []Row
}

// join returns the rows of a table, with up to longest rows of one level in one
// row. The first and the last row have length 1: a start then begins with the
// count of the timer as it is in the tune.
func join(levels []int, longest int) []Row {
	var out []Row
	for i := 0; i < len(levels); {
		n := 1
		for i > 0 && n < longest && i+n < len(levels)-1 && levels[i+n] == levels[i] {
			n++
		}
		out = append(out, Row{Level: levels[i], Length: n})
		i += n
	}
	return out
}

// repeats reports whether every level of a table comes n times in turn.
func repeats(levels []int, n int) bool {
	if len(levels)%n != 0 {
		return false
	}
	for i, level := range levels {
		if level != levels[i-i%n] {
			return false
		}
	}
	return true
}

// formOf returns the number of the form for a table and the highest count of
// the timer in a note, which is 0 if the note cannot join rows.
func (s *Song) formOf(table, count, voice int) int {
	levels, one := s.Tables[table], form{table: table, times: 1, longest: 1, voice: voice,
		effect: s.Voices[voice].Effect}
	if s.Joined && count > 0 {
		for n := 256 / count; n > 1 && one.times == 1; n-- {
			if len(levels)/n >= 2 && repeats(levels, n) {
				one.times = n
			}
		}
		if one.times > 1 {
			var few []int
			for i := 0; i < len(levels); i += one.times {
				few = append(few, levels[i])
			}
			levels = few
		}
		one.longest = max(1, min(8, 256/(count*one.times)))
	}
	one.rows = join(levels, one.longest)
	one.longest = 1
	for _, row := range one.rows {
		one.longest = max(one.longest, row.Length)
	}
	for i, other := range s.forms {
		if other.table == table && other.times == one.times && other.longest == one.longest &&
			other.voice == voice {
			return i
		}
	}
	s.forms = append(s.forms, one)
	return len(s.forms) - 1
}

// prepare replaces the table of each frame by its form. All rows of a note have
// one form. A note that changes its table has forms without joined rows, since
// the place in the cycle is a row.
func (s *Song) prepare() error {
	for v := range s.Voices {
		frames := s.Voices[v].Frames
		for begin := 0; begin < len(frames); {
			end, count := begin, 0
			for ; end < len(frames) && (end == begin || frames[end][3] == 0); end++ {
				if table := frames[end][0]; table < 0 || table >= len(s.Tables) {
					return fmt.Errorf("row %d of voice %d has table %d", end+1, v+1, table)
				}
				count = max(count, frames[end][5])
			}
			for _, frame := range frames[begin:end] {
				if frame[0] != frames[begin][0] {
					count = 0
				}
			}
			for ; begin < end; begin++ {
				number := s.formOf(frames[begin][0], count, v)
				frames[begin][0] = number
				frames[begin][5] *= s.forms[number].times
			}
		}
	}
	return nil
}

// Voice has the rows of one voice, and the effect whose timer runs its table. A
// begin of 1 starts the table, and one of 2 stops it. The voice then has a plain
// tone period up to the next start.
type Voice struct {
	Effect int      `json:"effect"`
	Frames [][6]int `json:"frames"` // table, period, depth, begin, prescaler, count
}

// Notes has the figures of a tune.
type Notes struct {
	Sources   int `json:"sources"`
	Levels    int `json:"levels"`    // bytes of the levels
	Programs  int `json:"programs"`  // bytes of the programs in the bound tune
	Periods   int `json:"periods"`   // bytes of the period table
	Sets      int `json:"sets"`      // bytes of the sets
	Workspace int `json:"workspace"` // of the core, with the two above
	Core      int `json:"core"`      // bytes of the core
	Bound     int `json:"bound"`     // bytes of the bound tune with its image
	Whole     int `json:"whole"`     // updates that fill a set
	Fast      int `json:"fast"`      // updates of the fine halves alone
	Lowest    int `json:"lowest"`    // the lowest position of the table
}

// Made is a tune in its three forms.
type Made struct {
	Tune, Sndh []byte
	Notes      Notes
}

var prescalers = map[int]int{4: 1, 10: 2, 16: 3, 50: 4, 64: 5, 100: 6, 200: 7}

// written has what the writer keeps of a song while it makes the columns.
type written struct {
	columns       [][]byte
	low, high     int
	effects       int
	whole, faster int

	shapeLow, shapeHigh int
}

// highs returns the coarse half of each level that a table uses.
func highs(steps []int, note, depth int) [16]int {
	var out [16]int
	for _, level := range steps {
		out[level] = Period(note+(level-8)*depth) >> 8
	}
	return out
}

func columnsOf(song *Song) (written, error) {
	if len(song.Voices) > 3 {
		return written{}, fmt.Errorf("%d voices, and the chip has 3", len(song.Voices))
	}
	rows := 0
	if song.Envelope != nil {
		rows = len(song.Envelope.Frames)
	} else if len(song.Voices) > 0 {
		rows = len(song.Voices[0].Frames)
	}
	if rows == 0 {
		return written{}, errors.New("the song has no rows")
	}
	out := written{low: 1 << 20, high: -1, shapeLow: 1 << 20, shapeHigh: -1}
	out.columns = make([][]byte, Columns)
	for c := range out.columns {
		out.columns[c] = make([]byte, rows)
	}
	column := out.columns
	column[7][0] = 0x80 | 56
	for v, voice := range song.Voices {
		if len(voice.Frames) != rows {
			return written{}, errors.New("the voices have different numbers of rows")
		}
		out.effects |= 1 << voice.Effect
		if voice.Frames[0][3] == 0 {
			return written{}, errors.New("the first row does not start a table")
		}
		column[8+v][0] = 0x80 | 12
		effect := column[14+4*voice.Effect:]
		var note, depth, prescaler, count int
		var half [16]int
		stopped := false
		for row, frame := range voice.Frames {
			if stopped = frame[3] == 2 || stopped && frame[3] == 0; stopped {
				if frame[3] == 2 {
					effect[1][row] = 0x80
					column[2*v][row] = byte(frame[1])
					column[2*v+1][row] = byte(0x80 | frame[1]>>8)
					if frame[1]&255 == 0 {
						column[2*v+1][row] |= 0x40 // a fine half of 0 (SPEC.md 1.2.2)
					}
				}
				continue
			}
			rows := song.forms[frame[0]].rows
			steps := used(rows)
			next := Note(rows, frame[1], frame[2])
			low := next + (steps[len(steps)-1]-8)*frame[2]
			high := next + (steps[0]-8)*frame[2]
			if low < 1 || next > 4095 {
				return written{}, fmt.Errorf("row %d of voice %d has the periods of the"+
					" positions %d to %d, and level 8 at %d", row+1, v+1, low, high, next)
			}
			out.low, out.high = min(out.low, low), max(out.high, high)
			moved := row == 0 || next != note || frame[2] != depth
			halves := highs(steps, next, frame[2])
			marks := 0
			sel, known := prescalers[frame[4]]
			if !known {
				return written{}, fmt.Errorf("a prescaler of %d", frame[4])
			}
			control, value := 0, 0
			starts := frame[3] != 0 || frame[0] != voice.Frames[row-1][0]
			if starts {
				effect[0][row] = byte(0x80 | Target + v)
				effect[1][row] = byte(0x80 | frame[0] + 1)
				marks = marksNote
			}
			if frame[3] != 0 {
				control, value = 0xE0|sel, frame[5]
			} else {
				if moved && !starts {
					marks = marksNote | marksSet
					if halves != half {
						marks |= marksWhole
						out.whole++
					} else {
						out.faster++
					}
				}
				if frame[4] != prescaler {
					control, value = 0x80|sel, frame[5]
				} else if frame[5] != count {
					value = frame[5]
				}
			}
			if value == 256 { // the count 0 is 256, and needs bit 4
				control |= 0x90 | sel
			}
			effect[2][row], effect[3][row] = byte(control), byte(value)
			if marks != 0 {
				column[2*v][row] = byte(next)
				column[2*v+1][row] = byte(marks | next>>8)
				half = halves
			}
			column[DepthColumn+v][row] = byte(frame[2])
			note, depth, prescaler, count = next, frame[2], frame[4], frame[5]
		}
	}
	if song.Envelope != nil {
		if err := shapeColumns(song, &out); err != nil {
			return written{}, err
		}
	}
	for i, plain := range song.Plain {
		out.effects |= 1 << plain.Effect
		effect := column[14+4*plain.Effect:]
		for row, begin := range plain.Frames {
			switch begin {
			case 1:
				effect[0][row] = byte(0x80 | plain.Target)
				effect[1][row] = byte(0x80 | len(song.forms) + len(song.shaped) + i + 1)
				effect[2][row] = byte(0xF0 | prescalers[plain.Prescaler])
				effect[3][row] = byte(plain.Count)
			case 2:
				effect[1][row] = 0x80
			}
		}
	}
	return out, nil
}

// shapeColumns writes the columns of the envelope tables. The three envelope
// columns have the note: the low bytes of its two positions in columns 11 and
// 12, and the high bits in bits 1-0 and 3-2 of column 13, whose bit 4 is 1. Bit
// 7 is 1 if the row changes the note or the depth.
func shapeColumns(song *Song, out *written) error {
	voice, column := song.Envelope, out.columns
	out.effects |= 1 << voice.Effect
	column[8+voice.Voice][0] = 0x80 | 16
	effect := column[14+4*voice.Effect:]
	var before [6]int
	for begin := 0; begin < len(voice.Frames); {
		end, wide := begin, false
		if voice.Frames[begin][3] == 0 {
			return fmt.Errorf("row %d of the envelope does not start a table", begin+1)
		}
		// All tables of a note have handlers of one size.
		for ; end < len(voice.Frames) && (end == begin || voice.Frames[end][3] == 0); end++ {
			frame := voice.Frames[end]
			for _, n := range shapePositions(song.Shapes[frame[0]], frame[1], frame[2]) {
				if n < 0 {
					return fmt.Errorf("row %d has an envelope period above 32768", end+1)
				}
				wide = wide || EnvelopePeriod(n) > 255
				out.shapeLow, out.shapeHigh = min(out.shapeLow, n), max(out.shapeHigh, n)
			}
		}
		for ; begin < end; begin++ {
			frame := voice.Frames[begin]
			table, number := frame[0], -1
			for i, one := range song.shaped {
				if one.table == table && one.wide == wide {
					number = i
				}
			}
			if number < 0 {
				number = len(song.shaped)
				song.shaped = append(song.shaped, shaped{table: table, wide: wide})
			}
			starts := frame[3] != 0 || table != before[0]
			sel, known := prescalers[frame[4]]
			if !known {
				return fmt.Errorf("a prescaler of %d", frame[4])
			}
			note, scaled := shapeNote(song.Shapes[table], frame[1], frame[2])
			mark, control, count := 0, 0, 0
			if starts {
				mark = 0x10
				effect[0][begin] = byte(0x80 | ShapeTarget)
				effect[1][begin] = byte(0x80 | len(song.forms) + number + 1)
			}
			switch {
			case frame[3] != 0:
				control, count = 0xE0|sel, frame[5]
			case frame[4] != before[4]:
				control, count = 0x80|sel, frame[5]
			case frame[5] != before[5]:
				count = frame[5]
			}
			if !starts && (frame[1] != before[1] || frame[2] != before[2]) {
				mark = 0x90
			}
			if count == 256 {
				control |= 0x90 | sel
			}
			effect[2][begin], effect[3][begin] = byte(control), byte(count)
			if mark != 0 {
				column[11][begin], column[12][begin] = byte(note), byte(scaled)
				column[13][begin] = byte(mark | scaled>>8<<2 | note>>8)
			}
			before = frame
		}
	}
	return nil
}

// marked returns the values of a source, with the marker in the last row.
func (p Plain) marked() []byte {
	out := make([]byte, len(p.Values))
	for i, value := range p.Values {
		out[i] = byte(value)
	}
	out[len(out)-1] |= 0x80
	return out
}

// Of returns the tune file of a song, and the SNDH file that plays it.
func Of(song Song, lean bool) (Made, error) {
	if err := song.prepare(); err != nil {
		return Made{}, err
	}
	out, err := columnsOf(&song)
	if err != nil {
		return Made{}, err
	}
	var sources []ymxr.Source
	notes := Notes{Sources: len(song.forms), Lowest: out.low, Whole: out.whole, Fast: out.faster}
	for _, one := range song.forms {
		values := make([]byte, len(one.rows))
		for i, row := range one.rows {
			values[i] = byte((row.Length-1)<<4 | row.Level)
		}
		values[len(values)-1] |= 0x80 // the marker (SPEC.md 3.2.1)
		sources = append(sources, ymxr.SourceOf(ymxr.Sinus, 0, values, 0))
		notes.Levels += len(values)
	}
	for _, one := range song.shaped {
		from, shapes := shapeBytes(song.Shapes[one.table])
		sources = append(sources, ymxr.Source{Kind: ymxr.Sinus, Columns: [][]byte{from, shapes}})
		notes.Levels += len(from) + len(shapes)
	}
	for _, plain := range song.Plain {
		sources = append(sources, ymxr.SourceOf(ymxr.Sinus, 0, plain.marked(), 0))
	}
	notes.Sources = len(sources)
	variant, err := ymxr.VariantOf(nil)
	if err != nil {
		return Made{}, err
	}
	file, err := ymxr.Pack(ymxr.Columns{Column: out.columns, Effects: out.effects},
		ymxr.Passed(sources), song.Rate, variant.Unit(), ymxr.Choose,
		ymxr.PackersOf(variant, false, 0), report.Of(false), "")
	if err != nil {
		return Made{}, err
	}
	ymxr.PutWord(file.File, 4, TuneVersion)

	name := binaries.Pitch
	if lean {
		name = binaries.PitchLean
	}
	core, err := binaries.Read(name)
	if err != nil {
		return Made{}, err
	}
	notes.Core = len(core)
	bound, set, area, err := bind(song, out, file.Table, lean, &notes)
	if err != nil {
		return Made{}, err
	}
	state := ymxr.GetLong(bound, sndh.StateAt)
	notes.Workspace = ymxr.Align(ymxr.GetWord(core, sndh.CoreFixedAt)) + ymxr.Align(state) + area
	tags, err := sndh.Tags(sndh.Options{Title: "table", Asked: sndh.AskedVBL}, song.Rate, 1,
		[]int{0}, sndh.Claims(out.effects))
	if err != nil {
		return Made{}, err
	}
	made, err := sndh.Combine(core, set, tags, notes.Workspace+sndh.WorkRounding)
	if err != nil {
		return Made{}, err
	}
	return Made{Tune: file.File, Sndh: made, Notes: notes}, nil
}

// bind returns the bound tune with its image apart, and the bytes that the
// pitch tables need in the workspace.
func bind(song Song, out written, table []byte, lean bool, notes *Notes) ([]byte, sndh.Set, int,
	error) {
	image, at, err := ymxr.Alone([][]byte{table})
	if err != nil {
		return nil, sndh.Set{}, 0, err
	}
	tables := len(song.forms) + len(song.shaped)
	block := make([]byte, 10+4*tables)
	if out.high < 0 {
		out.low, out.high = 0, 0 // one period, so that the loop of the player ends
	}
	if out.shapeHigh < 0 {
		out.shapeLow = 0
	}
	notes.Periods = 2*(out.high-out.low+1) + 2*(out.shapeHigh-out.shapeLow+1)
	binary.BigEndian.PutUint16(block, uint16(out.low))
	binary.BigEndian.PutUint16(block[2:], uint16(out.high-out.low+1))
	binary.BigEndian.PutUint16(block[4:], uint16(out.shapeLow))
	binary.BigEndian.PutUint16(block[6:], uint16(out.shapeHigh-out.shapeLow+1))
	binary.BigEndian.PutUint16(block[8:], uint16(tables))
	one, err := dtx.NewTable(1, 0, 1, [][]byte{{0}})
	if err != nil {
		return nil, sndh.Set{}, 0, err
	}
	header := dtx.WriteDtx1(one)[:16]
	bound := make([]byte, indexAt+4*(tables+len(song.Plain)))
	copy(bound, sndh.BoundMagic)
	ymxr.PutWord(bound, 4, BoundVersion)
	ymxr.PutWord(bound, ymxr.FrameRateAt, song.Rate)
	bound[ymxr.EffectsAt] = byte(out.effects)
	bound[ymxr.CountAt] = byte(tables + len(song.Plain))
	ymxr.PutLong(bound, sndh.StateAt, ymxr.GetLong(image, sndh.FormatAt+sndh.FormatStateAt))
	ymxr.PutLong(bound, sndh.BoundTableAt, at[0])
	ymxr.PutLong(bound, blockAt, len(bound))
	most := 0
	for i, one := range song.forms {
		binary.BigEndian.PutUint16(block[10+4*i:], uint16(i+1))
		block[12+4*i], block[13+4*i] = byte(one.effect), byte(one.voice)
		size := SetsBytes(one.rows, lean)
		notes.Sets += size
		most = max(most, size)
	}
	for i, one := range song.shaped {
		number := len(song.forms) + i
		binary.BigEndian.PutUint16(block[10+4*number:], uint16(number+1))
		block[12+4*number] = byte(song.Envelope.Effect)
		size := 8 + len(song.Shapes[one.table])*38
		notes.Sets += size
		most = max(most, 2*size)
	}
	bound = append(bound, block...)
	places := map[string]int{} // one program for all voices of a table
	for i := range tables {
		var program []byte
		if i < len(song.forms) {
			program, err = Program(song.forms[i].rows, lean)
		} else {
			one := song.shaped[i-len(song.forms)]
			program, err = ShapeProgram(song.Shapes[one.table], one.wide, song.Envelope.Effect,
				lean)
		}
		if err != nil {
			return nil, sndh.Set{}, 0, fmt.Errorf("table %d: %w", i+1, err)
		}
		at, found := places[string(program)]
		if !found {
			notes.Programs += len(program)
			bound = append(bound, make([]byte, ymxr.Align(len(bound))-len(bound))...)
			at = len(bound)
			places[string(program)] = at
			bound = append(append(bound, header...), program...)
		}
		ymxr.PutLong(bound, indexAt+4*i, at)
	}
	for i, plain := range song.Plain {
		values := plain.marked()
		one, err := dtx.NewTable(len(values), 0, 1, [][]byte{values})
		if err != nil {
			return nil, sndh.Set{}, 0, err
		}
		bound = append(bound, make([]byte, ymxr.Align(len(bound))-len(bound))...)
		ymxr.PutLong(bound, indexAt+4*(tables+i), len(bound))
		bound = append(bound, dtx.WriteDtx1(one)...)
	}
	bound = append(bound, make([]byte, ymxr.Align(len(bound))-len(bound))...)
	notes.Bound = len(bound) + len(image)
	set := sndh.Set{Images: [][]byte{image}, Shapes: []string{"DTX7"}, Tunes: [][]byte{bound},
		Image: []int{0}, Table: at}
	// The two sets of a pair are in one block of 64 KB, so up to the size of a
	// pair is left free before one of them.
	return bound, set, ymxr.Align(notes.Periods + notes.Sets + most), nil
}
