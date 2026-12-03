// Command ymxs-csv-to-json reads a YMXS structure as CSV on standard
// input and writes it as JSON on standard output. It is YMXS's tool,
// built here so a release of YMXR ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxscsvtojson"

func main() {
	ymxscsvtojson.Main()
}
