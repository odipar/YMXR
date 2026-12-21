// Command ymxs-json-to-csv reads a YMXS structure as JSON on standard input
// and writes it as CSV on standard output. It is the command of YMXS at the
// version go.mod requires, built here so a release of YMXR ships it
// (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxsjsontocsv"

func main() {
	ymxsjsontocsv.Main()
}
