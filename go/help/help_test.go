package help

import (
	"os"
	"strings"
	"testing"

	ymxs "github.com/odipar/ymxs/go/help"
)

// shared has the commands of YMXS, whose help comes from there.
var shared = map[string]bool{"ym-to-ymxs": true, "ymxs-check": true, "ymxs-merge": true,
	"ymxs-json-to-csv": true, "ymxs-csv-to-json": true}

// Every command in go/cmd must have a help text, here or in YMXS. It must
// begin with the name of the tool, and end with the section of tools.md about
// the tool.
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
		text := ""
		if shared[command.Name()] {
			text = ymxs.Text(command.Name())
		} else {
			text = Text(command.Name())
		}
		if !strings.HasPrefix(text, command.Name()+": ") {
			t.Errorf("%s: the text begins %q", command.Name(), strings.SplitN(text, "\n", 2)[0])
		}
		if !strings.HasSuffix(text, "/doc/tools.md\n") {
			t.Errorf("%s: the last line is the URL of tools.md", command.Name())
		}
		if !shared[command.Name()] && !strings.HasSuffix(text,
			"/YMXR/blob/v"+Version()+"/doc/tools.md\n") {
			t.Errorf("%s: the URL is that of the release", command.Name())
		}
	}
}

// Each name for the help or the release is a flag anywhere in the arguments.
// An argument that only begins with one of them is another flag.
func TestAsked(t *testing.T) {
	for _, args := range [][]string{{"-help"}, {"-h"}, {"--help"}, {"-zz", "-h"}, {"one.ymxs", "--help"},
		{"-version"}, {"-zz", "--version"}} {
		if !Asked(args) {
			t.Errorf("%v is a call for the help or the release", args)
		}
	}
	for _, args := range [][]string{{}, {"-hz"}, {"-helpful"}, {"-tHelp"}, {"help"},
		{"-versions"}, {"version"}} {
		if Asked(args) {
			t.Errorf("%v is a call of the tool", args)
		}
	}
}
