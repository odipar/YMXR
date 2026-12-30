package sndh

import (
	"fmt"
	"sort"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// The form of a page, which is the place of the entry for the value k (SPEC.md
// 3.4.4). In PagePlain it is at k. In PageMarked, for a column with a marker,
// it is at k, and for k up to 127 at k + 128 with bit 7 set. In PagePorts, for
// a counted source on setR7, it is for k up to 63 at k + 192 with bits 7 and 6
// set.
const (
	PagePlain  = 0
	PageMarked = 1
	PagePorts  = 2
)

// MostPages is the highest number of pages in a list, since its count is a
// byte.
const MostPages = 255

// PagesTag is the two bytes at the start of a list, by which it is found
// after the transformation block.
var PagesTag = []byte{'Y', 'P'}

// Targets for which the form of a page is different: setNoiseA is the first
// target with two columns where the mapped value does not have the marker,
// setBuzzer is the only one with three where it does (SPEC.md 1.10.1, 2.1),
// and a counted source on setR7 writes the bits of the ports (2.1.5).
const (
	pagesNoise  = 22
	pagesBuzzer = 21
	pagesMixer  = 7
)

// pagesEffect is the state of an effect while the rows are read.
type pagesEffect struct {
	target  int
	mapping int
	running bool
	forms   map[int]bool
}

func (one *pagesEffect) state() string {
	var forms []int
	for form := range one.forms {
		forms = append(forms, form)
	}
	sort.Ints(forms)
	return fmt.Sprint(one.target, one.mapping, one.running, forms)
}

// Pages returns the list of the pages that a tune needs for its mappings
// (SPEC.md 3.4.4). A page is a table of 256 bytes, in which the handler looks
// up a value. It is for one transformation, in one form, on one effect.
//
// A bound tune has the list after its transformation block (doc/BINARIES.md
// 1.2): the tag YP, a count, and for each page its effect, its form and its
// transformation, a byte each.
//
// The rows are read in the order in which a player reads them. The loop is
// read again and again, until every effect is at the repeat row in a state
// that it had there before. The state of an effect has its target, its
// mapping, whether a source runs on it, and the forms of the handlers that its
// timer can run. A deferred start adds its form to those before it, since the
// tick in which it happens is not in the rows.
//
// The effects in loops have a handler for each row of a short loop (LoopsOf).
// Such a short loop does not need a page. A list for every player has 0 there.
//
// The result is nil for a tune without mapping columns.
func Pages(tune ymxr.File, loops int) []byte {
	if !ymxr.HasMapping(tune.Effects) {
		return nil
	}
	pages := make([][]int, 4)
	listed := make([]map[int]bool, 4)
	effects := make([]*pagesEffect, 4)
	for i := range effects {
		listed[i] = map[int]bool{}
		effects[i] = &pagesEffect{forms: map[int]bool{}}
	}
	add := func(i, key int) {
		if !listed[i][key] {
			listed[i][key] = true
			pages[i] = append(pages[i], key)
		}
	}
	table := tune.Table
	columns := make([][]byte, ymxr.Mapped)
	for c := ymxr.Effect; c < ymxr.Mapped; c++ {
		columns[c] = table.Column(c)
	}
	// the mapping columns are 30 to 33 in every table that has them (SPEC.md
	// 3.3.5)
	for row := 0; row < table.Rows(); row++ {
		pagesPlay(tune, columns, row, effects, loops, add)
	}
	// the loop, until every effect is at the repeat row in a state that it
	// had there before
	seen := map[string]bool{}
	for table.Repeat() < table.Rows() {
		state := ""
		for _, one := range effects {
			state += one.state() + ";"
		}
		if seen[state] {
			break
		}
		seen[state] = true
		for row := table.Repeat(); row < table.Rows(); row++ {
			pagesPlay(tune, columns, row, effects, loops, add)
		}
	}
	// The list keeps a place for each later effect that needs a page. An
	// effect without a page in the list has no fallback pages (BINARIES.md
	// 1.1, 5.6).
	later := 0
	for _, one := range pages {
		if len(one) > 0 {
			later++
		}
	}
	list := append(append([]byte{}, PagesTag...), 0)
	n := len(PagesTag)
	for i := 0; i < 4; i++ {
		if len(pages[i]) > 0 {
			later--
		}
		for _, key := range pages[i] {
			if int(list[n]) < MostPages-later {
				list = append(list, byte(i), byte(key&0xFF), byte(key>>8))
				list[n]++
			}
		}
	}
	return list
}

// pagesPlay reads the columns of each effect in one row (SPEC.md 4.3,
// 1.10.2).
func pagesPlay(tune ymxr.File, columns [][]byte, row int, effects []*pagesEffect,
	loops int, add func(i, key int)) {
	for i := 0; i < 4; i++ {
		if tune.Effects&(1<<i) == 0 {
			continue
		}
		one := effects[i]
		t := ymxr.Effect + 4*i
		target := int(columns[t][row])
		source := int(columns[t+1][row])
		control := int(columns[t+2][row])
		mapping := int(columns[ymxr.MappingColumn+i][row])
		if target&0x80 != 0 {
			one.target = target & 0x7F
		}
		if source&0x80 != 0 {
			s := source & 0x7F
			if s == 0 {
				// a stop, which ignores its mapping column
				one.running = false
				one.forms = map[int]bool{}
				continue
			}
			if mapping&0x80 != 0 {
				one.mapping = mapping & 0x7F
			}
			form := -1
			if loops&(1<<i) == 0 || !ShortLoop(tune, s) {
				form = PageForm(tune, s, one.target)
			}
			if one.mapping != 0 && form >= 0 {
				add(i, one.mapping<<8|form)
			}
			deferred := control&0x80 != 0 && control&ymxr.Deferred != 0
			if !deferred || !one.running {
				one.forms = map[int]bool{}
			}
			if form >= 0 {
				one.forms[form] = true
			}
			one.running = true
		} else if mapping&0x80 != 0 {
			one.mapping = mapping & 0x7F
			if one.running && one.mapping != 0 {
				var forms []int
				for form := range one.forms {
					forms = append(forms, form)
				}
				sort.Ints(forms)
				for _, form := range forms {
					add(i, one.mapping<<8|form)
				}
			}
		}
	}
}

// CopyForm returns the form of a page for copy from frame on this target. It
// is that of a counted source: PagePorts on setR7, and PagePlain on the
// others (SPEC.md 3.4.4).
func CopyForm(target int) int {
	if target == pagesMixer {
		return PagePorts
	}
	return PagePlain
}

// PageForm returns the form of a page for source s on this target, or -1 if
// it does not need a page (SPEC.md 3.4.4).
//
//   - A square or a source of one row does not need a page, because the handler
//     has the mapped values itself. This is different if the tune has cut
//     columns: with a cut, a tick reads such a source like any other source of
//     one column.
//   - A counted source is plain, or has the form of the ports on setR7.
//   - A source of one column with a marker is marked.
//   - One of two columns is plain on the targets for noise, and marked on the
//     others.
//   - One of three columns is marked on setBuzzer, and plain on the voices.
//   - A source on a pitch target does not need a page.
func PageForm(tune ymxr.File, s, target int) int {
	if tune.Copies() && s == tune.Count() {
		return CopyForm(target)
	}
	if s > len(tune.Sources) || ymxr.IsPitch(target) {
		return -1
	}
	source := tune.Sources[s-1]
	if tune.Counted[s-1] {
		if target == pagesMixer {
			return PagePorts
		}
		return PagePlain
	}
	switch source.Columns() {
	case 1:
		if source.Repeat() == 0 && (source.Rows() == 1 || source.Rows() == 2) &&
			!ymxr.HasCuts(tune.Effects) {
			return -1
		}
		return PageMarked
	case 2:
		if target >= pagesNoise {
			return PagePlain
		}
		return PageMarked
	}
	if target == pagesBuzzer {
		return PageMarked
	}
	return PagePlain
}

// PagesOf returns the number of pages in the list after the transformation
// block at at, or 0 if there is no list (BINARIES.md 1.1).
func PagesOf(bytes []byte, at int) int {
	end := listAt(bytes, at)
	if !tagged(bytes, end) {
		return 0
	}
	return int(bytes[end+len(PagesTag)])
}

// tagged reports whether the tag of a list is at at.
func tagged(bytes []byte, at int) bool {
	return at+len(PagesTag) < len(bytes) && bytes[at] == PagesTag[0] &&
		bytes[at+1] == PagesTag[1]
}

// listAt returns where the list is that belongs to the transformation block
// at at: after its index and its last transformation.
func listAt(bytes []byte, at int) int {
	count := ymxr.GetWord(bytes, at)
	end := at + 2 + 4*count
	for n := 0; n < count; n++ {
		table := at + ymxr.GetLong(bytes, at+2+4*n)
		if last := table + 2 + ymxr.GetWord(bytes, table); last > end {
			end = last
		}
	}
	return end
}

// AreaOf returns the size of the page area for a transformation block, if the
// area can have at most reach bytes. The pages are placed by the rule of
// BINARIES.md 5.6: those that do not fit share the fallback pages of their
// effect, fallback for each. The result is 0 if the list is empty, and -1 if
// even the fallback pages do not fit.
func AreaOf(block []byte, reach, fallback int) int {
	pages := PagesOf(block, 0)
	if pages == 0 {
		return 0
	}
	first := listAt(block, 0) + len(PagesTag) + 1
	pairs := map[int]bool{}
	last := make([]int, 4)
	for j := 0; j < pages; j++ {
		effect := int(block[first+3*j])
		pairs[effect<<8|int(block[first+3*j+1])] = true
		last[effect&3] = j + 1
	}
	tables := len(pairs)*ymxr.GetWord(block, 0) + PageSpan
	most := floorDiv(reach-tables, PageBytes)
	placed, dropped := pages, 0
	for placed+fallback*dropped > most {
		placed--
		if placed < 0 {
			return -1
		}
		dropped = 0
		for _, one := range last {
			if one > placed {
				dropped++
			}
		}
	}
	return tables + PageBytes*(placed+fallback*dropped)
}

// LeastOf returns the smallest page area that a block can have: its tables,
// and the fallback pages of each effect in its list (BINARIES.md 5.6).
func LeastOf(block []byte, fallback int) int {
	pages := PagesOf(block, 0)
	first := listAt(block, 0) + len(PagesTag) + 1
	pairs := map[int]bool{}
	effects := map[int]bool{}
	for j := 0; j < pages; j++ {
		effects[int(block[first+3*j])] = true
		pairs[int(block[first+3*j])<<8|int(block[first+3*j+1])] = true
	}
	return len(pairs)*ymxr.GetWord(block, 0) + PageSpan + PageBytes*fallback*len(effects)
}

func floorDiv(a, b int) int {
	q := a / b
	if a%b != 0 && (a < 0) != (b < 0) {
		q--
	}
	return q
}
