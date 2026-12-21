// Command ymxs-check reads a YMXS structure as JSON on standard input,
// writes the text read on standard output where it is a structure, and
// reports each warning of YMXS's rules for writing. It is the command of
// YMXS at the version go.mod requires, built here so a release of YMXR
// ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxscheck"

func main() {
	ymxscheck.Main()
}
