// Command ymxr-multi writes the tune files in its arguments as one multi file
// on standard output. The name of a tune is that of -nNAME, in the order of
// the files, or else the name in the tune file, or else that of the file.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrmulti"

func main() {
	ymxrmulti.Main()
}
