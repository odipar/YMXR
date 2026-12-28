// Command ymxr-pitch reads a test tune with pitch tables (SPEC.md 9, a
// proposal) as JSON on standard input, and writes an SNDH file on standard
// output. The JSON has the tables, and for each voice the note and the depth
// in every frame (go/pitch, Song).
//
//   - -lean: ticks that do not write an end of interrupt
//   - -joined: rows with one level become one row of a longer time
//   - -tuneFILE: also writes the tune file
//   - -notesFILE: also writes the figures of the tune as JSON
package main

import (
	"encoding/json"
	"fmt"
	"io"
	"os"
	"strings"

	"github.com/odipar/ymxr/go/pitch"
)

func main() {
	if err := run(os.Args[1:]); err != nil {
		fmt.Fprintln(os.Stderr, "ymxr-pitch:", err)
		os.Exit(1)
	}
}

func run(args []string) error {
	lean, joined, tune, notes := false, false, "", ""
	for _, arg := range args {
		switch {
		case arg == "-lean":
			lean = true
		case arg == "-joined":
			joined = true
		case strings.HasPrefix(arg, "-tune"):
			tune = arg[5:]
		case strings.HasPrefix(arg, "-notes"):
			notes = arg[6:]
		default:
			return fmt.Errorf("not a flag of the tool: %s", arg)
		}
	}
	data, err := io.ReadAll(os.Stdin)
	if err != nil {
		return err
	}
	var song pitch.Song
	if err := json.Unmarshal(data, &song); err != nil {
		return err
	}
	song.Joined = song.Joined || joined
	made, err := pitch.Of(song, lean)
	if err != nil {
		return err
	}
	if tune != "" {
		if err := os.WriteFile(tune, made.Tune, 0o644); err != nil {
			return err
		}
	}
	if notes != "" {
		text, err := json.Marshal(made.Notes)
		if err != nil {
			return err
		}
		if err := os.WriteFile(notes, text, 0o644); err != nil {
			return err
		}
	}
	_, err = os.Stdout.Write(made.Sndh)
	return err
}
