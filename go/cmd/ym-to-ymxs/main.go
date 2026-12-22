// Command ym-to-ymxs reads a YM3!, YM3b, YM5! or YM6! dump on standard input,
// and writes a YMXS structure with one tune as JSON on standard output. It is
// the command of YMXS, in the version of go.mod. It is built here so that a
// release of YMXR has it too (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymtoymxs"

func main() {
	ymtoymxs.Main()
}
