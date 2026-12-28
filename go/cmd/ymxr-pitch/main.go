// Command ymxr-pitch writes a tune file with a pitch block (a proposal,
// SPEC.md 8.11), for the test of that block. It reads the columns, the sources
// and the block as JSON from standard input, and writes the tune file on
// standard output. A complete writer would make these from the tune.
package main

import (
	"encoding/json"
	"fmt"
	"io"
	"os"

	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/ymxr"
)

// tune is the input: the columns of SPEC.md 1.10 with the twelve pitch columns
// after them, the levels of each source, and the block. A byte is a number.
type tune struct {
	Rate    int
	Repeat  int
	Effects int
	Columns [][]int
	Sources []struct {
		Target int
		Repeat int
		Rows   []int
	}
	Period  int
	Entries int
	Steps   int
	Pairs   []ymxr.PitchPair
	Lists   [][]int
	Maps    [][]int
}

func main() {
	if err := run(); err != nil {
		fmt.Fprintln(os.Stderr, "ymxr-pitch: "+err.Error())
		os.Exit(1)
	}
}

func run() error {
	text, err := io.ReadAll(os.Stdin)
	if err != nil {
		return err
	}
	var in tune
	if err := json.Unmarshal(text, &in); err != nil {
		return err
	}
	columns := ymxr.Columns{Repeat: in.Repeat, Effects: in.Effects | ymxr.Pitches,
		Pitch: ymxr.Pitch{Period: in.Period, Entries: in.Entries, Steps: in.Steps,
			Pairs: in.Pairs, Lists: in.Lists, Maps: in.Maps}}
	for _, one := range in.Columns {
		columns.Column = append(columns.Column, bytesOf(one))
	}
	var list []ymxr.Source
	for _, one := range in.Sources {
		list = append(list, ymxr.Source{Kind: one.Target, Columns: [][]byte{bytesOf(one.Rows)},
			Repeat: one.Repeat})
	}
	variant, err := ymxr.VariantOf(nil)
	if err != nil {
		return err
	}
	written, err := ymxr.PackPeriod(columns, ymxr.Passed(list), in.Rate, variant.Unit(), 1,
		ymxr.Choose, ymxr.PackersOf(variant, false, 0), report.Quiet(), "")
	if err != nil {
		return err
	}
	if _, err := ymxr.Read(written.File); err != nil {
		return err
	}
	_, err = os.Stdout.Write(written.File)
	return err
}

func bytesOf(numbers []int) []byte {
	out := make([]byte, len(numbers))
	for i, one := range numbers {
		out[i] = byte(one)
	}
	return out
}
