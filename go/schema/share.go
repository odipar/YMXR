package schema

import (
	"maps"
	"slices"
	"strconv"

	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// ShareLeast is the lowest number of rows of a sample that Share replaces. A
// transformation needs a page of 256 bytes in the workspace of the player for
// each timer that uses it (BINARIES.md 5.6). A sample of this length is as
// large as the pages for all four timers.
const ShareLeast = 1024

// Share returns a tune that writes the same values, but has one source for a
// sample that plays at several volumes. It also returns the number of samples
// that it replaced.
//
// A sample is a source that only starts on a volume register, without a
// transformation. If a map of the volumes makes its rows from those of
// another sample, its starts use that other one, through a transformation
// with this map. The transformations of the tune are used first, and a new
// one is added if none of them fits.
//
// The tune is then smaller, but a tick through a transformation needs more
// cycles. The tools therefore only do this with the flag -share.
func Share(tune ymxs.Tune) (ymxs.Tune, int) {
	rows := ymxs.Rows(tune)
	repeat := len(rows)
	if at, repeats := tune.Table.Repeat(); repeats {
		repeat = at
	}
	passes := passesOf(rows, repeat)
	// The entries that each part of a mapping selects. Part 0 is the identity.
	parts := [][]int{make([]int, ymxs.Most(ymxs.R8)+1)}
	for volume := range parts[0] {
		parts[0][volume] = volume
	}
	for _, one := range tune.Transformations {
		parts = append(parts, one.Entries)
	}
	type use struct{ source, part int }
	replaced := map[int]use{}
	var kept []int
	for _, n := range samplesOf(tune, rows, repeat, passes) {
		for _, other := range kept {
			part := partOf(&parts, tune.Sources[other-1], tune.Sources[n-1])
			if part != open {
				replaced[n] = use{source: other, part: part}
				break
			}
		}
		if _, is := replaced[n]; !is {
			kept = append(kept, n)
		}
	}
	if len(replaced) == 0 {
		return tune, 0
	}
	out := slices.Clone(rows)
	for f, row := range rows {
		out[f].Operations = maps.Clone(row.Operations)
		for timer, one := range row.Operations {
			start, is := one.(ymxs.Start)
			if !is {
				continue
			}
			other, replaces := replaced[start.Source]
			// A timer keeps its mapping for the next start. Every start
			// therefore sets the part that it had, or that of its sample. A
			// part can also differ between the first pass and the loop. The
			// start then cannot set it, and the tune stays as it is.
			mapping := map[ymxs.Register]int{}
			for _, after := range passes.after(f, timer) {
				registers := ymxs.TargetRegisters(after.Target)
				last := registers[len(registers)-1]
				part := after.Part(last)
				if replaces {
					part = other.part
				}
				if before, set := mapping[last]; set && before != part {
					return tune, 0
				}
				mapping[last] = part
			}
			for register, part := range start.Change.Mapping {
				if _, set := mapping[register]; !set {
					mapping[register] = part
				}
			}
			start.Change.Mapping = mapping
			if replaces {
				start.Source = other.source
			}
			out[f].Operations[timer] = start
		}
	}
	list := slices.Clone(tune.Transformations)
	for n := len(list) + 1; n < len(parts); n++ {
		list = append(list, ymxs.Transformation{Name: "volumes " + strconv.Itoa(n),
			Entries: parts[n]})
	}
	tune.Transformations = list
	if repeat < len(rows) {
		tune.Table = ymxs.Repeating(out, repeat)
	} else {
		tune.Table = ymxs.Once(out)
	}
	return tune, len(replaced)
}

// samplesOf returns the numbers of the sources that Share can replace, or use
// for another one. They have ShareLeast rows or more, and only start on a
// volume register with the identity. No remap comes while they can run, since
// it would replace the transformation of the start.
//
// The samples with the most different volumes come first, because a sample
// can only replace one that has as many or fewer.
func samplesOf(tune ymxs.Tune, rows []ymxs.Row, repeat int, passes passes) []int {
	others := map[int]bool{}
	running := map[ymxs.Timer]map[int]bool{}
	for _, from := range []int{0, repeat} {
		for f := from; f < len(rows); f++ {
			for _, one := range ymxs.Operations(rows[f]) {
				switch o := one.Operation.(type) {
				case ymxs.Start:
					// The source before a deferred start runs on until the
					// switch.
					if !o.Deferred || running[one.Timer] == nil {
						running[one.Timer] = map[int]bool{}
					}
					running[one.Timer][o.Source] = true
					for _, after := range passes.after(f, one.Timer) {
						set, is := after.Target.(ymxs.SetRegister)
						if !is || set.Register < ymxs.R8 || set.Register > ymxs.R10 ||
							after.Part(set.Register) != ymxs.Identity {
							others[o.Source] = true
						}
					}
				case ymxs.Change:
					if len(o.Mapping) != 0 {
						maps.Copy(others, running[one.Timer])
					}
				}
			}
		}
	}
	volumes := map[int]int{}
	var out []int
	for _, n := range startedOf(rows) {
		values := tune.Sources[n-1].Table.Rows
		if others[n] || len(values) < ShareLeast {
			continue
		}
		seen := map[int]bool{}
		for _, row := range values {
			seen[row[0]] = true
		}
		volumes[n] = len(seen)
		out = append(out, n)
	}
	slices.SortStableFunc(out, func(a, b int) int { return volumes[b] - volumes[a] })
	return out
}

// partOf returns the first of the parts that makes the rows of sample to from
// those of sample from. If there is none it adds one. The result is open if
// the rows of to are not a map of those of from, or if the tune would have too
// many transformations.
func partOf(parts *[][]int, from, to ymxs.Source) int {
	a, once := from.Table.Repeat()
	b, again := to.Table.Repeat()
	if a != b || once != again || len(from.Table.Rows) != len(to.Table.Rows) {
		return open
	}
	entries := slices.Repeat([]int{open}, ymxs.Most(ymxs.R8)+1)
	for r, row := range from.Table.Rows {
		volume, value := row[0], to.Table.Rows[r][0]
		if entries[volume] != open && entries[volume] != value {
			return open
		}
		entries[volume] = value
	}
	for part, one := range *parts {
		fits := true
		for volume, value := range entries {
			fits = fits && (value == open || volume < len(one) && one[volume] == value)
		}
		if fits {
			return part
		}
	}
	if len(*parts) > ymxr.MostTransformations {
		return open
	}
	for volume := range entries {
		entries[volume] = max(entries[volume], 0)
	}
	*parts = append(*parts, entries)
	return len(*parts) - 1
}
