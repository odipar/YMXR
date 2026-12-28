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

// The new parts of the format (SPEC.md 9, BINARIES.md 1.6, both proposals).
const (
	TuneVersion  = 17 // a tune file with pitch tables
	BoundVersion = 12 // a bound tune with a pitch block
	Target       = 28 // the target for voice A; 29 is voice B and 30 voice C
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

	forms []form
}

// form is a table as its notes play it: each row has times periods of the timer
// in it, and up to longest rows of one level are one row.
type form struct {
	table, times, longest int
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
func (s *Song) formOf(table, count int) int {
	levels, one := s.Tables[table], form{table: table, times: 1, longest: 1}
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
		if other.table == table && other.times == one.times && other.longest == one.longest {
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
				number := s.formOf(frames[begin][0], count)
				frames[begin][0] = number
				frames[begin][5] *= s.forms[number].times
			}
		}
	}
	return nil
}

// Voice is what one voice plays, and the effect whose timer runs its table.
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
	pairs         []Pairs
	low, high     int
	effects       int
	whole, faster int
}

// highs returns the coarse half of each level that a table uses.
func highs(steps []int, note, depth int) [16]int {
	var out [16]int
	for _, level := range steps {
		out[level] = Period(note+(level-8)*depth) >> 8
	}
	return out
}

func columnsOf(song Song) (written, error) {
	if len(song.Voices) == 0 || len(song.Voices) > 3 {
		return written{}, fmt.Errorf("%d voices, and the chip has 1 to 3", len(song.Voices))
	}
	rows := len(song.Voices[0].Frames)
	out := written{pairs: make([]Pairs, len(song.forms)), low: 1 << 20, high: -1}
	out.columns = make([][]byte, Columns)
	for c := range out.columns {
		out.columns[c] = make([]byte, rows)
	}
	column := out.columns
	column[7][0] = 0x80 | 56
	if song.Voices[0].Frames[0][3] == 0 {
		return written{}, errors.New("the first row does not start a table")
	}
	for v, voice := range song.Voices {
		if len(voice.Frames) != rows {
			return written{}, errors.New("the voices have different numbers of rows")
		}
		out.effects |= 1 << voice.Effect
		column[8+v][0] = 0x80 | 12
		effect := column[14+4*voice.Effect:]
		var note, depth, prescaler, count int
		var half [16]int
		for row, frame := range voice.Frames {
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
				out.pairs[frame[0]][3*voice.Effect+v] = true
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
	return out, nil
}

// Of returns the tune file of a song, and the SNDH file that plays it.
func Of(song Song, lean bool) (Made, error) {
	if err := song.prepare(); err != nil {
		return Made{}, err
	}
	out, err := columnsOf(song)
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
	block := make([]byte, 6+2*len(song.forms))
	notes.Periods = (out.high - out.low + 2) &^ 1
	binary.BigEndian.PutUint16(block, uint16(out.low))
	binary.BigEndian.PutUint16(block[2:], uint16(out.high-out.low+1))
	binary.BigEndian.PutUint16(block[4:], uint16(len(song.forms)))
	one, err := dtx.NewTable(1, 0, 1, [][]byte{{0}})
	if err != nil {
		return nil, sndh.Set{}, 0, err
	}
	header := dtx.WriteDtx1(one)[:16]
	bound := make([]byte, indexAt+4*len(song.forms))
	copy(bound, sndh.BoundMagic)
	ymxr.PutWord(bound, 4, BoundVersion)
	ymxr.PutWord(bound, ymxr.FrameRateAt, song.Rate)
	bound[ymxr.EffectsAt] = byte(out.effects)
	bound[ymxr.CountAt] = byte(len(song.forms))
	ymxr.PutLong(bound, sndh.StateAt, ymxr.GetLong(image, sndh.FormatAt+sndh.FormatStateAt))
	ymxr.PutLong(bound, sndh.BoundTableAt, at[0])
	ymxr.PutLong(bound, blockAt, len(bound))
	most := 0
	for i, one := range song.forms {
		binary.BigEndian.PutUint16(block[6+2*i:], uint16(i+1))
		size := PairBytes(one.rows, lean)
		for _, pair := range out.pairs[i] {
			if pair {
				notes.Sets += size
				most = max(most, size)
			}
		}
	}
	bound = append(bound, block...)
	for i, one := range song.forms {
		program, err := Program(one.rows, out.pairs[i], lean)
		if err != nil {
			return nil, sndh.Set{}, 0, fmt.Errorf("table %d: %w", i+1, err)
		}
		notes.Programs += len(program)
		bound = append(bound, make([]byte, ymxr.Align(len(bound))-len(bound))...)
		ymxr.PutLong(bound, indexAt+4*i, len(bound))
		bound = append(append(bound, header...), program...)
	}
	bound = append(bound, make([]byte, ymxr.Align(len(bound))-len(bound))...)
	notes.Bound = len(bound) + len(image)
	set := sndh.Set{Images: [][]byte{image}, Shapes: []string{"DTX7"}, Tunes: [][]byte{bound},
		Image: []int{0}, Table: at}
	// The two sets of a pair are in one block of 64 KB, so up to the size of a
	// pair is left free before one of them.
	return bound, set, ymxr.Align(notes.Periods + notes.Sets + most), nil
}
