// Package ymxrprg is the tool ymxr-prg: cmd/ymxr-prg runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrprg

import (
	"fmt"
	"os"
	"slices"
	"strings"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/cli/ymxrsndh"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// instead is the end of the message for a YMXS structure (flags.NoStructure).
const instead = "ymxs-to-prg reads it"

// Main reads the files in the call, or standard input. A tune file (YMXR) or
// a multi file (YMXM) is linked as in ymxr-sndh, with the flags of that tool.
// Several files must all be of these kinds. A single file of another kind is
// an SNDH file, and it is then an error to pass a flag of ymxr-sndh.
func Main() {
	help.Of("ymxr-prg", os.Args[1:])
	t, args := tool.Of("ymxr-prg", os.Args[1:], append(slices.Clone(flags.Rows),
		flags.Fill...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.Rows, flags.Clocks, flags.Tags, flags.Links, flags.Fills,
		flags.Fill, sndh.Bands, sndh.Notes)
	rows := flags.RowsOf(t, args, 0)
	ring := flags.FillOfRing(t, args)
	notes := sndh.NotesOf(args)
	asked := flags.AskedOf(t, args)
	pal := flags.PalOf(t, args)
	options := ymxrsndh.OptionsOf(t, args)
	said := report.Of(t.Reports())
	var one []byte
	switch len(files) {
	case 0:
		one = t.Bytes()
		flags.NoStructure(t, "", one, instead)
	case 1:
		read, err := os.ReadFile(files[0])
		if err != nil {
			t.Wrong(tool.Failed, "cannot read "+files[0]+": "+flags.Reason(err))
		}
		one = read
		flags.NoStructure(t, files[0], one, instead)
	}
	var file []byte
	written := one != nil && !ymxrsndh.IsTunes(one)
	if written {
		for _, flag := range args {
			if !flags.CountsRows(flag) &&
				!slices.Contains(flags.Clocks, flag) && !strings.HasPrefix(flag, "-fill") &&
				flag != sndh.Bands[0] && !strings.HasPrefix(flag, sndh.Notes[0]) {
				t.Usage(flag + " is a flag of a tune file or a multi file," +
					" and the input is an SNDH file")
			}
		}
		file = one
	} else {
		var read ymxrsndh.Tunes
		if len(files) == 0 {
			read = ymxrsndh.TunesOf(t, one, instead)
		} else {
			read = ymxrsndh.TunesOfFiles(t, files, instead)
		}
		file = ymxrsndh.Linked(t, options, read, said, true)
	}
	var prg []byte
	program := func() (err error) {
		prg, err = sndh.ProgramBands(file, rows, asked, pal, slices.Contains(args, sndh.Bands[0]))
		if err == nil {
			prg, err = sndh.Filled(prg, file, ring)
		}
		if err == nil {
			prg, err = detailed(prg, file, options, notes)
		}
		if err == nil {
			made(said, file, prg, rows, asked, notes)
			flags.Warn(t, file, prg)
		}
		return err
	}
	var err error
	if written {
		err = sndh.Inside(fmt.Errorf("the SNDH file's offsets run past its %d bytes",
			len(file)), program)
	} else {
		err = program()
	}
	if err != nil {
		flags.Ended(t, err)
	}
	rowed := "until a key stops it"
	if rows != 0 {
		rowed = report.Count(rows, "row", "rows")
	}
	t.Report(report.Count(len(prg), "byte", "bytes") + ", " + rowed)
	t.WriteBytes(prg)
}

// detailed returns the program with the details of each subtune. The credits
// are those of the call, or else those in the tags of the file.
func detailed(prg, file []byte, options sndh.Options, notes []string) ([]byte, error) {
	tags, err := sndh.ReadTags(file)
	if err != nil {
		return nil, err
	}
	return sndh.Details(prg, file, tags.Credits(options.Composer, options.Converter), notes)
}

// made reports how the program was made: the SNDH file in it, and the values
// that were filled in in the stub.
func made(said *report.Report, file, prg []byte, rows int64, asked sndh.Asked,
	notes []string) {
	if !said.Says() {
		return
	}
	tags, err := sndh.ReadTags(file)
	if err != nil {
		return
	}
	clocks := sndh.ClocksOf(prg)
	rate := " at "
	if clocks != nil {
		rate = ", callbacks at "
	}
	said.Say(fmt.Sprintf("the SNDH file: %s, %s%s%d Hz, FLAG %s",
		report.Count(len(file), "byte", "bytes"), report.Count(tags.Subtunes, "subtune",
			"subtunes"), rate, tags.Rate, tags.Flag))
	stub := sndh.SndhAt(prg, file) - sndh.Header
	flags := ymxr.GetWord(prg, sndh.Header+sndh.StubFlagsAt)
	said.Say("the stub: " + report.Count(stub, "byte", "bytes") + ", patched")
	said.Row("the subtunes", fmt.Sprintf("%d", tags.Subtunes))
	if rows == 0 {
		said.Row("the rows to play", "0, until a key stops it")
	} else {
		said.Row("the rows to play", fmt.Sprintf("%d", rows))
	}
	if clocks != nil {
		said.Row("it plays from", "the frame timer of each subtune")
		said.Row("the timers", each(clocks, "", sndh.SubtuneClock.Letter))
		said.Row("the rates", each(clocks, " Hz", func(clock sndh.SubtuneClock) string {
			return fmt.Sprint(clock.Rate)
		}))
		said.Row("the ticks", each(clocks, " a second", func(clock sndh.SubtuneClock) string {
			return fmt.Sprint(clock.Timer.Ticks)
		}))
	} else {
		said.Row("it plays from", from(prg, tags, flags, asked))
	}
	if flags&sndh.FlagFill != 0 {
		core := sndh.SndhAt(prg, file) + ymxr.GetLong(prg, sndh.Header+sndh.StubCoreAt)
		slot := sndh.LargestSlot(prg, core, tags.Subtunes)
		ring := ymxr.GetLong(prg, sndh.Header+sndh.StubRingAt)
		said.Row("the key loop", fmt.Sprintf("fills a ring of %s, %s of %d, %s ahead,"+
			" through the advance of the buffered core", report.Count(ring, "byte", "bytes"),
			report.Count(ring/slot, "slot", "slots"), slot,
			report.Count(ring/slot-1, "frame", "frames")))
		length := ymxr.GetLong(prg, sndh.Header+sndh.StubLengthAt)
		switch {
		case clocks != nil:
			said.Row("the frames", each(clocks, " MFP cycles", func(clock sndh.SubtuneClock) string {
				return fmt.Sprint(sndh.FrameLength(clock.Timer, clock.Rate))
			}))
		case flags&sndh.FlagVBL != 0:
			said.Row("the frame", sndh.VBLFrame)
		case flags&sndh.FlagPAL != 0:
			said.Row("the frame", fmt.Sprintf("%s from the VBL, %d from Timer %s",
				sndh.VBLFrame, length, sndh.TimerOf(flags)))
		default:
			said.Row("the frame", fmt.Sprintf("%d MFP cycles", length))
		}
		gs := make([]string, tags.Subtunes)
		for i := range gs {
			gs[i] = fmt.Sprintf("%d", ymxr.GetWord(prg, sndh.GsAt(prg)+2*i))
		}
		said.Row("G of the subtunes", strings.Join(gs, ", ")+" MFP cycles")
	}
	said.Row("the screen", "cleared before the banner")
	said.Row("the details", sndh.DetailsMade(prg, notes))
	said.Say("the program: " + report.Count(len(prg), "byte", "bytes"))
}

// each returns a list with a value of the clock of each subtune, and the unit
// after the last one.
func each(clocks []sndh.SubtuneClock, unit string, value func(sndh.SubtuneClock) string) string {
	values := make([]string, len(clocks))
	for i, clock := range clocks {
		values[i] = value(clock)
	}
	return strings.Join(values, ", ") + unit
}

// from returns the clock from which the program plays, and why: -perf, the
// call, the clock tag of the file, or its claims. If the display selects it,
// the result has both clocks.
func from(prg []byte, tags sndh.Tagged, flags int, asked sndh.Asked) string {
	if flags&sndh.FlagVBL == 0 {
		ticks := ymxr.GetWord(prg, sndh.Header+sndh.StubTicksAt)
		at := fmt.Sprintf("Timer %s, %s a second and a row every %d", sndh.TimerOf(flags),
			report.Count(ticks, "tick", "ticks"), ticks/tags.Rate)
		if flags&sndh.FlagPAL != 0 {
			return "the VBL on a 50 Hz colour display, otherwise " + at
		}
		if asked == sndh.AskedTimerC {
			return at + ", asked for"
		}
		return at
	}
	alone := "the VBL on a 50 Hz colour display alone, "
	if flags&sndh.FlagBands != 0 {
		return alone + sndh.Bands[0]
	}
	if asked == sndh.AskedVBL {
		return alone + "asked for"
	}
	if !sndh.Free(tags.Flag) {
		return alone + "the set claims Timers C and D"
	}
	return alone + "the file's clock tag"
}
