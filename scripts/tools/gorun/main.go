package main

import (
	"fmt"
	"os"
	"strconv"

	"github.com/odipar/ymxr/go/sndh"
	"github.com/odipar/ymxr/go/ymxr"
)

// main runs the Go model on a tune file: gorun file L mapped defers frames.
func main() {
	file, _ := os.ReadFile(os.Args[1])
	tune, err := ymxr.Read(file)
	if err != nil {
		panic(err)
	}
	length, _ := strconv.ParseInt(os.Args[2], 10, 64)
	frames, _ := strconv.Atoi(os.Args[5])
	core := sndh.CarriedCore(os.Args[3] == "1", os.Args[4] == "1")
	run, _ := sndh.Ticked(tune, length, core, frames)
	out := "wrong"
	for _, read := range run.Otherwise {
		out += fmt.Sprintf(" %d:%d", read.Frame, read.Effect)
	}
	fmt.Fprintln(os.Stderr, out)
}
