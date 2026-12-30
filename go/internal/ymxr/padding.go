package ymxr

import (
	"fmt"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxs/go/ymxs"
)

// Short is the length from which a loop gets empty rows. A shorter loop is
// repeated instead, since one more frame would make each pass of it more than
// a sixty-fourth longer, which slows the tune down (experiments.md). Repeated
// rows keep the tempo, and cost only one match in each packed column.
const Short = 64

// Unset is an empty row. It does not set a register or stop a timer, and it
// keeps the sync length of each voice, so that the ticks in its frame are as
// long as before (SPEC.md 1.12.2, 6.3; YMXS, SPEC.md 1.6).
var Unset = ymxs.Row{}

// PadToUnit returns the tune with rows added, so that its table can be packed
// at unit (SPEC.md 6, rule 6), with a note in the report for each addition.
// It also returns, for each row, the row of the original tune, or -1 for an
// empty one.
//
// DTX packs a column in units of k bytes, so the number of rows and the
// repeat row must both be multiples of k (DTX R5.6, R5.11). If they are not,
// the table can only be packed at unit 1, which costs more in the player: a
// refill then has about twice as many units as at unit 2, and up to twice as
// many operations to read (experiments.md).
//
// Empty rows are therefore added in two places. The first is before the
// repeat row, until that is a multiple of the unit. The second is the end of
// the tune. If the loop is shorter than Short rows, it is repeated there
// instead, until the number of rows is a multiple.
//
// An empty row does not set a register or stop a timer, so the tune lasts one
// frame longer there and its effects continue. A repeated loop sounds the
// same as before. Each place gets at most k - 1 empty rows, and a tune that
// already fits is not changed.
func PadToUnit(tune ymxs.Tune, unit int, said *report.Report) (ymxs.Tune, []int) {
	return PadNumbered(tune, unit, said, "")
}

// PadNumbered is PadToUnit for a tune of a call with several. Each note
// begins with number, the number of the tune (tools.md 7.1).
func PadNumbered(tune ymxs.Tune, unit int, said *report.Report,
	number string) (ymxs.Tune, []int) {
	rows := append([]ymxs.Row(nil), tune.Table.Rows...)
	frames := make([]int, len(rows))
	for i := range frames {
		frames[i] = i
	}
	at, repeats := tune.Table.Repeat()
	if unit > 1 && repeats && at%unit != 0 {
		added := unit - at%unit
		rows = append(rows[:at], append(unsetRows(added), rows[at:]...)...)
		frames = append(frames[:at], append(unsetFrames(added), frames[at:]...)...)
		said.Note(number + noted(added, at, true, unit))
		at += added
	}
	if unit > 1 && len(rows)%unit != 0 {
		loop := 0
		if repeats {
			loop = len(rows) - at
		}
		if loop > 0 && loop < Short {
			once := append([]ymxs.Row(nil), rows[at:]...)
			onceFrames := append([]int(nil), frames[at:]...)
			times := 1
			for len(rows)%unit != 0 {
				rows = append(rows, once...)
				frames = append(frames, onceFrames...)
				times++
			}
			said.Note(number + written(loop, times, unit))
		} else {
			added := unit - len(rows)%unit
			said.Note(number + noted(added, len(rows), false, unit))
			rows = append(rows, unsetRows(added)...)
			frames = append(frames, unsetFrames(added)...)
		}
	}
	if len(rows) == len(tune.Table.Rows) {
		return tune, frames
	}
	var table ymxs.Table[ymxs.Row]
	if repeats {
		table = ymxs.Repeating(rows, at)
	} else {
		table = ymxs.Once(rows)
	}
	padded := tune
	padded.Table = table
	return padded, frames
}

func unsetRows(n int) []ymxs.Row {
	out := make([]ymxs.Row, n)
	for i := range out {
		out[i] = Unset
	}
	return out
}

func unsetFrames(n int) []int {
	out := make([]int, n)
	for i := range out {
		out[i] = -1
	}
	return out
}

// noted returns the note for empty rows. The Java tree has the same text.
func noted(added, at int, beforeRepeat bool, unit int) string {
	before := ""
	if beforeRepeat {
		before = ", before the repeat row"
	}
	return fmt.Sprintf("padded: %s at row %d%s, so the table packs at unit %d",
		report.Count(added, "unset row", "unset rows"), at, before, unit)
}

// written returns the note for a repeated loop. The Java tree has the same
// text.
func written(loop, times, unit int) string {
	how := "twice"
	if times != 2 {
		how = fmt.Sprintf("%d times", times)
	}
	return fmt.Sprintf("padded: the loop's %s written %s, so the table packs at unit %d",
		report.Count(loop, "row", "rows"), how, unit)
}
