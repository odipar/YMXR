package schema_test

import (
	"fmt"
	"slices"

	"github.com/odipar/ymxs/go/ymxs"
)

// This file makes a tune of version 12 of the structure, and converts it to
// version 13 in the way that YMXS reads a file of version 12 (json.md 2.4):
//
// - The sources are in the order of their first start, and equal sources
//   become one.
// - The transformations are in the order of their first use: by row, then by
//   timer from A to D, then by part from 0. Equal ones become one.
// - A start sets its target, its rate, its cut and the mapping of every
//   register of its target.
// - A remap sets part i for register i of each target that a start on its
//   timer uses.
// - A retune and a recut become changes.
// - A row sets the sync length of a voice if it differs from the row before,
//   or in the repeat row also if it differs from the last row.
//
// Tests that were written for version 12 make their tunes with this file, so
// they check what YMXR writes for a file of that version. The types and the
// functions are those of YMXS 0.12.0, with the targets of version 13.

// Tune is a tune of version 12. Its rows have the sources and the
// transformations themselves instead of their numbers.
type Tune struct {
	Title    string
	Composer string
	Writer   string
	Rate     int
	Table    ymxs.Table[Row]
}

// Row is a row of version 12, with a sync length for each voice, which is 1
// for a voice that is not in it.
type Row struct {
	Registers map[ymxs.Register]int
	Effects   map[ymxs.Timer]Effect
	Syncs     [3]bool
	SyncSteps map[ymxs.Voice]int
}

// Effect is a Start, a Retune, a Stop, a Remap or a Recut.
type Effect interface {
	effect()
}

// Start starts a source on a target, with a timing, a mapping and a cut.
type Start struct {
	Connection Connection
	Timing     Timing
	Deferred   bool
	Mapping    Mapping
	Cut        ymxs.Cut
}

// Connection is a target with a source of the same width, or with copy from
// frame.
type Connection interface {
	connection()
}

// OneConnection, TwoConnection and ThreeConnection are a target of one, two
// or three registers with a source of that width.
type (
	OneConnection struct {
		Target ymxs.Target
		Source Single
	}
	TwoConnection struct {
		Target ymxs.Target
		Source Pair
	}
	ThreeConnection struct {
		Target ymxs.Target
		Source Triple
	}
)

// CopyFromFrame is copy from frame on a target.
type CopyFromFrame struct {
	Target ymxs.Target
}

// Timing is a prescaler, a count and the two resets.
type Timing struct {
	Prescaler  ymxs.Prescaler
	Count      int
	TimerReset bool
	PlaceReset bool
}

// Retune, Stop, Remap and Recut are the other effects of version 12.
type (
	Retune struct {
		Timing Timing
	}
	Stop  struct{}
	Remap struct {
		Mapping Mapping
	}
	Recut struct {
		Cut ymxs.Cut
	}
)

// Source is a Single, a Pair or a Triple.
type Source interface {
	source()
}

// Single, Pair and Triple are sources with one, two and three values in a
// row.
type (
	Single struct {
		Name  string
		Table ymxs.Table[int]
	}
	Pair struct {
		Name  string
		Table ymxs.Table[Two]
	}
	Triple struct {
		Name  string
		Table ymxs.Table[Three]
	}
	Two struct {
		First, Second int
	}
	Three struct {
		First, Second, Third int
	}
)

// Mapping has a part for each register of the target. Without parts it is the
// identity.
type Mapping struct {
	Parts []Part
}

// Part is an Identity or a Transformation.
type Part interface {
	part()
}

// Identity writes each value as it is.
type Identity struct{}

// Transformation is a table, with the value for key k in entry k.
type Transformation struct {
	Name    string
	Entries []int
}

func (Start) effect()  {}
func (Retune) effect() {}
func (Stop) effect()   {}
func (Remap) effect()  {}
func (Recut) effect()  {}

func (OneConnection) connection()   {}
func (TwoConnection) connection()   {}
func (ThreeConnection) connection() {}
func (CopyFromFrame) connection()   {}

func (Single) source() {}
func (Pair) source()   {}
func (Triple) source() {}

func (Identity) part()       {}
func (Transformation) part() {}

// RepeatingSource returns a source with one value in a row that repeats to
// this row.
func RepeatingSource(name string, values []int, repeat int) Single {
	return Single{Name: name, Table: ymxs.Repeating(values, repeat)}
}

// Mapped returns the mapping with these parts.
func Mapped(parts ...Part) Mapping {
	return Mapping{Parts: parts}
}

// Starting returns a start of the source on the target with the mapping and
// the cut, or an error if the source does not have the width of the target.
func Starting(target ymxs.Target, source Source, timing Timing, deferred bool,
	mapping Mapping, cut ymxs.Cut) (Start, error) {
	if columns(source) != ymxs.TargetColumns(target) {
		return Start{}, fmt.Errorf("a source on %s of another width",
			ymxs.TargetName(target))
	}
	var connection Connection
	switch s := source.(type) {
	case Single:
		connection = OneConnection{Target: target, Source: s}
	case Pair:
		connection = TwoConnection{Target: target, Source: s}
	case Triple:
		connection = ThreeConnection{Target: target, Source: s}
	}
	return Start{Connection: connection, Timing: timing, Deferred: deferred,
		Mapping: mapping, Cut: cut}, nil
}

// Whole returns the cut with all rows of the source.
func Whole(source Source) ymxs.Cut {
	return ymxs.Cut{First: 0, Last: len(rowsOf(source).Rows) - 1}
}

// Effects returns the effects of a row, in the order of the timers.
func Effects(row Row) []TimerEffect {
	var out []TimerEffect
	for _, timer := range ymxs.Timers {
		if effect, ok := row.Effects[timer]; ok {
			out = append(out, TimerEffect{Timer: timer, Effect: effect})
		}
	}
	return out
}

// TimerEffect is a timer with the effect that a row sets on it.
type TimerEffect struct {
	Timer  ymxs.Timer
	Effect Effect
}

// target returns the target of a connection.
func target(connection Connection) ymxs.Target {
	switch c := connection.(type) {
	case OneConnection:
		return c.Target
	case TwoConnection:
		return c.Target
	case ThreeConnection:
		return c.Target
	case CopyFromFrame:
		return c.Target
	}
	panic("no connection")
}

// sourceOf returns the source of a connection, or nil for copy from frame.
func sourceOf(connection Connection) Source {
	switch c := connection.(type) {
	case OneConnection:
		return c.Source
	case TwoConnection:
		return c.Source
	case ThreeConnection:
		return c.Source
	}
	return nil
}

// columns returns the number of values in a row of the source.
func columns(source Source) int {
	switch source.(type) {
	case Pair:
		return 2
	case Triple:
		return 3
	}
	return 1
}

// nameOf returns the name of a source.
func nameOf(source Source) string {
	switch s := source.(type) {
	case Single:
		return s.Name
	case Pair:
		return s.Name
	case Triple:
		return s.Name
	}
	panic("no source")
}

// rowsOf returns the rows of a source, each as a list of its values.
func rowsOf(source Source) ymxs.Table[[]int] {
	var rows [][]int
	var repeat int
	var repeats bool
	switch s := source.(type) {
	case Single:
		for _, one := range s.Table.Rows {
			rows = append(rows, []int{one})
		}
		repeat, repeats = s.Table.Repeat()
	case Pair:
		for _, one := range s.Table.Rows {
			rows = append(rows, []int{one.First, one.Second})
		}
		repeat, repeats = s.Table.Repeat()
	case Triple:
		for _, one := range s.Table.Rows {
			rows = append(rows, []int{one.First, one.Second, one.Third})
		}
		repeat, repeats = s.Table.Repeat()
	}
	if repeats {
		return ymxs.Repeating(rows, repeat)
	}
	return ymxs.Once(rows)
}

// Repeats reports whether a source repeats.
func Repeats(source Source) bool {
	_, repeats := rowsOf(source).Repeat()
	return repeats
}

// sourceEqual reports whether two sources are equal: they have the same name,
// the same rows and the same repeat row.
func sourceEqual(a, b Source) bool {
	return nameOf(a) == nameOf(b) && ymxs.SourceEqual(ymxs.Source{Table: rowsOf(a)},
		ymxs.Source{Table: rowsOf(b)})
}

// transformationEqual reports whether two transformations are equal.
func transformationEqual(a, b Transformation) bool {
	return a.Name == b.Name && slices.Equal(a.Entries, b.Entries)
}

// Sources returns the sources that the rows start, in the order of their
// first start, without duplicates.
func Sources(tune Tune) []Source {
	var out []Source
	for _, row := range tune.Table.Rows {
		for _, one := range Effects(row) {
			if start, ok := one.Effect.(Start); ok {
				source := sourceOf(start.Connection)
				if source != nil && indexOf(out, source, sourceEqual) < 0 {
					out = append(out, source)
				}
			}
		}
	}
	return out
}

// Transformations returns the transformations that the rows use, in the order
// of their first use, without duplicates.
func Transformations(tune Tune) []Transformation {
	var out []Transformation
	for _, row := range tune.Table.Rows {
		for _, one := range Effects(row) {
			for _, part := range mappingOf(one.Effect).Parts {
				if transformation, ok := part.(Transformation); ok &&
					indexOf(out, transformation, transformationEqual) < 0 {
					out = append(out, transformation)
				}
			}
		}
	}
	return out
}

// mappingOf returns the mapping of a start or a remap, and an empty one for
// another effect.
func mappingOf(effect Effect) Mapping {
	switch e := effect.(type) {
	case Start:
		return e.Mapping
	case Remap:
		return e.Mapping
	}
	return Mapping{}
}

// Number returns the number of part in list, where 0 is the identity.
func Number(list []Transformation, part Part) int {
	if transformation, ok := part.(Transformation); ok {
		return indexOf(list, transformation, transformationEqual) + 1
	}
	return ymxs.Identity
}

func indexOf[T any](list []T, one T, equal func(a, b T) bool) int {
	return slices.IndexFunc(list, func(other T) bool { return equal(other, one) })
}

// Multi returns these tunes as version 13, in a multi.
func Multi(tunes ...Tune) ymxs.Multi {
	var out ymxs.Multi
	for _, tune := range tunes {
		out.Tunes = append(out.Tunes, Read(tune))
	}
	return out
}

// Read returns the tune as version 13.
func Read(tune Tune) ymxs.Tune {
	sources := Sources(tune)
	used := Transformations(tune)
	targets := map[ymxs.Timer][]ymxs.Target{}
	for _, row := range tune.Table.Rows {
		for _, one := range Effects(row) {
			if start, ok := one.Effect.(Start); ok {
				on := target(start.Connection)
				if !slices.Contains(targets[one.Timer], on) {
					targets[one.Timer] = append(targets[one.Timer], on)
				}
			}
		}
	}
	all := tune.Table.Rows
	rows := make([]ymxs.Row, len(all))
	for at, row := range all {
		operations := map[ymxs.Timer]ymxs.Operation{}
		for _, one := range Effects(row) {
			switch e := one.Effect.(type) {
			case Start:
				mapping := map[ymxs.Register]int{}
				put(mapping, target(e.Connection), e.Mapping, used)
				number := ymxs.Frame
				if source := sourceOf(e.Connection); source != nil {
					number = indexOf(sources, source, sourceEqual) + 1
				}
				operations[one.Timer] = ymxs.Starting(number, target(e.Connection),
					e.Timing.Prescaler, e.Timing.Count, e.Timing.TimerReset,
					e.Timing.PlaceReset, e.Deferred, mapping, e.Cut)
			case Remap:
				mapping := map[ymxs.Register]int{}
				for _, on := range targets[one.Timer] {
					put(mapping, on, e.Mapping, used)
				}
				// a remap on a timer that never starts a source does not set
				// a part, so the row leaves that timer out
				if len(mapping) != 0 {
					operations[one.Timer] = ymxs.Remap(mapping)
				}
			case Retune:
				operations[one.Timer] = ymxs.Retune(e.Timing.Prescaler, e.Timing.Count,
					e.Timing.TimerReset, e.Timing.PlaceReset)
			case Recut:
				operations[one.Timer] = ymxs.Recut(e.Cut)
			case Stop:
				operations[one.Timer] = ymxs.Stop{}
			}
		}
		rows[at] = ymxs.Row{Registers: row.Registers, Operations: operations,
			Syncs: row.Syncs, SyncSteps: lengthsOf(all, at, tune.Table)}
	}
	var listed []ymxs.Source
	for _, source := range sources {
		listed = append(listed, ymxs.Source{Name: nameOf(source), Table: rowsOf(source)})
	}
	var transformations []ymxs.Transformation
	for _, one := range used {
		transformations = append(transformations,
			ymxs.Transformation{Name: one.Name, Entries: one.Entries})
	}
	table := ymxs.Once(rows)
	if repeat, repeats := tune.Table.Repeat(); repeats {
		table = ymxs.Repeating(rows, repeat)
	}
	return ymxs.Tune{Metadata: ymxs.Metadata{Title: tune.Title, Composer: tune.Composer,
		Writer: tune.Writer}, Rate: tune.Rate, Sources: listed,
		Transformations: transformations, Table: table}
}

// put sets part i of mapping for register i of target, with its number in
// used. If the mapping does not have any parts, it sets the identity for
// every register.
func put(out map[ymxs.Register]int, target ymxs.Target, mapping Mapping,
	used []Transformation) {
	for at, register := range ymxs.TargetRegisters(target) {
		out[register] = ymxs.Identity
		if len(mapping.Parts) != 0 {
			out[register] = Number(used, mapping.Parts[at])
		}
	}
}

// lengthsOf returns the sync lengths that row at must set: for each voice
// whose length differs from the row before it, where the length before row 0
// is 1, and in the repeat row also if it differs from the last row.
func lengthsOf(rows []Row, at int, table ymxs.Table[Row]) map[ymxs.Voice]int {
	out := map[ymxs.Voice]int{}
	repeat, repeats := table.Repeat()
	for _, voice := range ymxs.Voices {
		length := lengthOf(rows[at], voice)
		before := ymxs.FirstSteps
		if at > 0 {
			before = lengthOf(rows[at-1], voice)
		}
		loops := repeats && repeat == at && length != lengthOf(rows[len(rows)-1], voice)
		if length != before || loops {
			out[voice] = length
		}
	}
	return out
}

func lengthOf(row Row, voice ymxs.Voice) int {
	if length, ok := row.SyncSteps[voice]; ok {
		return length
	}
	return ymxs.FirstSteps
}
