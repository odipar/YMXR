package sndh

import (
	"fmt"
	"math/bits"
	"regexp"
	"slices"
	"sort"
	"strconv"
	"strings"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/binaries"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Kinds are the kinds of tick handler with a block. The general handler does
// not have one, because it is part of the block of each effect. Its start is
// in the blocks general0 to general3.
var Kinds = []string{"square", "one", "counted", "two", "three", "envelope", "countedthree",
	"synced"}

// Lookups are the kinds of tick handler with a lookup
// (68k/player/lookup_kinds.S), in this order: general, counted, two columns,
// noise, buzzer, voice, counted with two columns, counted for noise, counted
// for the buzzer, and counted for a voice.
var Lookups = []string{"lk", "lc", "lt", "ln", "lb", "lv", "le", "lf", "lg", "lh"}

// Tests are the tests that the head of an effect can have besides the one of
// the source column. Each is a block without code, such as target0. The mask
// for its name marks, for init of the player, the effects that need it
// (68k/player/tables.S, ymxr_k_target).
var Tests = []string{"target", "control", "count"}

// LoopRows are the blocks for the rows of a short loop, each with a number
// for the effect: four has the handlers of rows 2 and 3, eight those of rows
// 4 to 7, and so on (68k/player/ticks.S, ROWS). Rows 0 and 1 have those of a
// square.
var LoopRows = []string{"four", "eight", "twelve", "sixteen"}

// SquareStarts are the pieces with the start and the remap of a square. A
// link with short loops has other pieces for both, in the blocks loop and
// loop0 to loop3 (68k/player/loops.S).
var SquareStarts = map[string]bool{"square0_3": true, "square1_3": true, "square2_3": true,
	"square3_3": true, "lookup_8": true, "lookup_10": true}

// Blocks are the names of all blocks, in the order of doc/LINKER.md, which
// has a description of each. A handler kind has a block for its loop in init,
// and one for its handler on each effect.
var Blocks = func() []string {
	var all []string
	for _, kind := range Kinds {
		all = append(all, kind)
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", kind, i))
		}
	}
	all = append(all, "loop")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("loop%d", i))
	}
	for _, rows := range LoopRows {
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", rows, i))
		}
	}
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("general%d", i))
	}
	all = append(all, "several")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("effect%d", i))
	}
	all = append(all, "effects")
	for _, test := range Tests {
		for i := 0; i < 4; i++ {
			all = append(all, fmt.Sprintf("%s%d", test, i))
		}
	}
	for _, part := range []string{"map", "defer", "rate", "ratesync"} {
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
	all = append(all, "copy", "copydefer", "sync", "copysync", "copysyncdefer", "claims")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("claim%d", i))
	}
	all = append(all, "claimsync", "claimcopysync", "pitch")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("pitch%d", i))
	}
	all = append(all, "pitchcut")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("pitchcut%d", i))
	}
	all = append(all, "pitchwait")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("pitchwait%d", i))
	}
	all = append(all, "buzzer")
	for i := 0; i < 4; i++ {
		all = append(all, fmt.Sprintf("buzzer%d", i))
	}
	return append(all, "buzzercopy", "change", "wide", "recut", "align")
}()

// Piece is a range of bytes in a core that a link can leave out. Its name is
// <block>_<n>. From is its first byte, and To the byte after its last.
type Piece struct {
	Name     string
	From, To int
}

// Block returns the block to which the piece belongs.
func (p Piece) Block() string {
	return p.Name[:strings.LastIndex(p.Name, "_")]
}

// Field is a value in the core that changes when a piece is left out: its
// offset, its width in bytes, and a coefficient c for each piece that it
// refers across. Without such a piece, -c times the size of the piece is
// added to the value (doc/LINKER.md, The library).
type Field struct {
	At, Width int
	Moves     map[string]int
}

// Mask is a word in the core, at the label ymxr_k_<prefix>. The linker sets
// bit i if it keeps block <prefix>i.
type Mask struct {
	Prefix string
	At     int
}

// Zero is a table of four words, at the label ymxr_z_<prefix>, with the
// handler of a kind for each effect. A start compares the running handler
// with it. If block <prefix>i is left out, the linker writes 0 in word i.
type Zero struct {
	Prefix string
	At     int
}

// Twin is a piece of the second bank of handlers, Copy, and the same piece in
// the first bank, First. They have the same size, and a link keeps both or
// neither. The coefficients of First in a field are for both together.
type Twin struct {
	Copy, First string
}

// Align is a piece of padding, Gap, whose size the linker calculates. In the
// linked core, the byte at Base after the gap must have the same offset
// modulo 256 as the byte at Add after Anchor.
//
// The gap before a lookup handler is for its read of a page. The address of
// that byte must match the reference of its effect, Add after ymxr_ref
// (68k/player/lookup_ref.S). The linker chooses the reference and writes it
// in the word at Word. If Word is -1, Add is a constant.
type Align struct {
	Gap                     string
	Base, Anchor, Add, Word int
}

// Room is a word that depends on the size of the workspace: its offset, and
// the number that is subtracted from it for each source less, or for each byte
// that a slot is smaller.
type Room struct {
	At, By int
}

// mostSources is the number of sources for which the complete core has room: a
// source column has seven bits.
const mostSources = 127

// Pieces has everything that the linker needs of a core, each list in the
// order of the core. Sources has the words that depend on the room for sources
// in the workspace, and Slots those that depend on the size of the two slots
// in the workspace of a buffered core.
type Pieces struct {
	Pieces  []Piece
	Masks   []Mask
	Zeros   []Zero
	Twins   []Twin
	Aligns  []Align
	Fields  []Field
	Sources []Room
	Slots   []Room
}

var move = regexp.MustCompile(`^([a-z][a-z0-9]*_[0-9]+)(?:\.\.([a-z][a-z0-9]*_[0-9]+))?([+-][0-9]+)$`)

// ReadPieces reads such a table from text, with a line for each piece, mask,
// zero, twin, align, field, and word that depends on the size of the workspace.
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
		case (word[0] == "sources" || word[0] == "slots") && len(word) >= 3:
			rooms := &table.Sources
			if word[0] == "slots" {
				rooms = &table.Slots
			}
			by, err1 := strconv.Atoi(word[1])
			for _, one := range word[2:] {
				at, err2 := strconv.Atoi(one)
				if err1 != nil || err2 != nil {
					return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
				}
				*rooms = append(*rooms, Room{at, by})
			}
		case line != "":
			return Pieces{}, fmt.Errorf("a line of a table reads %s", line)
		}
	}
	return table, nil
}

// Text returns the table as text, as the build writes it.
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
		// Successive pieces with the same coefficient are one word,
		// first..last+c.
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
	roomText(&out, "sources", t.Sources)
	roomText(&out, "slots", t.Slots)
	return out.String()
}

// roomText adds a line for each number that is subtracted: the number, and the
// offsets of its words.
func roomText(out *strings.Builder, kind string, rooms []Room) {
	for i, r := range rooms {
		if i == 0 || rooms[i-1].By != r.By {
			if i > 0 {
				out.WriteString("\n")
			}
			fmt.Fprintf(out, "%s %d", kind, r.By)
		}
		fmt.Fprintf(out, " %d", r.At)
	}
	if len(rooms) > 0 {
		out.WriteString("\n")
	}
}

// Cuts reports whether the build makes a table for the core with this name,
// which it does for every SNDH core.
func Cuts(core string) bool {
	return strings.HasPrefix(core, "YMXR_sndh")
}

// CarriedPieces returns the table that is included for the core with this
// name.
func CarriedPieces(core string) (Pieces, error) {
	text, err := binaries.Read(strings.TrimSuffix(core, ".bin") + ".pieces")
	if err != nil {
		return Pieces{}, err
	}
	return ReadPieces(string(text))
}

// Links reports whether a set with these effects can be linked, which is
// always so.
func Links(defers, maps bool) bool {
	return true
}

// Kind returns the kind of tick handler for a source, which is also the name
// of its block, or general. Init of the player chooses in the same way
// (68k/player/init.S).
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

// BlocksOf returns the blocks that a set of tunes needs, in the order of
// Blocks. A block is needed if one tune needs it:
//   - effects if it uses any effect, and effect0 to effect3 for each effect
//     that it uses
//   - map0 to map3 for each effect with a mapping or a cut, and defer0 to
//     defer3 for each effect with a deferred start
//   - rate0 to rate3 for each effect that can have another prescaler and
//     another count in one row while its timer runs, and ratesync0 to
//     ratesync3 if a tune of the set also syncs a voice or writes R13 with
//     that effect
//   - buzzer, and buzzer0 to buzzer3, for each effect whose ticks write R13, if a
//     row stops it or changes its timer beside R13 (RampsOf), and buzzercopy
//     if a tune of the set also copies from frame
//   - for each source that an effect starts, the handler of its kind on that
//     effect, and the loop of init for that kind
//   - general0 to general3 for each effect that starts a source on the general
//     handler, and with short loops for each effect that is used
//   - several if it starts a source that is counted or has several columns
//   - target0 to count3 for the tests that the head of an effect needs
//   - lookup if it has transformations, with the handlers of the lookup kinds
//     that it uses
//   - cut, and cut0 to cut3, for each effect that cuts a source, with the
//     counted handlers that this needs
//   - copy for copy from frame, with copydefer if an effect with it also has
//     a deferred start, and sync for syncs, with copysync if it has both, and
//     copysyncdefer if it has all three
//   - claims for a claim list, claim0 to claim3 for the effects in it, and
//     claimsync and claimcopysync if it also has syncs, or syncs and copy from
//     frame
//   - pitch for a pitch source, and pitch0 to pitch3 for the effects that
//     start one. Its tick handlers are in the workspace
//   - pitchcut in a tune with a cut or a deferred start on a pitch source, and
//     pitchcut0 to pitchcut3 for each effect that has one
//   - pitchwait, and pitchwait0 to pitchwait3 for each effect with a deferred
//     start and with a pitch source that has a cut or such a start
//
// align, the padding before the second bank of handlers, is always needed.
// Three blocks are only for a core with a ring whose slots have code:
//   - change if a row changes a timer that can run (ChangesOf)
//   - wide, the writers for several columns, with several or synced
//   - recut, the writers and the lists for cuts, if a tune has the cut columns
//
// The effects in loops have a handler for each row of a short loop (LoopsOf).
// If there are any, the player also needs:
//   - loop, and loop0 to loop3 for each effect that starts a short loop or a
//     square
//   - for each effect with handlers for its short loops, the handlers of a
//     square, and the blocks of LoopRows up to its last row
//
// buffered is true for a core with a ring whose slots have code, one without
// deferred starts. A tune with cuts can then need a counted handler because of
// a cut in another tune (CountedOf).
func BlocksOf(tunes []ymxr.File, loops int, buffered bool) []string {
	needed := map[string]bool{"align": true}
	// the effects that any tune of the set cuts
	cuts := 0
	for _, tune := range tunes {
		for i := 0; i < 4; i++ {
			if tune.Effects&(1<<i) != 0 && CutsOf(tune, i) {
				cuts |= 1 << i
			}
		}
	}
	maps := slices.ContainsFunc(tunes, needsMap)
	// with the ring these start some more sources on the counted handler
	cutting := 0
	if buffered {
		cutting = cuts
	}
	for _, tune := range tunes {
		if buffered && ymxr.HasCuts(tune.Effects) {
			needed["recut"] = true
		}
		if buffered && ymxr.HasPitchCuts(tune.Effects) {
			needed["cut"] = true // the model reads the rows of a cut
		}
		if tune.Version == ymxr.Version || ymxr.HasMapping(tune.Effects) {
			needed["lookup"] = true
		}
		claims := !tune.Claims.Empty()
		if ymxr.HasSyncs(tune.Effects) {
			needed["sync"] = true
			if tune.Copies() {
				needed["copysync"] = true
			}
			// with a claim list, the tests of a sync use the select masks
			if claims {
				needed["claimsync"] = true
				if tune.Copies() {
					needed["claimcopysync"] = true
				}
			}
		}
		// the claim list, and the code to claim and restore the timer of each
		// effect in it (doc/claims.md 4.4)
		if claims {
			needed["claims"] = true
			for i := 0; i < 4; i++ {
				if tune.Claims.Effects()&(1<<i) != 0 {
					needed[fmt.Sprintf("claim%d", i)] = true
				}
			}
		}
		// the pitch block of a file can also have a pair that is not started
		for _, pair := range tune.Pitch.Pairs {
			for _, block := range []string{"pitch", "effect"} {
				needed[fmt.Sprintf("%s%d", block, pair.Effect)] = true
			}
			needed["pitch"], needed["effects"] = true, true
			if ymxr.HasPitchCuts(tune.Effects) {
				needed["pitchcut"] = true
			}
			if pair.Cuts {
				needed[fmt.Sprintf("pitchcut%d", pair.Effect)] = true
			}
			if pair.Cuts && defers(tune, pair.Effect) {
				needed[fmt.Sprintf("pitchwait%d", pair.Effect)] = true
				needed["pitchwait"] = true
			}
		}
		for _, lookup := range LookupsOf(tune, loops) {
			needed[lookup] = true
			needed[lookup[:2]] = true
		}
		for _, block := range CountedOf(tune, cutting) {
			needed[block] = true
		}
		for i := 0; i < 4; i++ {
			if tune.Effects&(1<<i) == 0 {
				continue
			}
			needed[fmt.Sprintf("effect%d", i)] = true
			needed["effects"] = true
			if loops != 0 {
				needed[fmt.Sprintf("general%d", i)] = true
			}
			if buffered && ChangesOf(tune, i, maps) {
				needed["change"] = true
			}
			for _, test := range TestsOf(tune, i, cuts>>i&1 != 0) {
				needed[fmt.Sprintf("%s%d", test, i)] = true
			}
			if CutsOf(tune, i) {
				needed[fmt.Sprintf("cut%d", i)] = true
				needed[fmt.Sprintf("map%d", i)] = true
			}
			if cuts>>i&1 != 0 && cutsOther(tune, i) {
				needed["cut"] = true
			}
			if ymxr.HasMapping(tune.Effects) && sets(tune, tune.Mapping(i), 0) {
				needed[fmt.Sprintf("map%d", i)] = true
			}
			if defers(tune, i) {
				needed[fmt.Sprintf("defer%d", i)] = true
			}
			if RatesOf(tune, i) {
				needed[fmt.Sprintf("rate%d", i)] = true
			}
			for _, target := range CopiesOf(tune, i) {
				// Copy from frame uses the counted handler for the number of
				// columns of its target. The start of several columns has the
				// tables with which it is found (copy.S).
				needed["copy"] = true
				kind := CopyKind(target)
				needed[kind] = true
				needed[fmt.Sprintf("%s%d", kind, i)] = true
				needed["several"] = true
				if defers(tune, i) {
					needed["copydefer"] = true
					if ymxr.HasSyncs(tune.Effects) {
						needed["copysyncdefer"] = true
					}
				}
			}
			targets := TargetsOf(tune, i)
			if RampsOf(tune, i) {
				needed["buzzer"] = true
				needed[fmt.Sprintf("buzzer%d", i)] = true
			}
			for _, s := range Started(tune, i) {
				source := tune.Sources[s-1]
				kind := Kind(source, tune.Counted[s-1])
				looped := loops&(1<<i) != 0 && ShortLoop(tune, s)
				if looped {
					kind = "square"
				}
				synced, other := false, false
				for target := range targets[s] {
					switch {
					case ymxr.IsPitch(target):
						// its handlers are in the workspace
					case target >= ymxr.SyncTarget:
						synced = true
					default:
						other = true
					}
				}
				// a sync target has one handler for all kinds of source
				// (start.S, ymxr_widestart)
				if synced {
					needed["synced"] = true
					needed[fmt.Sprintf("synced%d", i)] = true
				}
				// init tags each short loop as a square, so an effect without
				// the handlers for short loops needs the test of LP_MOST
				if loops != 0 && other && ShortLoop(tune, s) {
					needed[fmt.Sprintf("loop%d", i)] = true
				}
				if kind == "general" && other {
					needed[fmt.Sprintf("general%d", i)] = true
				}
				if kind != "general" && other {
					needed[kind] = true
					needed[fmt.Sprintf("%s%d", kind, i)] = true
					if loops != 0 && kind == "square" {
						needed["loop"] = true
						needed[fmt.Sprintf("loop%d", i)] = true
					}
					for k := 0; looped && 4*k < source.Rows(); k++ {
						needed[fmt.Sprintf("%s%d", LoopRows[k], i)] = true
					}
				}
				if tune.Counted[s-1] || source.Columns() > 1 {
					needed["several"] = true
				}
			}
		}
	}
	// every tune of the set runs the code of rate, so its test is needed if
	// any of them starts the timer of the effect with a sync, or with a restart
	// of the envelope
	for i := 0; i < 4; i++ {
		if needed[fmt.Sprintf("rate%d", i)] &&
			(needed[fmt.Sprintf("synced%d", i)] || needed[fmt.Sprintf("buzzer%d", i)]) {
			needed[fmt.Sprintf("ratesync%d", i)] = true
		}
	}
	if needed["buzzer"] && needed["copy"] {
		needed["buzzercopy"] = true
	}
	if buffered && (needed["several"] || needed["synced"]) {
		needed["wide"] = true
	}
	var ordered []string
	for _, block := range Blocks {
		if needed[block] {
			ordered = append(ordered, block)
		}
	}
	return ordered
}

// CopyKind returns the kind of handler that copy from frame uses on a target
// (copy.S). It is a counted one, with one row for each pass, since a value
// from the frame does not have a marker.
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

// TargetsOf returns, for each source with a table that effect i starts, the
// targets on which it is started. The target of a start is the last that a
// row set, also in the pass before, or 0 if no row has set one yet.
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

// CopyLookup returns the kind of lookup handler that copy from frame uses on
// a target with a transformation: the counted one for the columns of the
// target.
func CopyLookup(target int) string {
	return countedLookup(CopyColumns(target), target)
}

// CopyColumns returns the number of columns of copy from frame on a target,
// one for each register.
func CopyColumns(target int) int {
	switch {
	case target < 14:
		return 1
	case target >= 17 && target <= 21 && target != 20:
		return 3
	}
	return 2
}

// CopiesOf returns the targets on which effect i starts copy from frame
// (SPEC.md 3.1.7), in the order of their first start. The target of a start
// is found as in TargetsOf.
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

// TestsOf returns the Tests that the head of effect i needs. The test of the
// source finds every row that sets it. So the others only depend on the rows
// that leave it unset:
//
//   - target if such a row sets the target, or the cut in a player with the
//     code for it, which cut is (CutsOf)
//   - control if such a row sets the mapping, or the control column without a
//     count
//   - count if such a row has a count
func TestsOf(tune ymxr.File, i int, cut bool) []string {
	t := ymxr.Effect + 4*i
	none := make([]byte, tune.Table.Rows())
	mappings, cuts := none, none
	if ymxr.HasMapping(tune.Effects) {
		mappings = tune.Table.Column(tune.Mapping(i))
	}
	if cut && ymxr.HasCuts(tune.Effects) {
		cuts = tune.Table.Column(tune.CutColumn(i))
	}
	targets, sources := tune.Table.Column(t), tune.Table.Column(t+1)
	controls, counts := tune.Table.Column(t+2), tune.Table.Column(t+3)
	target, control, count := false, false, false
	for r := range sources {
		if sources[r]&0x80 != 0 {
			continue
		}
		target = target || (targets[r]|cuts[r])&0x80 != 0
		control = control || mappings[r]&0x80 != 0 || controls[r]&0x80 != 0 && counts[r] == 0
		count = count || counts[r] != 0
	}
	var out []string
	for n, needed := range []bool{target, control, count} {
		if needed {
			out = append(out, Tests[n])
		}
	}
	return out
}

// CutsOf reports whether effect i needs the code for its cut column: the tune
// has cut columns, and a row sets that of this effect. The code of a pitch
// source also reads the column, at a start and with a note
// (68k/player/pitch_cut.S). So an effect that only starts pitch sources needs
// this code in three cases: it defers a start, the tune claims its timer, or
// another row sets the column.
func CutsOf(tune ymxr.File, i int) bool {
	if !ymxr.HasCuts(tune.Effects) || !sets(tune, tune.CutColumn(i), 0) {
		return false
	}
	return !ymxr.HasPitchCuts(tune.Effects) || startsOther(tune, i) || defers(tune, i) ||
		tune.Claims.Effects()&(1<<i) != 0 || cutAlone(tune, i, false)
}

// cutsOther reports whether effect i, in a player with the code for its cut
// column, can go to the code that the effects share for a cut (68k/player/cut.S).
// A pitch source does not use that. It can be another source, or a cut in a row
// before the first start, while the timer runs for another program.
func cutsOther(tune ymxr.File, i int) bool {
	return ymxr.HasCuts(tune.Effects) &&
		(!ymxr.HasPitchCuts(tune.Effects) || startsOther(tune, i) ||
			tune.Claims.Effects()&(1<<i) != 0 || cutAlone(tune, i, true))
}

// startsOther reports whether effect i starts a source that is not a pitch
// source.
func startsOther(tune ymxr.File, i int) bool {
	for _, targets := range TargetsOf(tune, i) {
		for target := range targets {
			if !ymxr.IsPitch(target) {
				return true
			}
		}
	}
	return len(CopiesOf(tune, i)) > 0
}

// cutAlone reports whether a row sets the cut column of effect i without a start
// and without a note for a pitch source that runs. With early that is only for
// the rows before the first start of the effect. The tune has pitch columns.
func cutAlone(tune ymxr.File, i int, early bool) bool {
	sources := tune.Table.Column(ymxr.Effect + 4*i + 1)
	cuts := tune.Table.Column(tune.CutColumn(i))
	notes := tune.Table.Column(ymxr.PitchColumnOf(tune.Effects) + 4 + i)
	started, runs := false, false
	for pass, first := range []int{0, tune.Table.Repeat()} {
		for row := first; row < tune.Table.Rows(); row++ {
			switch {
			case sources[row]&0x80 != 0:
				runs = sources[row]&0x7F != 0
				started = started || runs
			case cuts[row]&0x80 != 0 && !(runs && notes[row]&ymxr.NoteSet != 0) &&
				!(early && (started || pass > 0)):
				return true
			}
		}
	}
	return false
}

// RampsOf reports whether a row needs the block buzzer on the timer of effect
// i, whose ticks write R13 before or after the row (SPEC.md 4.3). One kind of
// row stops the effect without a control column, and its stop waits. The other
// sets R13, with a start or a control column, and the player writes R11 to R13
// at that change (68k/player/buzzer.S). The effect is on R13 if its last start
// was on such a target, also in the pass before.
func RampsOf(tune ymxr.File, i int) bool {
	targets := tune.Table.Column(ymxr.Effect + 4*i)
	sources := tune.Table.Column(ymxr.Effect + 4*i + 1)
	controls := tune.Table.Column(ymxr.Effect + 4*i + 2)
	shapes := tune.Table.Column(13)
	kept, on, from := 0, false, 0
	for pass := 0; pass < 2; pass++ {
		for r := from; r < tune.Table.Rows(); r++ {
			if targets[r]&0x80 != 0 {
				kept = int(targets[r] & 0x7F)
			}
			before := on
			if sources[r]&0x80 != 0 && sources[r]&0x7F != 0 {
				on = ymxr.Shapes(kept)
			}
			stops := sources[r] == 0x80 && controls[r]&0x80 == 0
			changes := shapes[r]&0x80 != 0 && (sources[r]|controls[r])&0x80 != 0
			if (before || on) && (stops || changes) {
				return true
			}
		}
		from = tune.Table.Repeat()
	}
	return false
}

// RatesOf reports whether a row can change the prescaler and the count of
// effect i while its timer runs: one sets both without a timer reset and
// without a deferred start, whose tick writes them, and the rows of the
// effect have more than one prescaler. The player then writes both at level 7
// (68k/player/effect.S, .both).
func RatesOf(tune ymxr.File, i int) bool {
	controls := tune.Table.Column(ymxr.Effect + 4*i + 2)
	counts := tune.Table.Column(ymxr.Effect + 4*i + 3)
	selects, both := uint(0), false
	for r, control := range controls {
		if control&0x80 != 0 {
			selects |= 1 << (control & 7)
			both = both || control&(ymxr.TimerReset|ymxr.Deferred) == 0 &&
				(counts[r] != 0 || control&ymxr.CountValue != 0)
		}
	}
	return both && bits.OnesCount(selects) > 1
}

// ChangesOf reports whether a row can change a timer of effect i that the model
// of the buffered player follows, so that the model has to read where the timer
// is (68k/player/buffer.S, ymxr_mtake). That is a start that does not reset
// both the timer and the place, and a row without a start that sets the control
// column or a count. In a core with the lookup, which maps is, a stop is one as
// well, and so is a claim list, whose restores are stops.
//
// An effect whose sources all repeat needs less in a core without the lookup.
// The model does not follow such a source through a row that writes the timer.
// Only the rows up to the first start that resets both then count, because the
// model has the timer as stopped until then.
func ChangesOf(tune ymxr.File, i int, maps bool) bool {
	if maps && tune.Claims.Effects()&(1<<i) != 0 {
		return true
	}
	t := ymxr.Effect + 4*i
	sources, controls := tune.Table.Column(t+1), tune.Table.Column(t+2)
	counts := tune.Table.Column(t + 3)
	repeats := !maps
	for _, s := range Started(tune, i) {
		repeats = repeats && tune.Sources[s-1].Repeat() < tune.Sources[s-1].Rows()
	}
	for r, source := range sources {
		if source > 0x80 {
			if controls[r] < 0x80|ymxr.TimerReset|ymxr.PlaceReset {
				return true
			}
			if repeats {
				return false
			}
		} else if controls[r]&0x80 != 0 || counts[r] != 0 || source == 0x80 && maps {
			return true // the model only notes a stop without these
		}
	}
	return false
}

// endsAlone reports whether source s has one column with a marker and plays
// once. With the ring the player starts it on the counted handler also under
// cut 0 (68k/player/effect.S, _xnow).
func endsAlone(tune ymxr.File, s int) bool {
	if s < 1 || s > len(tune.Sources) || tune.Counted[s-1] {
		return false
	}
	source := tune.Sources[s-1]
	return source.Columns() == 1 && source.Repeat() == source.Rows()
}

// sets reports whether a row sets column c and has all of these bits in it.
// For the mapping column this is whether an effect needs its code for a remap,
// and for the control column whether it needs that for a deferred start.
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

// defers reports whether a row of the tune has a deferred start of effect i.
func defers(tune ymxr.File, i int) bool {
	return tune.Effects&ymxr.Defers != 0 && sets(tune, ymxr.Effect+4*i+2, ymxr.Deferred)
}

// LookupsOf returns the lookup handlers that a tune uses, as blocks such as
// lt1. An effect needs one when it starts a source with a transformation, and
// when a remap changes a running source to a transformation. The kind follows
// from the source and from the target on which it was started. A square and a
// source of one row use their normal handler, which has the result in its
// values.
//
// The rows are followed as the player reads them. The loop is repeated until
// each effect is in a state in which it was before. After a deferred start on
// a running timer there are two sources that a remap can reach, the old and
// the new one.
//
// A short loop on one of the effects in loops has the result in the values of
// its handlers too.
func LookupsOf(tune ymxr.File, loops int) []string {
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
		lookupRow(tune, columns, row, &target, &mapping, &running, loops, add)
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
			lookupRow(tune, columns, row, &target, &mapping, &running, loops, add)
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

// lookupRow handles the effect columns of one row for LookupsOf. A running
// source is kept with its target in one number, 64 times the source plus the
// target.
func lookupRow(tune ymxr.File, columns [][]byte, row int, target, mapping *[4]int,
	running *[4]map[int]bool, loops int, add func(string)) {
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
				mapped(tune, s, target[i], i, loops, add)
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
					mapped(tune, one/64, one%64, i, loops, add)
				}
			}
		}
	}
}

// mapped adds the lookup handler on effect i for source s with a
// transformation on this target.
func mapped(tune ymxr.File, s, target, i, loops int, add func(string)) {
	if loops&(1<<i) != 0 && ShortLoop(tune, s) {
		return
	}
	if kind := Lookup(tune, s, target); kind != "" {
		add(fmt.Sprintf("%s%d", kind, i))
	}
}

// CountedOf returns the counted handlers that a tune with cuts uses, as
// blocks such as counted and counted0, or lc and lc1 with a transformation.
// The rows are followed as for the lookup handlers, with these rules
// (68k/player/cut.S, ymxr_recut):
//
//   - A start with cut 1 to 127 runs on the counted handler. The cut can be one
//     that an earlier row set.
//   - A row that changes the cut of a running source, a recut, also moves it to
//     the counted handler. The exception is a square or a source of one row if
//     the new cut is its whole table. It then keeps its handler, unless a start
//     is still pending.
//   - After a recut to cut 0 the source stays on the counted handler. In a core
//     without the ring that needs several, which has the routine ymxr_widereset
//     for this.
//   - A remap changes between the counted handler without and with a
//     transformation.
//   - A row with a recut and a remap makes the recut first, so it uses the
//     counted handlers of both mappings.
//   - With the ring, a source of one column that plays once also starts on the
//     counted handler, if no mapping runs. This is so on the effects in
//     cutting, which are those that any tune of the set cuts. For a core
//     without the ring cutting is 0.
//   - A deferred start on a running timer has the cut and the mapping of its
//     row, and can happen at any later row. Until then both sources are
//     followed.
//   - A Stop ends the source of the effect.
func CountedOf(tune ymxr.File, cutting int) []string {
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
		countedRow(tune, columns, row, cutting, &all, add)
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
			countedRow(tune, columns, row, cutting, &all, add)
		}
	}
	return out
}

// runs is a source that an effect runs, or will run when a pending start
// happens: its target, whether it has a cut 1 to 127, its mapping, and
// whether it is on the counted handler.
type runs struct {
	source, target    int
	cut               bool
	mapping           int
	counting, pending bool
}

// under is the state of an effect for CountedOf: the last target, cut and
// mapping that rows set, and its sources.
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

// countedRow handles the effect columns of one row for CountedOf.
func countedRow(tune ymxr.File, columns [][]byte, row, cutting int, all *[4]under,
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
			counting := one.cut != 0 ||
				cutting&(1<<i) != 0 && one.mapping == 0 && endsAlone(tune, s)
			one.runs[runs{s, one.target, one.cut != 0, one.mapping, counting, pending}] = true
		} else {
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
				// the remap of this row comes after the recut
				// (68k/player/effect.S, _remapck)
				handlers(tune, i, cutting, one, add)
			}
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
		}
		handlers(tune, i, cutting, one, add)
	}
}

// handlers adds the counted handlers of the sources of effect i, for
// CountedOf. A reset of the place without a cut calls ymxr_widereset. That is
// in several, and in a core with the ring it is outside the blocks
// (68k/player/buffer.S). With the ring cutting is not 0.
func handlers(tune ymxr.File, i, cutting int, one *under, add func(string)) {
	for r := range one.runs {
		if !r.counting || ymxr.IsPitch(r.target) {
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
		if !r.cut && cutting == 0 {
			add("several")
		}
	}
}

// whole reports whether cut n is the whole table of source s, in the cases
// where a recut then keeps the handler (68k/player/cut.S, ymxr_recut). These
// are the sources with the handler for one row, with any cut, and squares,
// with cut 0 or with a cut of rows 0 and 1. All other sources change to the
// counted handler.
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

// countedLookup returns the counted lookup kind for a source with this many
// columns on this target (68k/player/cut.S, ymxr_kstart).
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

// Two targets for which the transformation is not for the usual column: from
// setNoiseA on it is for the first value, and for setBuzzer, with three
// columns, it is for the last (SPEC.md 1.10.1).
const (
	noise  = 22
	buzzer = 21
)

// Lookup returns the lookup kind for source s on this target, or "" for a
// square or a source of one row (68k/player/lookup_start.S, .kind), and for a
// pitch target, which does not use the mapping (SPEC.md 1.10.1).
func Lookup(tune ymxr.File, s, target int) string {
	if tune.Copies() && s == tune.Count() {
		return CopyLookup(target)
	}
	if s < 1 || s > len(tune.Sources) || ymxr.IsPitch(target) {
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

// gaps calculates how many bytes are removed from each gap that the link
// keeps, and adds this to lost. A gap gets the size with which the byte after
// it has the required offset modulo 256. For a lookup handler that offset is
// the reference of its effect. With pick, the first gap of an effect chooses
// the reference, so that this gap is empty. If another effect already has
// that reference, it is the next free one, in steps of 2 bytes.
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

// free returns the first reference from at on, in steps of 2 bytes and modulo
// 256, that is not in use.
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

// Started returns the sources that effect i starts, in order: the numbers in
// its source column with bit 7 set, from 1 up to the number of sources
// (SPEC.md 1.8.3).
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

// LeftOut returns the blocks of the table that are not in blocks, in the
// order of Blocks.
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

// HasLoops returns whether the core with this table has the code for the short
// loops. A core with deferred starts or with the ring does not have it.
func HasLoops(table Pieces) bool {
	for _, p := range table.Pieces {
		if p.Block() == "loop" {
			return true
		}
	}
	return false
}

// reduce corrects the words that depend on the size of the workspace, for less
// sources less, or for slots that are so many bytes smaller.
func reduce(core []byte, words []Room, less int) {
	for _, w := range words {
		ymxr.PutWord(core, w.At, int(ymxr.GetWord(core, w.At))-w.By*less)
	}
}

// Link returns the core with only these blocks (doc/LINKER.md, The link). It
// leaves out the pieces of the others, sets the size of each gap, corrects
// each field, and writes the masks and the zeros for the blocks. With the
// block loop it also leaves out SquareStarts. A value that does not fit its
// field is an error.
//
// The workspace only has room for tunes: for as many sources as the tune with
// the most has, and in a buffered core for two slots of the largest size that
// a tune needs. Without tunes it keeps the room of the complete core.
func Link(core []byte, table Pieces, blocks []string, tunes []ymxr.File) ([]byte, error) {
	kept := map[string]bool{}
	for _, block := range blocks {
		kept[block] = true
	}
	// the bytes that are removed from each piece: all of them for a piece
	// that is left out, and a part of a gap that gets smaller
	lost := map[string]int{}
	byName := map[string]Piece{}
	loops := kept["loop"] && HasLoops(table)
	for _, p := range table.Pieces {
		byName[p.Name] = p
		if !kept[p.Block()] || loops && SquareStarts[p.Name] {
			lost[p.Name] = p.To - p.From
		}
	}
	// The gaps are calculated twice, with the references of the complete core
	// and with newly chosen ones. The link uses the smaller result, or the
	// first if they are equal.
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
			// a short branch with displacement 0 does not exist, since on a
			// 68000 it is a branch with a word
			if value < -128 || value > 127 || value == 0 {
				return nil, fmt.Errorf("the byte field at %d is %d linked", f.At, value)
			}
			moved[f.At] = byte(value)
		} else {
			// the field at 26 is an offset from the start of the core, and
			// all other fields of a word are displacements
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
	if len(tunes) > 0 {
		flags := int(ymxr.GetWord(core, CoreFlagsAt))
		sources, slot := 0, 0
		for _, tune := range tunes {
			sources = max(sources, tune.Count())
			slot = max(slot, slotIn(flags, tune))
		}
		reduce(moved, table.Sources, mostSources-sources)
		if len(table.Slots) > 0 {
			reduce(moved, table.Slots, int(ymxr.GetWord(core, FrameAt(flags)))-slot)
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
		// a gap with another size is filled with zeros, as the assembler does
		out = append(out, make([]byte, (p.To-p.From)-loses)...)
		from = p.To
	}
	return append(out, moved[from:]...), nil
}
