package trace

import (
	"bytes"
	"fmt"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/ymxr"
)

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

// Header returns the first line of a record: the rate, the effects and the
// sources, then the transformations if the file has mapping columns, and the
// cuts if it has cut columns (SPEC.md 7.2). Copy from frame does not have a
// table, and is left out.
func Header(tune ymxr.File) string {
	var line bytes.Buffer
	fmt.Fprintf(&line, "{\"rate\":%d,\"effects\":%d,\"sources\":[", tune.FrameRate,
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
				fmt.Fprintf(&line, "%d", columns[c][r])
			}
		}
		fmt.Fprintf(&line, "],\"repeat\":%d}", s.Repeat())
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
				fmt.Fprintf(&line, "%d", entry)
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
			fmt.Fprintf(&line, "{\"first\":%d,\"last\":%d}", one.First, one.Last)
		}
		line.WriteByte(']')
	}
	line.WriteString("}\n")
	return line.String()
}

// Trace returns the first line and a line for each frame, up to calls frames.
// A line with result -1 is the last one. From version 10 on an effect has its
// mapping, and from version 11 on its cut (SPEC.md 7.3).
func Trace(tune ymxr.File, calls int) []byte {
	var out bytes.Buffer
	out.WriteString(Header(tune))
	table := tune.Table
	model := Of(table, tune.Effects)
	before := -1
	for call := 0; call < calls; call++ {
		if model.Row() == table.Rows() {
			out.WriteString("{\"result\":-1}\n")
			return out.Bytes()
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
				fmt.Fprintf(&out, "\"%d\":%d", c, model.Written[c])
				first = false
			}
		}
		out.WriteByte('}')
		// After w come, if there are any, the voices with a sync in versions
		// 13 to 15, then in version 14 those with bit 4 set, and in version
		// 15 the sync lengths above 1 (SPEC.md 7.3).
		voices(&out, "s", model.Syncs)
		voices(&out, "even", model.Evens)
		if ymxr.HasLengths(tune.Effects) {
			lengths(&out, model.Lengths)
		}
		// In version 16 come the effects whose timers are claimed before this
		// frame, at init or at the end of the call before it, and those that
		// are restored at the end of this call (SPEC.md 7.3).
		claimed := tune.Claims.Init
		if before >= 0 {
			claimed = tune.Claims.Claimed(before)
		}
		effects(&out, "claims", claimed)
		effects(&out, "restores", tune.Claims.Restored(f))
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
			fmt.Fprintf(&out, "\"%d\":{\"target\":%d,\"source\":%d,\"select\":%d,"+
				"\"count\":%d,\"timer\":%t,\"place\":%t,\"deferred\":%t", i, e.Target,
				e.Source, e.Select, e.Count, e.Timer, e.Place, e.Deferred)
			if tune.Version >= ymxr.Version {
				fmt.Fprintf(&out, ",\"mapping\":%d", e.Mapping)
			}
			if tune.Version >= ymxr.VersionCut {
				fmt.Fprintf(&out, ",\"cut\":%d", e.Cut)
			}
			out.WriteByte('}')
			first = false
		}
		out.WriteString("}}\n")
	}
	return out.Bytes()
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
	return Trace(tune, calls)
}

// effects writes a list with the numbers of the effects in bits, in ascending
// order. The key is left out if there are none (SPEC.md 7.3).
func effects(out *bytes.Buffer, key string, bits int) {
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
func lengths(out *bytes.Buffer, of [3]int) {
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
func voices(out *bytes.Buffer, key string, mask int) {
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
