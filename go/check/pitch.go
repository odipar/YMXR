package check

import (
	"fmt"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ymxr"
)

// pitches checks the pitch block and the pitch columns of a tune file (SPEC.md
// 6.2, rule 7). The model of package trace has the note and the detune that
// each effect keeps.
type pitches struct {
	file     ymxr.File
	columns  [][]byte
	model    *trace.Replay
	periods  [2][]int
	restores map[ymxr.ClaimEntry]bool

	// row is the row of the last step, and was has the effects before it
	row int
	was [4]trace.Effect

	// runs has the pair of the pitch source that runs on each effect, or nil,
	// and wrong is true if the source that was started does not have one. last
	// has the source that was last started on the effect, 0 before the first
	// start, and pitched is true if that was on a pitch target. A deferred start
	// is here as if it was performed at its row.
	runs    [4]*ymxr.PitchPair
	wrong   [4]bool
	last    [4]int
	pitched [4]bool

	// repeats is true if the source that was last started repeats and was not
	// stopped, so that a deferred start waits for its switch (SPEC.md 4.8).
	repeats [4]bool
}

func pitchesOf(file ymxr.File) *pitches {
	p := &pitches{file: file, columns: ymxr.TableColumns(file.Table),
		model: trace.Of(file.Table, file.Effects), restores: map[ymxr.ClaimEntry]bool{}}
	for i, scale := range file.Pitch.Scales {
		if scale.Entries > 0 {
			p.periods[i] = scale.Periods()
		}
	}
	for _, entry := range file.Claims.Entries {
		if entry.Restore {
			p.restores[entry] = true
		}
	}
	return p
}

// block checks the pairs of the pitch block: the rows of each source, and for
// a tone the order of its levels.
func (p *pitches) block() []string {
	var lines []string
	source := 0
	for k, pair := range p.file.Pitch.Pairs {
		// the pairs of a source are next to each other, and have one N
		if pair.Source != source {
			source = pair.Source
			lines = append(lines, p.source(pair)...)
		}
		if pair.Target == ymxr.PitchBuzzer {
			continue
		}
		for d, one := range p.file.Pitch.Lists[pair.List] {
			entries := p.file.Pitch.Detunes[one]
			for v := 1; v < len(entries); v++ {
				if entries[v] < entries[v-1] {
					lines = append(lines, fmt.Sprintf("detune %d of pair %d has a lower entry for"+
						" level %d than for level %d, and the levels of a tone are in the order of"+
						" their entries", d, k+1, v, v-1))
					break
				}
			}
		}
	}
	return lines
}

// source checks the source of a pair.
func (p *pitches) source(pair ymxr.PitchPair) []string {
	source := p.file.Sources[pair.Source-1]
	name := fmt.Sprintf("source %d", pair.Source)
	if source.Columns() != 1 {
		return []string{fmt.Sprintf("%s has %d columns, and a pitch source has 1", name,
			source.Columns())}
	}
	var lines []string
	rows := source.Rows()
	if rows < 2 || rows > ymxr.PitchRows {
		lines = append(lines, fmt.Sprintf("%s has %s, and a pitch source has 2 to %d", name,
			report.Count(rows, "row", "rows"), ymxr.PitchRows))
	}
	if repeat := source.Repeat(); repeat >= rows {
		lines = append(lines, name+" plays once, and a pitch source repeats from row 0")
	} else if repeat > 0 {
		lines = append(lines, fmt.Sprintf("%s repeats from row %d, and a pitch source repeats"+
			" from row 0", name, repeat))
	}
	levels := ymxr.LevelsOf(source, pair.Target)
	for r, value := range source.Column(0) {
		marker := value&ymxr.Mark != 0
		if marker != (r == rows-1) {
			said := "is not the marker"
			if marker {
				said = "is a marker"
			}
			lines = append(lines, fmt.Sprintf("%s row %d %s", name, r, said))
		}
		if levels[r] >= pair.Levels {
			lines = append(lines, fmt.Sprintf("%s row %d has level %d, and its pair has %d"+
				" levels", name, r, levels[r], pair.Levels))
		}
	}
	return lines
}

// step plays the next row of the table, for the calls of effect for this row.
func (p *pitches) step() {
	p.row = p.model.Row()
	p.was = p.model.Effect
	p.model.Step()
}

// target reports whether the target of effect i is a pitch target after the
// last step.
func (p *pitches) target(i int) bool {
	return ymxr.IsPitch(p.model.Effect[i].Target)
}

// effect checks the columns of effect i in the row of the last step.
func (p *pitches) effect(i int) []string {
	var lines []string
	add := func(format string, args ...any) {
		lines = append(lines, fmt.Sprintf("%d: effect %d ", p.row, i)+fmt.Sprintf(format, args...))
	}
	now := p.model.Effect[i]
	noted := p.columns[ymxr.PitchColumnOf(p.file.Effects)+4+i][p.row]&ymxr.NoteSet != 0
	under := p.runs[i]
	waits := now.Started && now.Deferred && p.repeats[i] && p.file.Version >= ymxr.VersionPitchCut
	switch {
	case now.Started && now.Source > p.file.Count():
		p.runs[i], p.wrong[i] = nil, true
	case now.Started:
		p.starts(i, now, waits, add)
		if p.runs[i] != nil && !noted {
			add("starts source %d, and its note is unset", now.Source)
		}
	case now.Source == 0:
		p.runs[i], p.wrong[i], p.repeats[i] = nil, false, false
	}
	pair := p.runs[i]
	if noted && pair != nil {
		p.note(i, *pair, now, add)
	} else if noted && !p.wrong[i] {
		add("sets its note, and it does not run a pitch source")
	}
	if p.restores[ymxr.ClaimEntry{Row: p.row, Effect: i, Restore: true}] {
		p.runs[i], p.wrong[i], p.repeats[i] = nil, false, false // it stops after the frame
		return lines
	}
	if pair = p.runs[i]; waits {
		pair = under // the source before the start runs up to the switch
	}
	if pair == nil {
		return lines
	}
	first := 2 * (pair.Target - ymxr.PitchTarget)
	if pair.Target == ymxr.PitchBuzzer {
		first = 11
	}
	for c := first; c < first+2; c++ {
		if p.model.Written[c] >= 0 {
			lines = append(lines, fmt.Sprintf("%d: R%d's column is set while effect %d runs on"+
				" it", p.row, c, i))
		}
	}
	return lines
}

// starts checks the start of a source, and keeps its pair. waits is true for a
// deferred start that waits for its switch.
func (p *pitches) starts(i int, now trace.Effect, waits bool, add func(string, ...any)) {
	pitch := ymxr.IsPitch(now.Target)
	pair := p.file.Pitch.PairOf(i, now.Source)
	p.wrong[i] = pitch && pair == nil || pair != nil && pair.Target != now.Target
	if pitch && pair == nil {
		add("starts source %d on target %d, and the pitch block does not have this pair",
			now.Source, now.Target)
	} else if p.wrong[i] {
		add("starts source %d on target %d, and its pair is for target %d", now.Source,
			now.Target, pair.Target)
		pair = nil
	}
	if now.Deferred && (pitch || p.runs[i] != nil) && p.file.Version < ymxr.VersionPitchCut {
		add("defers the start of source %d, and a start from or to a pitch source is"+
			" immediate", now.Source)
	}
	if p.last[i] > 0 && p.pitched[i] != pitch && !now.Place && !waits {
		add("starts source %d at the place of source %d, and only one of the two is a pitch"+
			" source", now.Source, p.last[i])
	}
	p.runs[i], p.last[i], p.pitched[i] = pair, now.Source, pitch
	p.repeats[i] = now.Source > len(p.file.Sources) ||
		p.file.Sources[now.Source-1].Repeat() < p.file.Sources[now.Source-1].Rows()
}

// note checks the note, the detune and the coarse bit that the row sets for a
// pitch source.
func (p *pitches) note(i int, pair ymxr.PitchPair, now trace.Effect, add func(string, ...any)) {
	pitch := p.file.Pitch
	detune := pitch.DetuneOf(pair, now.Detune)
	if detune == nil {
		add("selects detune %d, and the list of source %d has %s", now.Detune, pair.Source,
			report.Count(len(pitch.Lists[pair.List]), "detune", "detunes"))
		return
	}
	entries := pitch.ScaleOf(pair.Target).Entries
	for v, distance := range detune {
		if entry := now.Note + distance; entry < 0 || entry >= entries {
			add("selects entry %d for level %d, and the scale has %s", entry, v,
				report.Count(entries, "entry", "entries"))
			return
		}
	}
	if now.Coarse {
		return
	}
	if reason := p.coarse(i, pair, now, detune); reason != "" {
		add("sets its note with a coarse bit of 0, and %s", reason)
	}
}

// coarse returns why the coarse bit is 1 in this row, or an empty string if it
// can be 0.
func (p *pitches) coarse(i int, pair ymxr.PitchPair, now trace.Effect, detune []int) string {
	if now.Started {
		return fmt.Sprintf("it starts source %d", now.Source)
	}
	if now.Place {
		return "it resets the place"
	}
	was := p.was[i]
	before := p.file.Pitch.DetuneOf(pair, was.Detune)
	if before == nil || was.Note == now.Note && was.Detune == now.Detune {
		return ""
	}
	periods := p.periods[(pair.Target-ymxr.PitchTarget)/3]
	levels := ymxr.LevelsOf(p.file.Sources[pair.Source-1], pair.Target)
	one := true
	for _, v := range levels {
		one = one && v == levels[0]
		if v >= pair.Levels {
			continue
		}
		from := was.Note + before[v]
		if from >= 0 && from < len(periods) &&
			periods[from]>>8 != periods[now.Note+detune[v]]>>8 {
			return fmt.Sprintf("the coarse half of level %d changes", v)
		}
	}
	if one {
		return fmt.Sprintf("source %d has one level", pair.Source)
	}
	return ""
}

// again plays one pass of the loop, and returns the lines that are not in the
// list yet. The effects then begin as the last row leaves them.
func (p *pitches) again(lines []string) []string {
	known := map[string]bool{}
	for _, one := range lines {
		known[one] = true
	}
	var out []string
	for r := p.file.Table.Repeat(); r < p.file.Table.Rows(); r++ {
		p.step()
		for i := range 4 {
			for _, one := range p.effect(i) {
				if !known[one] {
					known[one] = true
					out = append(out, one)
				}
			}
		}
	}
	return out
}
