package schema

import (
	"fmt"
	"maps"
	"slices"
	"strconv"

	"github.com/odipar/ymxr/go/internal/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// ShareLeast is the lowest number of rows of a sample that Share replaces. A
// transformation needs a page of 256 bytes in the workspace of the player for
// each timer that uses it (BINARIES.md 5.6). A sample of this length is as
// large as the pages for all four timers.
const ShareLeast = 1024

// ShareWhen is the condition for a sample to use the source of another one.
type ShareWhen int

const (
	// ShareSmaller is the default: where it saves bytes (ShareSaves).
	ShareSmaller ShareWhen = iota
	// ShareAlways is for -share.
	ShareAlways
	// ShareNever is for -separate.
	ShareNever
)

// The bytes that the transformations of shared samples need. They are
// measured, and ShareTest of the Java tree compares them with the files of the
// tools.
const (
	// ShareLookups is for the lookups in the player that is linked for a tune.
	ShareLookups = 6 << 10
	// ShareBuffered is for the same in a buffered player, in addition.
	ShareBuffered = 2 << 10
	// ShareCarried is for the same in a complete core (-carried), in addition.
	ShareCarried = 18 << 10
	// ShareBoth is for the same in a complete buffered core, in addition to both.
	ShareBoth = 6 << 10

	// A page of the workspace, for each timer and transformation (BINARIES.md
	// 5.6).
	sharePage = 256
	// The first mapping of a timer: the ring and the decoder of its column,
	// and the page for the identity.
	shareColumn = 1 << 10
	// The number of rows for which a packed mapping column has one byte.
	shareRowsAByte = 32
	// A transformation in the file, with its place in the index.
	shareTransformation = 40
	// The header of a source, with its place in the index.
	shareHeader = 20
)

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
// The sources are then smaller, but a player with transformations is larger,
// and a tick through one needs more cycles. The tools therefore only do this
// where it saves bytes (ShareSaves), unless a flag makes the choice
// (ShareWhen).
func Share(tune ymxs.Tune) (ymxs.Tune, int) {
	long := 0
	for _, one := range tune.Sources {
		if len(one.Table.Rows) >= ShareLeast {
			long++
		}
	}
	if long < 2 {
		return tune, 0
	}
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

// ShareSaves reports whether the tunes of a call need at most as many bytes
// with the shared samples as without. This is an estimate from the tunes,
// before they are packed, and it can be too low (tools.md 7.8). A set has the
// table of a source once, and one player and one workspace for all its tunes.
// lookups is the number of bytes by which a player with transformations is
// larger. It counts if the shared samples bring the first transformation of
// the call.
func ShareSaves(tunes, shared []ymxs.Tune, lookups int) bool {
	before, after := map[string]int{}, map[string]int{}
	transforms, needs := false, false
	files, workspace := 0, 0
	for n, tune := range tunes {
		rows, made := ymxs.Rows(tune), ymxs.Rows(shared[n])
		tablesOf(tune, rows, before)
		tablesOf(shared[n], made, after)
		had, has := selectedOf(rows), selectedOf(made)
		pages, columns := 0, 0
		for timer, parts := range has {
			for part := range parts {
				if !had[timer][part] {
					pages++
				}
			}
			if len(had[timer]) == 0 {
				columns++
			}
		}
		workspace = max(workspace, sharePage*pages+shareColumn*columns)
		files += shareTransformation*(countOf(has)-countOf(had)) +
			len(rows)/shareRowsAByte*columns
		transforms = transforms || len(had) > 0
		needs = needs || len(has) > 0
	}
	if !needs || transforms {
		lookups = 0
	}
	saved := 0
	for _, size := range before {
		saved += size
	}
	for _, size := range after {
		saved -= size
	}
	return saved >= files+workspace+lookups
}

// selectedOf returns the transformations that each timer selects.
func selectedOf(rows []ymxs.Row) map[ymxs.Timer]map[int]bool {
	out := map[ymxs.Timer]map[int]bool{}
	for _, row := range rows {
		for _, one := range ymxs.Operations(row) {
			for _, part := range ymxs.MappingOf(one.Operation) {
				if part.Value == ymxs.Identity {
					continue
				}
				if out[one.Timer] == nil {
					out[one.Timer] = map[int]bool{}
				}
				out[one.Timer][part.Value] = true
			}
		}
	}
	return out
}

// countOf returns the number of different transformations of all timers.
func countOf(selected map[ymxs.Timer]map[int]bool) int {
	all := map[int]bool{}
	for _, parts := range selected {
		maps.Copy(all, parts)
	}
	return len(all)
}

// tablesOf adds the tables of the sources that start to out, each with its
// size in a tune file. A column has an even number of bytes.
func tablesOf(tune ymxs.Tune, rows []ymxs.Row, out map[string]int) {
	for _, n := range startedOf(rows, nil) {
		table := tune.Sources[n-1].Table
		at, repeats := table.Repeat()
		width := len(table.Rows[0])
		key := []byte(fmt.Sprintln(at, repeats, width))
		for _, row := range table.Rows {
			for _, value := range row {
				key = append(key, byte(value))
			}
		}
		out[string(key)] = shareHeader + width*((len(table.Rows)+1)&^1)
	}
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
	for _, n := range startedOf(rows, nil) {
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
