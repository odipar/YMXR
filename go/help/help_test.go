package help

import (
	"os"
	"strings"
	"testing"
)

// Each command under go/cmd has a text, which begins with the tool's name
// and ends with the section of tools.md that defines the tool.
func TestEachCommandHasAText(t *testing.T) {
	entries, err := os.ReadDir("../cmd")
	if err != nil {
		t.Fatal(err)
	}
	var commands []os.DirEntry
	for _, entry := range entries {
		if entry.IsDir() {
			commands = append(commands, entry)
		}
	}
	if len(commands) != 16 {
		t.Fatalf("go/cmd has %d commands, and tools.md 2 lists sixteen", len(commands))
	}
	for _, command := range commands {
		text := Text(command.Name())
		if !strings.HasPrefix(text, command.Name()+": ") {
			t.Errorf("%s: the text begins %q", command.Name(), strings.SplitN(text, "\n", 2)[0])
		}
		if !strings.HasSuffix(text, "/doc/tools.md\n") {
			t.Errorf("%s: the last line is the URL of tools.md", command.Name())
		}
	}
}

// Each of the three names is the flag, at any place among the arguments; an
// argument that begins with one of them is another flag.
func TestAsked(t *testing.T) {
	for _, args := range [][]string{{"-help"}, {"-h"}, {"--help"}, {"-zz", "-h"}, {"one.ymxs", "--help"}} {
		if !Asked(args) {
			t.Errorf("%v is a call for the help", args)
		}
	}
	for _, args := range [][]string{{}, {"-hz"}, {"-helpful"}, {"-tHelp"}, {"help"}} {
		if Asked(args) {
			t.Errorf("%v is a call of the tool", args)
		}
	}
}
