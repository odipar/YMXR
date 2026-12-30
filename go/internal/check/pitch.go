package check

import (
	"fmt"
	"slices"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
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
	// has the last start on the effect. A deferred start is here as if it was
	// performed at its row.
	runs  [4]*ymxr.PitchPair
	wrong [4]bool
	last  [4]begun

	// repeats is true if the source that was last started repeats and was not
	// stopped, so that a deferred start waits for its switch (SPEC.md 4.8).
	repeats [4]bool

	// parts is true in version 18, in which a pitch source plays under a cut, and
	// a start from or to one can be deferred. pass is 0 in the first pass and 1 in
	// the loop. For each effect, waits has the starts that can still wait, begun
	// the start in each row, and start the row of the last one. flagged has the
	// lines about the flags of a pair, of which each comes once.
	parts   bool
	pass    int
	waits   [4]ymxr.Waits
	begun   [4]map[int]begun
	start   [4]int
	flagged map[string]bool
}

// begun is a start of the table: its source, the pair, or nil for a source
// without one, and whether its target is a pitch target. The source is 0 before
// the first start.
type begun struct {
	source int
	pair   *ymxr.PitchPair
	pitch  bool
}

func pitchesOf(file ymxr.File) *pitches {
	p := &pitches{file: file, columns: ymxr.TableColumns(file.Table),
		model: trace.Of(file.Table, file.Effects), restores: map[ymxr.ClaimEntry]bool{},
		parts: file.Version >= ymxr.VersionPitchCut, flagged: map[string]bool{}}
	for i := range p.begun {
		p.begun[i] = map[int]begun{}
	}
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
	if p.parts {
		p.waitsOf()
	}
	return p
}

// waitsOf finds the deferred starts of each effect that can still wait in a row.
func (p *pitches) waitsOf() {
	rows, repeat := p.file.Table.Rows(), p.file.Table.Repeat()
	model := trace.Of(p.file.Table, p.file.Effects)
	var after [2][][4]trace.Effect
	for pass, from := range []int{0, repeat} {
		after[pass] = make([][4]trace.Effect, rows)
		for r := from; r < rows; r++ {
			model.Step()
			after[pass][r] = model.Effect
		}
	}
	for i := range p.waits {
		p.waits[i] = ymxr.WaitsOf(rows, repeat, p.file.FrameRate, func(pass, r int) ymxr.TimerRow {
			return p.timerRow(i, r, after[pass][r][i])
		})
	}
}

// timerRow returns what row r does to the timer of effect i, whose state after
// the row is now. A reset of the timer writes the kept count (SPEC.md 1.9.1).
func (p *pitches) timerRow(i, r int, now trace.Effect) ymxr.TimerRow {
	t := ymxr.Effect + 4*i
	out := ymxr.TimerRow{Select: -1, Count: -1, Rows: -1, Timer: now.Timer, Place: now.Place,
		Restores: p.restores[ymxr.ClaimEntry{Row: r, Effect: i, Restore: true}]}
	control, count := p.columns[t+2][r], p.columns[t+3][r]
	if control&0x80 != 0 {
		out.Select = now.Select
	}
	if now.Timer || count != 0 || control&0x80 != 0 && control&ymxr.CountValue != 0 {
		out.Count = now.Count
	}
	if now.Started || p.setsCut(i, r) {
		under := p.under(now.Source, now.Cut)
		out.Rows = under.Last - under.First + 1
	}
	out.Starts, out.Deferred = now.Started, now.Deferred
	out.Repeats = now.Started && p.repeating(now.Source)
	out.Stops = p.columns[t+1][r] == 0x80
	return out
}

// setsCut reports whether row r sets the cut column of effect i, and does not
// stop the effect.
func (p *pitches) setsCut(i, r int) bool {
	c := p.file.CutColumn(i)
	return c >= 0 && p.columns[c][r]&0x80 != 0 && p.columns[ymxr.Effect+4*i+1][r] != 0x80
}

// under returns the rows that a source plays under a cut. A cut that the file
// does not have, or that is not inside the source, has its line and is the whole
// source here.
func (p *pitches) under(source, cut int) ymxr.Cut {
	rows := 1 // of copy from frame, and of a source that the file does not have
	if source > 0 && source <= len(p.file.Sources) {
		rows = p.file.Sources[source-1].Rows()
	}
	if cut > 0 && cut <= len(p.file.Cuts) && p.file.Cuts[cut-1].Last < rows {
		return p.file.Cuts[cut-1]
	}
	return ymxr.Cut{First: 0, Last: rows - 1}
}

// repeating reports whether a source repeats, as copy from frame does.
func (p *pitches) repeating(source int) bool {
	return source > len(p.file.Sources) ||
		p.file.Sources[source-1].Repeat() < p.file.Sources[source-1].Rows()
}

// block checks the pairs of the pitch block: the rows of each source, the flags,
// and for a tone the order of its levels.
func (p *pitches) block() []string {
	var lines []string
	source := 0
	for k, pair := range p.file.Pitch.Pairs {
		// the pairs of a source are next to each other, and have one N
		if pair.Source != source {
			source = pair.Source
			lines = append(lines, p.source(pair)...)
		}
		if pair.Waits && !pair.Cuts {
			lines = append(lines, fmt.Sprintf("pair %d has bit 14 set, and its bit 15 is 0", k+1))
		}
		if pair.Again && !pair.Waits {
			lines = append(lines, fmt.Sprintf("pair %d has bit 13 set, and its bit 14 is 0", k+1))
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
	waits := now.Started && now.Deferred && p.repeats[i] && p.parts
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
	} else if noted && !p.wrong[i] && len(p.meanwhile(i, now)) == 0 {
		add("sets its note, and it does not run a pitch source")
	}
	if p.parts {
		p.part(i, now, under, noted, add)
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

// part checks what version 18 adds: a cut of a pitch source, and a deferred
// start from or to one. under is the pair of the pitch source that runs before
// the row, or nil, and noted is true if the row sets the note.
func (p *pitches) part(i int, now trace.Effect, under *ymxr.PitchPair, noted bool,
	add func(string, ...any)) {
	pair, cuts := p.runs[i], p.setsCut(i, p.row)
	if now.Started {
		p.flags(i, now, append(p.earlier(i), under), add)
		p.start[i] = p.row
		return
	}
	if len(p.meanwhile(i, now)) > 0 {
		for n, sets := range []bool{noted, cuts} {
			if sets {
				add("sets its %s while the start of row %d can still wait, and that start is from"+
					" or to a pitch source", []string{"note", "cut"}[n], p.start[i])
			}
		}
	} else if cuts && !noted && pair != nil && p.recuts(i, *pair, now) {
		add("changes the cut of source %d, and its note is unset", pair.Source)
	}
	if cuts {
		p.flags(i, now, nil, add)
	}
}

// earlier returns the pair of each source on effect i that can still run before
// this row although a later start waits. It is nil for a source without one.
func (p *pitches) earlier(i int) []*ymxr.PitchPair {
	var out []*ymxr.PitchPair
	for _, one := range p.startsOf(p.waits[i].Before, i) {
		out = append(out, one.pair)
	}
	return out
}

// startsOf returns the starts of effect i in a list of the waits for this row.
func (p *pitches) startsOf(list [2][][]int, i int) []begun {
	var out []begun
	if rows := list[p.pass]; rows != nil {
		for _, row := range rows[p.row] {
			out = append(out, p.begun[i][row])
		}
	}
	return out
}

// meanwhile returns the pairs of the pitch sources before and after a start that
// can still wait in this row. There are none if the row starts a source or stops
// the timer.
func (p *pitches) meanwhile(i int, now trace.Effect) []*ymxr.PitchPair {
	earlier := p.earlier(i)
	if now.Started || now.Source == 0 || len(earlier) == 0 {
		return nil
	}
	return slices.DeleteFunc(append(earlier, p.runs[i]),
		func(one *ymxr.PitchPair) bool { return one == nil })
}

// flags checks bits 15 to 13 of the pairs for a row that starts a source or
// changes the cut. before has the pairs of the sources that can run before the
// row, or nil. Each line comes once for a pair.
func (p *pitches) flags(i int, now trace.Effect, before []*ymxr.PitchPair,
	add func(string, ...any)) {
	once := func(pair *ymxr.PitchPair, right bool, format string) {
		line := fmt.Sprintf(format, pair.Source)
		if key := fmt.Sprint(i, line); !right && !p.flagged[key] {
			p.flagged[key] = true
			add("%s", line)
		}
	}
	pair := p.runs[i]
	if pair != nil && p.under(pair.Source, now.Cut) != p.under(pair.Source, 0) {
		once(pair, pair.Cuts, "runs source %d under a cut, and bit 15 of its pair is 0")
	}
	if !now.Started || !now.Deferred {
		return
	}
	for _, one := range append(before, pair) {
		if one != nil {
			once(one, one.Cuts, "defers a start from or to source %d, and bit 15 of its pair is 0")
		}
	}
	for _, one := range before {
		if one != nil {
			once(one, one.Waits, "defers a start while source %d runs, and bit 14 of its pair is 0")
			once(one, one.Again || one != pair,
				"defers another start of source %d, which runs, and bit 13 of its pair is 0")
		}
	}
}

// recuts reports whether the row changes the rows that a pitch source plays.
func (p *pitches) recuts(i int, pair ymxr.PitchPair, now trace.Effect) bool {
	return p.parts && p.under(pair.Source, now.Cut) != p.under(pair.Source, p.was[i].Cut)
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
	if now.Deferred && (pitch || p.runs[i] != nil) && !p.parts {
		add("defers the start of source %d, and a start from or to a pitch source is"+
			" immediate", now.Source)
	}
	if !now.Place && !waits {
		p.place(i, now, pitch, add)
	}
	p.runs[i], p.last[i] = pair, begun{source: now.Source, pair: pair, pitch: pitch}
	p.begun[i][p.row] = p.last[i]
	p.repeats[i] = p.repeating(now.Source)
}

// place checks a start without a reset of the place that is performed at its
// row. The source that ran last must be on a pitch target too, or neither of the
// two. It is not known which one that is if a stop, a restore or this start ends
// the wait of a deferred start. A deferred start instead waits for the sources
// that can still run, and is performed at once after the last one alone.
func (p *pitches) place(i int, now trace.Effect, pitch bool, add func(string, ...any)) {
	starts, others := "starts", p.startsOf(p.waits[i].Places, i)
	if now.Deferred && len(p.earlier(i)) > 0 {
		others = nil
	}
	if len(others) > 0 {
		starts = "can start"
	}
	for _, one := range append(others, p.last[i]) {
		if one.source > 0 && one.pitch != pitch {
			add("%s source %d at the place of source %d, and only one of the two is a pitch"+
				" source", starts, now.Source, one.source)
			return
		}
	}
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
	if p.recuts(i, pair, now) {
		return "it changes the cut"
	}
	was := p.was[i]
	before := p.file.Pitch.DetuneOf(pair, was.Detune)
	if before == nil || was.Note == now.Note && was.Detune == now.Detune {
		return ""
	}
	periods := p.periods[(pair.Target-ymxr.PitchTarget)/3]
	levels := ymxr.LevelsOf(p.file.Sources[pair.Source-1], pair.Target)
	cut := p.under(pair.Source, 0)
	if p.parts {
		cut = p.under(pair.Source, now.Cut)
	}
	one := true
	for r, v := range levels {
		one = one && (r < cut.First || r > cut.Last || v == levels[cut.First])
		if v >= pair.Levels {
			continue
		}
		from := was.Note + before[v]
		if from >= 0 && from < len(periods) &&
			periods[from]>>8 != periods[now.Note+detune[v]]>>8 {
			return fmt.Sprintf("the coarse half of level %d changes", v)
		}
	}
	if one && cut != p.under(pair.Source, 0) {
		return fmt.Sprintf("source %d has one level under cut %d", pair.Source, now.Cut)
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
	p.pass = 1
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
