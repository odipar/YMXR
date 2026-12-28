package ymxr

// The sources of a tune, with numbers from 1 (SPEC.md 2.2, 3.1). What a
// source sounds like is part of YMXS (YMXS, SPEC.md 3.2). The marker, bit 7
// of the last row, with which a tick finds the end of the source, is only
// part of this format (SPEC.md 3.2).

// Most is the highest number of sources in a tune, since the source column
// has seven bits for it.
const Most = 127

// Mark is the marker, bit 7 of the last row of a source.
const Mark = 0x80

// The kinds of effect in a YM dump (SPEC.md 1.8): a SID voice, which is a
// square wave on a volume register; a digidrum, which is a recording on one;
// a sinus SID, for which the reference player has an empty handler; and a
// sync buzzer, which restarts the envelope at the rate of the timer.
const (
	SID    = 1
	Drum   = 2
	Sinus  = 3
	Buzzer = 4
)

// Source is a source, with its values in columns (SPEC.md 2.2.1). Repeat is
// the row to which it repeats, or the number of rows if it plays once. The
// marker is bit 7 of the last row, in the column that the target selects
// (SPEC.md 3.2.1). A counted source does not have one, because its values use
// all eight bits. There the player counts the rows.
type Source struct {
	Kind    int
	Data    int
	Columns [][]byte
	Repeat  int
	Counted bool

	// Array has the members if this is an array of sources, and is nil
	// otherwise. Columns then has those of the first member.
	Array *Array
}

// SourceOf returns a source with one column, as made from a YM dump.
func SourceOf(kind, data int, rows []byte, repeat int) Source {
	return Source{Kind: kind, Data: data, Columns: [][]byte{rows}, Repeat: repeat}
}

// Rows returns the number of rows.
func (s Source) Rows() int {
	return len(s.Columns[0])
}

// Width returns the number of columns, which is the number of values in a row
// (SPEC.md 3.1.3).
func (s Source) Width() int {
	return len(s.Columns)
}

// Sources has the sources of a tune, in the order in which the rows first
// start them.
type Sources struct {
	list []Source
}

// Passed returns the sources of a tune, with numbers from 1 in this order.
func Passed(passed []Source) *Sources {
	return &Sources{list: append([]Source{}, passed...)}
}

// At returns the source with this number, from 1.
func (s *Sources) At(number int) Source {
	return s.list[number-1]
}

// Count returns the number of sources.
func (s *Sources) Count() int {
	return len(s.list)
}

// All returns every source, in order.
func (s *Sources) All() []Source {
	return append([]Source{}, s.list...)
}

// MaxSubtunes is the highest number of subtunes in an SNDH file, since the
// '##' tag has two digits.
const MaxSubtunes = 99
