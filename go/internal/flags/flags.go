// Package flags has what the tools share that read a YMXS file: their flags,
// the read of the structure, and the conversion to tune files (doc/ymxs.md).
//
// A structure with several tunes is a set. Each tune becomes a tune file, and
// package sndh puts these behind one core as subtunes.
package flags

import (
	"bytes"
	"errors"
	"fmt"
	"io/fs"
	"os"
	"slices"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/dtx/go/st4"
	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/text"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/convert"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Packing has the settings of the packer: the unit, the multiple of the
// period, the size of the ring, whether and how long to search for copies,
// the DTX variant with its limits, whether the table gets the bar column, when
// the volumes of a sample share one source, and the bytes of the lookups that
// the player then needs. Plain, if it is set, is the packer for the columns
// without copies in place of the default.
type Packing struct {
	Unit     int
	Multiple int
	Ring     int
	Copies   bool
	Seconds  float64
	Variant  ymxr.Variant
	Bar      bool
	Share    schema.ShareWhen
	Lookups  int
	Plain    dtx.Packer
}

// Bar is the flag for the bar column (SPEC.md 1.13).
const Bar = "-perf"

// Share is the flag for one source for a sample that plays at several
// volumes, and Separate the one for a separate source for each (schema.Share).
// By default this depends on the number of bytes.
const (
	Share    = "-share"
	Separate = "-separate"
)

// Unit is the default unit of a table, except for DTX7 (ymxr.Variant.Unit).
const Unit = 2

// PackingFlags has the flags for the packer.
var PackingFlags = []string{"-k", "-m", "-copies", "-dtx3", "-dtx4", "-dtx5", "-dtx6",
	"-dtx7", ymxr.PairsFlag, ymxr.ExtraFlag, "-cap", ymxr.DepthFlag, ymxr.PeriodFlag, Bar,
	Share, Separate}

// Tags has the flags of ymxs-to-sndh for the tags, for the choice of the
// core, and for the clock.
var Tags = []string{"-t", "-c", "-w", Raster, "-lean", "-pcrel", "-abs", "-callbacks",
	"-buffered", "-vbl", "-tc"}

// Fill is the flag for a program that fills a ring. -fill is for
// sndh.FillFrames frames ahead, and -fillN for a ring of N bytes. -fillNf is
// for N frames ahead: the ring then has N + 1 slots of the largest size in
// the subtunes (sndh.LargestSlot).
var Fill = []string{"-fill"}

// FillFrames is the end of -fillNf, a ring for N frames ahead.
const FillFrames = "f"

// FillOfRing returns the ring in the -fill flag: a number of bytes, or -N for
// N frames ahead, or 0 without the flag. A number that cannot be read is an
// error in the call (exit 2).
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
		at, err := ymxr.Number(n)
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

// Rows is the flag for the number of rows after which a program stops.
var Rows = []string{"-r"}

// Links has the flag for a complete core. By default the core is linked.
var Links = []string{"-carried"}

// Fills has the flags that add claims for the implicit timers (doc/claims.md
// 4.3): -lazy, and -restoreG with G frames, which can be left out. These are
// flags of ymxr-bind, of the two tools that write SNDH files and of the two
// that write programs.
var Fills = []string{"-lazy", restore}

// Host is the flag with which ymxr-sndh writes a host player, and ymxr-bind a
// host tune (doc/BINARIES.md 7).
var Host = []string{"-host"}

// HostOf reports whether args has -host. This flag does not have a value, and
// it cannot be used with the flags for the tags.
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

var (
	// Banks is the flag of ymxr-sndh for a resident bank. -bankN writes the
	// source tables that N or more of the tunes use.
	Banks = []string{"-bank"}
	// Uses is the flag -useFILE, in which FILE is the bank for a host player
	// or a host tune.
	Uses = []string{"-use"}
)

// BankOf returns the N of -bankN, or sndh.BankLeast if the flag has no N. It
// returns 0 if the call does not have the flag. A bank only has source tables,
// so any other flag in the same call is an error.
func BankOf(t *tool.Tool, args []string) int {
	least := 0
	for _, flag := range args {
		if !strings.HasPrefix(flag, Banks[0]) {
			continue
		}
		least = sndh.BankLeast
		if n := flag[len(Banks[0]):]; n != "" {
			at, err := ymxr.Number(n)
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

// UseOf reads the bank in FILE of -useFILE, and returns nil without the flag.
// host reports whether the call has -host. Without that the flag is an error,
// since only a host player and a host tune can use a bank.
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
			t.Wrong(tool.Failed, "cannot read "+name+": "+Reason(err))
		}
		if bank, err = sndh.ReadBank(file); err != nil {
			t.Wrong(tool.Wrong, name+": "+err.Error())
		}
	}
	return bank
}

// restore is the flag -restoreG without its G.
const restore = "-restore"

// Restores reports whether flag is -restoreG. It begins with -r too, but it
// belongs to FillOf.
func Restores(flag string) bool {
	return strings.HasPrefix(flag, restore)
}

// Raster is the flag for the core with the raster monitor, which shows the
// time of the ticks.
const Raster = "-raster"

// CountsRows reports whether flag is -rROWS: it begins with -r, but it is not
// -restoreG or Raster.
func CountsRows(flag string) bool {
	return strings.HasPrefix(flag, "-r") && !Restores(flag) && flag != Raster
}

// FillOf returns the claims to add according to the flags: -lazy, and
// -restoreG with its number of frames. That is ymxr.Gap if G is left out.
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
			gap, err := ymxr.Number(g)
			if len(g) > 9 || err != nil || strings.TrimLeft(g, "0123456789") != "" {
				t.Usage("not a gap of frames: " + flag)
			}
			fill.Gap = gap
		}
	}
	return fill
}

// Clocks has the flags for the clock of a program. -vbl and -tc replace the
// clock of the file. With -pal the program plays from the VBL on a colour
// display at 50 Hz, and from a timer on others.
var Clocks = []string{"-vbl", "-tc", "-pal"}

// AskedOf returns the clock that -vbl or -tc selects. It is an error to pass
// both (exit 2).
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

// PalOf reports whether -pal is passed. The program then looks at the display
// when it starts a subtune (BINARIES.md 4.7). It is an error to pass two of
// -vbl, -tc and -pal (exit 2). The message has the first two in this order.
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

// PackingOf returns the settings of the packer according to the flags.
func PackingOf(t *tool.Tool, args []string) Packing {
	variant, err := ymxr.VariantOf(args)
	if err != nil {
		t.Usage(err.Error())
	}
	out := Packing{Unit: variant.Unit(), Multiple: 1, Ring: ymxr.Choose, Variant: variant,
		Lookups: lookupsOf(args)}
	for _, flag := range args {
		switch {
		case flag == Bar:
			out.Bar = true
		case flag == Share:
			out.Share = schema.ShareAlways
		case flag == Separate:
			out.Share = schema.ShareNever
		case strings.HasPrefix(flag, "-copies"):
			out.Copies, out.Seconds = true, 0
			if len(flag) > 7 {
				out.Seconds = decimal(t, flag[7:], flag)
			}
		case strings.HasPrefix(flag, "-k"):
			out.Unit = number(t, flag[2:], flag)
			if err := variant.CheckUnit(out.Unit); err != nil {
				t.Usage(err.Error())
			}
		case strings.HasPrefix(flag, "-m"):
			out.Ring = number(t, flag[2:], flag)
		case strings.HasPrefix(flag, ymxr.PeriodFlag):
			out.Multiple = number(t, flag[len(ymxr.PeriodFlag):], flag)
			if !ymxr.IsMultiple(out.Multiple) {
				t.Usage(fmt.Sprintf("the period multiple is 1, 2 or 4, not %d", out.Multiple))
			}
		}
	}
	if err := variant.CheckFlags(args); err != nil {
		t.Usage(err.Error())
	}
	return out
}

// CheckPairs ends the tool if -pairs is passed for this number of tunes and it
// is not one: several tunes share a state block (ymxr.Variant).
func CheckPairs(t *tool.Tool, args []string, tunes int) {
	if tunes != 1 && slices.Contains(args, ymxr.PairsFlag) {
		t.Usage(fmt.Sprintf("%s is for one tune, and the call has %d", ymxr.PairsFlag, tunes))
	}
}

// lookupsOf returns the number of bytes by which the player of these flags is
// larger with transformations. For a tune file it is that of the player that
// is linked for it, which is the default.
func lookupsOf(args []string) int {
	out := schema.ShareLookups
	buffered := slices.ContainsFunc(args, func(flag string) bool {
		return flag == "-buffered" || strings.HasPrefix(flag, Fill[0])
	})
	carried := slices.Contains(args, "-carried")
	if buffered {
		out += schema.ShareBuffered
	}
	if carried {
		out += schema.ShareCarried
	}
	if buffered && carried {
		out += schema.ShareBoth
	}
	return out
}

// Packers returns the packers for a live column. By default there is one,
// which does not use copies. With -copies there is another that does, and the
// smaller result is used. For DTX4 to DTX7 the packer is that of the variant.
// If Plain is a Maat, it gets the variant of the call.
func (p Packing) Packers() []dtx.Packer {
	packers := ymxr.PackersOf(p.Variant, p.Copies, p.Seconds)
	if p.Plain != nil {
		packers[0] = p.Plain
	}
	if maat, ok := packers[0].(ymxr.Maat); ok {
		maat.Variant = p.Variant
		packers[0] = maat
	}
	return packers
}

// shared returns the settings for a call with this number of tunes. Several
// tunes share a state block, so -pairs is only for a call with one
// (ymxr.Variant).
func (p Packing) shared(tunes int) Packing {
	p.Variant.Pairs = p.Variant.Pairs && tunes == 1
	return p
}

// Dumps has the flags of ym-to-ymxr. Those for the bar column and for one
// source at several volumes are flags of the tools that read a structure.
var Dumps = []string{"-k", "-m", "-copies", "-r", "-dtx3", "-dtx4", "-dtx5", "-dtx6", "-dtx7",
	ymxr.PairsFlag, ymxr.ExtraFlag, "-cap", ymxr.DepthFlag, ymxr.PeriodFlag}

// valued has the flags with a value directly after the name. Any other flag is
// compared in full, so -leanx is not -lean.
var valued = []string{"-k", "-m", "-copies", "-cap", ymxr.DepthFlag, ymxr.PeriodFlag,
	ymxr.ExtraFlag, "-t", "-c", "-w", "-r", restore, "-bank", "-use", "-fill", "-note"}

// Only checks that every argument is a flag of the tool. Another flag or the
// name of a file is an error (exit 2). A flag that begins with -dtx is not a
// ymxr.DepthFlag, so -dtx8 is such an error. -raster and -restore are other
// flags than -rROWS.
func Only(t *tool.Tool, args []string, reads ...[]string) {
	for _, flag := range args {
		read := false
		for _, set := range reads {
			for _, one := range set {
				if flag == one || slices.Contains(valued, one) && strings.HasPrefix(flag, one) &&
					(one != ymxr.DepthFlag || ymxr.IsDepth(flag)) &&
					(one != Rows[0] || CountsRows(flag)) {
					read = true
				}
			}
		}
		if !read {
			t.Usage("not a flag of the tool: " + flag)
		}
	}
}

// Numbers reads all flags with a number, so that an error in one of them ends
// the tool with exit 2 before it reads standard input.
func Numbers(t *tool.Tool, args []string) {
	PackingOf(t, args)
	if _, err := convert.RepeatOf(args); err != nil {
		t.Usage(err.Error())
	}
}

// RowsOf returns the number of rows in the last -rROWS, or none if the flag is
// not passed.
func RowsOf(t *tool.Tool, args []string, none int64) int64 {
	rows := none
	for _, flag := range args {
		if CountsRows(flag) {
			at, err := strconv.ParseInt(flag[2:], 10, 64)
			if err != nil {
				t.Usage("not a row count: " + flag)
			}
			rows = at
		}
	}
	return rows
}

// Files splits the arguments into files and flags. A flag begins with -.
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

// Read reads the structures of the call and checks them. They come from the
// files, one after another, or from standard input if there are no files. A
// file can have several structures after each other, as for ymxs-merge (YMXS,
// doc/tools.md 8.1). The result has all their tunes in this order.
//
// A file that cannot be read ends the tool with exit 2. A file that is not
// UTF-8 or not a structure, or a structure that cannot be played, ends it with exit 1. The
// name of the file comes before the message.
//
// The warnings of YMXS go to standard error (YMXS, SPEC.md 6). They are for a
// structure that can be played, but not exactly as it is written. Every tool
// that reads a tune prints them, because many people never run the check.
//
// With -unheard the tunes are those without the periods of silent voices, and
// so are the warnings (YMXS, doc/tools.md 3.9).
func Read(t *tool.Tool, files []string) ymxs.Multi {
	var tunes []ymxs.Tune
	if len(files) == 0 {
		tunes = tunesOf(t, "", t.Text())
	}
	for _, name := range files {
		read, err := os.ReadFile(name)
		if err != nil {
			t.Wrong(tool.Failed, "cannot read "+name+": "+Reason(err))
		}
		said, err := text.Decoded(read)
		if err != nil {
			t.Wrong(tool.Wrong, name+": "+err.Error())
		}
		tunes = append(tunes, tunesOf(t, name+": ", said)...)
	}
	multi := t.Heard(ymxs.Multi{Tunes: tunes})
	t.Warnings(multi)
	return multi
}

// tunesOf returns the tunes of all structures in a text, after a check of
// each. If one is wrong, the tool ends with exit 1, and the message begins
// with named. An empty text is not JSON.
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

// TuneFiles returns a tune file for each tune, in the same order. For a set
// without -m, the size of the ring is chosen for all tunes together (tools.md
// 4.7). A Plan in the place of the packer ends the program here.
func TuneFiles(t *tool.Tool, multi ymxs.Multi, packing Packing,
	said *report.Report) [][]byte {
	packing = packing.shared(len(multi.Tunes))
	if plan, ok := packing.Plain.(Plan); ok {
		if err := plan(t, multi, packing); err != nil {
			t.Wrong(tool.Failed, err.Error())
		}
		os.Exit(tool.Done)
	}
	tunes := Shared(multi.Tunes, packing, said)
	var out [][]byte
	if len(tunes) == 1 || packing.Ring != ymxr.Choose {
		for i, tune := range tunes {
			out = append(out, tuneFile(t, tune, packing, said, Numbered(tunes, i)))
		}
		return out
	}
	made := make([]schema.Made, len(tunes))
	written := make([]ymxr.Written, len(tunes))
	for i, tune := range tunes {
		number := Numbered(tunes, i)
		one := Barred(t, warned(t, PreparedTune(t, tune, packing, said, number), number),
			packing, tune.Metadata.Title, number)
		// Without copies here. They depend on the size of the ring, which is
		// chosen after this, and then the tunes are packed again.
		packed, err := ymxr.PackPeriod(one.Columns, one.Sources, one.Rate, packing.Unit,
			packing.Multiple, ymxr.Choose, packing.Packers()[:1], said, tune.Metadata.Title)
		if err != nil {
			t.Wrong(tool.Wrong, number+err.Error())
		}
		made[i], written[i] = one, packed
	}
	set, err := ymxr.ForSet(written, packing.Packers(), said)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	for i, tune := range tunes {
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

// Numbered returns the number of tune i, for a message about it. It is empty
// for a call with one tune (tools.md 7.1, 7.2).
func Numbered(tunes []ymxs.Tune, i int) string {
	if len(tunes) == 1 {
		return ""
	}
	return fmt.Sprintf("tune %d: ", i+1)
}

// warned prints the warnings about made, each after number, and returns made.
func warned(t *tool.Tool, made schema.Made, number string) schema.Made {
	for _, one := range made.Warnings {
		fmt.Fprintln(os.Stderr, t.Named()+": warning: "+number+one)
	}
	return made
}

// tuneFile returns a tune file for one tune: its columns, packed. Each
// message about the tune begins with number.
func tuneFile(t *tool.Tool, tune ymxs.Tune, packing Packing, said *report.Report,
	number string) []byte {
	made := Barred(t, warned(t, PreparedTune(t, tune, packing, said, number), number), packing,
		tune.Metadata.Title, number)
	written, err := ymxr.WritePeriod(made.Columns, made.Sources, made.Rate,
		packing.Unit, packing.Multiple, packing.Ring, packing.Packers(), said, tune.Metadata.Title)
	if err != nil {
		t.Wrong(tool.Wrong, number+err.Error())
	}
	row(said, tune, made, written.File)
	return written.File
}

// Shared returns the tunes of a call, in which a sample that is another one at
// a different volume is replaced by that one. By default this depends on the
// number of bytes of all tunes together (schema.ShareSaves).
func Shared(tunes []ymxs.Tune, packing Packing, said *report.Report) []ymxs.Tune {
	if packing.Share == schema.ShareNever {
		return tunes
	}
	shared, replaced := make([]ymxs.Tune, len(tunes)), 0
	for i, tune := range tunes {
		made, n := schema.Share(tune)
		shared[i] = made
		replaced += n
	}
	if packing.Share == schema.ShareSmaller {
		if replaced == 0 {
			return tunes
		}
		if !schema.ShareSaves(tunes, shared, packing.Lookups) {
			said.Say(fmt.Sprintf("the samples: %d kept, because using another one at its"+
				" volume needs more bytes", replaced))
			return tunes
		}
	}
	said.Say(fmt.Sprintf("the samples: %d replaced by another one at its volume", replaced))
	return shared
}

// PreparedTune adds rows until the length fits the unit, and converts the
// tune to columns. An error, and each note about the added rows, begins with
// number.
func PreparedTune(t *tool.Tool, tune ymxs.Tune, packing Packing,
	said *report.Report, number string) schema.Made {
	padded, frames := ymxr.PadNumbered(tune, packing.Unit, said, number)
	made, err := schema.Padded(padded, frames)
	if err != nil {
		t.Wrong(tool.Wrong, number+err.Error())
	}
	return made
}

// Barred returns made with the bar column added if the settings have it. The
// load model reads a tune file, so the columns are first packed as DTX3 for
// it (sndh.LoadBar). An error begins with number.
func Barred(t *tool.Tool, made schema.Made, packing Packing, title, number string) schema.Made {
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
		t.Wrong(tool.Wrong, number+err.Error())
	}
	tune, err := ymxr.Read(packed.File)
	if err != nil {
		t.Wrong(tool.Wrong, number+err.Error())
	}
	column := append(append([][]byte{}, columns.Column...), sndh.LoadBar(tune))
	columns.Column = column
	columns.Effects |= ymxr.Bar
	made.Columns = columns
	return made
}

// row prints the row of a tune in the report (tools.md 7.3).
func row(said *report.Report, tune ymxs.Tune, made schema.Made, file []byte) {
	said.Row(Title(tune), fmt.Sprintf("%s at %d Hz, %s: %s",
		report.Count(len(ymxs.Rows(tune)), "row", "rows"), made.Rate,
		report.Count(made.Sources.Count(), "source", "sources"),
		report.Count(len(file), "byte", "bytes")))
}

// Title returns the title of a tune without the characters below a space
// (tools.md 4.6), or "(untitled)". In a multi file and in an SNDH file a zero
// byte ends a name.
func Title(tune ymxs.Tune) string {
	title := ymxr.Strip(strings.Map(func(one rune) rune {
		if one < ' ' {
			return -1
		}
		return one
	}, tune.Metadata.Title))
	if title == "" {
		return "(untitled)"
	}
	return title
}

func number(t *tool.Tool, said, flag string) int {
	at, err := ymxr.Number(said)
	if err != nil {
		t.Usage("not a number: " + flag)
	}
	return at
}

func decimal(t *tool.Tool, said, flag string) float64 {
	at, err := ymxr.Decimal(said)
	if err != nil {
		t.Usage("not a number: " + flag)
	}
	return at
}

// Reason returns the reason why a file cannot be read, for a message that has
// the name of the file. The error of package os has the call and the name
// before the reason.
func Reason(err error) string {
	var at *fs.PathError
	if errors.As(err, &at) {
		return at.Err.Error()
	}
	return err.Error()
}

// ToTune is the end of the message of NoStructure for a tool that needs a tune
// file.
const ToTune = "ymxs-to-ymxr makes a tune file from it"

// NoStructure ends the tool with exit code 1 if the file is a YMXS structure
// (doc/tools.md 3.9). file is the name of the file, or empty for standard
// input, and instead is the end of the message, with the tool for a structure.
func NoStructure(t *tool.Tool, file string, data []byte, instead string) {
	if !IsStructure(data) {
		return
	}
	if file != "" {
		file += ": "
	}
	t.Wrong(tool.Wrong, file+"this is a YMXS structure: "+instead)
}

// IsStructure reports whether the data begins as JSON and has the string
// "ymxs", the format of a structure.
func IsStructure(data []byte) bool {
	data = bytes.TrimLeft(bytes.TrimPrefix(data, []byte("\xEF\xBB\xBF")), " \t\r\n")
	return bytes.HasPrefix(data, []byte("{")) && bytes.Contains(data, []byte(`"ymxs"`))
}

// Ended ends the tool with this error of a file that it makes. The exit code
// is 2 if a core cannot be read, and otherwise 1.
func Ended(t *tool.Tool, err error) {
	var unread binaries.Unread
	if errors.As(err, &unread) {
		t.Wrong(tool.Failed, err.Error())
	}
	t.Wrong(tool.Wrong, err.Error())
}

// Warn prints the warnings for an SNDH file, or for the program prg with this
// file in it if prg is not nil (sndh.Warnings). They go to standard error,
// after the name of the tool and "warning: ", as YMXS does (tools.md 7.2).
func Warn(t *tool.Tool, file, prg []byte) {
	warnings, err := sndh.Warnings(file, prg)
	if err != nil {
		return
	}
	Print(t, warnings)
}

// Print prints each warning on standard error, after the name of the tool.
func Print(t *tool.Tool, warnings []string) {
	for _, one := range warnings {
		fmt.Fprintln(os.Stderr, t.Named()+": warning: "+one)
	}
}

// SndhWithPacker returns the SNDH file for these tunes, according to the flags.
// Every tune is a subtune, in the same order, behind one core. The title, the
// composer and the converter come from -t, -c and -w, or else from the first
// tune. With several tunes, the title of each is the name of its subtune. plain
// is the packer for the columns without copies, or nil for the default. If the
// file is for a program, the tunes can select the lean ticks (sndh.LeanBy).
func SndhWithPacker(t *tool.Tool, multi ymxs.Multi, args []string, said *report.Report,
	plain dtx.Packer, program bool) []byte {
	options := sndh.Options{Asked: AskedOf(t, args), Link: true, Fill: FillOf(t, args)}
	title, composer, writer := "", "", ""
	for _, flag := range args {
		switch {
		case flag == Raster:
			options.Monitor = true
		case flag == "-lean":
			options.Lean = true
		case flag == "-lazy" || Restores(flag):
			// the claims, which FillOf reads below
		case flag == "-carried":
			options.Link = false
		case flag == "-callbacks":
			options.Callbacks = true
		case flag == "-buffered" || strings.HasPrefix(flag, "-fill"):
			// -fill is a flag of ymxs-to-prg, and fills the ring of a
			// buffered core
			options.Buffered = true
		case flag == "-pcrel":
			options.Ticks = sndh.Pcrel
		case flag == "-abs":
			options.Ticks = sndh.Absolute
		case flag == "-vbl" || flag == "-tc":
			// the clock, which AskedOf reads below
		case strings.HasPrefix(flag, "-copies") || strings.HasPrefix(flag, "-cap") ||
			strings.HasPrefix(flag, ymxr.PeriodFlag):
		case strings.HasPrefix(flag, "-t"):
			title = ymxr.Strip(flag[2:])
		case strings.HasPrefix(flag, "-c"):
			composer = ymxr.Strip(flag[2:])
		case strings.HasPrefix(flag, "-w"):
			writer = ymxr.Strip(flag[2:])
		}
	}
	first := multi.Tunes[0]
	if title == "" {
		title = Title(first)
	}
	if composer == "" {
		// COMM is for the person who made the music: the author of the first
		// tune, or its composer if it does not have an author that a tag can
		// have
		made := first.Metadata.Author
		if ymxr.Strip(sndh.Clean(made)) == "" {
			made = first.Metadata.Composer
		}
		composer = ymxr.Strip(made)
	}
	if writer == "" && ymxr.Strip(first.Metadata.Writer) != "" {
		writer = ymxr.Strip(first.Metadata.Writer)
	}
	options.Title = title
	options.Composer = composer
	options.Converter = writer
	var names []string
	for _, tune := range multi.Tunes {
		names = append(names, Title(tune))
	}
	packing := PackingOf(t, args)
	CheckPairs(t, args, len(multi.Tunes))
	packing.Plain = plain
	// a file of one tune has the player for that tune alone, so -pairs is the
	// default
	packing.Variant.Pairs = packing.Variant.DTX == dtx.DTX7
	tunes := TuneFiles(t, multi, packing, said)
	options.Lean = options.Lean || program && !options.Buffered && sndh.LeanBy(tunes) != ""
	options.Program = program
	if len(tunes) > 1 {
		options.Names = names
	}
	file, err := sndh.Of(tunes, options)
	if err != nil {
		Ended(t, err)
	}
	Print(t, sndh.TagWarnings(options))
	return file
}
