package sndh

import (
	"fmt"
	"regexp"
	"sort"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/ymxr"
)

// Kinds are the handler kinds that are blocks: the general handler is in
// each effect's block.
var Kinds = []string{"square", "one", "counted", "two", "three", "envelope", "countedthree",
	"synced"}

// Lookups are the lookup kinds, each a block on each effect: the general,
// the counted, two columns, noise, buzzer, voice, the counted of two
// columns and the counted on noise (68k/player/lookup_kinds.S).
var Lookups = []string{"lk", "lc", "lt", "ln", "lb", "lv", "le", "lf", "lg", "lh"}

// Blocks are the blocks a core's pieces belong to, in the order
// doc/LINKER.md lists them: each handler kind, which init's loop over it
// is, and its instance on each effect; the start of several columns; each
// effect's frame code, general handler and timer code; init's and stop's
// work for the effects; each effect's remap and deferred start; the cut's
// routines and each effect's paths that read the cut column; the lookup's
// routines and tables; each lookup kind and its instance on each effect;
// and align, the padding before the second bank.
var Blocks = func() []string {
	var all []string
	for _, kind := range Kinds {
		all = append(all, kind)
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", kind, i))
		}
	}
	all = append(all, "several")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("effect%d", i))
	}
	all = append(all, "effects")
	for _, part := range []string{"map", "defer"} {
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", part, i))
		}
	}
	all = append(all, "cut")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("cut%d", i))
	}
	all = append(all, "lookup")
	for _, kind := range Lookups {
		all = append(all, kind)
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", kind, i))
		}
	}
	all = append(all, "copy", "sync", "copysync", "claims")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("claim%d", i))
	}
	return append(all, "claimsync", "claimcopysync", "align")
}()

// Piece is a run of bytes of a core a player linked for one song leaves
// out: its name, <block>_<n>, its first byte and the byte past its last.
type Piece struct {
	Name     string
	From, To int
}

// Block is the block the piece is of.
func (p Piece) Block() string {
	return p.Name[:strings.LastIndex(p.Name, "_")]
}

// Field is a value of the core that moves where a piece is left out: its
// offset, its width in bytes, and for each piece whose end it refers
// across, the coefficient c (doc/LINKER.md, The library).
type Field struct {
	At, Width int
	Moves     map[string]int
}

// Mask is a word of the core, at the label ymxr_k_<prefix>, that a link
// writes with bit i set where it keeps block <prefix>i.
type Mask struct {
	Prefix string
	At     int
}

// Zero is a table of four words, each effect's handler of a kind, at the
// label ymxr_z_<prefix>: a link writes word i with 0, the table's first
// byte, where it leaves block <prefix>i out. A start compares the running
// handler with the table.
type Zero struct {
	Prefix string
	At     int
}

// Twin is a piece of the second bank, Copy, and the piece of the first it
// copies, First: a link leaves both out or keeps both, at one length, and
// a field's coefficient for the two is First's.
type Twin struct {
	Copy, First string
}

// Align is a piece of padding, Gap, whose length a link sets: the byte
// Base past its end, linked, is the byte Add past Anchor, linked, modulo
// 256. A lookup instance's page read is Base past the gap before it, and
// its effect's reference is Add past ymxr_ref (68k/player/lookup_ref.S),
// the word at Word, which a link writes with the reference it picks; -1
// where Add is a constant.
type Align struct {
	Gap                     string
	Base, Anchor, Add, Word int
}

// Pieces is the table of a core: its pieces, its masks, its zeros, its
// twins, its aligns and its fields, in the core's order.
type Pieces struct {
	Pieces []Piece
	Masks  []Mask
	Zeros  []Zero
	Twins  []Twin
	Aligns []Align
	Fields []Field
}

var move = regexp.MustCompile(`^([a-z][a-z0-9]*_[0-9]+)(?:\.\.([a-z][a-z0-9]*_[0-9]+))?([+-][0-9]+)$`)

// ReadPieces is the table in that text: a line a piece, a mask, a zero, a
// twin, an align and a field.
func ReadPieces(text string) (Pieces, error) {
	var table Pieces
	index := map[string]int{}
	for _, line := range strings.Split(text, "\n") {
		word := strings.Split(line, " ")
		switch {
		case word[0] == "piece" && len(word) == 4:
			from, err1 := strconv.Atoi(word[2])
			to, err2 := strconv.Atoi(word[3])
			if err1 != nil || err2 != nil {
				return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
			}
			table.Pieces = append(table.Pieces, Piece{word[1], from, to})
		case word[0] == "mask" && len(word) == 3:
			at, err := strconv.Atoi(word[1])
			if err != nil {
				return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
			}
			table.Masks = append(table.Masks, Mask{word[2], at})
		case word[0] == "zero" && len(word) == 3:
			at, err := strconv.Atoi(word[1])
			if err != nil {
				return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
			}
			table.Zeros = append(table.Zeros, Zero{word[2], at})
		case word[0] == "twin" && len(word) == 3:
			table.Twins = append(table.Twins, Twin{word[1], word[2]})
		case word[0] == "align" && (len(word) == 5 || len(word) == 6):
			base, err1 := strconv.Atoi(word[2])
			anchor, err2 := strconv.Atoi(word[3])
			add, err3 := strconv.Atoi(word[4])
			at, err4 := -1, error(nil)
			if len(word) == 6 {
				at, err4 = strconv.Atoi(word[5])
			}
			if err1 != nil || err2 != nil || err3 != nil || err4 != nil {
				return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
			}
			table.Aligns = append(table.Aligns, Align{word[1], base, anchor, add, at})
		case word[0] == "field" && len(word) >= 4:
			at, err1 := strconv.Atoi(word[1])
			width, err2 := strconv.Atoi(word[2])
			if err1 != nil || err2 != nil {
				return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
			}
			for k := len(index); k < len(table.Pieces); k++ {
				index[table.Pieces[k].Name] = k
			}
			moves := map[string]int{}
			for _, one := range word[3:] {
				m := move.FindStringSubmatch(one)
				from, ok1 := 0, false
				to, ok2 := 0, false
				if m != nil {
					from, ok1 = index[m[1]]
					to, ok2 = from, ok1
					if m[2] != "" {
						to, ok2 = index[m[2]]
					}
				}
				if !ok1 || !ok2 || to < from {
					return Pieces{}, fmt.Errorf("a field's move reads %s", one)
				}
				c, _ := strconv.Atoi(m[3])
				for k := from; k <= to; k++ {
					moves[table.Pieces[k].Name] = c
				}
			}
			table.Fields = append(table.Fields, Field{at, width, moves})
		case line != "":
			return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
		}
	}
	return table, nil
}

// Text is the table as the build writes it.
func (t Pieces) Text() string {
	var out strings.Builder
	for _, p := range t.Pieces {
		fmt.Fprintf(&out, "piece %s %d %d\n", p.Name, p.From, p.To)
	}
	for _, m := range t.Masks {
		fmt.Fprintf(&out, "mask %d %s\n", m.At, m.Prefix)
	}
	for _, z := range t.Zeros {
		fmt.Fprintf(&out, "zero %d %s\n", z.At, z.Prefix)
	}
	for _, w := range t.Twins {
		fmt.Fprintf(&out, "twin %s %s\n", w.Copy, w.First)
	}
	for _, a := range t.Aligns {
		fmt.Fprintf(&out, "align %s %d %d %d", a.Gap, a.Base, a.Anchor, a.Add)
		if a.Word >= 0 {
			fmt.Fprintf(&out, " %d", a.Word)
		}
		out.WriteString("\n")
	}
	for _, f := range t.Fields {
		fmt.Fprintf(&out, "field %d %d", f.At, f.Width)
		// A run of pieces in the table's order with one coefficient is
		// one word, first..last+c.
		first, last, c := -1, -1, 0
		for i := 0; i <= len(t.Pieces); i++ {
			move, ok := 0, false
			if i < len(t.Pieces) {
				move, ok = f.Moves[t.Pieces[i].Name]
			}
			if ok && first >= 0 && i == last+1 && move == c {
				last = i
				continue
			}
			if first >= 0 {
				fmt.Fprintf(&out, " %s", t.Pieces[first].Name)
				if last > first {
					fmt.Fprintf(&out, "..%s", t.Pieces[last].Name)
				}
				fmt.Fprintf(&out, "%+d", c)
			}
			first, last, c = -1, i, 0
			if ok {
				first, c = i, move
			}
		}
		out.WriteString("\n")
	}
	return out.String()
}

// Cuts is whether the build cuts a table from the core of that name: every
// SNDH core.
func Cuts(core string) bool {
	return strings.HasPrefix(core, "YMXR_sndh")
}

// CarriedPieces is the table carried beside the core of that name.
func CarriedPieces(core string) (Pieces, error) {
	text, err := binaries.Read(strings.TrimSuffix(core, ".bin") + ".pieces")
	if err != nil {
		return Pieces{}, err
	}
	return ReadPieces(string(text))
}

// Links is whether a set of these effects links: every set does, on the
// core its switches and its effects select.
func Links(defers, maps bool) bool {
	return true
}

// Kind is the block of a source's handler kind, or general for the
// general handler, which every player has (68k/player/init.S resolves
// the same shapes).
func Kind(source *dtx.Table, counted bool) string {
	switch {
	case counted && source.Columns() == 1:
		return "counted"
	case counted && source.Columns() == 2:
		return "envelope"
	case counted:
		return "countedthree"
	case source.Columns() == 2:
		return "two"
	case source.Columns() == 3:
		return "three"
	case source.Repeat() == 0 && source.Rows() == 2:
		return "square"
	case source.Repeat() == 0 && source.Rows() == 1:
		return "one"
	}
	return "general"
}

// BlocksOf is the blocks a set of tunes needs: effects, init's and stop's
// work for the effects, where a tune runs an effect; the block of each
// effect a tune runs, bits 0 to 3 of its effects byte, and its remap where
// the tune maps a value and a row sets the effect's mapping column, and
// its deferred start where the tune defers a start and a row of the effect
// does; for each source an effect's rows start, the instance of its
// handler kind on that effect and the kind's loop of init; several where a
// start is of a counted source or one of several columns; lookup, the
// lookup's routines and tables, where a tune is of version 10 or maps a
// value, bit 5 of its effects byte; the lookup instance of each kind an
// effect maps a source through, and the kind's loop of init; and align,
// the padding before the second bank; in the order of Blocks. An effect
// that cuts a source, in a tune of version 11 whose row sets the effect's
// cut column, needs its paths that read the column, cut0 for effect 0, the
// cut's routines, its remap, and the counted kinds and several that
// CountedOf reads in its rows. A tune of versions 13 to 16, which syncs a
// voice, needs sync, and copysync where it copies from frame. A tune with
// a claim list needs claims and the claims block of each effect the list
// names, and where it syncs a voice as well, claimsync, and claimcopysync
// where it copies from frame.
func BlocksOf(tunes []ymxr.File) []string {
	needed := map[string]bool{"align": true}
	for _, tune := range tunes {
		if tune.Version == ymxr.Version || ymxr.HasMapping(tune.Effects) {
			needed["lookup"] = true
		}
		claims := !tune.Claims.Empty()
		if ymxr.HasSyncs(tune.Effects) {
			needed["sync"] = true
			if tune.Copies() {
				needed["copysync"] = true
			}
			// the writes of the select masks in the sync's tests
			if claims {
				needed["claimsync"] = true
				if tune.Copies() {
					needed["claimcopysync"] = true
				}
			}
		}
		// the claim list, and the claim and the restore of each effect it
		// names (doc/claims.md 4.4)
		if claims {
			needed["claims"] = true
			for i := 0; i < 4; i++ {
				if tune.Claims.Effects()&(1<<i) != 0 {
					needed[fmt.Sprintf("claim%d", i)] = true
				}
			}
		}
		for _, lookup := range LookupsOf(tune) {
			needed[lookup] = true
			needed[lookup[:2]] = true
		}
		for _, block := range CountedOf(tune) {
			needed[block] = true
		}
		for i := 0; i < 4; i++ {
			if tune.Effects&(1<<i) == 0 {
				continue
			}
			needed[fmt.Sprintf("effect%d", i)] = true
			needed["effects"] = true
			cuts := CutsOf(tune, i)
			if cuts {
				needed["cut"] = true
				needed[fmt.Sprintf("cut%d", i)] = true
				needed[fmt.Sprintf("map%d", i)] = true
			}
			if ymxr.HasMapping(tune.Effects) && sets(tune, tune.Mapping(i), 0) {
				needed[fmt.Sprintf("map%d", i)] = true
			}
			if tune.Effects&ymxr.Defers != 0 && sets(tune, ymxr.Effect+4*i+2, ymxr.Deferred) {
				needed[fmt.Sprintf("defer%d", i)] = true
			}
			for _, target := range CopiesOf(tune, i) {
				// copy from frame runs the counted handler of its
				// target's columns, of the kinds the start of several
				// columns finds in its tables (copy.S)
				needed["copy"] = true
				kind := CopyKind(target)
				needed[kind] = true
				needed[fmt.Sprintf("%s%d", kind, i)] = true
				needed["several"] = true
			}
			targets := TargetsOf(tune, i)
			for _, s := range Started(tune, i) {
				source := tune.Sources[s-1]
				kind := Kind(source, tune.Counted[s-1])
				synced, other := false, false
				for target := range targets[s] {
					if target >= ymxr.SyncTarget {
						synced = true
					} else {
						other = true
					}
				}
				// a target of a sync runs its handler at every shape of
				// source (start.S, ymxr_widestart)
				if synced {
					needed["synced"] = true
					needed[fmt.Sprintf("synced%d", i)] = true
				}
				if kind != "general" && other {
					needed[kind] = true
					needed[fmt.Sprintf("%s%d", kind, i)] = true
				}
				if tune.Counted[s-1] || source.Columns() > 1 {
					needed["several"] = true
				}
			}
		}
	}
	var ordered []string
	for _, block := range Blocks {
		if needed[block] {
			ordered = append(ordered, block)
		}
	}
	return ordered
}

// CopyKind is the handler kind copy from frame runs on a target (copy.S): the
// counted handler of the target's columns, whose count of one row ends each
// pass, so a frame value has no marker.
func CopyKind(target int) string {
	if target >= ymxr.SyncTarget {
		return "synced"
	}
	switch CopyColumns(target) {
	case 1:
		return "counted"
	case 2:
		return "envelope"
	}
	return "countedthree"
}

// TargetsOf is the kept targets of effect i at each start of each table
// source, by source number: the target column last set on the effect,
// through the wrap, 0 before a row sets it.
func TargetsOf(tune ymxr.File, i int) map[int]map[int]bool {
	out := map[int]map[int]bool{}
	table := tune.Table
	t := ymxr.Effect + 4*i
	targets, sources := table.Column(t), table.Column(t+1)
	kept := 0
	for pass := 0; pass < 2; pass++ {
		from := 0
		if pass == 1 {
			from = table.Repeat()
		}
		for r := from; r < table.Rows(); r++ {
			target := int(targets[r])
			if target&0x80 != 0 {
				kept = target & 0x7F
			}
			s := int(sources[r])
			if s&0x80 != 0 && s&0x7F > 0 && s&0x7F <= len(tune.Sources) {
				if out[s&0x7F] == nil {
					out[s&0x7F] = map[int]bool{}
				}
				out[s&0x7F][kept] = true
			}
		}
	}
	return out
}

// CopyLookup is the lookup kind copy from frame runs on a target through a
// transformation, the counted lookup kind of its columns.
func CopyLookup(target int) string {
	return countedLookup(CopyColumns(target), target)
}

// CopyColumns is the columns of copy from frame on a target, a register each.
func CopyColumns(target int) int {
	switch {
	case target < 14:
		return 1
	case target >= 17 && target <= 21 && target != 20:
		return 3
	}
	return 2
}

// CopiesOf is the kept targets of effect i at each start of copy from frame,
// source S of a tune of version 12 (SPEC.md 3.1.7): the target column last set
// on the effect, through the wrap, 0 before a row sets it, each once in the
// order of the first start on it.
func CopiesOf(tune ymxr.File, i int) []int {
	if !tune.Copies() {
		return nil
	}
	var out []int
	seen := map[int]bool{}
	t := ymxr.Effect + 4*i
	targets, sources := tune.Table.Column(t), tune.Table.Column(t+1)
	kept := 0
	rows, repeat := tune.Table.Rows(), tune.Table.Repeat()
	for pass := 0; pass < 2; pass++ {
		from := 0
		if pass == 1 {
			from = repeat
		}
		for r := from; r < rows; r++ {
			if target := int(targets[r]); target&0x80 != 0 {
				kept = target & 0x7F
			}
			if int(sources[r]) == 0x80|tune.Count() && !seen[kept] {
				seen[kept] = true
				out = append(out, kept)
			}
		}
	}
	return out
}

// CutsOf is whether effect i cuts a source: the tune is of version 11,
// bit 6 of its effects byte, and a row sets the effect's cut column.
func CutsOf(tune ymxr.File, i int) bool {
	return ymxr.HasCuts(tune.Effects) && sets(tune, tune.CutColumn(i), 0)
}

// sets is whether a row of the tune sets column c, bit 7, with the bits of
// bits set too: the remap's piece of an effect's frame code runs where its
// mapping column is set, and the deferred start's where its control column
// defers a start.
func sets(tune ymxr.File, c int, bits byte) bool {
	if c >= tune.Table.Columns() {
		return false
	}
	for _, b := range tune.Table.Column(c) {
		if b&0x80 != 0 && b&bits == bits {
			return true
		}
	}
	return false
}

// LookupsOf is the lookup instances a tune runs, as blocks such as lt1:
// for each start of a source through a transformation, the kept mapping
// not 0, and each remap of a running source to a transformation, the
// lookup kind of the source on the target it started on. A square and a
// source of one row keep their entries in the identity handler. The rows
// are read as a player reads them, through the repeat row until each
// effect's state there is one it has had before, as the pages are read;
// a deferred start on a running timer adds its source to the ones a
// remap reaches. The counted kinds under a cut are CountedOf's.
func LookupsOf(tune ymxr.File) []string {
	var out []string
	if !ymxr.HasMapping(tune.Effects) {
		return out
	}
	seen := map[string]bool{}
	add := func(block string) {
		if !seen[block] {
			seen[block] = true
			out = append(out, block)
		}
	}
	var target, mapping [4]int
	running := [4]map[int]bool{{}, {}, {}, {}}
	table := tune.Table
	columns := ymxr.TableColumns(table)
	for row := 0; row < table.Rows(); row++ {
		lookupRow(tune, columns, row, &target, &mapping, &running, add)
	}
	states := map[string]bool{}
	for table.Repeat() < table.Rows() {
		var state strings.Builder
		for i := 0; i < 4; i++ {
			fmt.Fprintf(&state, "%d %d -1", target[i], mapping[i])
			for _, one := range sortedKeys(running[i]) {
				fmt.Fprintf(&state, " %d", one)
			}
			state.WriteString(";")
		}
		if states[state.String()] {
			break
		}
		states[state.String()] = true
		for row := table.Repeat(); row < table.Rows(); row++ {
			lookupRow(tune, columns, row, &target, &mapping, &running, add)
		}
	}
	return out
}

func sortedKeys(set map[int]bool) []int {
	keys := make([]int, 0, len(set))
	for k := range set {
		keys = append(keys, k)
	}
	sort.Ints(keys)
	return keys
}

// lookupRow is one row's effect columns for LookupsOf: a running source is
// kept with its target, its number times 64 plus the target.
func lookupRow(tune ymxr.File, columns [][]byte, row int, target, mapping *[4]int,
	running *[4]map[int]bool, add func(string)) {
	for i := 0; i < 4; i++ {
		if tune.Effects&(1<<i) == 0 {
			continue
		}
		t := ymxr.Effect + 4*i
		tg := int(columns[t][row])
		src := int(columns[t+1][row])
		control := int(columns[t+2][row])
		m := int(columns[tune.Mapping(i)][row])
		if tg&0x80 != 0 {
			target[i] = tg & 0x7F
		}
		if src&0x80 != 0 {
			s := src & 0x7F
			if s == 0 {
				running[i] = map[int]bool{}
				continue
			}
			if m&0x80 != 0 {
				mapping[i] = m & 0x7F
			}
			if mapping[i] != 0 {
				mapped(tune, s, target[i], i, add)
			}
			deferred := control&0x80 != 0 && control&ymxr.Deferred != 0
			if !deferred || len(running[i]) == 0 {
				running[i] = map[int]bool{}
			}
			running[i][s*64+target[i]] = true
		} else if m&0x80 != 0 {
			mapping[i] = m & 0x7F
			if mapping[i] != 0 {
				for _, one := range sortedKeys(running[i]) {
					mapped(tune, one/64, one%64, i, add)
				}
			}
		}
	}
}

// mapped adds the lookup instance on effect i of source s mapped on that
// target, the kind of its shape.
func mapped(tune ymxr.File, s, target, i int, add func(string)) {
	if kind := Lookup(tune, s, target); kind != "" {
		add(fmt.Sprintf("%s%d", kind, i))
	}
}

// CountedOf is the counted kinds a tune runs under a cut, as blocks such as
// counted and counted0, or lc and lc1: on each effect, the counted kind of
// the columns of each source the counted handler runs after a start under
// a cut 1 to 127 or a recut, the identity's where the source runs through
// it and the lookup's on the source's target where it runs through a
// transformation; and several where a recut to cut 0 leaves a source on
// the counted handler, whose place's reset under cut 0 runs
// ymxr_widereset. The rows are read as LookupsOf reads them. A stop leaves the effect no source; a
// start runs under the kept cut, on the counted handler where that cut is
// 1 to 127; a deferred start on an effect that runs a source keeps the cut
// and the mapping of its row while it is pending and may switch at any
// row after it; a remap moves a source between the identity's counted
// kind and the lookup's; and a recut aims the counted handler, but from
// cut 0 to cut 0 and where a recut with no start pending leaves the
// square's or the one-row source's handler running under the source's
// whole table (68k/player/cut.S, ymxr_recut).
func CountedOf(tune ymxr.File) []string {
	var out []string
	if !ymxr.HasCuts(tune.Effects) {
		return out
	}
	seen := map[string]bool{}
	add := func(block string) {
		if !seen[block] {
			seen[block] = true
			out = append(out, block)
		}
	}
	var all [4]under
	for i := range all {
		all[i].runs = map[runs]bool{}
	}
	table := tune.Table
	columns := ymxr.TableColumns(table)
	for row := 0; row < table.Rows(); row++ {
		countedRow(tune, columns, row, &all, add)
	}
	states := map[string]bool{}
	for table.Repeat() < table.Rows() {
		var state strings.Builder
		for i := range all {
			state.WriteString(all[i].String())
			state.WriteString(";")
		}
		if states[state.String()] {
			break
		}
		states[state.String()] = true
		for row := table.Repeat(); row < table.Rows(); row++ {
			countedRow(tune, columns, row, &all, add)
		}
	}
	return out
}

// runs is a source an effect runs, or runs once a pending start switches:
// its target, whether a cut 1 to 127 runs, its mapping, and whether the
// counted handler runs it.
type runs struct {
	source, target    int
	cut               bool
	mapping           int
	counting, pending bool
}

// under is an effect's state for CountedOf: the kept target, cut and
// mapping, and the sources it runs.
type under struct {
	target, cut, mapping int
	runs                 map[runs]bool
}

func (u under) String() string {
	each := make([]string, 0, len(u.runs))
	for one := range u.runs {
		each = append(each, fmt.Sprintf("%v", one))
	}
	sort.Strings(each)
	return fmt.Sprintf("%d %d %d %v", u.target, u.cut, u.mapping, each)
}

// countedRow is one row's effect columns for CountedOf.
func countedRow(tune ymxr.File, columns [][]byte, row int, all *[4]under,
	add func(string)) {
	for i := 0; i < 4; i++ {
		if tune.Effects&(1<<i) == 0 {
			continue
		}
		one := &all[i]
		t := ymxr.Effect + 4*i
		tg := int(columns[t][row])
		src := int(columns[t+1][row])
		control := int(columns[t+2][row])
		m := 0
		if ymxr.HasMapping(tune.Effects) {
			m = int(columns[tune.Mapping(i)][row])
		}
		x := int(columns[tune.CutColumn(i)][row])
		if tg&0x80 != 0 {
			one.target = tg & 0x7F
		}
		if src&0x80 != 0 {
			s := src & 0x7F
			if s == 0 {
				one.runs = map[runs]bool{}
				continue
			}
			if m&0x80 != 0 {
				one.mapping = m & 0x7F
			}
			if x&0x80 != 0 {
				one.cut = x & 0x7F
			}
			deferred := control&0x80 != 0 && control&ymxr.Deferred != 0
			pending := deferred && len(one.runs) > 0
			if !pending {
				one.runs = map[runs]bool{}
			}
			one.runs[runs{s, one.target, one.cut != 0, one.mapping, one.cut != 0, pending}] = true
		} else {
			if m&0x80 != 0 {
				one.mapping = m & 0x7F
				next := map[runs]bool{}
				for r := range one.runs {
					if r.pending {
						next[r] = true
					}
					next[runs{r.source, r.target, r.cut, one.mapping, r.counting, false}] = true
				}
				one.runs = next
			}
			if x&0x80 != 0 {
				one.cut = x & 0x7F
				pending := false
				for r := range one.runs {
					pending = pending || r.pending
				}
				next := map[runs]bool{}
				for r := range one.runs {
					if r.pending {
						next[r] = true
					}
					counting := r.counting || r.cut || one.cut != 0
					if !r.counting && !pending && whole(tune, r.source, one.cut) {
						counting = r.counting
					}
					next[runs{r.source, r.target, one.cut != 0, r.mapping, counting, false}] = true
				}
				one.runs = next
			}
		}
		for r := range one.runs {
			if !r.counting {
				continue
			}
			var kind string
			switch {
			case tune.Copies() && r.source == tune.Count():
				kind = CopyKind(r.target)
				if r.mapping != 0 {
					kind = CopyLookup(r.target)
				}
			case r.source >= 1 && r.source <= len(tune.Sources):
				source := tune.Sources[r.source-1]
				kind = Kind(source, true)
				if r.mapping != 0 {
					kind = countedLookup(source.Columns(), r.target)
				}
			default:
				continue
			}
			add(kind)
			add(fmt.Sprintf("%s%d", kind, i))
			if !r.cut {
				add("several")
			}
		}
	}
}

// whole is whether cut n is the whole table of source s, where a recut
// leaves its handler running: any cut of a source of the one-row kind,
// and cut 0 and rows 0 and 1 of a square (Kind; 68k/player/cut.S,
// ymxr_recut). A source of one row and several columns, and one that
// plays once, runs another handler, which a recut moves to the counted
// kind of its columns.
func whole(tune ymxr.File, s, n int) bool {
	if s < 1 || s > len(tune.Sources) {
		return false
	}
	switch Kind(tune.Sources[s-1], tune.Counted[s-1]) {
	case "one":
		return true
	case "square":
		if n == 0 {
			return true
		}
		if n > len(tune.Cuts) {
			return false
		}
		cut := tune.Cuts[n-1]
		return cut.First == 0 && cut.Last == 1
	}
	return false
}

// countedLookup is the lookup's counted kind of a source of that many
// columns on that target (68k/player/cut.S, ymxr_kstart).
func countedLookup(columns, target int) string {
	switch {
	case columns == 1:
		return "lc"
	case columns == 2 && target >= noise:
		return "lf"
	case columns == 2:
		return "le"
	case target == buzzer:
		return "lg"
	}
	return "lh"
}

// The first target that maps its first value, setNoiseA, and the target
// of three columns that maps its last, setBuzzer (SPEC.md 1.10.1).
const (
	noise  = 22
	buzzer = 21
)

// Lookup is the lookup kind of source s on that target, or "" for a square
// or a source of one row (68k/player/lookup_start.S, .kind).
func Lookup(tune ymxr.File, s, target int) string {
	if tune.Copies() && s == tune.Count() {
		return CopyLookup(target)
	}
	if s < 1 || s > len(tune.Sources) {
		return ""
	}
	switch Kind(tune.Sources[s-1], tune.Counted[s-1]) {
	case "square", "one":
		return ""
	case "general":
		return "lk"
	case "counted":
		return "lc"
	case "two":
		if target >= noise {
			return "ln"
		}
		return "lt"
	case "three":
		if target == buzzer {
			return "lb"
		}
		return "lv"
	case "countedthree":
		if target == buzzer {
			return "lg"
		}
		return "lh"
	}
	if target >= noise {
		return "lf"
	}
	return "le"
}

// gaps writes into lost the bytes each gap the link keeps loses: a gap's
// length puts the byte its align names on the offset modulo 256 of its
// anchor and add, the add of an instance's gap its effect's reference.
// Where pick, the link picks an effect's reference on its first gap it
// keeps: the reference that gap is 0 bytes for, or 2 bytes on from it
// where another effect's reference is on that offset.
func gaps(table Pieces, byName map[string]Piece, lost map[string]int, references map[int]int,
	pick bool) {
	linked := func(at int) int {
		by := 0
		for _, p := range table.Pieces {
			if p.To <= at {
				by += lost[p.Name]
			}
		}
		return at - by
	}
	for _, a := range table.Aligns {
		gap, ok := byName[a.Gap]
		if _, out := lost[a.Gap]; !ok || out {
			continue
		}
		from, anchor, add := linked(gap.From), linked(a.Anchor), a.Add
		if a.Word >= 0 {
			if _, chosen := references[a.Word]; pick && !chosen {
				references[a.Word] = free(references, (from+a.Base-anchor)&255)
			}
			add = references[a.Word]
		}
		length := (anchor + add - from - a.Base) & 255
		lost[a.Gap] = (gap.To - gap.From) - length
	}
}

// free is the first offset modulo 256 from at on, 2 bytes a step, that no
// reference picked is on.
func free(references map[int]int, at int) int {
	for {
		taken := false
		for _, n := range references {
			taken = taken || n == at
		}
		if !taken {
			return at
		}
		at = (at + 2) & 255
	}
}

func copyLost(lost map[string]int) map[string]int {
	out := make(map[string]int, len(lost))
	for k, v := range lost {
		out[k] = v
	}
	return out
}

func sum(lost map[string]int) int {
	total := 0
	for _, v := range lost {
		total += v
	}
	return total
}

// Started is the sources effect i's rows start: a source column with its
// bit 7 set and a number from 1 up (SPEC.md 1.8.3), a number of a source
// the tune has, in order.
func Started(tune ymxr.File, i int) []int {
	seen := map[int]bool{}
	for _, b := range tune.Table.Column(ymxr.Effect + 4*i + 1) {
		s := int(b & 0x7F)
		if b&0x80 != 0 && s > 0 && s <= len(tune.Sources) {
			seen[s] = true
		}
	}
	var out []int
	for s := 1; s <= len(tune.Sources); s++ {
		if seen[s] {
			out = append(out, s)
		}
	}
	return out
}

// LeftOut is the blocks the table has that the set named leaves out, in
// the order of Blocks.
func LeftOut(table Pieces, blocks []string) []string {
	kept := map[string]bool{}
	for _, block := range blocks {
		kept[block] = true
	}
	has := map[string]bool{}
	for _, p := range table.Pieces {
		has[p.Block()] = true
	}
	var out []string
	for _, block := range Blocks {
		if has[block] && !kept[block] {
			out = append(out, block)
		}
	}
	return out
}

// Link is the core linked for the blocks named: every piece of another
// block left out, each gap kept at the length its align sets, every field
// in the bytes kept moved by -c times the bytes each piece it refers
// across loses, each mask written with the blocks kept, and 0 in each
// table of a zero line for a handler left out (doc/LINKER.md, The link).
// A value that no longer fits its field is an error.
func Link(core []byte, table Pieces, blocks []string) ([]byte, error) {
	kept := map[string]bool{}
	for _, block := range blocks {
		kept[block] = true
	}
	// the bytes each piece loses: all of a piece left out, and a kept
	// gap's length less the length the alignment sets
	lost := map[string]int{}
	byName := map[string]Piece{}
	for _, p := range table.Pieces {
		byName[p.Name] = p
		if !kept[p.Block()] {
			lost[p.Name] = p.To - p.From
		}
	}
	// the gaps on the references as carried, and on the references
	// picked; the link keeps the shorter, and the carried on a tie
	carried := map[int]int{}
	var words []int
	for _, a := range table.Aligns {
		if _, seen := carried[a.Word]; a.Word >= 0 && !seen {
			carried[a.Word] = int(int16(ymxr.GetWord(core, a.Word)))
			words = append(words, a.Word)
		}
	}
	asCarried := copyLost(lost)
	gaps(table, byName, asCarried, carried, false)
	references := map[int]int{}
	picked := copyLost(lost)
	gaps(table, byName, picked, references, true)
	for _, at := range words {
		if _, chosen := references[at]; !chosen {
			references[at] = free(references, carried[at])
		}
	}
	if sum(picked) <= sum(asCarried) {
		references = carried
		lost = asCarried
	} else {
		lost = picked
	}
	for _, w := range table.Twins {
		if lost[w.Copy] != lost[w.First] {
			return nil, fmt.Errorf("piece %s loses %d bytes and %s, which it copies, %d",
				w.Copy, lost[w.Copy], w.First, lost[w.First])
		}
	}
	moved := append([]byte(nil), core...)
	for _, f := range table.Fields {
		by := 0
		for name, c := range f.Moves {
			by += c * lost[name]
		}
		if by == 0 {
			continue
		}
		if f.Width == 1 {
			value := int(int8(core[f.At])) - by
			// a short branch of 0 is a word branch on the 68000
			if value < -128 || value > 127 || value == 0 {
				return nil, fmt.Errorf("the byte field at %d is %d linked", f.At, value)
			}
			moved[f.At] = byte(value)
		} else {
			// the field at 26 is an offset from the core's first byte,
			// and every other word field a displacement
			value := int(int16(ymxr.GetWord(core, f.At))) - by
			least, most := -32768, 32767
			if f.At == coreHandlers {
				value = int(ymxr.GetWord(core, f.At)) - by
				least, most = 0, 0xFFFF
			}
			if value < least || value > most {
				return nil, fmt.Errorf("the word field at %d is %d linked", f.At, value)
			}
			ymxr.PutWord(moved, f.At, value)
		}
	}
	for _, m := range table.Masks {
		bits := 0
		for i := 0; i < 16; i++ {
			if kept[fmt.Sprintf("%s%d", m.Prefix, i)] {
				bits |= 1 << i
			}
		}
		ymxr.PutWord(moved, m.At, bits)
	}
	for _, z := range table.Zeros {
		for i := 0; i < 4; i++ {
			if !kept[fmt.Sprintf("%s%d", z.Prefix, i)] {
				ymxr.PutWord(moved, z.At+2*i, 0)
			}
		}
	}
	for _, at := range words {
		ymxr.PutWord(moved, at, references[at])
	}
	out := make([]byte, 0, len(core))
	from := 0
	for _, p := range table.Pieces {
		loses := lost[p.Name]
		if loses == 0 {
			continue
		}
		out = append(out, moved[from:p.From]...)
		// a gap kept at its new length is zeros, as the assembler pads
		out = append(out, make([]byte, (p.To-p.From)-loses)...)
		from = p.To
	}
	return append(out, moved[from:]...), nil
}
