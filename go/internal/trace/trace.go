package trace

import (
	"bufio"
	"bytes"
	"fmt"
	"io"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// block is the size of the blocks in which a record is written, in bytes.
const block = 64 << 10

// Calls returns the number of calls in a record of the kit: the first pass
// and one pass of the loop, or for a tune that plays once the first pass and
// the call that reports the end.
func Calls(table *dtx.Table) int {
	rows := table.Rows()
	repeat := table.Repeat()
	if repeat < rows {
		return rows + rows - repeat
	}
	return rows + 1
}

// Said returns the size of the table of a tune and its repeat row, for the
// reports of ymxr-trace and ymxr-bind (tools.md 9.2).
func Said(table *dtx.Table) string {
	size := report.Count(table.Rows(), "row", "rows") + " of " +
		report.Count(table.Columns(), "column", "columns")
	if table.Repeat() < table.Rows() {
		return fmt.Sprintf("%s, repeating at row %d", size, table.Repeat())
	}
	return size + ", playing once"
}

// header writes the first line of a record: the rate, the effects and the
// sources, then the transformations if the file has mapping columns, the cuts
// if it has cut columns, and the scales and the pairs if it has a pitch block
// (SPEC.md 7.2). Copy from frame does not have a table, and is left out.
func header(line *bufio.Writer, tune ymxr.File) {
	fmt.Fprintf(line, "{\"rate\":%d,\"effects\":%d,\"sources\":[", tune.FrameRate,
		tune.Effects&0xFF)
	for i, s := range tune.Sources {
		if i > 0 {
			line.WriteByte(',')
		}
		line.WriteString("{\"rows\":[")
		// row by row, a byte for each column (SPEC.md 7.2)
		columns := ymxr.TableColumns(s)
		for r := 0; r < s.Rows(); r++ {
			for c := range columns {
				if r > 0 || c > 0 {
					line.WriteByte(',')
				}
				fmt.Fprintf(line, "%d", columns[c][r])
			}
		}
		fmt.Fprintf(line, "],\"repeat\":%d}", s.Repeat())
	}
	line.WriteByte(']')
	if ymxr.HasMapping(tune.Effects) {
		line.WriteString(",\"transformations\":[")
		for n, entries := range tune.Transformations {
			if n > 0 {
				line.WriteByte(',')
			}
			line.WriteByte('[')
			for k, entry := range entries {
				if k > 0 {
					line.WriteByte(',')
				}
				fmt.Fprintf(line, "%d", entry)
			}
			line.WriteByte(']')
		}
		line.WriteByte(']')
	}
	if ymxr.HasCuts(tune.Effects) {
		line.WriteString(",\"cuts\":[")
		for n, one := range tune.Cuts {
			if n > 0 {
				line.WriteByte(',')
			}
			fmt.Fprintf(line, "{\"first\":%d,\"last\":%d}", one.First, one.Last)
		}
		line.WriteByte(']')
	}
	if ymxr.HasPitch(tune.Effects) {
		pitches(line, tune.Pitch)
	}
	line.WriteString("}\n")
}

// pitches writes the two scales of a pitch block, and its pairs with their
// detunes. A detune has the distance of each level from the note, from level 0
// on (SPEC.md 7.2).
func pitches(line *bufio.Writer, block ymxr.Pitch) {
	for i, scale := range block.Scales {
		line.WriteString([]string{",\"scales\":[", ","}[i])
		fmt.Fprintf(line, "{\"period\":%d,\"entries\":%d,\"octave\":%d}", scale.Period,
			scale.Entries, scale.Octave)
	}
	line.WriteString("],\"pairs\":[")
	for n, pair := range block.Pairs {
		if n > 0 {
			line.WriteByte(',')
		}
		fmt.Fprintf(line, "{\"effect\":%d,\"source\":%d,\"target\":%d,\"detunes\":[",
			pair.Effect, pair.Source, pair.Target)
		for k, number := range block.Lists[pair.List] {
			if k > 0 {
				line.WriteByte(',')
			}
			line.WriteByte('[')
			for v, distance := range block.Detunes[number] {
				if v > 0 {
					line.WriteByte(',')
				}
				fmt.Fprintf(line, "%d", distance)
			}
			line.WriteByte(']')
		}
		line.WriteString("]}")
	}
	line.WriteByte(']')
}

// Trace writes the first line and a line for each frame to to, up to calls
// frames. A line with result -1 is the last one. From version 10 on an effect
// has its mapping, from version 11 on its cut, and from version 17 on its note,
// its detune and the coarse bit (SPEC.md 7.3).
//
// A record can be much larger than its tune, so it is written in blocks while
// it is made. The error is that of the first write that fails, after which
// Trace stops.
func Trace(to io.Writer, tune ymxr.File, calls int) error {
	out := bufio.NewWriterSize(to, block)
	header(out, tune)
	table := tune.Table
	model := Of(table, tune.Effects)
	before := -1
	for call := 0; call < calls; call++ {
		if model.Row() == table.Rows() {
			out.WriteString("{\"result\":-1}\n")
			break
		}
		f := model.Row()
		model.Step()
		out.WriteString("{\"result\":0,\"w\":{")
		first := true
		for c := 0; c < 14; c++ {
			if model.Written[c] >= 0 {
				if !first {
					out.WriteByte(',')
				}
				fmt.Fprintf(out, "\"%d\":%d", c, model.Written[c])
				first = false
			}
		}
		out.WriteByte('}')
		// After w come, if there are any, the voices with a sync, then in
		// version 14 those with bit 4 set, and in a file with sync length
		// columns the lengths above 1 (SPEC.md 7.3).
		voices(out, "s", model.Syncs)
		voices(out, "even", model.Evens)
		if ymxr.HasLengths(tune.Effects) {
			lengths(out, model.Lengths)
		}
		// From version 16 on come the effects whose timers are claimed before
		// this frame, at init or at the end of the call before it, and those
		// that are restored at the end of this call (SPEC.md 7.3).
		claimed := tune.Claims.Init
		if before >= 0 {
			claimed = tune.Claims.Claimed(before)
		}
		effects(out, "claims", claimed)
		effects(out, "restores", tune.Claims.Restored(f))
		before = f
		out.WriteString(",\"e\":{")
		first = true
		for i := 0; i < 4; i++ {
			e := model.Effect[i]
			if !e.Set {
				continue
			}
			if !first {
				out.WriteByte(',')
			}
			fmt.Fprintf(out, "\"%d\":{\"target\":%d,\"source\":%d,\"select\":%d,"+
				"\"count\":%d,\"timer\":%t,\"place\":%t,\"deferred\":%t", i, e.Target,
				e.Source, e.Select, e.Count, e.Timer, e.Place, e.Deferred)
			if tune.Version >= ymxr.Version {
				fmt.Fprintf(out, ",\"mapping\":%d", e.Mapping)
			}
			if tune.Version >= ymxr.VersionCut {
				fmt.Fprintf(out, ",\"cut\":%d", e.Cut)
			}
			if ymxr.HasPitch(tune.Effects) {
				fmt.Fprintf(out, ",\"note\":%d,\"detune\":%d,\"coarse\":%t", e.Note, e.Detune,
					e.Coarse)
			}
			out.WriteByte('}')
			first = false
		}
		if _, err := out.WriteString("}}\n"); err != nil {
			return err
		}
	}
	return out.Flush()
}

// Record returns the record of a tune file, which is empty if this reader
// does not support the version of the file (R6.1).
func Record(file []byte, calls int) []byte {
	tune, err := ymxr.Read(file)
	if err != nil {
		return nil
	}
	if calls < 0 {
		calls = Calls(tune.Table)
	}
	var out bytes.Buffer
	if Trace(&out, tune, calls) != nil {
		return nil // a buffer in memory has no failed write
	}
	return out.Bytes()
}

// effects writes a list with the numbers of the effects in bits, in ascending
// order. The key is left out if there are none (SPEC.md 7.3).
func effects(out *bufio.Writer, key string, bits int) {
	if bits == 0 {
		return
	}
	fmt.Fprintf(out, ",\"%s\":[", key)
	first := true
	for i := 0; i < 4; i++ {
		if bits&(1<<i) != 0 {
			if !first {
				out.WriteByte(',')
			}
			fmt.Fprintf(out, "%d", i)
			first = false
		}
	}
	out.WriteByte(']')
}

// lengths writes an object with the sync lengths above 1, with the letter of
// each voice as the key. The object is left out if there are none (SPEC.md
// 7.3).
func lengths(out *bufio.Writer, of [3]int) {
	first := true
	for v := 0; v < 3; v++ {
		if of[v] > 1 {
			if first {
				out.WriteString(",\"lengths\":{")
			} else {
				out.WriteByte(',')
			}
			fmt.Fprintf(out, "\"%c\":%d", 'A'+v, of[v])
			first = false
		}
	}
	if !first {
		out.WriteByte('}')
	}
}

// voices writes a list with the letters of the voices in mask, voice A in bit
// 0 to voice C in bit 2. The key is left out if there are none (SPEC.md 7.3).
func voices(out *bufio.Writer, key string, mask int) {
	if mask == 0 {
		return
	}
	fmt.Fprintf(out, ",\"%s\":[", key)
	first := true
	for v := 0; v < 3; v++ {
		if mask&(1<<v) != 0 {
			if !first {
				out.WriteByte(',')
			}
			fmt.Fprintf(out, "\"%c\"", 'A'+v)
			first = false
		}
	}
	out.WriteByte(']')
}
