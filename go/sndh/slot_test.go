package sndh_test

import (
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// The flags words of the buffered cores of ym/slots/kit.txt: bit 2 ticks
// through the program counter, bit 3 the deferred start, bit 4 the lookup.
var slotCores = map[string]int{
	"plain":         sndh.CoreBuffered | 4,
	"defer":         sndh.CoreBuffered | 4 | 8,
	"map":           sndh.CoreBuffered | 4 | 16,
	"abs-map":       sndh.CoreBuffered | 16,
	"defer-map":     sndh.CoreBuffered | 4 | 8 | 16,
	"abs-defer-map": sndh.CoreBuffered | 8 | 16,
}

// S of each tune of the kit on six buffered cores at G 0, 102 and 506 is
// the rig's figure of ym/slots/kit.txt (#473, decision 29), from the
// effects byte and byte 10 of its bound tune, as in the Java tree's
// SlotTest.
func TestTheSlotOfEachTuneOfTheKitIsTheRigs(t *testing.T) {
	paths, err := filepath.Glob("../../doc/conformance/tunes/*.ymxr")
	if err != nil {
		t.Fatal(err)
	}
	bound := map[string][]byte{}
	for _, path := range paths {
		if filepath.Base(path) == "wrong-version.ymxr" {
			continue
		}
		file, err := os.ReadFile(path)
		if err != nil {
			t.Fatal(err)
		}
		if bound[filepath.Base(path)], err = sndh.Bound(file); err != nil {
			t.Fatal(path, err)
		}
	}
	text, err := os.ReadFile("../../ym/slots/kit.txt")
	if err != nil {
		t.Fatal(err)
	}
	read := map[string]bool{}
	for _, line := range strings.Split(strings.TrimSpace(string(text)), "\n") {
		fields := strings.Fields(line)
		tune, ok := bound[fields[0]]
		if !ok {
			t.Fatalf("a tune of the rig outside the kit: %s", fields[0])
		}
		flags, ok := slotCores[fields[1]]
		if !ok {
			t.Fatalf("a core of another name: %s", fields[1])
		}
		for i, g := range []int{0, 102, 506} {
			want, err := strconv.Atoi(fields[2+i])
			if err != nil {
				t.Fatal(err)
			}
			if got := sndh.Slot(flags, int(tune[8]), int(tune[sndh.SyncAt]), g); got != want {
				t.Errorf("%s on the %s core at G %d: S %d, and the rig's %d", fields[0],
					fields[1], g, got, want)
			}
		}
		read[fields[0]+" "+fields[1]] = true
	}
	if len(read) != len(bound)*len(slotCores) {
		t.Fatalf("%d lines, and a line a tune of the kit and core: %d", len(read),
			len(bound)*len(slotCores))
	}
}

// S on a core with the raster monitor is 8 bytes more, the ticks of the
// frame: FRAME_MAX of a file on each of the two cores is S of the most a
// subtune runs.
func TestTheMonitorAddsTheTicksOfTheFrameToASlot(t *testing.T) {
	var most [2]int
	for i, monitor := range []bool{false, true} {
		file, err := sndh.Of([][]byte{tuneOf(t, "counted", 50)},
			sndh.Options{Title: "Slot", Buffered: true, Monitor: monitor})
		if err != nil {
			t.Fatal(err)
		}
		core := (ymxr.GetWord(file, 2) + 3) &^ 1
		flags := ymxr.GetWord(file, core+sndh.CoreFlagsAt)
		most[i] = ymxr.GetWord(file, core+sndh.FrameAt(flags))
		if got := sndh.Slot(flags, 0xFF, 0xA0, 1); got != most[i] {
			t.Fatalf("the largest S is %d, and FRAME_MAX %d", got, most[i])
		}
	}
	if most[1]-most[0] != sndh.SlotMonitor {
		t.Fatalf("FRAME_MAX is %d, and %d with the raster monitor", most[0], most[1])
	}
}

// A program sizes its ring by the largest S of the file's subtunes: of
// chambers, without an effect at G 0, 42 bytes, and counted, four effects
// at G 102, 432 bytes on the core without the lookup (ym/slots/kit.txt),
// four frames ahead are five slots of 432.
func TestARingIsFiveSlotsOfTheLargestSlot(t *testing.T) {
	file, err := sndh.Of([][]byte{tuneOf(t, "chambers", 50), tuneOf(t, "counted", 50)},
		sndh.Options{Title: "Ring", Buffered: true, Link: true})
	if err != nil {
		t.Fatal(err)
	}
	plain, err := sndh.Program(file, 0, sndh.AskedChosen)
	if err != nil {
		t.Fatal(err)
	}
	prg, err := sndh.Filled(plain, file, 0)
	if err != nil {
		t.Fatal(err)
	}
	core := len(plain) - 4 - len(file) + ymxr.GetLong(plain, sndh.Header+sndh.StubCoreAt)
	for i, want := range []int{42, 432} {
		if got := sndh.SlotOf(plain, core, i); got != want {
			t.Fatalf("S of subtune %d is %d bytes, and the rig's %d", i+1, got, want)
		}
	}
	if got := ymxr.GetLong(prg, sndh.Header+sndh.StubRingAt); got != 5*432 {
		t.Fatalf("the ring is %d bytes, and five slots of 432", got)
	}
}
