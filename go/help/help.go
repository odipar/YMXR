// Package help is the text each tool of YMXR writes for -help, -h or
// --help: a file a tool, <tool>.txt in this directory. The Java tree's
// build copies the same files onto its class path, so both trees write the
// same bytes (doc/tools.md 3.8). The five commands of YMXS write the texts
// of YMXS.
package help

import (
	"embed"
	"fmt"
	"os"
)

//go:embed *.txt
var texts embed.FS

// Flags is the three names of the flag.
var Flags = []string{"-help", "-h", "--help"}

// Asked is whether args has one of the three names.
func Asked(args []string) bool {
	for _, arg := range args {
		for _, one := range Flags {
			if arg == one {
				return true
			}
		}
	}
	return false
}

// Text is the help of the tool named.
func Text(tool string) string {
	text, err := texts.ReadFile(tool + ".txt")
	if err != nil {
		panic("no help for " + tool)
	}
	return string(text)
}

// Of writes the help of the tool named on standard output and exits with
// 0 where args has one of the three names, before any other argument or
// standard input is read; otherwise it returns. A write that fails exits
// with 2, as a tool's output does (doc/tools.md 3.5).
func Of(tool string, args []string) {
	if !Asked(args) {
		return
	}
	if _, err := os.Stdout.WriteString(Text(tool)); err != nil {
		fmt.Fprintln(os.Stderr, tool+": cannot write standard output")
		os.Exit(2)
	}
	os.Exit(0)
}
