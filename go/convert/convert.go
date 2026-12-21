// Package convert reads a YM dump into a tune file: the one call
// ym-to-ymxr makes, and what the check replays against the dump.
//
// Every conversion passes through the structure (doc/ymxs.md): the
// register streams become a YMXS tune, and the schema maps that onto the
// columns.
package convert

import (
	"fmt"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/ym"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ymxr"
)

// Unit is the unit a table packs at by default.
const Unit = 2

// Converted is a conversion: the tune file written, its sources, and what
// the tool prints of it.
type Converted struct {
	Written ymxr.Written
	Sources *ymxr.Sources
	Said    string
	Effects int
	// Frames is the frame of the dump each row of the table answers to,
	// once the table is padded to its unit (SPEC.md 6, rule 6): -1 for a
	// row that sets no column, and the rows of a loop written again
	// answer to its frames again.
	Frames []int
}

// Of is the dump converted with the tool's flags, -kK, -periodQ, -mN, -rRR
// or -r, -copies[S], -dtx3, -dtx4, -dtx5 or -dtx6, -capT, as the tool
// does it. The import and the repeat rules are those of ym-to-ymxs (YMXS,
// doc/tools.md 9.2).
func Of(dump []byte, args []string, said *report.Report) (Converted, error) {
	song, err := ym.Read(dump)
	if err != nil {
		return Converted{}, err
	}
	unit := Unit
	multiple := 1
	ring := ymxr.Choose
	copies := false
	seconds := 0.0
	// the variant of the table: DTX3, the default, DTX4 or DTX5 under a cap
	// of T tokens a refill, 0 for no cap, or DTX6
	variant, err := ymxr.VariantOf(args)
	if err != nil {
		return Converted{}, err
	}
	for _, flag := range args {
		var err error
		switch {
		case strings.HasPrefix(flag, "-dtx") || strings.HasPrefix(flag, "-cap"):
		case strings.HasPrefix(flag, "-k"):
			unit, err = strconv.Atoi(flag[2:])
		case strings.HasPrefix(flag, "-m"):
			ring, err = strconv.Atoi(flag[2:])
		case strings.HasPrefix(flag, ymxr.PeriodFlag):
			multiple, err = strconv.Atoi(flag[len(ymxr.PeriodFlag):])
			if err == nil && !ymxr.IsMultiple(multiple) {
				return Converted{}, fmt.Errorf("the period multiple is 1, 2 or 4, not %d",
					multiple)
			}
		case strings.HasPrefix(flag, "-copies"):
			// the packer's, spelled as DTX's dtx-write spells it: a live
			// column is packed with copies from its literal stream and
			// without, the smaller kept, and -copiesS searches S seconds
			// for a better parse with them
			copies = true
			if len(flag) > 7 {
				seconds, err = strconv.ParseFloat(flag[7:], 64)
			}
		case flag == "-silent" || countsRows(flag):
		default:
			return Converted{}, fmt.Errorf("not a flag of the tool: %s", flag)
		}
		if err != nil {
			return Converted{}, fmt.Errorf("not a number: %s", flag)
		}
	}
	option, err := RepeatOf(args)
	if err != nil {
		return Converted{}, err
	}
	repeat, repeats := option.Row, option.Repeats
	if !option.Given {
		repeat, repeats = ym.Row(song), true
	}
	// the tune ym-to-ymxs writes, which has the name of that tool
	reading, err := ym.AtRow(song, "ym-to-ymxs", repeat, repeats)
	if err != nil {
		return Converted{}, WrongCall{err.Error()}
	}
	said.Sinus = reading.Said.Unsupported
	said.MissingDrums = reading.Said.Missing
	said.Preempted = reading.Said.Preempted
	said.CutAtRepeat = reading.Said.CutAtRepeat
	read(said, song)
	if !option.Given && int64(repeat) != song.LoopFrame {
		said.Note(fmt.Sprintf("the dump's loop frame %d is past its last frame: the tune"+
			" repeats to row 0", song.LoopFrame))
	}
	flagsRead(said, args, unit, multiple, ring, repeated(song, option), copies, seconds, variant)
	padded, frames := ymxr.PadToUnit(reading.Tune, unit, said)
	made, err := schema.Padded(padded, frames)
	if err != nil {
		return Converted{}, err
	}
	sources := made.Sources
	found(said, sources, made.Columns.Effects)
	packers := ymxr.PackersOf(variant, copies, seconds)
	written, err := ymxr.WritePeriod(made.Columns, sources, song.PlayerHz, unit,
		multiple, ring, packers, said, song.Name)
	if err != nil {
		return Converted{}, err
	}
	at := "no row"
	if repeats {
		at = fmt.Sprintf("row %d", written.Repeat)
	}
	return Converted{Written: written, Sources: sources,
		Effects: made.Columns.Effects,
		Said: fmt.Sprintf("%s at %d Hz, %s, effects %b, repeats at %s: %s",
			report.Count(song.Frames, "frame", "frames"), song.PlayerHz,
			report.Count(sources.Count(), "source", "sources"), made.Columns.Effects, at,
			report.Count(len(written.File), "byte", "bytes")), Frames: frames}, nil
}

// WrongCall is a call with a wrong repeat option, an exit of 2 (YMXS,
// doc/tools.md 9.2).
type WrongCall struct {
	Said string
}

func (w WrongCall) Error() string {
	return w.Said
}

// Repeat is the repeat option of a call: -rRR, whose row is Row, -r, which
// plays once, or neither.
type Repeat struct {
	Given   bool
	Repeats bool
	Row     int
}

// RepeatOf is the repeat option among the flags. A call has one at most.
func RepeatOf(args []string) (Repeat, error) {
	var out Repeat
	chosen := ""
	for _, flag := range args {
		if !countsRows(flag) {
			continue
		}
		if flag != "-r" {
			row, err := strconv.ParseInt(flag[2:], 10, 32)
			if err != nil || row < 0 {
				return Repeat{}, WrongCall{flag + " is not a row number"}
			}
			out.Repeats, out.Row = true, int(row)
		}
		if chosen != "" {
			return Repeat{}, WrongCall{chosen + " and " + flag +
				" are two repeat options, and one is the most"}
		}
		chosen, out.Given = flag, true
	}
	return out, nil
}

// countsRows is whether flag is -r or -rRR: a flag that begins with -r,
// other than -restoreG and -raster.
func countsRows(flag string) bool {
	return strings.HasPrefix(flag, "-r") && !strings.HasPrefix(flag, "-restore") &&
		flag != "-raster"
}

// repeated is the repeat row of a report: the row, and the option or the
// frame of the dump it is from.
func repeated(song ym.Song, option Repeat) string {
	switch {
	case option.Repeats:
		return fmt.Sprintf("%d, asked for", option.Row)
	case option.Given:
		return "none, the tune plays once"
	case int64(ym.Row(song)) == song.LoopFrame:
		return fmt.Sprintf("%d, the dump's loop frame", song.LoopFrame)
	}
	return fmt.Sprintf("%d, the first row", ym.Row(song))
}

// vectors is attribute bit 0 of a dump: the frames are a vector a register,
// and a record a frame where the bit is clear.
const vectors = 1

// read says what the dump was.
func read(said *report.Report, song ym.Song) {
	if !said.Says() {
		return
	}
	title := "(untitled)"
	if strings.TrimSpace(song.Name) != "" {
		title = strings.TrimSpace(song.Name)
	}
	by := ""
	if strings.TrimSpace(song.Author) != "" {
		by = " by " + strings.TrimSpace(song.Author)
	}
	said.Say(song.Format + ": " + title + by)
	rate := song.PlayerHz
	if rate < 1 {
		rate = 1
	}
	seconds := song.Frames / rate
	how := ", a record a frame"
	if song.Attribute&vectors != 0 {
		how = ", interleaved"
	}
	said.Row("frames", fmt.Sprintf("%d at %d Hz (%d:%02d)%s", song.Frames, song.PlayerHz,
		seconds/60, seconds%60, how))
	said.Row("the loop frame", fmt.Sprintf("%d of the dump's header", song.LoopFrame))
	if len(song.Drums) > 0 {
		bytes := 0
		for _, drum := range song.Drums {
			bytes += len(drum)
		}
		said.Row("digidrums", fmt.Sprintf("%d of %s in all", len(song.Drums),
			report.Count(bytes, "byte", "bytes")))
	}
}

// flagsRead says which flags the tool read and what each came to.
func flagsRead(said *report.Report, args []string, unit, multiple, ring int, repeat string,
	copies bool, seconds float64, variant ymxr.Variant) {
	if !said.Says() {
		return
	}
	read := "none, so the defaults below"
	if len(args) > 0 {
		read = strings.Join(args, " ")
	}
	said.Say("the flags: " + read)
	asked := ", asked for"
	if unit == Unit {
		asked = ", the default"
	}
	said.Row("-k, the unit", fmt.Sprintf("%d%s", unit, asked))
	asked = ", the default"
	for _, flag := range args {
		if strings.HasPrefix(flag, ymxr.PeriodFlag) {
			asked = ", asked for"
		}
	}
	said.Row("-period, the multiple", fmt.Sprintf("%d%s", multiple, asked))
	switch {
	case ring != ymxr.Choose:
		said.Row("-m, the ring", report.Count(ring, "byte", "bytes")+", asked for")
	case variant.DTX == dtx.DTX6:
		said.Row("-m, the ring", "256 bytes, the ring of DTX6")
	default:
		said.Row("-m, the ring", "the one the writer chooses, the default")
	}
	said.Row("-r, the repeat row", repeat)
	if variant.MAAT() {
		packs := ""
		if variant.Cap > 0 {
			packs = fmt.Sprintf(", under a cap of %d tokens a refill", variant.Cap)
		} else if variant.Capped() {
			packs = ", without a cap"
		}
		if variant.Nested() {
			packs += fmt.Sprintf(", at most %d calls open at once", dtx.DepthDtx5)
		}
		said.Row(fmt.Sprintf("-dtx%d, the variant", variant.DTX),
			fmt.Sprintf("DTX%d, asked for%s", variant.DTX, packs))
		capIgnored(said, args, variant)
		ignored := "no"
		if copies {
			ignored = "ignored"
		}
		said.Row("-copies", fmt.Sprintf("%s: DTX%d packs a live column with MAAT", ignored,
			variant.DTX))
		return
	}
	capIgnored(said, args, variant)
	switch {
	case !copies:
		said.Row("-copies", "no, the default: a live column packs without copies")
	case seconds == 0:
		said.Row("-copies", "yes, the opening passes alone, where copies pack a live column"+
			" smaller")
	default:
		said.Row("-copies", fmt.Sprintf("yes, %s seconds of search, which packs another"+
			" parse a run, where copies pack a live column smaller", said2(seconds)))
	}
}

// capIgnored is the row of a -capT the variant ignores.
func capIgnored(said *report.Report, args []string, variant ymxr.Variant) {
	if variant.Capped() {
		return
	}
	for _, flag := range args {
		if strings.HasPrefix(flag, "-cap") {
			said.Row("-cap", fmt.Sprintf("ignored: the cap is DTX4's and DTX5's, and"+
				" the table is DTX%d", variant.DTX))
			return
		}
	}
}

// said2 writes a count of seconds as the Java tree writes it.
func said2(seconds float64) string {
	return strconv.FormatFloat(seconds, 'f', -1, 64)
}

// found says what the sources and the effects the dump's frames came to.
func found(said *report.Report, sources *ymxr.Sources, effects int) {
	if !said.Says() {
		return
	}
	var rows, kinds [ymxr.Buzzer + 1]int
	for _, source := range sources.All() {
		kinds[source.Kind]++
		rows[source.Kind] += source.Rows()
	}
	said.Say(fmt.Sprintf("the effects: %d of 4 run, %s, at most %d",
		bits(effects&0x0F), report.Count(sources.Count(), "source", "sources"), ymxr.Most))
	for kind := 0; kind <= ymxr.Buzzer; kind++ {
		if kinds[kind] > 0 {
			said.Row(kindName(kind), fmt.Sprintf("%d, %s in all", kinds[kind],
				report.Count(rows[kind], "row", "rows")))
		}
	}
}

// kindName names a source of a kind.
func kindName(kind int) string {
	switch kind {
	case ymxr.SID:
		return "square waves"
	case ymxr.Drum:
		return "digidrums"
	case ymxr.Sinus:
		return "sinus SIDs"
	case ymxr.Buzzer:
		return "buzzers"
	}
	return fmt.Sprintf("kind %d", kind)
}

func bits(of int) int {
	count := 0
	for of != 0 {
		count += of & 1
		of >>= 1
	}
	return count
}
