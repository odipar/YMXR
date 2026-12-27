//go:build unix

package ymxrcheck

import (
	"os"
	"os/exec"
	"strings"
	"testing"
)

// A closed pipe is a failed write: one line, and exit code 2 (doc/tools.md
// 3.5, 3.8). The test runs its program again as the tool, with a pipe as
// standard output whose reader is closed.
func TestAClosedPipeIsReported(t *testing.T) {
	if args, tool := os.LookupEnv("YMXR_CHECK_ARGS"); tool {
		os.Args = append([]string{"ymxr-check"}, strings.Fields(args)...)
		Main()
	}
	for _, args := range []string{"-silent", "-silent ymxrcheck.go", "-help"} {
		reader, writer, err := os.Pipe()
		if err != nil {
			t.Fatal(err)
		}
		reader.Close()
		var said strings.Builder
		run := exec.Command(os.Args[0], "-test.run=^TestAClosedPipeIsReported$")
		run.Env = append(os.Environ(), "YMXR_CHECK_ARGS="+args)
		run.Stdin = strings.NewReader("text")
		run.Stdout, run.Stderr = writer, &said
		err = run.Run()
		writer.Close()
		if run.ProcessState.ExitCode() != 2 ||
			said.String() != "ymxr-check: cannot write standard output\n" {
			t.Errorf("%s: %v, %q", args, err, said.String())
		}
	}
}
