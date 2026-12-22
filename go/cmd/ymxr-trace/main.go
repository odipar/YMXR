// Command ymxr-trace reads a tune file on standard input, and writes its
// record on standard output: a first line, and a line for each row. -rROWS
// sets the number of rows. By default these are the first pass and one pass
// of the loop.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrtrace"

func main() {
	ymxrtrace.Main()
}
