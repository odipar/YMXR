// Package help has the text that each tool of YMXR prints for -help, -h or
// --help. It is a file for each tool, <tool>.txt in this directory. The Java
// build copies the same files, so both print the same text (doc/tools.md
// 3.8). The five commands of YMXS print the texts of YMXS.
package help

import (
	"embed"
	"fmt"
	"os"
)

//go:embed *.txt
var texts embed.FS

// Flags has the three names of the flag.
var Flags = []string{"-help", "-h", "--help"}

// Asked reports whether args has one of these names.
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

// Text returns the help of a tool.
func Text(tool string) string {
	text, err := texts.ReadFile(tool + ".txt")
	if err != nil {
		panic("no help for " + tool)
	}
	return string(text)
}

// Of prints the help of a tool and exits with 0, if args has one of the three
// names. This comes before the other arguments and standard input are read.
// If the text cannot be written, the exit code is 2, as for the output of a
// tool (doc/tools.md 3.5).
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
