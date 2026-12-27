//go:build unix

package help

import (
	"os/signal"
	"syscall"
)

// A write to a closed pipe returns an error, so that the tool reports it and
// exits with 2 (doc/tools.md 3.5). Without this the signal SIGPIPE ends the
// program, as it does in the five commands of YMXS 0.19.2. The next release of
// YMXS has the same function in its package tool, and with that release this
// file can be deleted.
func init() {
	signal.Ignore(syscall.SIGPIPE)
}
