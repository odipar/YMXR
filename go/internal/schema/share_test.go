package schema_test

import (
	"fmt"
	"testing"

	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxs/go/ymxs"
)

// These are the tests of ShareTest in the Java tree on the rule for shared
// samples, with the same numbers.

// sampleOf returns a sample with every volume from 0 to 15, each lowered by
// down.
func sampleOf(rows, down int) ymxs.Source {
	values := make([]int, rows)
	for row := range values {
		values[row] = max(0, row*7%16-down)
	}
	return ymxs.OnceSource(fmt.Sprintf("lower by %d", down), values)
}

// play returns a start of the whole source on the register, with this part of
// the mapping.
func play(source int, register ymxs.Register, part int) ymxs.Start {
	start := ymxs.Starting(source, ymxs.Setting(register), by10, 100, true, true, false,
		map[ymxs.Register]int{register: part}, ymxs.Cut{})
	start.Change.Cut = nil
	return start
}

// drums returns a tune of 64 rows. Each of the timers plays a sample of this
// length on another voice, at two volumes in turn, which are two sources.
func drums(length int, timers ...ymxs.Timer) ymxs.Tune {
	rows := make([]ymxs.Row, 64)
	for f := range rows {
		if voice := f % 8; voice < len(timers) {
			rows[f] = alone(timers[voice], play(1+f/8%2, ymxs.R8+ymxs.Register(voice), 0))
		}
	}
	return listing([]ymxs.Source{sampleOf(length, 0), sampleOf(length, 2)}, nil, rows, 0)
}

// savesOf reports whether the tunes share by the rule for a linked player.
func savesOf(tunes ...ymxs.Tune) bool {
	shared := make([]ymxs.Tune, len(tunes))
	for i, tune := range tunes {
		shared[i], _ = schema.Share(tune)
	}
	return schema.ShareSaves(tunes, shared, schema.ShareLookups)
}

// leastOf returns the lowest even length of a sample at which the tunes
// share.
func leastOf(tunes func(length int) []ymxs.Tune) int {
	low, high := schema.ShareLeast-2, 1<<16
	for high-low > 2 {
		length := (low + high) / 4 * 2
		if savesOf(tunes(length)...) {
			high = length
		} else {
			low = length
		}
	}
	return high
}

func TestTheRuleCountsWhatTheTransformationsNeed(t *testing.T) {
	for _, one := range []struct {
		want  int
		tunes func(length int) []ymxs.Tune
	}{
		{6144 + 40 + 256 + 1024 + 2 - 20, func(length int) []ymxs.Tune {
			return []ymxs.Tune{drums(length, ymxs.TimerA)}
		}},
		{6144 + 40 + 3*(256+1024+2) - 20, func(length int) []ymxs.Tune {
			return []ymxs.Tune{drums(length, ymxs.TimerA, ymxs.TimerB, ymxs.TimerD)}
		}},
		// a set has one player and one workspace, and the table of a source
		// once
		{6144 + 256 + 1024 + 2*(40+2) - 20, func(length int) []ymxs.Tune {
			return []ymxs.Tune{drums(length, ymxs.TimerA), drums(length, ymxs.TimerA)}
		}},
	} {
		if got := leastOf(one.tunes); got != one.want {
			t.Errorf("the samples share from %d rows, not %d", got, one.want)
		}
	}
}

func TestASetSharesIfNoTuneNeedsBothSources(t *testing.T) {
	tune := drums(20_000, ymxs.TimerA)
	if !savesOf(tune) {
		t.Error("the tune alone shares")
	}
	keeps := listing(tune.Sources, []ymxs.Transformation{half}, []ymxs.Row{
		alone(ymxs.TimerA, play(1, ymxs.R8, 0)),
		alone(ymxs.TimerA, play(2, ymxs.R8, 1))}, 0)
	if savesOf(tune, keeps) {
		t.Error("another tune needs both sources, and the set shares")
	}
}

func TestATuneWithTransformationsHasTheLookups(t *testing.T) {
	sources := []ymxs.Source{sampleOf(schema.ShareLeast, 0), sampleOf(schema.ShareLeast, 2),
		twelve}
	for part, want := range []bool{false, true} {
		tune := listing(sources, []ymxs.Transformation{half}, []ymxs.Row{
			alone(ymxs.TimerA, play(1, ymxs.R8, 0)),
			alone(ymxs.TimerA, play(2, ymxs.R8, 0)),
			alone(ymxs.TimerA, play(3, ymxs.R8, part))}, 0)
		if savesOf(tune) != want {
			t.Errorf("a square with part %d: the samples share is not %v", part, want)
		}
	}
}
