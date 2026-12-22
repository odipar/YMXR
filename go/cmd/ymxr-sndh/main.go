// Command ymxr-sndh reads tune files or multi files (doc/BINARIES.md 0), from
// its arguments or on standard input, and writes an SNDH file on standard
// output.
//
// Each tune is a subtune, in the same order, with the name that its file has.
// The title is that of -tTITLE, or else the name of the first tune.
//
// These flags select the core, and can be combined:
//
//   - -raster: ticks that mark the background
//   - -lean: ticks that do not lower the interrupt level and do not write an
//     end of interrupt
//   - -pcrel or -abs: ticks that read a row through the program counter or
//     through an address (BINARIES.md 5.5); by default this depends on the
//     distance to the tunes
//
// -lazy and -restoreG add claims for the implicit timers (doc/claims.md 4.3).
// -lazy claims a timer just before the first row that runs its effect.
// -restoreG restores it at a Stop if its effect does not run again within G
// frames, which is 50 by default.
//
// The clock tag is for a timer, or with -vbl for the VBL. A host plays from
// the clock in this tag (BINARIES.md 3.2).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrsndh"

func main() {
	ymxrsndh.Main()
}
