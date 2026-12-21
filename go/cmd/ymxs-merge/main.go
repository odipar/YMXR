// Command ymxs-merge reads several YMXS structures as JSON on standard
// input, one after another, and writes one of their tunes on standard
// output. It is the command of YMXS at the version go.mod requires, built
// here so a release of YMXR ships it (doc/tools.md 22).
package main

import "github.com/odipar/ymxs/go/cli/ymxsmerge"

func main() {
	ymxsmerge.Main()
}
