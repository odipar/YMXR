// Command ym-to-ymxs reads a YM3!, YM3b, YM5! or YM6! dump on standard
// input and writes a YMXS structure of one tune as JSON on standard output.
// It is the command of YMXS at the version go.mod requires, built here so a
// release of YMXR ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymtoymxs"

func main() {
	ymtoymxs.Main()
}
