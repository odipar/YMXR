// Package convert converts a YM dump to a tune file, for ym-to-ymxr and for
// the check of that conversion. The frames of the dump become a YMXS tune
// first, and the schema converts that to columns (doc/ymxs.md).
package convert

import (
	"fmt"
	"slices"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/ymxs/go/ym"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ymxr"
)

// Converted is the result of a conversion: the tune file, its sources, and
// the text that the tool prints.
type Converted struct {
	Written ymxr.Written
	Sources *ymxr.Sources
	Said    string
	Effects int
	// Frames has the frame of the dump for each row of the table (SPEC.md 6,
	// rule 6). It is -1 for a row that does not set a column. When rows of a
	// loop are repeated in the table, their frames are repeated here too.
	Frames []int
}

// Of converts a dump with the flags of the tool. The rules for the import and
// for the repeat row are those of ym-to-ymxs (YMXS, doc/tools.md 9.2).
func Of(dump []byte, args []string, said *report.Report) (Converted, error) {
	song, err := ym.Read(dump)
	if err != nil {
		return Converted{}, err
	}
	multiple := 1
	ring := ymxr.Choose
	copies := false
	seconds := 0.0
	// the variant of the table, with the cap for DTX4 and DTX5 and the depth
	// for DTX5 to DTX7
	variant, err := ymxr.VariantOf(args)
	if err != nil {
		return Converted{}, err
	}
	unit := variant.Unit()
	for _, flag := range args {
		var err error
		switch {
		case strings.HasPrefix(flag, "-dtx") || strings.HasPrefix(flag, "-cap") ||
			ymxr.IsDepth(flag) || flag == ymxr.PairsFlag ||
			strings.HasPrefix(flag, ymxr.ExtraFlag):
		case strings.HasPrefix(flag, "-k"):
			unit, err = ymxr.Number(flag[2:])
			// the padding adds rows up to a multiple of the unit, so the unit
			// is checked before it
			if err == nil {
				if wrong := variant.CheckUnit(unit); wrong != nil {
					return Converted{}, wrong
				}
			}
		case strings.HasPrefix(flag, "-m"):
			ring, err = ymxr.Number(flag[2:])
		case strings.HasPrefix(flag, ymxr.PeriodFlag):
			multiple, err = ymxr.Number(flag[len(ymxr.PeriodFlag):])
			if err == nil && !ymxr.IsMultiple(multiple) {
				return Converted{}, fmt.Errorf("the period multiple is 1, 2 or 4, not %d",
					multiple)
			}
		case strings.HasPrefix(flag, "-copies"):
			// -copies packs a live column with and without copies, and uses
			// the smaller result; -copiesS searches S seconds for better
			// copies (as in dtx-write)
			copies, seconds = true, 0
			if len(flag) > 7 {
				seconds, err = ymxr.Decimal(flag[7:])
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
	// the tune has the name of the tool ym-to-ymxs in it, as if that tool had
	// written it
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
	if !variant.Periods() {
		multiple = 1
	}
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

// WrongCall is an error in the flags for the repeat row, for which the exit
// code is 2 (YMXS, doc/tools.md 9.2).
type WrongCall struct {
	Said string
}

func (w WrongCall) Error() string {
	return w.Said
}

// Repeat is the choice of the call: -rRR with row RR, or -r for a tune that
// plays once, or neither.
type Repeat struct {
	Given   bool
	Repeats bool
	Row     int
}

// RepeatOf reads this choice from the flags. A call can have only one of
// them.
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

// countsRows reports whether flag is -r or -rRR: it begins with -r, but it is
// not -restoreG or -raster.
func countsRows(flag string) bool {
	return strings.HasPrefix(flag, "-r") && !strings.HasPrefix(flag, "-restore") &&
		flag != "-raster"
}

// repeated returns the repeat row for the report, and where it comes from:
// the flag, the loop frame of the dump, or the default.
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

// vectors is attribute bit 0 of a dump: the frames are stored as a vector for
// each register. If it is clear, they are stored as a record for each frame.
const vectors = 1

// read reports what the dump is.
func read(said *report.Report, song ym.Song) {
	if !said.Says() {
		return
	}
	title := "(untitled)"
	if ymxr.Strip(song.Name) != "" {
		title = ymxr.Strip(song.Name)
	}
	by := ""
	if ymxr.Strip(song.Author) != "" {
		by = " by " + ymxr.Strip(song.Author)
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

// flagsRead reports the flags and the settings that follow from them.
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
	if unit == variant.Unit() {
		asked = ", the default"
	}
	said.Row("-k, the unit", fmt.Sprintf("%d%s", unit, asked))
	asked = ", the default"
	for _, flag := range args {
		if strings.HasPrefix(flag, ymxr.PeriodFlag) {
			asked = ", asked for"
		}
	}
	switch {
	case variant.Periods():
		said.Row("-period, the multiple", fmt.Sprintf("%d%s", multiple, asked))
	case asked == ", asked for":
		said.Row("-period", fmt.Sprintf("ignored: a DTX%d table does not have a period"+
			" multiple", variant.DTX))
	}
	switch {
	case ring != ymxr.Choose:
		said.Row("-m, the ring", report.Count(ring, "byte", "bytes")+", asked for")
	case variant.DTX == dtx.DTX6:
		said.Row("-m, the ring", "256 bytes, the ring of DTX6")
	default:
		said.Row("-m, the ring", "the one the writer chooses, the default")
	}
	said.Row("-r, the repeat row", repeat)
	packs := ", the default"
	for _, flag := range args {
		if strings.HasPrefix(flag, "-dtx") {
			packs = ", asked for"
		}
	}
	if variant.Cap > 0 {
		packs += fmt.Sprintf(", under a cap of %d tokens a refill", variant.Cap)
	} else if variant.Capped() {
		packs += ", without a cap"
	}
	if variant.Nested() {
		packs += ", at most " + report.Count(variant.Open(), "call", "calls") + " open at once"
	}
	said.Row(fmt.Sprintf("-dtx%d, the variant", variant.DTX),
		fmt.Sprintf("DTX%d%s", variant.DTX, packs))
	if variant.MAAT() {
		capIgnored(said, args, variant)
		depthIgnored(said, args, variant)
		pairsRead(said, args, variant)
		extraRead(said, args, variant)
		ignored := "no"
		if copies {
			ignored = "ignored"
		}
		said.Row("-copies", fmt.Sprintf("%s: DTX%d packs a live column with MAAT", ignored,
			variant.DTX))
		return
	}
	capIgnored(said, args, variant)
	depthIgnored(said, args, variant)
	pairsRead(said, args, variant)
	extraRead(said, args, variant)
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

// capIgnored reports a -capT that the variant ignores.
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

// depthIgnored reports a -dD that the variant ignores.
func depthIgnored(said *report.Report, args []string, variant ymxr.Variant) {
	if !variant.Nested() && slices.ContainsFunc(args, ymxr.IsDepth) {
		said.Row(ymxr.DepthFlag, fmt.Sprintf("ignored: nested calls are those of DTX5 to"+
			" DTX7, and the table is DTX%d", variant.DTX))
	}
}

// pairsRead reports -pairs, which every variant except DTX7 ignores.
func pairsRead(said *report.Report, args []string, variant ymxr.Variant) {
	switch {
	case variant.Pairs:
		said.Row(ymxr.PairsFlag, "yes: two rings in a page of 256 bytes, if they are 128"+
			" bytes or less")
	case slices.Contains(args, ymxr.PairsFlag):
		said.Row(ymxr.PairsFlag, fmt.Sprintf("ignored: two rings in a page are DTX7's, and"+
			" the table is DTX%d", variant.DTX))
	}
}

// extraRead reports -extraN, which every variant except DTX7 ignores.
func extraRead(said *report.Report, args []string, variant ymxr.Variant) {
	if !slices.ContainsFunc(args, func(flag string) bool {
		return strings.HasPrefix(flag, ymxr.ExtraFlag)
	}) {
		return
	}
	if variant.DTX == dtx.DTX7 {
		said.Row(ymxr.ExtraFlag, "at most "+report.Count(variant.Extra, "thousandth",
			"thousandths")+" more bytes, for a shorter longest play call")
		return
	}
	said.Row(ymxr.ExtraFlag, fmt.Sprintf("ignored: a shorter longest play call is DTX7's,"+
		" and the table is DTX%d", variant.DTX))
}

// said2 returns a number of seconds in the form in which Java writes it.
func said2(seconds float64) string {
	return strconv.FormatFloat(seconds, 'f', -1, 64)
}

// found reports the sources and the effects of the dump.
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

// kindName returns the name of a kind of source.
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
