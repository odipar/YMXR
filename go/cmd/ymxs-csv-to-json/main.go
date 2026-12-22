// Command ymxs-csv-to-json reads a YMXS structure as CSV on standard input,
// and writes it as JSON on standard output. It is the command of YMXS, in the
// version of go.mod. It is built here so that a release of YMXR has it too
// (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxscsvtojson"

func main() {
	ymxscsvtojson.Main()
}
