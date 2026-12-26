// Command ym-to-ymxr reads a YM3!, YM3b, YM5! or YM6! dump on standard input,
// and writes a tune file on standard output.
//
// The frames of the dump become a YMXS tune first, and the schema converts
// that to columns (doc/ymxs.md). The result is therefore the same as that of
// ym-to-ymxs | ymxs-to-ymxr -separate, except for a timer above 125,000 ticks
// a second (doc/tools.md 5.1).
package main

import "github.com/odipar/ymxr/go/internal/cli/ymtoymxr"

func main() {
	ymtoymxr.Main()
}
