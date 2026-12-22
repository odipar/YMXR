// Command ymxs-json-to-csv reads a YMXS structure as JSON on standard input,
// and writes it as CSV on standard output. It is the command of YMXS, in the
// version of go.mod. It is built here so that a release of YMXR has it too
// (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxsjsontocsv"

func main() {
	ymxsjsontocsv.Main()
}
