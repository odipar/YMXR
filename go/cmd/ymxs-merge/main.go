// Command ymxs-merge reads several YMXS structures as JSON on standard input,
// one after another, and writes one structure with all their tunes on
// standard output. It is the command of YMXS, in the version of go.mod. It is
// built here so that a release of YMXR has it too (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxsmerge"

func main() {
	ymxsmerge.Main()
}
