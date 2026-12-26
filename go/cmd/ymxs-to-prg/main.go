// Command ymxs-to-prg reads YMXS structures as JSON, from the files in the call
// or from standard input, and writes a TOS program on standard output.
//
// The program is the SNDH file of ymxs-to-sndh with a stub before it
// (doc/BINARIES.md 4). It plays the tune from the VBL or a timer in
// supervisor mode. In a set, LEFT, RIGHT or a number selects a subtune, and
// SPACE or ESC ends the program and restores the machine.
//
// -rROWS stops the program after this number of rows. With 0 it plays until a
// key stops it. ymxs-to-prg -help lists the other flags.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxstoprg"

func main() {
	ymxstoprg.Main()
}
