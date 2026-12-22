// Package report prints what a tool does, and collects its warnings.
//
// A tool prints its report by default, and -silent turns it off. Code that
// uses this as a library passes a quiet report, so that a test or a run over
// thousands of dumps only prints its lines.
//
// The report goes to standard error, and the result of the tool to standard
// output. A program or a file that reads the result therefore gets the same
// with and without the report.
//
// A long run prints its progress. A line comes when another tenth of the run
// is done, but not within a second after the one before it. A short run
// therefore does not print progress, and one of minutes prints about ten
// lines. These are ordinary lines, so a log file has them too.
package report

import (
	"fmt"
	"io"
	"os"
	"strconv"
	"strings"
	"sync"
	"time"
)

// name is the width of the name in a row of the report.
const name = 22

// apart is the shortest time between two lines of progress.
const apart = time.Second

// Report is the report of a run.
type Report struct {
	mutex sync.Mutex
	notes []string
	says  bool
	to    io.Writer

	// The tenth of the run at the last line of progress, and the time of that
	// line.
	tenth int
	last  time.Time

	// Preempted is the number of frames in which a drum kept a SID on the
	// same voice from running.
	Preempted    int
	Sinus        int
	MissingDrums int
	CutAtRepeat  int
}

// Fixed returns v with this number of digits after the point, in the same way
// as %.Nf in Java: it rounds the shortest decimal number that reads as v,
// with halves up. %.Nf in Go rounds the exact value, with halves to even. For
// 3,600 of 57,600, which is 6.25 per cent, it would write 6.2 instead of 6.3.
func Fixed(v float64, places int) string {
	digits := strconv.FormatFloat(v, 'f', -1, 64)
	sign := ""
	if strings.HasPrefix(digits, "-") {
		sign, digits = "-", digits[1:]
	}
	whole, frac, _ := strings.Cut(digits, ".")
	if len(frac) <= places {
		frac += strings.Repeat("0", places-len(frac))
	} else {
		up := frac[places] >= '5'
		frac = frac[:places]
		if up {
			// add one to the last digit that is kept, and carry to the left
			kept := []byte(whole + frac)
			i := len(kept) - 1
			for ; i >= 0 && kept[i] == '9'; i-- {
				kept[i] = '0'
			}
			if i < 0 {
				kept = append([]byte{'1'}, kept...)
			} else {
				kept[i]++
			}
			whole, frac = string(kept[:len(kept)-places]), string(kept[len(kept)-places:])
		}
	}
	if places == 0 {
		return sign + whole
	}
	return sign + whole + "." + frac
}

// Count returns a count with its noun: one for a count of 1, and many for the
// others (tools.md 1.9).
func Count[N ~int | ~int32 | ~int64](count N, one, many string) string {
	if count == 1 {
		return fmt.Sprintf("%d %s", count, one)
	}
	return fmt.Sprintf("%d %s", count, many)
}

// Quiet returns a report that does not print.
func Quiet() *Report {
	return Of(false)
}

// Of returns a report that prints if says is set.
func Of(says bool) *Report {
	return To(says, os.Stderr)
}

// To returns a report that prints to this writer if says is set.
func To(says bool, to io.Writer) *Report {
	return &Report{says: says, to: to, tenth: -1, last: time.Now()}
}

// Says reports whether this report prints. Code that needs much work for a
// line tests this first.
func (r *Report) Says() bool {
	return r.says
}

// Say prints a line, without an indent.
func (r *Report) Say(line string) {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	r.said(line)
}

func (r *Report) said(line string) {
	if r.says {
		fmt.Fprintln(r.to, line)
	}
}

// Step prints a line with an indent, as a detail of the line above it.
func (r *Report) Step(line string) {
	r.Say("  " + line)
}

// Row prints a row of a table: a name and its value.
func (r *Report) Row(named, what string) {
	if r.says {
		r.Say(fmt.Sprintf("  %-*s %s", name, named, what))
	}
}

// Progress prints how many steps of a run are done. It only prints when
// another tenth of the run is done, and at least a second after the last line
// of progress.
func (r *Report) Progress(what string, done, of int) {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	if !r.says || of <= 0 {
		return
	}
	now := done * 10 / of
	clock := time.Now()
	if now == r.tenth || clock.Sub(r.last) < apart {
		return
	}
	r.tenth = now
	r.last = clock
	r.said(fmt.Sprintf("  %s %d of %d (%d%%)", what, done, of, done*100/of))
}

// Note adds a warning. If the report is quiet, the tool prints it at the end.
func (r *Report) Note(text string) {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	r.notes = append(r.notes, text)
	r.said("  note: " + text)
}

// Unsaid returns the warnings that the tool still has to print. These are the
// counts, which are only complete at the end, and with a quiet report also
// those from Note.
func (r *Report) Unsaid() []string {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	all := r.all()
	if r.says {
		return all[len(r.notes):]
	}
	return all
}

// Notes returns all warnings of the run.
func (r *Report) Notes() []string {
	r.mutex.Lock()
	defer r.mutex.Unlock()
	return r.all()
}

func (r *Report) all() []string {
	out := append([]string{}, r.notes...)
	if r.Sinus > 0 {
		out = append(out, Count(r.Sinus, "sinus SID frame", "sinus SID frames")+
			" dropped: the reference player runs an empty handler for them")
	}
	if r.MissingDrums > 0 {
		out = append(out, Count(r.MissingDrums, "digidrum trigger", "digidrum triggers")+
			" dropped: the file has no sample at that number")
	}
	if r.CutAtRepeat > 0 {
		out = append(out, Count(r.CutAtRepeat, "digidrum", "digidrums")+
			" stopped at the row the tune repeats to")
	}
	if r.Preempted > 0 {
		out = append(out, Count(r.Preempted, "frame", "frames")+
			" on which a drum kept a SID from running on its voice")
	}
	return out
}
