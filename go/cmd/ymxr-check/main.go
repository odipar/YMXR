// Command ymxr-check reads a dump or a tune file on standard input, and
// prints a line with the result, with the faults below it. The exit code is 1
// if there are faults.
//
// A dump is converted with the flags of the converter, and its frames are
// compared with the result. For a tune file it checks the numbers of the
// sources, transformations and cuts, the rows of the cuts, and the pitch block
// with its columns (check.Places).
//
// With files and directories as arguments, it checks all of these, and prints
// a line for each and the totals at the end. For a directory these are the
// .ym and .ymxr files directly in it.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrcheck"

func main() {
	ymxrcheck.Main()
}
