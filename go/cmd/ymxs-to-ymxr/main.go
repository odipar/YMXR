// Command ymxs-to-ymxr reads YMXS structures as JSON, from the files in the call
// or from standard input, and writes a tune file (SPEC.md 3.3) on standard output.
//
// Every conversion here uses this step (doc/ymxs.md). A tune file has only
// one tune, so several tunes become a multi file (doc/BINARIES.md 0).
// ymxr-sndh reads that as a set of subtunes, each with the title of its tune
// as its name.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxstoymxr"

func main() {
	ymxstoymxr.Main()
}
