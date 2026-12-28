// Command pitch-to-ymxr writes a tune file with pitch tables (SPEC.md 9, a
// proposal). It is the writer of the prototype: YMXS does not have the pitch
// targets and the depth yet.
//
// It reads the rows as JSON on standard input: the frame rate, the row to
// which the tune repeats, the effects used, the 34 columns, and the levels of
// each source.
package main

import (
	"encoding/json"
	"fmt"
	"os"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

func main() {
	var tune struct {
		Rate, Repeat, Effects int
		Columns, Sources      [][]int
	}
	if err := json.NewDecoder(os.Stdin).Decode(&tune); err != nil {
		ended(err)
	}
	var sources []ymxr.Source
	for _, levels := range bytesOf(tune.Sources) {
		// The marker is on the last level (SPEC.md 3.1).
		levels[len(levels)-1] |= 0x80
		sources = append(sources, ymxr.Source{Columns: [][]byte{levels}})
	}
	variant, err := ymxr.VariantOf(nil)
	if err != nil {
		ended(err)
	}
	made, err := ymxr.WritePeriod(ymxr.Columns{Column: bytesOf(tune.Columns),
		Repeat: tune.Repeat, Effects: tune.Effects | ymxr.Pitch}, ymxr.Passed(sources),
		tune.Rate, variant.Unit(), 1, ymxr.Choose, ymxr.PackersOf(variant, false, 0),
		report.Quiet(), "")
	if err != nil {
		ended(err)
	}
	if _, err := os.Stdout.Write(made.File); err != nil {
		ended(err)
	}
}

// bytesOf returns the rows as bytes.
func bytesOf(rows [][]int) [][]byte {
	out := make([][]byte, len(rows))
	for i, row := range rows {
		out[i] = make([]byte, len(row))
		for j, value := range row {
			out[i][j] = byte(value)
		}
	}
	return out
}

// ended writes the error and ends the program.
func ended(err error) {
	fmt.Fprintln(os.Stderr, "pitch-to-ymxr: "+err.Error())
	os.Exit(1)
}
