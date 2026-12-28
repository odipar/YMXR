// Package binaries has the assembled 68000 programs: the cores for SNDH files
// and the stub of a program (doc/BINARIES.md).
//
// There are ninety-six cores, which differ in seven switches: the raster
// monitor, lean ticks, sources that are read through absolute addresses,
// deferred starts, lookups for mappings and cuts, callbacks, and the ring of
// slots for a buffered player. The ring and lean ticks do not go together.
// Every core supports the claim list of a tune (SPEC.md 3.6). A tool only
// selects the lookups and the deferred starts if a subtune needs them. By
// default a source is read through the program counter.
//
// The Maven build copies the files into data/, and go:embed adds them to the
// executable. If the environment variable YMXR_68K is set, they come from
// that directory.
package binaries

import (
	"embed"
	"fmt"
	"os"
	"path/filepath"
)

// This names the directory instead of the files. Before the first Maven build
// it has no .bin files, and a pattern without matching files does not
// compile.
//
//go:embed data
var data embed.FS

// The file names of the core without switches, the stub, the clock for mixed
// rates, the front of a host player, the front of a set, and the front of a
// host player that can use a resident bank.
const (
	Core  = "YMXR_sndh.bin"
	Stub  = "YMXR_prg.bin"
	Clock = "YMXR_clock.bin"
	Host  = "YMXR_host.bin"
	Front = "YMXR_set.bin"
	// HostBank is the front of a host player that can use a resident bank.
	HostBank = "YMXR_host-bank.bin"
	// Pitch is the plain core with pitch tables (SPEC.md 9, a proposal), and
	// PitchLean the same with lean ticks.
	Pitch     = "YMXR_sndh-pitch.bin"
	PitchLean = "YMXR_sndh-pitch-lean.bin"
)

// all has the names of the files. release/publish.sh reads them from here.
var all = []string{
	Core, "YMXR_sndh-perf.bin", "YMXR_sndh-lean.bin", "YMXR_sndh-perf-lean.bin",
	"YMXR_sndh-abs.bin", "YMXR_sndh-perf-abs.bin", "YMXR_sndh-lean-abs.bin",
	"YMXR_sndh-perf-lean-abs.bin",
	"YMXR_sndh-defer.bin", "YMXR_sndh-perf-defer.bin", "YMXR_sndh-lean-defer.bin",
	"YMXR_sndh-perf-lean-defer.bin", "YMXR_sndh-abs-defer.bin",
	"YMXR_sndh-perf-abs-defer.bin", "YMXR_sndh-lean-abs-defer.bin",
	"YMXR_sndh-perf-lean-abs-defer.bin",
	"YMXR_sndh-map.bin", "YMXR_sndh-perf-map.bin", "YMXR_sndh-lean-map.bin",
	"YMXR_sndh-perf-lean-map.bin", "YMXR_sndh-abs-map.bin", "YMXR_sndh-perf-abs-map.bin",
	"YMXR_sndh-lean-abs-map.bin", "YMXR_sndh-perf-lean-abs-map.bin",
	"YMXR_sndh-defer-map.bin", "YMXR_sndh-perf-defer-map.bin",
	"YMXR_sndh-lean-defer-map.bin", "YMXR_sndh-perf-lean-defer-map.bin",
	"YMXR_sndh-abs-defer-map.bin", "YMXR_sndh-perf-abs-defer-map.bin",
	"YMXR_sndh-lean-abs-defer-map.bin", "YMXR_sndh-perf-lean-abs-defer-map.bin",
	"YMXR_sndh-cb.bin", "YMXR_sndh-perf-cb.bin", "YMXR_sndh-lean-cb.bin",
	"YMXR_sndh-perf-lean-cb.bin", "YMXR_sndh-abs-cb.bin", "YMXR_sndh-perf-abs-cb.bin",
	"YMXR_sndh-lean-abs-cb.bin", "YMXR_sndh-perf-lean-abs-cb.bin", "YMXR_sndh-defer-cb.bin",
	"YMXR_sndh-perf-defer-cb.bin", "YMXR_sndh-lean-defer-cb.bin",
	"YMXR_sndh-perf-lean-defer-cb.bin", "YMXR_sndh-abs-defer-cb.bin",
	"YMXR_sndh-perf-abs-defer-cb.bin", "YMXR_sndh-lean-abs-defer-cb.bin",
	"YMXR_sndh-perf-lean-abs-defer-cb.bin", "YMXR_sndh-map-cb.bin",
	"YMXR_sndh-perf-map-cb.bin", "YMXR_sndh-lean-map-cb.bin",
	"YMXR_sndh-perf-lean-map-cb.bin", "YMXR_sndh-abs-map-cb.bin",
	"YMXR_sndh-perf-abs-map-cb.bin", "YMXR_sndh-lean-abs-map-cb.bin",
	"YMXR_sndh-perf-lean-abs-map-cb.bin", "YMXR_sndh-defer-map-cb.bin",
	"YMXR_sndh-perf-defer-map-cb.bin", "YMXR_sndh-lean-defer-map-cb.bin",
	"YMXR_sndh-perf-lean-defer-map-cb.bin", "YMXR_sndh-abs-defer-map-cb.bin",
	"YMXR_sndh-perf-abs-defer-map-cb.bin", "YMXR_sndh-lean-abs-defer-map-cb.bin",
	"YMXR_sndh-perf-lean-abs-defer-map-cb.bin",
	"YMXR_sndh-buf.bin", "YMXR_sndh-perf-buf.bin", "YMXR_sndh-abs-buf.bin",
	"YMXR_sndh-perf-abs-buf.bin", "YMXR_sndh-defer-buf.bin",
	"YMXR_sndh-perf-defer-buf.bin", "YMXR_sndh-abs-defer-buf.bin",
	"YMXR_sndh-perf-abs-defer-buf.bin", "YMXR_sndh-map-buf.bin",
	"YMXR_sndh-perf-map-buf.bin", "YMXR_sndh-abs-map-buf.bin",
	"YMXR_sndh-perf-abs-map-buf.bin", "YMXR_sndh-defer-map-buf.bin",
	"YMXR_sndh-perf-defer-map-buf.bin", "YMXR_sndh-abs-defer-map-buf.bin",
	"YMXR_sndh-perf-abs-defer-map-buf.bin", "YMXR_sndh-cb-buf.bin",
	"YMXR_sndh-perf-cb-buf.bin", "YMXR_sndh-abs-cb-buf.bin",
	"YMXR_sndh-perf-abs-cb-buf.bin", "YMXR_sndh-defer-cb-buf.bin",
	"YMXR_sndh-perf-defer-cb-buf.bin", "YMXR_sndh-abs-defer-cb-buf.bin",
	"YMXR_sndh-perf-abs-defer-cb-buf.bin", "YMXR_sndh-map-cb-buf.bin",
	"YMXR_sndh-perf-map-cb-buf.bin", "YMXR_sndh-abs-map-cb-buf.bin",
	"YMXR_sndh-perf-abs-map-cb-buf.bin", "YMXR_sndh-defer-map-cb-buf.bin",
	"YMXR_sndh-perf-defer-map-cb-buf.bin", "YMXR_sndh-abs-defer-map-cb-buf.bin",
	"YMXR_sndh-perf-abs-defer-map-cb-buf.bin",
	Stub, Clock, Host, Front, HostBank, Pitch, PitchLean,
}

// All returns the names of the files in the order of the build: the
// thirty-two cores without callbacks, the same thirty-two with callbacks, the
// thirty-two buffered cores in the same order, the stub, the clock for mixed
// rates, the front of a host player, the front of a set, the front of a host
// player that can use a resident bank, and the two cores with pitch tables.
func All() []string {
	return append([]string(nil), all...)
}

// Named returns the file name of the core with these switches. The switches
// add their names in this order:
//
//   - -perf: the raster monitor, with which ticks mark the background
//   - -lean: ticks that do not lower the interrupt level and do not write an
//     end of interrupt
//   - -abs: sources that are read through absolute addresses, instead of
//     through the program counter
//   - -defer: deferred starts, which a subtune with bit 4 of the effects byte
//     needs
//   - -map: lookups, which a subtune with bit 5 or 6 of the effects byte needs
//   - -cb: callbacks
//   - -buf: the ring of slots, for a buffered player (BINARIES.md 2.12); it
//     does not go together with -lean
//
// A core with -map reads bound tunes of versions 7 to 11, and the others 7 to
// 9 (doc/BINARIES.md 2).
func Named(monitor, lean, pcrel, deferred, mapped, callbacks, buffered bool) string {
	name := "YMXR_sndh"
	if monitor {
		name += "-perf"
	}
	if lean {
		name += "-lean"
	}
	if !pcrel {
		name += "-abs"
	}
	if deferred {
		name += "-defer"
	}
	if mapped {
		name += "-map"
	}
	if callbacks {
		name += "-cb"
	}
	if buffered {
		name += "-buf"
	}
	return name + ".bin"
}

// Unread is the error for a file that cannot be read from the directory in
// YMXR_68K. The exit code of the tools is 2 for it, as for any failed read.
type Unread struct{ error }

// Read returns a file, from this executable or from the directory in
// YMXR_68K. It is an error if there is none with this name.
func Read(name string) ([]byte, error) {
	if where := os.Getenv("YMXR_68K"); where != "" {
		file, err := os.ReadFile(filepath.Join(where, name))
		if err != nil {
			return nil, Unread{fmt.Errorf("cannot read %s from the directory in YMXR_68K: %w",
				name, err)}
		}
		return file, nil
	}
	file, err := data.ReadFile("data/" + name)
	if err != nil {
		return nil, fmt.Errorf("no binary carried at data/%s, and YMXR_68K names no"+
			" directory to read it from: the build's binaries step writes it", name)
	}
	return file, nil
}

// Embedded returns the number of files in this executable. A test uses it to
// skip its checks if the build has not run.
func Embedded() int {
	said, err := data.ReadDir("data")
	if err != nil {
		return 0
	}
	count := 0
	for _, one := range said {
		if filepath.Ext(one.Name()) == ".bin" {
			count++
		}
	}
	return count
}
