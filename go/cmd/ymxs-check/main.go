// Command ymxs-check reads a YMXS structure as JSON on standard input. If it
// is a correct structure, it writes the same text on standard output, and
// prints a warning for each rule for writers that the structure does not
// follow. It is the command of YMXS, in the version of go.mod. It is built
// here so that a release of YMXR has it too (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxscheck"

func main() {
	ymxscheck.Main()
}
