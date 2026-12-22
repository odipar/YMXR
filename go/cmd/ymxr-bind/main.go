// Command ymxr-bind reads a tune file on standard input, and writes its bound
// tune, which is the form that the player reads, on standard output. If the
// file cannot be bound, for example because it has another version, it prints
// a line on standard error, and the exit code is 1.
package main

import "github.com/odipar/ymxr/go/internal/cli/ymxrbind"

func main() {
	ymxrbind.Main()
}
