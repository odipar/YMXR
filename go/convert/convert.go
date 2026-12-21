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
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/ym"
	"github.com/odipar/ymxr/go/ymxr"
)

// Unit is the unit a table packs at by default.
const Unit = 2

// Converted is a conversion: the tune file written, the dump's frame the
// tune repeats to, or its frame count where it plays once, the sources it
// named, and what the tool prints of it.
type Converted struct {
	Written ymxr.Written
	Repeat  int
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
// does it.
func Of(song ym.Song, args []string, said *report.Report) (Converted, error) {
	unit := Unit
	multiple := 1
	ring := ymxr.Choose
	repeat := -1
	once := false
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
		case flag == "-r":
			once = true
		case strings.HasPrefix(flag, "-r"):
			repeat, err = strconv.Atoi(flag[2:])
		case flag == "-silent":
		default:
			return Converted{}, fmt.Errorf("not a flag of the tool: %s", flag)
		}
		if err != nil {
			return Converted{}, fmt.Errorf("not a number: %s", flag)
		}
	}
	switch {
	case once:
		repeat = song.Frames
	case repeat > song.Frames:
		return Converted{}, fmt.Errorf("the repeat row %d is past the dump's %d frames",
			repeat, song.Frames)
	case repeat < 0:
		repeat = song.Frames
		if song.LoopFrame < int64(song.Frames) {
			repeat = int(song.LoopFrame)
		} else {
			said.Note(fmt.Sprintf("the dump's loop frame %d is past its last frame: the"+
				" tune plays once", song.LoopFrame))
		}
	}
	flagsRead(said, args, unit, multiple, ring, repeat, once, copies, seconds, variant)
	sources := ymxr.Drums(song.Drums, song.Attributes&ym.Drums4Bit != 0)
	padded, frames := ymxr.PadToUnit(ym.Of(song, sources, repeat, said), unit, said)
	made, err := schema.Padded(padded, frames)
	if err != nil {
		return Converted{}, err
	}
	found(said, sources, made.Columns.Effects)
	packers := ymxr.PackersOf(variant, copies, seconds)
	written, err := ymxr.WritePeriod(made.Columns, made.Sources, song.PlayerHz, unit,
		multiple, ring, packers, said, song.Name)
	if err != nil {
		return Converted{}, err
	}
	repeats := "no row"
	if repeat < song.Frames {
		repeats = fmt.Sprintf("row %d", written.Repeat)
	}
	return Converted{Written: written, Repeat: repeat, Sources: sources,
		Effects: made.Columns.Effects,
		Said: fmt.Sprintf("%s at %d Hz, %s, effects %b, repeats at %s: %s",
			report.Count(song.Frames, "frame", "frames"), song.PlayerHz,
			report.Count(sources.Count(), "source", "sources"), made.Columns.Effects, repeats,
			report.Count(len(written.File), "byte", "bytes")), Frames: frames}, nil
}

// flagsRead says which flags the tool read and what each came to.
func flagsRead(said *report.Report, args []string, unit, multiple, ring, repeat int,
	once, copies bool, seconds float64, variant ymxr.Variant) {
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
	if once {
		said.Row("-r, the repeat row", "none, the tune plays once")
	} else {
		named := ", the dump's loop frame"
		for _, flag := range args {
			if strings.HasPrefix(flag, "-r") {
				named = ", asked for"
			}
		}
		said.Row("-r, the repeat row", fmt.Sprintf("%d%s", repeat, named))
	}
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
