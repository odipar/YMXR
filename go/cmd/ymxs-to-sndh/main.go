// Command ymxs-to-sndh reads YMXS structures as JSON, from the files in the call
// or from standard input, and writes an SNDH file on standard output.
//
// Every tune is a subtune, in the same order, behind one core
// (doc/BINARIES.md 2). The title, the composer and the converter come from
// -t, -c and -w, or else from the first tune. With several tunes, the title
// of each is the name of its subtune.
//
//   - -perf adds the bar column (SPEC.md 1.13).
//   - -raster selects the core whose ticks mark the background, and -lean the
//     core whose ticks do not lower the interrupt level and do not write an end
//     of interrupt (doc/performance.md).
//   - -lazy and -restoreG add claims for the implicit timers (doc/claims.md
//     4.3).
//   - -vbl sets the VBL as the clock from which a host plays (BINARIES.md 3.2).
//   - The flags for the packer are those of ymxs-to-ymxr.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxstosndh"

func main() {
	ymxstosndh.Main()
}
