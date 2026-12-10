package schedule

import (
	"bufio"
	"bytes"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"testing"

	"github.com/odipar/ymxr/go/ymxr"
)

// reference is a line of testdata/reference.jsonl: a tune played on the
// plain core of the #473 branch under the rig's timers (ref.py), the halts
// as [frame, effect, cycles from the play call] and the play calls' reads
// of a control register as [frame, effect, routine, whether it counts].
type reference struct {
	Name     string
	Rate     int
	R, RR    int
	Effects  int
	Frames   int
	Ticks    [4]int
	Halts    [][]float64
	Restarts [][]int
	Reads    [][]any
	Error    string
}

func references(t *testing.T) []reference {
	t.Helper()
	in, err := os.Open(filepath.Join("testdata", "reference.jsonl"))
	if err != nil {
		t.Fatal(err)
	}
	defer in.Close()
	var out []reference
	lines := bufio.NewScanner(in)
	lines.Buffer(nil, 64<<20)
	for lines.Scan() {
		var r reference
		if err := json.Unmarshal(lines.Bytes(), &r); err != nil {
			t.Fatal(err)
		}
		out = append(out, r)
	}
	if err := lines.Err(); err != nil {
		t.Fatal(err)
	}
	return out
}

func built(t *testing.T, name string) *Schedule {
	t.Helper()
	file, err := os.ReadFile(filepath.Join("testdata", "tunes", name))
	if err != nil {
		t.Fatal(err)
	}
	tune, err := ymxr.Read(file)
	if err != nil {
		t.Fatal(err)
	}
	s, err := Build(tune, 0)
	if err != nil {
		t.Fatal(err)
	}
	return s
}

// TestHaltsAsTheRig plays each tune and reads every halt back against the
// rig's: the frame, the effect and the cycles from the play call, to the
// bit; and each read of whether a timer counts against the plain core's
// read of the control register at that frame, where it makes one.
func TestHaltsAsTheRig(t *testing.T) {
	for _, ref := range references(t) {
		t.Run(ref.Name, func(t *testing.T) {
			if ref.Error != "" {
				t.Skip(ref.Error)
			}
			s := built(t, ref.Name)
			if s.Frames != ref.Frames {
				t.Errorf("%d frames, and the rig's %d", s.Frames, ref.Frames)
			}
			byFrame := func(h Halt) string {
				return fmt.Sprintf("%d %d %v", h.Frame, h.Effect, h.At)
			}
			var want []string
			for _, h := range ref.Halts {
				want = append(want, byFrame(Halt{Frame: int(h[0]), Effect: int(h[1]), At: h[2]}))
			}
			got := make(map[string]int)
			for _, h := range s.Halts {
				got[byFrame(h)]++
			}
			for _, w := range want {
				if got[w] == 0 {
					t.Errorf("the rig's halt %s is not the schedule's", w)
					continue
				}
				got[w]--
			}
			for h, n := range got {
				if n > 0 {
					t.Errorf("the schedule's halt %s is not the rig's", h)
				}
			}
			// the frame's first read of the timer: a remap in a row that
			// resets the timer reads the register before the reset
			plain := make(map[[2]int]bool)
			for _, r := range ref.Reads {
				at := [2]int{int(r[0].(float64)), int(r[1].(float64))}
				if _, read := plain[at]; !read {
					plain[at] = r[3].(float64) != 0
				}
			}
			for _, r := range s.Reads {
				if counts, read := plain[[2]int{r.Frame, r.Effect}]; read && counts != r.Counts {
					t.Errorf("frame %d, effect %d: the %s read counts %v, and the plain"+
						" core's %v", r.Frame, r.Effect, r.Kind, r.Counts, counts)
				}
			}
		})
	}
}

// TestReport writes each tune's schedule for the report (go test -v -run
// TestReport).
func TestReport(t *testing.T) {
	for _, ref := range references(t) {
		if ref.Error != "" {
			continue
		}
		s := built(t, ref.Name)
		differ, plain := 0, 0
		seen := make(map[[2]int]bool)
		for _, r := range ref.Reads {
			seen[[2]int{int(r[0].(float64)), int(r[1].(float64))}] = true
		}
		for _, r := range s.Reads {
			if r.Counts != r.Following {
				differ++
			}
			if seen[[2]int{r.Frame, r.Effect}] {
				plain++
			}
		}
		t.Logf("%-50.50s %3d Hz R %4d RR %4d frames %4d halts %3d reads %4d (plain core"+
			" %4d) differ %3d hard %X strict %X effects %X follows %X tracked %X %-9s"+
			" bits %d tau %.1f", ref.Name, s.Rate, ref.R, ref.RR, s.Frames, len(s.Halts),
			len(s.Reads), plain, differ, s.Hard, s.Strict, s.Effects, s.Follows, s.Tracked,
			s.Verdict, len(s.Changes), s.Tau)
	}
}

// verdict is a line of testdata/verdict.jsonl: a tune on the plain core
// and on the buffered core of pass 3e without a model block, which runs
// following (ref3e.py): per frame the selects of the records at the head
// of the advance, the frame code's first access to each, the timers'
// modes before the play call, and the rig's verdict, the effects whose
// select a first access reads other than the timer.
type verdict struct {
	Name   string
	Frames int
	Heads  [][4]int
	First  [][4]*string
	Modes  [][4]int
	Wrong  int
	Error  string
}

func TestFollowingAsTheBufferedCore(t *testing.T) {
	in, err := os.ReadFile(filepath.Join("testdata", "verdict.jsonl"))
	if err != nil {
		t.Fatal(err)
	}
	for _, line := range bytes.Split(bytes.TrimSpace(in), []byte("\n")) {
		var v verdict
		if err := json.Unmarshal(line, &v); err != nil {
			t.Fatal(err)
		}
		t.Run(v.Name, func(t *testing.T) {
			if v.Error != "" {
				t.Skip(v.Error)
			}
			s := built(t, v.Name)
			effects := s.Runs
			var rig []string
			for f := 0; f < min(v.Frames, s.Frames); f++ {
				for e := 0; e < 4; e++ {
					if effects&(1<<e) == 0 {
						continue
					}
					following := s.Followed[f]&(1<<e) != 0
					if head := v.Heads[f][e]&7 != 0; head != following {
						t.Errorf("frame %d, effect %d: following counts %v, and the buffered"+
							" core's %v", f, e, following, head)
					}
					if mode := v.Modes[f][e] != 0; mode != (s.Counting[f]&(1<<e) != 0) {
						t.Errorf("frame %d, effect %d: the timer counts %v, and the rig's %v",
							f, e, s.Counting[f]&(1<<e) != 0, mode)
					}
					if a := v.First[f][e]; a != nil && *a == "r" &&
						(v.Heads[f][e]&7 != 0) != (v.Modes[f][e] != 0) {
						rig = append(rig, fmt.Sprintf("%d/%d", f, e))
					}
				}
			}
			if s.Strict != v.Wrong {
				t.Errorf("the strict effects %X, and the rig's %X at reads %v", s.Strict,
					v.Wrong, rig)
			}
			reads := make(map[string]bool)
			for _, r := range s.Reads {
				at := fmt.Sprintf("%d/%d", r.Frame, r.Effect)
				reads[at] = true
				if a := v.First[min(r.Frame, len(v.First)-1)][r.Effect]; r.Frame < v.Frames &&
					(a == nil || *a != "r") {
					t.Errorf("frame %d, effect %d: a %s read, and the buffered core's first"+
						" access to the select %v", r.Frame, r.Effect, r.Kind, a)
				}
			}
			for f := 0; f < min(v.Frames, s.Frames); f++ {
				for e := 0; e < 4; e++ {
					at := fmt.Sprintf("%d/%d", f, e)
					if a := v.First[f][e]; a != nil && *a == "r" && !reads[at] {
						t.Errorf("frame %d, effect %d: the buffered core reads the select"+
							" and the schedule has no read", f, e)
					}
				}
			}
		})
	}
}

// TestCostAsTheSurvey compares the effects following runs for and those
// pass 3a tracks with the classes of the survey of #473 (classify.py, the
// rule of ymxr_mscan), in testdata/classes.jsonl.
func TestCostAsTheSurvey(t *testing.T) {
	in, err := os.ReadFile(filepath.Join("testdata", "classes.jsonl"))
	if err != nil {
		t.Fatal(err)
	}
	for _, line := range bytes.Split(bytes.TrimSpace(in), []byte("\n")) {
		var c struct {
			Name       string
			Case       string
			Tracked    int
			StartsOnce int `json:"starts_once"`
		}
		if err := json.Unmarshal(line, &c); err != nil {
			t.Fatal(err)
		}
		s := built(t, c.Name)
		if s.Follows != c.StartsOnce || s.Tracked != c.Tracked {
			t.Errorf("%s: follows %X and tracked %X, and the survey's %X and %X", c.Name,
				s.Follows, s.Tracked, c.StartsOnce, c.Tracked)
		}
	}
}

// TestVerdicts compares the verdict of each tune of the reference with the
// figures below; every other tune is Following with each set empty.
func TestVerdicts(t *testing.T) {
	type figures struct {
		hard, strict, effects int
		verdict               Verdict
	}
	want := map[string]figures{
		"map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr": {
			0, 4, 0, Following},
		"map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr": {
			0, 1, 0, Following},
		"map-v2-select-alone-on-the-halted-timer.ymxr":             {0, 1, 0, Following},
		"map-v4-stop-then-a-select-alone.ymxr":                     {0, 1, 0, Following},
		"map-v5-stop-then-a-start-at-the-kept-place.ymxr":          {0, 1, 0, Following},
		"map-v6-stop-and-count-then-a-select.ymxr":                 {0, 1, 0, Following},
		"map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr": {0, 1, 0, Following},
		"kit-cuts.ymxr":         {1, 1, 1, Scheduled},
		"kit-deferred.ymxr":     {1, 1, 1, Scheduled},
		"kit-sync.ymxr":         {0, 4, 0, Following},
		"crafted-gapped.ymxr":   {1, 1, 1, Scheduled},
		"crafted-drifting.ymxr": {1, 1, 1, Tracking},
	}
	for _, ref := range references(t) {
		if ref.Error != "" {
			continue
		}
		s := built(t, ref.Name)
		got := figures{s.Hard, s.Strict, s.Effects, s.Verdict}
		if got != want[ref.Name] {
			t.Errorf("%s: %+v, and %+v expected", ref.Name, got, want[ref.Name])
		}
	}
}

// TestSchedules compares the schedule of each scheduled tune with the
// figures below: the rows whose byte of the column is not 0, and tau.
func TestSchedules(t *testing.T) {
	want := map[string]struct {
		rows []int
		tau  float64
	}{
		"kit-cuts.ymxr":       {[]int{3, 8}, 648},
		"kit-deferred.ymxr":   {[]int{5, 32}, TauMost},
		"crafted-gapped.ymxr": {[]int{1, 9}, TauMost},
	}
	for name, w := range want {
		s := built(t, name)
		var rows []int
		for r, b := range s.Bits {
			if b != 0 {
				rows = append(rows, r)
			}
		}
		if fmt.Sprint(rows) != fmt.Sprint(w.rows) || s.Tau != w.tau {
			t.Errorf("%s: rows %v and tau %.1f, and %v and %.1f expected", name, rows, s.Tau,
				w.rows, w.tau)
		}
	}
}
