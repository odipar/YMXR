// Package ymxrcheck is the tool ymxr-check: cmd/ymxr-check runs it as an executable,
// and the WebAssembly module (wasm/) runs it by name.
package ymxrcheck

import (
	"bytes"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"github.com/odipar/ymxs/go/tool"
	shared "github.com/odipar/ymxs/go/ym"

	"github.com/odipar/ymxr/go/help"
	"github.com/odipar/ymxr/go/internal/check"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ym"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// kind is the kind of a file: a dump, a tune file, or neither.
type kind int

const (
	dump kind = iota
	tune
	neither
)

// result is the result for a file: its kind, and its faults, which can be
// none. pitched is true for a tune file with a pitch block.
type result struct {
	file    string
	kind    kind
	pitched bool
	wrong   []string
}

func Main() {
	help.Of("ymxr-check", os.Args[1:])
	t, args := tool.Of("ymxr-check", os.Args[1:], flags.Dumps...)
	var reads, named []string
	for _, arg := range args {
		if strings.HasPrefix(arg, "-") {
			reads = append(reads, arg)
		} else {
			named = append(named, arg)
		}
	}
	// The flags are also checked for a tune file, which does not use them.
	flags.Only(t, reads, flags.Dumps)
	flags.Numbers(t, reads)
	said := report.Of(t.Reports())
	var verdicts strings.Builder
	if len(named) == 0 {
		one := of(t.Bytes(), "standard input", reads)
		says(&verdicts, one)
		t.Write(verdicts.String())
		if one.kind != neither && len(one.wrong) == 0 {
			os.Exit(tool.Done)
		}
		os.Exit(tool.Wrong)
	}
	files, err := dumps(named)
	if err != nil {
		t.Wrong(tool.Failed, err.Error())
	}
	at := ""
	if len(reads) > 0 {
		at = ", at " + strings.Join(reads, " ")
	}
	said.Say(report.Count(len(files), "file", "files") + " to read" + at)
	dumped, failed, tunes, placed := 0, 0, 0, 0
	for i, name := range files {
		var one result
		if data, err := os.ReadFile(name); err != nil {
			one = result{file: name, kind: dump, wrong: []string{"unreadable: " + flags.Reason(err)}}
		} else {
			one = of(data, name, reads)
		}
		said.Progress("read", i+1, len(files))
		switch one.kind {
		case dump:
			dumped++
			if len(one.wrong) > 0 {
				failed++
			}
		case tune:
			tunes++
			if len(one.wrong) > 0 {
				placed++
			}
		}
		says(&verdicts, one)
	}
	read := ""
	if tunes > 0 {
		read = fmt.Sprintf(", %s, %d wrong", report.Count(tunes, "tune file", "tune files"),
			placed)
	}
	if others := len(files) - dumped - tunes; others > 0 {
		read += ", " + report.Count(others, "file", "files") + " neither a dump nor a tune file"
	}
	fmt.Fprintf(&verdicts, "%s, %d wrong%s\n", report.Count(dumped, "dump", "dumps"), failed, read)
	t.Write(verdicts.String())
	if failed == 0 && placed == 0 {
		os.Exit(tool.Done)
	}
	os.Exit(tool.Wrong)
}

// of checks a dump or a tune file in the data. name is its name in the
// result.
func of(data []byte, name string, reads []string) result {
	if bytes.HasPrefix(data, ymxr.Magic) {
		file, err := ymxr.Read(data)
		if err != nil {
			return result{file: name, kind: tune,
				wrong: []string{"the tune file does not read: " + err.Error()}}
		}
		return result{file: name, kind: tune, pitched: ymxr.HasPitch(file.Effects),
			wrong: check.Places(file)}
	}
	if shared.IsArchive(data) {
		unpacked, err := shared.Unpack(data)
		if err != nil {
			return result{file: name, kind: dump,
				wrong: []string{"the archive does not unpack: " + err.Error()}}
		}
		data = unpacked
	}
	if !ym.IsDump(data) {
		return result{file: name, kind: neither}
	}
	wrong, err := check.Of(data, reads)
	if err != nil {
		return result{file: name, kind: dump,
			wrong: []string{"the converter fails on it: " + err.Error()}}
	}
	return result{file: name, kind: dump, wrong: wrong}
}

// says adds the lines with the result for a file to the verdicts.
func says(verdicts *strings.Builder, one result) {
	name := filepath.Base(one.file)
	switch {
	case one.kind == neither:
		fmt.Fprintln(verdicts, name+": neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file")
	case len(one.wrong) == 0 && one.kind == dump:
		fmt.Fprintln(verdicts, name+": replays to its dump")
	case len(one.wrong) == 0 && one.pitched:
		fmt.Fprintln(verdicts, name+": the source, mapping, cut and pitch numbers pass the check")
	case len(one.wrong) == 0:
		fmt.Fprintln(verdicts, name+": the source, mapping and cut numbers pass the check")
	default:
		fmt.Fprintln(verdicts, name+":")
		for _, line := range one.wrong {
			fmt.Fprintln(verdicts, "  "+line)
		}
	}
}

// dumps returns the files to check: those that are named, and for a directory
// the .ym and .ymxr files directly in it. A directory without these is an
// error.
func dumps(named []string) ([]string, error) {
	var out []string
	for _, name := range named {
		at, err := os.Stat(name)
		if err != nil {
			return nil, fmt.Errorf("cannot read %s: %s", name, flags.Reason(err))
		}
		if !at.IsDir() {
			out = append(out, name)
			continue
		}
		read, err := os.ReadDir(name)
		if err != nil {
			return nil, fmt.Errorf("cannot read %s: %s", name, flags.Reason(err))
		}
		var under []string
		for _, one := range read {
			lower := strings.ToLower(one.Name())
			if !strings.HasSuffix(lower, ".ym") && !strings.HasSuffix(lower, ".ymxr") {
				continue
			}
			// os.Stat follows a link, as the Java tree does, and one.IsDir
			// does not
			path := filepath.Join(name, one.Name())
			if at, err := os.Stat(path); err == nil && at.IsDir() {
				continue
			}
			under = append(under, path)
		}
		if len(under) == 0 {
			return nil, fmt.Errorf("no .ym or .ymxr file in %s", name)
		}
		sort.Strings(under)
		out = append(out, under...)
	}
	return out, nil
}
