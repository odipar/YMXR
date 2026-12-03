// Command ymxs-json-to-csv reads a YMXS structure as JSON on standard
// input and writes it as CSV on standard output. It is YMXS's tool,
// built here so a release of YMXR ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxsjsontocsv"

func main() {
	ymxsjsontocsv.Main()
}
