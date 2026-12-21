package ymxr

// The sources a tune names (SPEC.md 2.2, 3.1), numbered from 1. What the
// shape of a source sounds is YMXS's (YMXS, SPEC.md 3.2). The last row of a
// source has bit 7 set, the marker a tick ends on, which is this format's
// and not the structure's (SPEC.md 3.2).

// Most is the most sources a tune names: the source column's seven bits.
const Most = 127

// Mark is bit 7 of a source's last row.
const Mark = 0x80

// The kinds a slot sounds, as the schema's effects read them (SPEC.md
// 1.8): a SID voice is a square wave on a volume register, a digidrum a
// recording through one, a sinus SID a shape the reference player runs an
// empty handler for, and a sync buzzer the envelope restarted at the
// timer's rate.
const (
	SID    = 1
	Drum   = 2
	Sinus  = 3
	Buzzer = 4
)

// Source is one source: a column a value of the row (SPEC.md 2.2.1), each
// column the R values of that column in row order, and the row it repeats
// to, R where it plays once. The marker is in bit 7 of the last row of
// the column the target names (SPEC.md 3.2.1), other than on a source
// whose column fills its byte, where every row is a whole byte and the end
// is in the count a player keeps.
type Source struct {
	Kind    int
	Data    int
	Columns [][]byte
	Repeat  int
	Counted bool
}

// SourceOf is a source of one column, the shape a YM dump converts to.
func SourceOf(kind, data int, rows []byte, repeat int) Source {
	return Source{Kind: kind, Data: data, Columns: [][]byte{rows}, Repeat: repeat}
}

// Rows is the rows of every column.
func (s Source) Rows() int {
	return len(s.Columns[0])
}

// Width is the values a row: C, the source's columns (SPEC.md 3.1.3).
func (s Source) Width() int {
	return len(s.Columns)
}

// Sources is the sources a tune names, in the order its rows first start
// them.
type Sources struct {
	list []Source
}

// Passed is the sources of a tune, numbered 1 upward in that order.
func Passed(passed []Source) *Sources {
	return &Sources{list: append([]Source{}, passed...)}
}

// At is source number, 1 upward.
func (s *Sources) At(number int) Source {
	return s.list[number-1]
}

// Count is how many sources the tune names.
func (s *Sources) Count() int {
	return len(s.list)
}

// All is every source, in order.
func (s *Sources) All() []Source {
	return append([]Source{}, s.list...)
}

// MaxSubtunes is the subtunes an SNDH file numbers: the '##' tag's two
// digits.
const MaxSubtunes = 99
