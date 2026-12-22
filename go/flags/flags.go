// Package flags is shared by the tools that read a YMXS file: the flags
// they read, the structure read off standard input, and the tune files it
// maps to (doc/ymxs.md).
//
// A YMXS multi of several tunes is a set of subtunes: one tune file each,
// which the sndh package puts behind one core.
package flags

import (
	"fmt"
	"os"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/st4"
	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/convert"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// Packing is the packer's settings: the unit, the period multiple, the
// ring, the search for a better parse, the variant of the table with its
// cap, and whether the table has the bar column.
type Packing struct {
	Unit     int
	Multiple int
	Ring     int
	Copies   bool
	Seconds  float64
	Variant  ymxr.Variant
	Bar      bool
	plain    dtx.Packer
}

// Bar is the flag of the bar column (SPEC.md 1.13).
const Bar = "-perf"

// Unit is the unit the table packs at by default.
const Unit = 2

// PackingFlags is the packer's flags.
var PackingFlags = []string{"-k", "-m", "-copies", "-dtx3", "-dtx4", "-dtx5", "-dtx6",
	"-cap", ymxr.PeriodFlag, Bar}

// Tags is the tags ymxs-to-sndh reads, the switches that select the core,
// and the clock asked for.
var Tags = []string{"-t", "-c", "-w", Raster, "-lean", "-pcrel", "-abs", "-callbacks",
	"-buffered", "-vbl", "-tc"}

// Fill is the flag that asks a program for the ring: -fill for
// sndh.FillFrames frames ahead, -fillN for a ring of N bytes, or -fillNf
// for N frames ahead, N + 1 slots of the largest S of the subtunes
// (sndh.LargestSlot).
var Fill = []string{"-fill"}

// FillFrames is the suffix of -fillNf, a ring of N frames ahead.
const FillFrames = "f"

// FillOfRing is the ring a -fill flag sets: its bytes, or for -fillNf N
// frames as -N, and 0 where the call has no such flag; a call with a
// number that is not one is wrong (exit 2).
func FillOfRing(t *tool.Tool, args []string) int {
	ring := 0
	for _, flag := range args {
		if !strings.HasPrefix(flag, Fill[0]) {
			continue
		}
		n := flag[len(Fill[0]):]
		if n == "" {
			ring = -sndh.FillFrames
			continue
		}
		frames := strings.HasSuffix(n, FillFrames)
		unit := "bytes"
		if frames {
			n = strings.TrimSuffix(n, FillFrames)
			unit = "frames"
		}
		at, err := strconv.Atoi(n)
		if err != nil {
			t.Usage("-fill reads a number of " + unit + ": " + flag)
		}
		if at < 1 {
			t.Usage("-fill reads a number of " + unit + ", 1 or more: " + flag)
		}
		ring = at
		if frames {
			ring = -at
		}
	}
	return ring
}

// Rows is the row count a program stops after.
var Rows = []string{"-r"}

// Links lists the core selection flags of the SNDH writers.
// -link is accepted as the default for existing calls.
var Links = []string{"-carried", "-link"}

// Fills is the flags that fill in the claims of the implicit timers
// (doc/claims.md 4.3), which ymxr-bind, the two SNDH writers and the two
// program writers read: -lazy, and -restoreG, G a whole number of frames
// or absent.
var Fills = []string{"-lazy", restore}

// Host is the flag of ymxr-sndh that writes a host player, and of
// ymxr-bind that writes a host tune (doc/BINARIES.md 7).
var Host = []string{"-host"}

// HostOf is whether args has -host, which has no value and leaves out the
// flags of the tag block.
func HostOf(t *tool.Tool, args []string) bool {
	asked := false
	for _, flag := range args {
		if flag == Host[0] {
			asked = true
		} else if strings.HasPrefix(flag, Host[0]) {
			t.Usage("not a flag of the tool: " + flag)
		}
	}
	for _, flag := range args {
		core := flag == "-callbacks" || flag == "-carried"
		if asked && (strings.HasPrefix(flag, "-t") || strings.HasPrefix(flag, "-w") ||
			strings.HasPrefix(flag, "-vbl") || strings.HasPrefix(flag, "-c") && !core) {
			t.Usage("a host player has no tag block: -host leaves out " + flag)
		}
	}
	return asked
}

// Banks is the flag of ymxr-sndh that writes a resident bank, -bankN for
// the source tables that N tunes or more use, and Uses the flag that names
// the bank of a host player or a host tune, -useFILE.
var (
	Banks = []string{"-bank"}
	Uses  = []string{"-use"}
)

// BankOf is the count of -bankN, sndh.BankLeast where N is absent, and 0
// where the call has no such flag. The bank has the source tables alone,
// so every other flag is wrong beside it.
func BankOf(t *tool.Tool, args []string) int {
	least := 0
	for _, flag := range args {
		if !strings.HasPrefix(flag, Banks[0]) {
			continue
		}
		least = sndh.BankLeast
		if n := flag[len(Banks[0]):]; n != "" {
			at, err := strconv.Atoi(n)
			if err != nil || at < sndh.BankLeast {
				t.Usage(fmt.Sprintf("-bank reads a number of tunes, %d or more: %s",
					sndh.BankLeast, flag))
			}
			least = at
		}
	}
	if least > 0 && len(args) > 1 {
		t.Usage("-bank writes the source tables that tunes share, and reads no other flag")
	}
	return least
}

// UseOf is the bank -useFILE names, nil without the flag. Only a host
// player and a host tune have one.
func UseOf(t *tool.Tool, args []string, host bool) *sndh.Bank {
	var bank *sndh.Bank
	for _, flag := range args {
		if !strings.HasPrefix(flag, Uses[0]) {
			continue
		}
		name := flag[len(Uses[0]):]
		if name == "" {
			t.Usage("-use names the file of a bank: -useGAME.YMI")
		}
		if !host {
			t.Usage("a bank is for a host player and its tunes: -use needs -host")
		}
		file, err := os.ReadFile(name)
		if err != nil {
			t.Wrong(tool.Failed, "cannot read "+name+": "+err.Error())
		}
		if bank, err = sndh.ReadBank(file); err != nil {
			t.Wrong(tool.Wrong, name+": "+err.Error())
		}
	}
	return bank
}

// restore is the flag of the restores, before its G.
const restore = "-restore"

// Restores is whether flag is -restoreG, which the flags that begin with
// -r leave to FillOf.
func Restores(flag string) bool {
	return strings.HasPrefix(flag, restore)
}

// Raster is the flag of the rasters of the ticks: the core with the raster
// monitor in.
const Raster = "-raster"

// CountsRows is whether flag is -rROWS: a flag that begins with -r, other
// than -restoreG and Raster.
func CountsRows(flag string) bool {
	return strings.HasPrefix(flag, "-r") && !Restores(flag) && flag != Raster
}

// FillOf is the fill the flags name: -lazy, and -restoreG with its gap,
// ymxr.Gap frames where G is absent.
func FillOf(t *tool.Tool, args []string) ymxr.Fill {
	fill := ymxr.NoFill
	for _, flag := range args {
		switch {
		case flag == "-lazy":
			fill.Lazy = true
		case Restores(flag):
			g := flag[len(restore):]
			fill.Restores = true
			if g == "" {
				fill.Gap = ymxr.Gap
				continue
			}
			gap, err := strconv.Atoi(g)
			if len(g) > 9 || err != nil || strings.TrimLeft(g, "0123456789") != "" {
				t.Usage("not a gap of frames: " + flag)
			}
			fill.Gap = gap
		}
	}
	return fill
}

// Clocks are the clocks the two program writers read: -vbl and -tc, each
// over the clock the file names, and -pal, the VBL on a 50 Hz colour
// display and Timer C on another.
var Clocks = []string{"-vbl", "-tc", "-pal"}

// AskedOf is the clock the flags ask for, where the two name one; a call
// that names both is wrong (exit 2).
func AskedOf(t *tool.Tool, args []string) sndh.Asked {
	asked := sndh.AskedChosen
	for _, flag := range args {
		if flag != "-vbl" && flag != "-tc" {
			continue
		}
		one := sndh.AskedVBL
		if flag == "-tc" {
			one = sndh.AskedTimerC
		}
		if asked != sndh.AskedChosen && asked != one {
			t.Usage("-vbl and -tc name two clocks")
		}
		asked = one
	}
	return asked
}

// PalOf is whether -pal is passed: the stub then reads the display as it
// starts a subtune (BINARIES.md 4.7). A call that passes it with -vbl or
// -tc, or passes those two, is wrong (exit 2), the first two of the three
// it passes named in that order.
func PalOf(t *tool.Tool, args []string) bool {
	asked := AskedOf(t, args)
	pal := false
	for _, flag := range args {
		pal = pal || flag == "-pal"
	}
	if !pal {
		return false
	}
	switch asked {
	case sndh.AskedVBL:
		t.Usage("-vbl and -pal name two clocks")
	case sndh.AskedTimerC:
		t.Usage("-tc and -pal name two clocks")
	}
	return true
}

// PackingOf is the packing the flags ask for.
func PackingOf(t *tool.Tool, args []string) Packing {
	out := Packing{Unit: Unit, Multiple: 1, Ring: ymxr.Choose}
	variant, err := ymxr.VariantOf(args)
	if err != nil {
		t.Usage(err.Error())
	}
	out.Variant = variant
	for _, flag := range args {
		switch {
		case flag == Bar:
			out.Bar = true
		case strings.HasPrefix(flag, "-copies"):
			out.Copies = true
			if len(flag) > 7 {
				out.Seconds = decimal(t, flag[7:], flag)
			}
		case strings.HasPrefix(flag, "-k"):
			out.Unit = number(t, flag[2:], flag)
		case strings.HasPrefix(flag, "-m"):
			out.Ring = number(t, flag[2:], flag)
		case strings.HasPrefix(flag, ymxr.PeriodFlag):
			out.Multiple = number(t, flag[len(ymxr.PeriodFlag):], flag)
			if !ymxr.IsMultiple(out.Multiple) {
				t.Usage(fmt.Sprintf("the period multiple is 1, 2 or 4, not %d", out.Multiple))
			}
		}
	}
	return out
}

// Packers packs a live column under this packing: without copies, or under
// -copies with copies and without, the smaller kept, and under -dtx4 to
// -dtx6 the table as DTX4 to DTX6, where -copies is ignored.
func (p Packing) Packers() []dtx.Packer {
	packers := ymxr.PackersOf(p.Variant, p.Copies, p.Seconds)
	if p.plain != nil && !p.Variant.MAAT() {
		packers[0] = p.plain
	}
	return packers
}

// Only reads every argument against the flags the tool reads: a call that
// passes another, or a file name, is wrong (exit 2).
func Only(t *tool.Tool, args []string, reads ...[]string) {
	for _, flag := range args {
		read := false
		for _, set := range reads {
			for _, one := range set {
				if strings.HasPrefix(flag, one) {
					read = true
				}
			}
		}
		if !read {
			t.Usage("not a flag of the tool: " + flag)
		}
	}
}

// Numbers reads every flag with a number in it, so a call this cannot read
// is an exit of 2 before standard input is read.
func Numbers(t *tool.Tool, args []string) {
	PackingOf(t, args)
	if _, err := convert.RepeatOf(args); err != nil {
		t.Usage(err.Error())
	}
}

// RowsOf is the row count -rROWS names, or none where the call names none.
func RowsOf(t *tool.Tool, args []string, none int64) int64 {
	for _, flag := range args {
		if CountsRows(flag) {
			at, err := strconv.ParseInt(flag[2:], 10, 64)
			if err != nil {
				t.Usage("not a row count: " + flag)
			}
			return at
		}
	}
	return none
}

// Files splits the arguments: the files named, each argument that begins
// with a character other than -, and the flags.
func Files(args []string) (files, rest []string) {
	for _, arg := range args {
		if strings.HasPrefix(arg, "-") {
			rest = append(rest, arg)
		} else {
			files = append(files, arg)
		}
	}
	return files, rest
}

// Read is the multi of the structures the call names, read and checked:
// those of the files named, one file after another, else those of
// standard input. A text is every structure in it, one after another, as
// ymxs-merge reads several concatenated (YMXS, doc/tools.md 8.1), and the
// multi is their tunes in that order. A file that fails to read exits 2; a
// text that is not this form, or a structure no player plays, exits 1,
// the file's name before the message where files are named.
//
// A structure that plays, but not as written, produces the warnings of
// YMXS, SPEC.md 6 on standard error and passes: every tool that reads a
// tune reports those, so a fault a writer left in is named where the tune
// is used rather than only where it is checked.
func Read(t *tool.Tool, files []string) ymxs.Multi {
	var tunes []ymxs.Tune
	if len(files) == 0 {
		tunes = tunesOf(t, "", t.Text())
	}
	for _, name := range files {
		read, err := os.ReadFile(name)
		if err != nil {
			t.Wrong(tool.Failed, "cannot read "+name+": "+err.Error())
		}
		tunes = append(tunes, tunesOf(t, name+": ", string(read))...)
	}
	multi := ymxs.Multi{Tunes: tunes}
	t.Warnings(multi)
	return multi
}

// tunesOf is the tunes of every structure in said, each checked, and an
// exit of 1 with the message after named where one is wrong. A text with
// no structure in it is not JSON.
func tunesOf(t *tool.Tool, named, said string) []ymxs.Tune {
	read, err := text.ReadAll(said)
	if err != nil {
		t.Wrong(tool.Wrong, named+err.Error())
	}
	if len(read) == 0 {
		t.Wrong(tool.Wrong, named+"this is not JSON: EOF")
	}
	var tunes []ymxs.Tune
	for _, multi := range read {
		if faults := check.Multi(multi); len(faults) > 0 {
			t.Wrong(tool.Wrong, named+strings.Join(faults, "\n"))
		}
		tunes = append(tunes, multi.Tunes...)
	}
	return tunes
}

// TuneFiles is one tune file a tune, in the multi's order. A multi of
// several tunes is a set, and without -m its rings are chosen for it
// (tools.md 4.7).
func TuneFiles(t *tool.Tool, multi ymxs.Multi, packing Packing,
	said *report.Report) [][]byte {
	var out [][]byte
	if len(multi.Tunes) == 1 || packing.Ring != ymxr.Choose {
		for _, tune := range multi.Tunes {
			out = append(out, TuneFile(t, tune, packing, said))
		}
		return out
	}
	made := make([]schema.Made, len(multi.Tunes))
	written := make([]ymxr.Written, len(multi.Tunes))
	for i, tune := range multi.Tunes {
		one := barred(t, PreparedTune(t, tune, packing.Unit, said), packing, tune.Title)
		// without copies: the set's choice packs with them through the
		// ring it chooses
		packed, err := ymxr.PackPeriod(one.Columns, one.Sources, one.Rate, packing.Unit,
			packing.Multiple, ymxr.Choose, packing.Packers()[:1], said, tune.Title)
		if err != nil {
			t.Wrong(tool.Wrong, err.Error())
		}
		made[i], written[i] = one, packed
	}
	set, err := ymxr.ForSet(written, packing.Packers(), said)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	for i, tune := range multi.Tunes {
		if err := ymxr.Report(said, set[i], ymxr.ChoseForSet); err != nil {
			t.Wrong(tool.Wrong, err.Error())
		}
		row(said, tune, made[i], set[i].File)
		out = append(out, set[i].File)
	}
	if err := ymxr.SaySet(said, set); err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	return out
}

// TuneFile is one tune file: the structure mapped onto the columns and
// packed.
func TuneFile(t *tool.Tool, tune ymxs.Tune, packing Packing,
	said *report.Report) []byte {
	made := barred(t, PreparedTune(t, tune, packing.Unit, said), packing, tune.Title)
	written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate,
		packing.Unit, packing.Multiple, packing.Ring, packing.Packers(), said, tune.Title)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	row(said, tune, made, written.File)
	return written.File
}

// PreparedTune pads a tune to the unit and maps it to the player columns.
func PreparedTune(t *tool.Tool, tune ymxs.Tune, unit int, said *report.Report) schema.Made {
	padded, frames := ymxr.PadToUnit(tune, unit, said)
	made, err := schema.Padded(padded, frames)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	return made
}

// barred is made with the bar column after its other columns where packing
// names it, and otherwise as it is: the columns are packed once as DTX3 for
// the load model to read them (sndh.LoadBar).
func barred(t *tool.Tool, made schema.Made, packing Packing, title string) schema.Made {
	if !packing.Bar {
		return made
	}
	columns := made.Columns
	ring := packing.Ring
	if ring == ymxr.Choose {
		if rings := ymxr.RingsOf(ymxr.Live(columns.Column), len(columns.Column), packing.Unit,
			packing.Multiple); len(rings) > 0 {
			ring = rings[0]
		}
	}
	packed, err := ymxr.PackPeriod(columns, made.Sources, made.Rate, packing.Unit,
		packing.Multiple, ring, []dtx.Packer{st4.Packer{}}, report.Quiet(), title)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	tune, err := ymxr.Read(packed.File)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	column := append(append([][]byte{}, columns.Column...), sndh.LoadBar(tune))
	columns.Column = column
	columns.Effects |= ymxr.Bar
	made.Columns = columns
	return made
}

// row is a tune's row of the report (tools.md 7.3).
func row(said *report.Report, tune ymxs.Tune, made schema.Made, file []byte) {
	said.Row(Title(tune), fmt.Sprintf("%s at %d Hz, %s: %s",
		report.Count(len(ymxs.Rows(tune)), "row", "rows"), made.Rate,
		report.Count(made.Sources.Count(), "source", "sources"),
		report.Count(len(file), "byte", "bytes")))
}

// Title names a tune, and its writer where it has no title.
func Title(tune ymxs.Tune) string {
	if strings.TrimSpace(tune.Title) == "" {
		return "(untitled)"
	}
	return strings.TrimSpace(tune.Title)
}

func number(t *tool.Tool, said, flag string) int {
	at, err := strconv.Atoi(said)
	if err != nil {
		t.Usage("not a number: " + flag)
	}
	return at
}

func decimal(t *tool.Tool, said, flag string) float64 {
	at, err := strconv.ParseFloat(said, 64)
	if err != nil {
		t.Usage("not a number: " + flag)
	}
	return at
}

// SndhOf is the SNDH file of the multi, as the flags ask for it: every
// tune a subtune, 1 upward in the multi's order, behind one core. The
// title, the composer and the writer are the first tune's unless -t, -c
// and -w name others, the writer the CONV tag's text, and a tune's title
// names its subtune where the multi has several.
func SndhOf(t *tool.Tool, multi ymxs.Multi, args []string,
	said *report.Report) []byte {
	return SndhWithPacker(t, multi, args, said, nil)
}

// Warn writes the warnings of file, an SNDH file, or of prg around it where
// prg is not nil (sndh.Warnings), on standard error after the tool's name
// and "warning: ", as YMXS's warnings are (tools.md 7.2).
func Warn(t *tool.Tool, file, prg []byte) {
	warnings, err := sndh.Warnings(file, prg)
	if err != nil {
		return
	}
	for _, one := range warnings {
		fmt.Fprintln(os.Stderr, t.Named()+": warning: "+one)
	}
}

// SndhWithPacker writes the same SNDH with the supplied plain packer.
func SndhWithPacker(t *tool.Tool, multi ymxs.Multi, args []string, said *report.Report,
	plain dtx.Packer) []byte {
	options := sndh.Options{Asked: AskedOf(t, args), Link: true, Fill: FillOf(t, args)}
	title, composer, writer := "", "", ""
	for _, flag := range args {
		switch {
		case flag == Raster:
			options.Monitor = true
		case flag == "-lean":
			options.Lean = true
		case flag == "-lazy" || Restores(flag):
			// the claims filled in, read by FillOf below
		case flag == "-carried":
			options.Link = false
		case flag == "-callbacks":
			options.Callbacks = true
		case flag == "-buffered" || strings.HasPrefix(flag, "-fill"):
			// -fill, a flag of ymxs-to-prg, fills a ring of a buffered core
			options.Buffered = true
		case flag == "-pcrel":
			options.Ticks = sndh.Pcrel
		case flag == "-abs":
			options.Ticks = sndh.Absolute
		case flag == "-vbl" || flag == "-tc":
			// the clock asked for, read by AskedOf below
		case strings.HasPrefix(flag, "-copies") || strings.HasPrefix(flag, "-cap") ||
			strings.HasPrefix(flag, ymxr.PeriodFlag):
		case strings.HasPrefix(flag, "-t"):
			title = flag[2:]
		case strings.HasPrefix(flag, "-c"):
			composer = flag[2:]
		case strings.HasPrefix(flag, "-w"):
			writer = flag[2:]
		}
	}
	first := multi.Tunes[0]
	if title == "" {
		title = Title(first)
	}
	if composer == "" {
		// COMM names who made the music: the first tune's author, or its
		// composer where it records no author
		made := first.Author
		if strings.TrimSpace(made) == "" {
			made = first.Composer
		}
		composer = strings.TrimSpace(made)
	}
	if writer == "" && strings.TrimSpace(first.Writer) != "" {
		writer = strings.TrimSpace(first.Writer)
	}
	options.Title = title
	options.Composer = composer
	options.Converter = writer
	var names []string
	for _, tune := range multi.Tunes {
		names = append(names, Title(tune))
	}
	packing := PackingOf(t, args)
	packing.plain = plain
	tunes := TuneFiles(t, multi, packing, said)
	if len(tunes) > 1 {
		options.Names = names
	}
	file, err := sndh.Of(tunes, options)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	return file
}
