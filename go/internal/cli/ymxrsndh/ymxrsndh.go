// Package ymxrsndh is the tool ymxr-sndh: cmd/ymxr-sndh runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrsndh

import (
	"bytes"
	"fmt"
	"os"
	"strings"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func Main() {
	help.Of("ymxr-sndh", os.Args[1:])
	t, args := tool.Of("ymxr-sndh", os.Args[1:], append(append(append(append(append(append(
		[]string(nil), flags.Tags...), flags.Links...), flags.Fills...), flags.Host...),
		flags.Banks...), flags.Uses...)...)
	files, args := flags.Files(args)
	flags.Only(t, args, flags.Tags, flags.Links, flags.Fills, flags.Host, flags.Banks,
		flags.Uses)
	least := flags.BankOf(t, args)
	host := flags.HostOf(t, args)
	options := OptionsOf(t, args)
	options.Bank = flags.UseOf(t, args, host)
	said := report.Of(t.Reports())
	var read Tunes
	instead := "ymxs-to-sndh reads it"
	if host || least > 0 {
		instead = flags.ToTune
	}
	if len(files) == 0 {
		read = TunesOf(t, t.Bytes(), instead)
	} else {
		read = TunesOfFiles(t, files, instead)
	}
	if least > 0 {
		bank := banked(t, read, least, said)
		t.Report(report.Count(len(bank), "byte", "bytes") + ", for " +
			report.Count(len(read.Tunes), "tune", "tunes"))
		t.WriteBytes(bank)
		return
	}
	if host {
		player := hosted(t, options, read, said)
		t.Report(report.Count(len(player), "byte", "bytes") + ", for " +
			report.Count(len(read.Tunes), "tune", "tunes"))
		t.WriteBytes(player)
		return
	}
	out := Linked(t, options, read, said, false)
	flags.Warn(t, out, nil)
	t.Report(report.Count(len(out), "byte", "bytes") + ", " +
		report.Count(len(read.Tunes), "subtune", "subtunes"))
	t.WriteBytes(out)
}

// banked returns the resident bank that ymxr-sndh -bank writes, and prints its
// report. least is the N of -bankN.
func banked(t *tool.Tool, read Tunes, least int, said *report.Report) []byte {
	bank, err := sndh.BankOf(read.Tunes, least)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	if said.Says() {
		said.Say(fmt.Sprintf("a resident bank of the source tables that %d tunes or more use",
			least))
		said.Row("the bank", fmt.Sprintf("%s, %s", report.Count(bank.Tables, "table", "tables"),
			report.Count(bank.Bytes, "byte", "bytes")))
		said.Row("left in the tunes", fmt.Sprintf("%s, %s",
			report.Count(bank.Left, "table", "tables"),
			report.Count(bank.LeftBytes, "byte", "bytes")))
		said.Row("without a bank", report.Count(bank.Before, "byte", "bytes")+" in the tunes")
	}
	return bank.File
}

// hosted returns the host player that ymxr-sndh -host writes, and prints its
// report.
func hosted(t *tool.Tool, options sndh.Options, read Tunes, said *report.Report) []byte {
	player, err := sndh.Host(read.Tunes, options)
	if err != nil {
		flags.Ended(t, err)
	}
	if said.Says() {
		said.Say("a host player for " + report.Count(len(read.Tunes), "tune", "tunes"))
		linked := ""
		if options.Link {
			linked = ", linked for the tunes"
		}
		said.Row("the core", player.Name+", "+report.Count(player.Core, "byte", "bytes")+linked)
		if player.Area > 0 {
			said.Row("the page area", report.Count(player.Area, "byte", "bytes"))
		}
		if player.Room > 0 {
			said.Row("the room", report.Count(player.Room, "byte", "bytes")+
				", the near part of the largest tune")
		} else {
			said.Row("the room", "none, ticks that read a row through an absolute address")
		}
		said.Row("the reader", sndh.ReaderShape(player.File, sndh.HostReader(player.File))+
			", "+report.Count(player.Reader, "byte", "bytes"))
		fixed := sndh.HostPlayerMemory(player.File)
		said.Row("the workspace", fmt.Sprintf("%s, which the host finds: %d of the player"+
			" and %d of the largest tune", report.Count(player.Workspace, "byte", "bytes"),
			fixed, player.Workspace-fixed))
	}
	return player.File
}

// OptionsOf returns the options for the SNDH file according to the flags of
// ymxr-sndh. ymxr-prg also uses this, for a tune file or a multi file. The
// title is empty without -t. The caller has already checked the flags.
func OptionsOf(t *tool.Tool, args []string) sndh.Options {
	options := sndh.Options{Asked: flags.AskedOf(t, args), Link: true,
		Fill: flags.FillOf(t, args)}
	for _, flag := range args {
		switch {
		case flag == flags.Raster:
			options.Monitor = true
		case flag == "-lean":
			options.Lean = true
		case flag == "-lazy" || flags.Restores(flag):
			// the claims, which FillOf has read above
		case flag == "-pcrel":
			options.Ticks = sndh.Pcrel
		case flag == "-abs":
			options.Ticks = sndh.Absolute
		case flag == "-carried":
			options.Link = false
		case flag == "-callbacks":
			options.Callbacks = true
		case flag == "-buffered" || strings.HasPrefix(flag, "-fill"):
			// -fill is a flag of ymxr-prg, and fills the ring of a buffered
			// core
			options.Buffered = true
		case flag == "-vbl" || flag == "-tc" || flag == "-pal" || strings.HasPrefix(flag, "-r"):
			// the clock, which AskedOf has read above, and the flags that
			// ymxr-prg reads itself
		case strings.HasPrefix(flag, "-copies") || strings.HasPrefix(flag, "-cap") ||
			strings.HasPrefix(flag, ymxr.PeriodFlag):
			t.Usage("not a flag of the tool: " + flag + "; a tune file is packed already")
		case strings.HasPrefix(flag, "-t"):
			options.Title = ymxr.Strip(flag[2:])
		case strings.HasPrefix(flag, "-c"):
			options.Composer = ymxr.Strip(flag[2:])
		case strings.HasPrefix(flag, "-w"):
			options.Converter = ymxr.Strip(flag[2:])
		}
	}
	return options
}

// Tunes has the subtunes from the files, each with its name.
type Tunes struct {
	Tunes [][]byte
	Names []string
}

// IsTunes reports whether a file is a tune file or a multi file, according to
// its first four bytes.
func IsTunes(file []byte) bool {
	return ymxr.IsMulti(file) || bytes.HasPrefix(file, []byte("YMXR"))
}

// TunesOf returns the subtunes in a file from standard input. A tune file is
// one subtune without a name. A multi file has several, with their names. For
// a YMXS structure see flags.NoStructure.
func TunesOf(t *tool.Tool, file []byte, instead string) Tunes {
	flags.NoStructure(t, "", file, instead)
	if !ymxr.IsMulti(file) {
		return Tunes{Tunes: [][]byte{file}, Names: []string{""}}
	}
	read, err := ymxr.ReadMulti(file)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	return Tunes{Tunes: read.Tunes, Names: read.Names}
}

// TunesOfFiles returns the subtunes in these files, in order. A tune file is
// one subtune. Its name is that in the file, or else the file name without
// its extension, as in ymxr-multi. A multi file has several, with their
// names. If a file cannot be read, the exit code is 2. If a multi file is not
// correct, it is 1, and the name of the file comes before the message. For a
// YMXS structure see flags.NoStructure.
func TunesOfFiles(t *tool.Tool, files []string, instead string) Tunes {
	var out Tunes
	for _, name := range files {
		file, err := os.ReadFile(name)
		if err != nil {
			t.Wrong(tool.Failed, "cannot read "+name+": "+flags.Reason(err))
		}
		flags.NoStructure(t, name, file, instead)
		if ymxr.IsMulti(file) {
			read, err := ymxr.ReadMulti(file)
			if err != nil {
				t.Wrong(tool.Wrong, name+": "+err.Error())
			}
			out.Tunes = append(out.Tunes, read.Tunes...)
			out.Names = append(out.Names, read.Names...)
			continue
		}
		recorded := ymxr.TuneName(file)
		if recorded == "" {
			recorded = ymxr.Stem(name)
		}
		out.Tunes = append(out.Tunes, file)
		out.Names = append(out.Names, recorded)
	}
	return out
}

// Linked returns the SNDH file for these subtunes, and prints its report. The
// title is that of -t, or else the name of the first subtune. If there are
// several subtunes, the file has the name of each. If the file is for a
// program, the tunes can select the lean ticks (sndh.LeanBy).
func Linked(t *tool.Tool, options sndh.Options, read Tunes, said *report.Report,
	program bool) []byte {
	asked := options.Lean
	options.Lean = asked || program && !options.Buffered && sndh.LeanBy(read.Tunes) != ""
	options.Program = program
	if options.Title == "" {
		options.Title = "(untitled)"
		if ymxr.Strip(read.Names[0]) != "" {
			options.Title = read.Names[0]
		}
	}
	if len(read.Tunes) > 1 {
		options.Names = read.Names
	}
	out, err := sndh.Of(read.Tunes, options)
	if err != nil {
		flags.Ended(t, err)
	}
	flags.Print(t, sndh.TagWarnings(options))
	made(said, options, asked, read.Names, read.Tunes, out)
	return out
}

// called returns the name of subtune i in the report. A blank one is "the
// tune" in a file with one subtune, and otherwise "subtune N", with N from 1.
func called(names []string, i int) string {
	switch {
	case ymxr.Strip(names[i]) != "":
		return names[i]
	case len(names) == 1:
		return "the tune"
	}
	return fmt.Sprintf("subtune %d", i+1)
}

// made reports how the file was made: the core, which it reads from the flags
// in the file, the tags, and the bound tune of each subtune. asked is whether
// the call has -lean.
func made(said *report.Report, options sndh.Options, asked bool, names []string,
	tunes [][]byte, file []byte) {
	if !said.Says() {
		return
	}
	at := sndh.CoreAt(file, even(ymxr.GetWord(file, 2)+2))
	flags := ymxr.GetWord(file, at+sndh.CoreFlagsAt)
	monitor, lean := flags&1 != 0, flags&2 != 0
	pcrel, deferred := flags&4 != 0, flags&8 != 0
	mapped, callbacks := flags&16 != 0, flags&64 != 0
	buffered := flags&sndh.CoreBuffered != 0
	carried := binaries.Named(monitor, lean, pcrel, deferred, mapped, callbacks, buffered)
	whole, err := binaries.Read(carried)
	if err != nil {
		return
	}
	core := len(whole)
	var read []ymxr.File
	var lists []ymxr.Claims
	for _, tune := range tunes {
		one, err := ymxr.Read(tune)
		if err == nil {
			one, err = ymxr.Filled(one, options.Fill)
		}
		if err != nil {
			return
		}
		read = append(read, one)
		lists = append(lists, one.Claims)
	}
	loops := sndh.ChosenLoops(options, deferred, read)
	if options.Link && sndh.Links(deferred, mapped) {
		table, err := sndh.CarriedPieces(carried)
		if err != nil {
			return
		}
		blocks := sndh.BlocksOf(read, loops, options.Buffered && !deferred)
		linked, err := sndh.Link(whole, table, blocks, nil)
		if err != nil {
			return
		}
		core = len(linked)
		kept := ", every block kept"
		if out := sndh.LeftOut(table, blocks); len(out) > 0 {
			kept = ", the blocks left out: " + strings.Join(out, ", ")
		}
		said.Say(fmt.Sprintf("the core: %s linked for the set, %s of %d%s", carried,
			report.Count(core, "byte", "bytes"), len(whole), kept))
	} else {
		said.Say(fmt.Sprintf("the core: %s, %s", carried,
			report.Count(core, "byte", "bytes")))
	}
	var switches []string
	if monitor {
		switches = append(switches, "-raster, the raster monitor in")
	}
	if lean {
		ticks := "ticks that neither drop the interrupt level nor write an end of interrupt"
		if asked {
			ticks = "-lean, " + ticks
		} else {
			ticks += ": " + sndh.LeanBy(tunes)
		}
		switches = append(switches, ticks)
	}
	if pcrel {
		switches = append(switches, "ticks that read a row through the program counter")
	} else if options.Ticks == sndh.Chosen {
		switches = append(switches, fmt.Sprintf("ticks that read a row through an absolute"+
			" address: the tunes end past the %d bytes a displacement reaches", 32767))
	} else {
		switches = append(switches, "-abs, ticks that read a row through an absolute"+
			" address")
	}
	if deferred {
		switches = append(switches, "the deferred start in: a subtune defers a start")
	}
	if mapped {
		switches = append(switches, "the lookup in: a subtune maps a value, cuts a"+
			" source, copies from frame or uses a pitch target")
	}
	if loops != 0 {
		var timers []string
		for i, timer := range sndh.EffectTimers {
			if loops&(1<<i) != 0 {
				timers = append(timers, "Timer "+timer)
			}
		}
		switches = append(switches, "a handler for each row of the short loops on "+
			strings.Join(timers, ", "))
	}
	if callbacks {
		switches = append(switches, "-callbacks, the room after each handler's rte for a"+
			" jmp to a host's callback")
	}
	if buffered {
		switches = append(switches, "-buffered, the ring the advance fills ahead of play,"+
			" slots of "+report.Count(ymxr.GetWord(file, at+sndh.FrameAt(flags)), "byte",
			"bytes")+" at most")
	}
	if options.Fill.Lazy {
		switches = append(switches, "-lazy, each implicit timer claimed in the call"+
			" before the first row that runs its effect")
	}
	if options.Fill.Restores {
		switches = append(switches, fmt.Sprintf("-restore%d, each implicit timer restored"+
			" at a Stop followed by %s or more before its effect runs again",
			options.Fill.Gap, report.Count(options.Fill.Gap, "frame", "frames")))
	}
	if len(switches) == 0 {
		said.Row("the switches", "none, the plain core")
	} else {
		said.Row("the switches", strings.Join(switches, "; "))
	}
	composer := ""
	if sndh.Comm(options) != "" {
		composer = ", COMM " + sndh.Comm(options)
	}
	named := ""
	if options.Names != nil {
		named = ", !#SN with " + report.Count(len(options.Names), "name", "names")
	}
	tags, err := sndh.ReadTags(file)
	if err != nil {
		return
	}
	said.Say(fmt.Sprintf("the tags: TITL %s%s, CONV %s, %s%d, FLAG ~%s%s",
		sndh.Named(options.Title), composer, sndh.Conv(options), tags.Clock, tags.Rate, tags.Flag,
		named))
	set, err := sndh.BindClaims(tunes, lists, loops)
	if err != nil {
		return
	}
	if front := sndh.InnerCore(file, at) - at; front > 0 {
		set, err = set.OneReader(tunes)
		if err != nil {
			return
		}
		said.Say("the front: " + report.Count(front, "byte", "bytes") + ", which writes the" +
			" period of the subtune into its reader at init")
		if _, bytes := sndh.RoomOf(file, at); bytes > 0 {
			var copied []string
			for i := range names {
				if sndh.Copied(file, at, i) {
					copied = append(copied, called(names, i))
				}
			}
			said.Row("the room", report.Count(bytes, "byte", "bytes")+" within the reach of"+
				" the ticks, into which init copies "+strings.Join(copied, ", "))
		}
	}
	bound := set.SharedSourceBytes()
	images := 0
	for _, image := range set.Images {
		images += len(image)
	}
	for i := range set.Tunes {
		bytes := set.TuneBytes(i)
		bound += bytes
		g := ""
		// a core with deferred starts reads the timers at play, without G
		if buffered && !deferred {
			g = fmt.Sprintf(", G %d MFP cycles", sndh.G(file, at, i))
		}
		said.Row(called(names, i), fmt.Sprintf("%s bound to %d, its table in image %d%s",
			report.Count(len(tunes[i]), "byte", "bytes"), bytes, set.Image[i]+1, g))
	}
	if bytes := set.SharedSourceBytes(); bytes > 0 {
		said.Row("the shared sources", report.Count(bytes, "byte", "bytes"))
	}
	said.Say(fmt.Sprintf("the images: %s of %s, DTX's reader once a set of tunes that"+
		" share one", report.Count(len(set.Images), "image", "images"),
		report.Count(images, "byte", "bytes")))
	// A set has several images if its tables need different readers. With the
	// same flags, the unit is always the same: a tune with an odd number of
	// rows or an odd repeat row gets more rows until it fits (SPEC.md 6, rule
	// 6).
	for i := range set.Images {
		of := 0
		for _, which := range set.Image {
			if which == i {
				of++
			}
		}
		said.Row(fmt.Sprintf("image %d", i+1), set.Shapes[i]+", "+report.Count(of, "tune",
			"tunes"))
	}
	said.Say(fmt.Sprintf("the file: %s, the core %d, the images %d, the tunes %d,"+
		" the workspace and the rest %d", report.Count(len(file), "byte", "bytes"), core,
		images, bound,
		len(file)-core-images-bound))
}

// even returns at rounded up to an even address, as for the parts of the file
// (doc/BINARIES.md 3.1).
func even(at int) int {
	return (at + 1) &^ 1
}
