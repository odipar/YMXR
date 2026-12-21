// Command ymxs-to-sndh reads a YMXS structure as JSON on standard input
// and writes an SNDH file on standard output.
//
// Every tune of the multi is a subtune, 1 upward in its order, behind one
// core (doc/BINARIES.md 2). The title, the composer and the writer are
// the first tune's unless -t, -c and -w name others, the writer the CONV
// tag's text, and a tune's title names its subtune where the multi has
// several.
//
// -perf writes the bar column (SPEC.md 1.13), -raster selects the core
// whose ticks mark the background and -lean the core whose ticks neither
// drop the interrupt level nor write an end of interrupt
// (doc/performance.md); -lazy claims each implicit timer at the first row
// that runs its effect, and -restoreG restores it at each Stop followed by
// G frames or more before its effect runs again (doc/claims.md 4.3); -vbl
// names the VBL as the clock a host plays from (BINARIES.md 3.2); the
// packer's flags are ymxs-to-ymxr's.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxstosndh"

func main() {
	ymxstosndh.Main()
}
