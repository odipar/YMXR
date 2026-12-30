// Package ymxrbind is the tool ymxr-bind: cmd/ymxr-bind runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrbind

import (
	"fmt"
	"os"
	"strings"

	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

func Main() {
	help.Of("ymxr-bind", os.Args[1:])
	// -silent, -help, -host, -useFILE, -lazy and -restoreG are the only flags,
	// and any other argument is an error
	t, args := tool.Of("ymxr-bind", os.Args[1:],
		append(append(append([]string(nil), flags.Fills...), flags.Host...), flags.Uses...)...)
	flags.Only(t, args, flags.Fills, flags.Host, flags.Uses)
	host := flags.HostOf(t, args)
	fill := flags.FillOf(t, args)
	bank := flags.UseOf(t, args, host)
	said := report.Of(t.Reports())
	tune := t.Bytes()
	flags.NoStructure(t, "", tune, flags.ToTune)
	if ymxr.IsMulti(tune) {
		t.Wrong(tool.Wrong, "this is a multi file of several tunes, and a bound tune is"+
			" one tune: ymxr-sndh reads a multi file")
	}
	read(said, tune)
	bind := sndh.BoundFilled
	if host {
		bind = func(tune []byte, fill ymxr.Fill) ([]byte, error) {
			return sndh.HostTuneOf(tune, fill, bank)
		}
	}
	bound, err := bind(tune, fill)
	if err != nil {
		t.Wrong(tool.Wrong, err.Error())
	}
	if host {
		loaded(said, tune, bound)
	} else {
		bound_(said, tune, bound)
	}
	t.Report(report.Count(len(bound), "byte", "bytes"))
	t.WriteBytes(bound)
}

// read reports what the tune file is.
func read(said *report.Report, tune []byte) {
	if !said.Says() {
		return
	}
	file, err := ymxr.Read(tune)
	if err != nil {
		return
	}
	said.Say("the tune file: " + report.Count(len(tune), "byte", "bytes"))
	said.Row("the table", trace.Said(file.Table))
	said.Row("the frame rate", fmt.Sprintf("%d Hz", file.FrameRate))
	said.Row("the sources", fmt.Sprintf("%d", len(file.Sources)))
}

// bound_ reports the bound tune, and what the player needs from its host.
func bound_(said *report.Report, tune, bound []byte) {
	if !said.Says() {
		return
	}
	file, err := ymxr.Read(tune)
	if err != nil {
		return
	}
	state := ymxr.GetLong(bound, sndh.StateAt)
	image := ymxr.GetLong(bound, sndh.ImageAt)
	// The sources are between their first table and the image. The image ends
	// at the transformation block if there is one, and otherwise at the end
	// of the file (BINARIES.md 1.3). The version of the bound tune determines
	// whether its header has the offset of the block, and not that of the tune
	// file: a tune of version 12 to 16 without mappings and cuts becomes a
	// bound tune of version 9, one of version 17 one of version 12, and one of
	// version 18 one of version 13.
	sources := len(file.Sources)
	block := 0
	if ymxr.GetWord(bound, 4) >= ymxr.Version {
		block = ymxr.GetLong(bound, sndh.BoundTransformationsAt)
	}
	ends := len(bound)
	if block > 0 {
		ends = block
	}
	said.Say("bound: DTX's reader for the table in place of the table")
	said.Row("the reader's image", fmt.Sprintf("at %d, %s", image,
		report.Count(ends-image, "byte", "bytes")))
	if sources > 0 {
		first := ymxr.GetLong(bound, sndh.BoundIndex(ymxr.GetWord(bound, 4))) &^ ymxr.Counted
		said.Row("the source tables", fmt.Sprintf("%d of %s", sources,
			report.Count(image-first, "byte", "bytes")))
	}
	if block > 0 {
		said.Row("the transformations", fmt.Sprintf("at %d, %d of %s", block,
			len(file.Transformations), report.Count(len(bound)-block, "byte", "bytes")))
	}
	if bound[sndh.SyncAt]&sndh.ClaimMark != 0 {
		at := sndh.BoundIndex(ymxr.GetWord(bound, 4)) + 4*sources
		init := int(bound[at+2])
		claims := ""
		if init != 0 {
			claims = ", the claims at init of " + effects(init)
		}
		said.Row("the claim list", fmt.Sprintf("at %d, %s%s", at,
			report.Count(ymxr.GetWord(bound, at), "entry", "entries"), claims))
	}
	if ymxr.HasPitch(file.Effects) {
		at := ymxr.GetLong(bound, sndh.BoundPitchAt)
		said.Row("the pitch block", fmt.Sprintf("at %d, %s, and %s in the state block", at,
			report.Count(ymxr.GetWord(bound, at+sndh.PitchSizeAt), "byte", "bytes"),
			report.Count(file.Pitch.Room(file.Sources, ymxr.HasPitchCuts(file.Effects)), "byte",
				"bytes")))
	}
	said.Row("the state block", report.Count(state, "byte", "bytes")+
		", which the host finds the workspace for")
	said.Row("in all", fmt.Sprintf("%s, %d over the tune file",
		report.Count(len(bound), "byte", "bytes"), len(bound)-len(tune)))
}

// loaded reports the parts of a host tune, and what its player needs from its
// host.
func loaded(said *report.Report, tune, host []byte) {
	if !said.Says() {
		return
	}
	near := ymxr.GetLong(host, sndh.HostNearAt)
	table := ymxr.GetLong(host, sndh.HostTuneTableAt)
	block := ymxr.GetLong(host, sndh.HostTransformationsAt)
	ends := len(host)
	if block > 0 {
		ends = block
	}
	said.Say("bound: a host tune, without the reader")
	said.Row("the reader it needs", fmt.Sprintf("DTX%d at unit %d, a period of %s",
		host[sndh.HostVariantAt], host[sndh.HostUnitAt],
		report.Count(ymxr.GetWord(host, sndh.HostPeriodAt), "row", "rows")))
	head, need, listed := sndh.HostBanked(host)
	said.Row("the near part", fmt.Sprintf("at %d, %s", head,
		report.Count(near, "byte", "bytes")))
	if listed > 0 {
		said.Row("the resident bank", fmt.Sprintf("%s of it, %s",
			report.Count(listed, "source table", "source tables"),
			report.Count(need-near, "byte", "bytes")))
	}
	said.Row("the packed table", fmt.Sprintf("at %d, %s", table,
		report.Count(ends-table, "byte", "bytes")))
	if block > 0 {
		said.Row("the transformations", fmt.Sprintf("at %d, %s", block,
			report.Count(len(host)-block, "byte", "bytes")))
	}
	said.Row("the workspace", report.Count(ymxr.GetLong(host, sndh.HostMemoryAt), "byte",
		"bytes")+", and those of the player")
	said.Row("in all", fmt.Sprintf("%s, %d over the tune file",
		report.Count(len(host), "byte", "bytes"), len(host)-len(tune)))
}

// effects returns the effects in bits, bit i for effect i, as a list in
// words.
func effects(bits int) string {
	var named []string
	for i := 0; i < 4; i++ {
		if bits&(1<<i) != 0 {
			named = append(named, fmt.Sprint(i))
		}
	}
	if len(named) == 1 {
		return "effect " + named[0]
	}
	return "effects " + strings.Join(named, ", ")
}
