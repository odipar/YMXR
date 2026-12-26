// Command ymxr-prg writes a TOS program that plays an SNDH file. It reads the
// files in the call, or else standard input. It also accepts tune files and
// multi files, and links these as ymxr-sndh does.
//
// The program plays until a key stops it, or for ROWS rows with -rROWS. It
// plays from the clock in the tag of the file, which is a timer or the VBL.
// -vbl, -tc and -pal select another (BINARIES.md 4.3).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrprg"

func main() {
	ymxrprg.Main()
}
