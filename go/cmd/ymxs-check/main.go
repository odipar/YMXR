// Command ymxs-check reads a YMXS structure as JSON on standard input,
// writes the text read on standard output where it is a structure, and
// reports each warning of YMXS's rules for writing. It is YMXS's tool,
// built here so a release of YMXR ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxscheck"

func main() {
	ymxscheck.Main()
}
