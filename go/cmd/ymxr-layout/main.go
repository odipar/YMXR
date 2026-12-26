// Command ymxr-layout reads a file that this repository writes on standard
// input, and writes the record of doc/BINARIES.md 6 on standard output, with
// a line of JSON for each part.
//
// There are seven kinds of files: the multi file (BINARIES.md 0), the bound
// tune (1), the SNDH file (3), the TOS program (4), and the host player, the
// host tune and the resident bank (7). The record of an SNDH file has the
// tags with their values, the descriptor of the core, the subtune table, each
// bound tune with its sources, the images, and the workspace. That of a
// program also has the PRG header, the descriptor of the stub, and where the
// SNDH file begins.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrlayout"

func main() {
	ymxrlayout.Main()
}
