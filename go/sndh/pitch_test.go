package sndh_test

// These tests play Pitched of the package built, a tune of version 17 with
// pitch sources on three timers, and PitchedCut, which also has mappings and
// cuts. PitchTest in the Java tree does the same.

import (
	"fmt"
	"reflect"
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/built"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

func pitchFile(t *testing.T, columns ymxr.Columns) []byte {
	t.Helper()
	file, err := built.PitchFile(columns)
	if err != nil {
		t.Fatal(err)
	}
	return file
}

func pitchTune(t *testing.T, columns ymxr.Columns) ymxr.File {
	t.Helper()
	tune, err := ymxr.Read(pitchFile(t, columns))
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// pitchLoad returns a tune of four rows with a pitch source of these rows on
// Timer A, with a prescaler of 4. Its three levels have the periods 1,000, 500
// and 495.
func pitchLoad(t *testing.T, target, count int, rows []byte) ymxr.File {
	t.Helper()
	c := make([][]byte, ymxr.C+ymxr.PitchColumns)
	for i := range c {
		c[i] = make([]byte, 4)
	}
	c[ymxr.Effect][0] = byte(0x80 | target)
	c[ymxr.Effect+1][0] = 0x81
	c[ymxr.Effect+2][0] = 0x80 | ymxr.TimerReset | ymxr.PlaceReset | 1
	c[ymxr.Effect+3][0] = byte(count)
	c[ymxr.C+4][0] = ymxr.NoteSet | ymxr.NoteCoarse
	scale := ymxr.Scale{Period: 1000 << 16, Entries: 300, Octave: 256}
	out, err := ymxr.Pack(ymxr.Columns{Column: c, Effects: 1 | ymxr.Pitches,
		Pitch: ymxr.Pitch{Scales: [2]ymxr.Scale{scale, scale},
			Pairs:   []ymxr.PitchPair{{Effect: 0, Source: 1, Target: target, Levels: 3}},
			Lists:   [][]int{{0}},
			Detunes: [][]int{{0, 256, 260}}}},
		ymxr.Passed([]ymxr.Source{ymxr.SourceOf(ymxr.SID, 0, rows, 0)}), 50, 1, 256,
		ymxr.Plain(), report.Quiet(), "load")
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(out.File)
	if err != nil {
		t.Fatal(err)
	}
	return tune
}

// pitchCore returns the core with the lookup for bound tunes to version 12.
func pitchCore(t *testing.T) []byte {
	t.Helper()
	core, err := binaries.Read(binaries.Named(false, false, true, false, true, false, false))
	if err != nil {
		t.Fatal(err)
	}
	ymxr.PutWord(core, 18, ymxr.BoundPitch)
	return core
}

// sameTune compares a bound tune with the tune file that it is for: the
// effects, the table, the sources, the cuts and the pitch block.
func sameTune(t *testing.T, bound, tune ymxr.File) {
	t.Helper()
	// a tune file of version 17 has a claim list, which is empty here
	if bound.Version != ymxr.BoundPitch || bound.Effects != tune.Effects&^ymxr.ClaimList ||
		bound.FrameRate != tune.FrameRate {
		t.Errorf("version %d, effects %#x at %d Hz", bound.Version, bound.Effects,
			bound.FrameRate)
	}
	if !reflect.DeepEqual(bound.Pitch, tune.Pitch) || !reflect.DeepEqual(bound.Cuts, tune.Cuts) ||
		!reflect.DeepEqual(bound.Counted, tune.Counted) {
		t.Errorf("the pitch block is %v, the cuts are %v", bound.Pitch, bound.Cuts)
	}
	if !reflect.DeepEqual(ymxr.TableColumns(bound.Table), ymxr.TableColumns(tune.Table)) {
		t.Error("the table is another one")
	}
	for i := range tune.Sources {
		if !reflect.DeepEqual(bound.Sources[i].Column(0), tune.Sources[i].Column(0)) {
			t.Errorf("source %d is another one", i+1)
		}
	}
}

// A bound tune of version 12 has its source index at 36, then the cut index
// if it has cuts, and then the pitch block. Its state block also has the
// workspace of the pitch sources (BINARIES.md 1.2, 1.6).
func TestABoundTuneWithAPitchBlockReadsBack(t *testing.T) {
	for _, columns := range []ymxr.Columns{built.Pitched(), built.PitchedCut()} {
		tune := pitchTune(t, columns)
		bound, err := sndh.Bound(pitchFile(t, columns))
		if err != nil {
			t.Fatal(err)
		}
		read, err := sndh.ReadBound(bound, 0)
		if err != nil {
			t.Fatal(err)
		}
		sameTune(t, read, tune)
		at := 36 + 4*len(tune.Sources)
		if cuts := ymxr.GetLong(bound, sndh.BoundCutsAt); len(tune.Cuts) > 0 {
			if cuts != at {
				t.Errorf("the cut index is at %d, not %d", cuts, at)
			}
			at = ymxr.Align(at + 2 + 8*len(tune.Cuts))
		} else if cuts != 0 || ymxr.GetLong(bound, sndh.BoundTransformationsAt) != 0 {
			t.Errorf("the offset of the cut index is %d in a tune without cuts", cuts)
		}
		if got := ymxr.GetLong(bound, sndh.BoundPitchAt); got != at {
			t.Errorf("the pitch block is at %d, not %d", got, at)
		}
		size := len(tune.Pitch.Bytes())
		if got := ymxr.GetWord(bound, at+sndh.PitchSizeAt); got != size {
			t.Errorf("the pitch block has a size of %d, not %d", got, size)
		}
		if first := ymxr.GetLong(bound, 36) &^ ymxr.Counted; first != ymxr.Align(at+size) {
			t.Errorf("source 1 is at %d, not %d", first, ymxr.Align(at+size))
		}
		image := bound[ymxr.GetLong(bound, sndh.ImageAt):]
		state := ymxr.Align(ymxr.GetLong(image, sndh.FormatAt+sndh.FormatStateAt)) +
			tune.Pitch.Room(tune.Sources)
		if got := ymxr.GetLong(bound, sndh.StateAt); got != state {
			t.Errorf("the state block is %d bytes, not %d", got, state)
		}
	}
}

// The record of a layout has the pitch block after the cut index, with its
// number of pairs and its size. The near part of a host tune is at 28
// (BINARIES.md 6.3, 6.7).
func TestTheLayoutHasThePitchBlock(t *testing.T) {
	file := pitchFile(t, built.PitchedCut())
	bound, err := sndh.Bound(file)
	if err != nil {
		t.Fatal(err)
	}
	host, err := sndh.HostTune(file, ymxr.NoFill)
	if err != nil {
		t.Fatal(err)
	}
	for at, made := range map[int][]byte{0: bound, 28: host} {
		record, err := sndh.Layout(made)
		if err != nil {
			t.Fatal(err)
		}
		for _, want := range []string{
			fmt.Sprintf(",\"cuts\":%d,\"pitch\":%d}\n", at+52, at+64),
			fmt.Sprintf("{\"part\":\"cuts\",\"at\":%d,\"count\":1,\"bytes\":10}\n"+
				"{\"part\":\"pitch\",\"at\":%d,\"count\":4,\"bytes\":94}\n"+
				"{\"part\":\"source\",\"number\":1,\"at\":%d}\n", at+52, at+64, at+160),
		} {
			if !strings.Contains(record, want) {
				t.Errorf("the record is\n%s, without\n%s", record, want)
			}
		}
	}
}

// Version 12 is above the others, so a set with a pitch block binds at 12, and
// so does a multi file (BINARIES.md 1.2, tools.md 11.1).
func TestASetWithAPitchBlockBindsAt12(t *testing.T) {
	nine, ten := files(t)
	pitch, both := pitchFile(t, built.Pitched()), pitchFile(t, built.PitchedCut())
	for _, one := range []struct {
		tunes [][]byte
		want  int
	}{
		{[][]byte{pitch}, 12}, {[][]byte{both}, 12}, {[][]byte{ten, pitch, nine}, 12},
		{[][]byte{ten, nine}, 10},
	} {
		if got := sndh.Binds(one.tunes); got != one.want {
			t.Errorf("%d tunes bind at %d, not %d", len(one.tunes), got, one.want)
		}
	}
	multi, err := ymxr.Multi([][]byte{ten, pitch}, []string{"ten", "pitch"})
	if err != nil {
		t.Fatal(err)
	}
	if version := ymxr.GetWord(multi, 4); version != 12 {
		t.Errorf("the multi file is of version %d", version)
	}
	read, err := ymxr.ReadMulti(multi)
	if err != nil || !reflect.DeepEqual(read.Tunes[1], pitch) {
		t.Errorf("tune 2 of the multi file is another one: %v", err)
	}
}

// Three subtunes with pitch sources in an SNDH file. The first and the last
// have the same sources, which are once in the file. The state block is that
// of the subtune that needs the most.
func TestAnSndhFileHasThePitchBlockOfEachSubtune(t *testing.T) {
	last := built.Pitched()
	last.Column[ymxr.C+8][1]++
	columns := []ymxr.Columns{built.Pitched(), built.PitchedCut(), last}
	var tunes [][]byte
	for _, one := range columns {
		tunes = append(tunes, pitchFile(t, one))
	}
	file, err := sndh.With(pitchCore(t), tunes, sndh.Options{Title: "set"})
	if err != nil {
		t.Fatal(err)
	}
	core := sndh.CoreAt(file, (ymxr.GetWord(file, 2)+3)&^1)
	table := core + ymxr.GetLong(file, core+28)
	sources := map[int]bool{}
	for i := range tunes {
		at := core + ymxr.GetLong(file, table+2+4*i)
		read, err := sndh.ReadBound(file, at)
		if err != nil {
			t.Fatalf("subtune %d: %v", i+1, err)
		}
		sameTune(t, read, pitchTune(t, columns[i]))
		for s := range read.Sources {
			sources[at+ymxr.GetLong(file, at+36+4*s)&^ymxr.Counted] = true
		}
	}
	if len(sources) != 4 {
		t.Errorf("the ten sources are %d tables in the file", len(sources))
	}
	if said, err := sndh.Warnings(file, nil); err != nil || len(said) > 0 {
		t.Errorf("the warnings are %q, %v", said, err)
	}
	if record, err := sndh.Layout(file); err != nil ||
		strings.Count(record, "{\"part\":\"pitch\",") != 3 {
		t.Errorf("the record is\n%s, %v", record, err)
	}
	if _, err := sndh.With(mappingCore(t), tunes, sndh.Options{Title: "set"}); err == nil ||
		err.Error() != "the core reads bound tunes to version 11, and this binds at 12" {
		t.Errorf("a core for version 11: %v", err)
	}
}

// The memory of a host tune is the state block of its near part, with the
// workspace of the pitch sources. With a bank, the sources leave the near part
// and the pitch block stays (BINARIES.md 7).
func TestTheMemoryOfAHostTuneHasThePitchSources(t *testing.T) {
	file, plain := pitchFile(t, built.Pitched()), built.Pitched()
	tune := pitchTune(t, plain)
	host, err := sndh.HostTune(file, ymxr.NoFill)
	if err != nil {
		t.Fatal(err)
	}
	near := host[sndh.HostHead:]
	if at := ymxr.GetLong(host, sndh.HostMemoryAt); at != ymxr.Align(ymxr.GetLong(near,
		sndh.StateAt)) || at < tune.Pitch.Room(tune.Sources) {
		t.Errorf("the memory is %d bytes", at)
	}
	made, err := sndh.BankOf([][]byte{file, file}, 1)
	if err != nil {
		t.Fatal(err)
	}
	bank, err := sndh.ReadBank(made.File)
	if err != nil {
		t.Fatal(err)
	}
	banked, err := sndh.HostTuneOf(file, ymxr.NoFill, bank)
	if err != nil {
		t.Fatal(err)
	}
	pitch := ymxr.GetLong(near, sndh.BoundPitchAt)
	end := pitch + ymxr.GetWord(near, pitch+sndh.PitchSizeAt)
	if got := banked[sndh.HostBankHead:]; !reflect.DeepEqual(got[pitch:end], near[pitch:end]) {
		t.Error("the pitch block is another one with a bank")
	}
	if a, b := ymxr.GetLong(host, sndh.HostNearAt), ymxr.GetLong(banked, sndh.HostNearAt); b >= a {
		t.Errorf("the near part is %d bytes with a bank, and %d without", b, a)
	}
}

// A pitch source has its handlers in the workspace. The player does not need
// the handler of a square, a lookup handler or a page for it (SPEC.md 1.10.1,
// 3.4.4).
func TestThePlayerHasNoOtherHandlerForAPitchSource(t *testing.T) {
	short := pitchLoad(t, 31, 13, []byte{0, 0x81})
	if sndh.ShortLoop(short, 1) || sndh.LoopsOf([]ymxr.File{short}) != 0 {
		t.Error("a pitch source of two rows is a short loop")
	}
	for _, loops := range []int{0, 1} {
		blocks := sndh.BlocksOf([]ymxr.File{short}, loops, false)
		for _, block := range []string{"square", "square0", "loop", "loop0", "several"} {
			if slices.Contains(blocks, block) {
				t.Errorf("with the loops %d the player has the block %s", loops, block)
			}
		}
	}
	tune := pitchTune(t, built.PitchedCut())
	for _, pair := range tune.Pitch.Pairs {
		if kind := sndh.Lookup(tune, pair.Source, pair.Target); kind != "" {
			t.Errorf("source %d on target %d has the lookup %s", pair.Source, pair.Target, kind)
		}
		if form := sndh.PageForm(tune, pair.Source, pair.Target); form >= 0 {
			t.Errorf("source %d on target %d has a page of form %d", pair.Source, pair.Target,
				form)
		}
	}
}
