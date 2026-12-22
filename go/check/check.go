// Package check replays a dump against the tune it converts to: the tune
// file's table stepped frame by frame by the reader model, every frame's
// registers against the dump's, a volume register an effect owns checked
// against an unset column instead, and every effect's source, target, rate
// and count checked against what the dump flags.
package check

import (
	"fmt"

	"github.com/odipar/ymxr/go/convert"
	"github.com/odipar/ymxr/go/report"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ym"
	"github.com/odipar/ymxr/go/ymxr"
)

// Most is the wrong frames listed for one tune, at most.
const Most = 20

// Of lists what is wrong with the dump's conversion at the tool's flags, or
// an empty list where every frame replays to the dump: the tune's rows are
// stepped through one pass and the loop once, as the kit's record runs
// (SPEC.md 7), each row checked against its frame of the dump. The
// converter reads the dump through YMXS, and the frames, slots and sources
// it is checked against are read here (ym, sounds).
func Of(dumped []byte, args []string) ([]string, error) {
	made, err := convert.Of(dumped, args, report.Quiet())
	if err != nil {
		return nil, err
	}
	song, err := ym.Read(dumped)
	if err != nil {
		return nil, err
	}
	var wrong []string
	from := soundsOf(song)
	sources := made.Sources
	tune, err := ymxr.Read(made.Written.File)
	if err != nil {
		return nil, err
	}
	if tune.FrameRate != song.PlayerHz {
		wrong = append(wrong, fmt.Sprintf("the frame rate is %d, not %d", tune.FrameRate,
			song.PlayerHz))
	}
	// the frame of the dump each row of the table answers to (SPEC.md 6,
	// rule 6): -1 for a row that sets no column, and the rows of a loop
	// written again answer to its frames again
	frames := made.Frames
	rows := len(frames)
	if tune.Table.Rows() != rows {
		wrong = append(wrong, fmt.Sprintf("the table has %d rows, not %d",
			tune.Table.Rows(), rows))
	}
	if tune.Table.Repeat() != made.Written.Repeat {
		wrong = append(wrong, fmt.Sprintf("the table repeats at %d, not %d",
			tune.Table.Repeat(), made.Written.Repeat))
	}
	if len(tune.Sources) != sources.Count() {
		wrong = append(wrong, fmt.Sprintf("the file has %d sources, not %d",
			len(tune.Sources), sources.Count()))
	}
	for i := 0; i < min(sources.Count(), len(tune.Sources)); i++ {
		s := tune.Sources[i]
		values := s.Column(0)
		want := sources.At(i + 1).Rows()
		if s.Columns() != 1 || len(values) != want {
			wrong = append(wrong, fmt.Sprintf("source %d is %d columns of %d rows, not"+
				" one of %d", i+1, s.Columns(), len(values), want))
			continue
		}
		for r, value := range values {
			marker := value&0x80 != 0
			if marker != (r == len(values)-1) {
				said := " is not the marker"
				if marker {
					said = " is a marker"
				}
				wrong = append(wrong, fmt.Sprintf("source %d row %d%s", i+1, r, said))
			}
		}
	}
	if len(wrong) > 0 {
		return wrong, nil
	}
	model := trace.Of(tune.Table, tune.Effects)
	drumEnd := [2]int{-1, -1}
	calls := trace.Calls(tune.Table)
	for call := 0; call < calls && len(wrong) < Most; call++ {
		r := model.Row()
		if r == rows {
			break // a tune that plays once has played
		}
		model.Step()
		f := frames[r]
		if f < 0 {
			// a row that sets no column: every register keeps its value, and the
			// effects run on through it
			for c := 0; c < 13; c++ {
				if model.Written[c] >= 0 {
					wrong = append(wrong, fmt.Sprintf("%d: a row that sets no column wrote R%d",
						r, c))
				}
			}
			if model.EnvelopeWritten {
				wrong = append(wrong, fmt.Sprintf("%d: a row that sets no column wrote R13", r))
			}
			continue
		}
		dump := registers(song, f)
		slots := ym.Slots(song, f)
		owned := 0
		mixer := 0
		for i := 0; i < 2; i++ {
			e := model.Effect[i]
			slot := slots[i]
			// A drum on a voice preempts a SID there: while the other
			// effect runs a drum on this slot's voice, the SID the dump
			// flags runs no source.
			o := model.Effect[1-i]
			preempted := slot.Kind == ymxr.SID && o.Source != 0 &&
				kindOf(tune.Sources[o.Source-1]) == ymxr.Drum && o.Target == slot.Target
			flagged, sounds := from.of(slot)
			switch {
			case preempted:
				if e.Source != 0 {
					wrong = append(wrong, fmt.Sprintf("%d: effect %d runs source %d under"+
						" a drum on its voice", f, i, e.Source))
				}
			case sounds:
				if e.Source == 0 {
					wrong = append(wrong, fmt.Sprintf("%d: effect %d runs no source where"+
						" the dump flags kind %d", f, i, slot.Kind))
				} else {
					s := tune.Sources[e.Source-1]
					number := numberOf(tune.Sources, flagged, e.Source)
					if e.Source != number || e.Target != slot.Target ||
						e.Select != slot.Select || e.Count != slot.Count {
						wrong = append(wrong, fmt.Sprintf("%d: effect %d runs source %d"+
							" (kind %d value %d) on R%d at %d/%d, not source %d (kind %d"+
							" value %d) on R%d at %d/%d", f, i, e.Source, kindOf(s),
							from.value(s), e.Target, e.Select, e.Count, number, flagged.Kind,
							flagged.Data, slot.Target, slot.Select, slot.Count))
					}
					if slot.Kind == ymxr.Drum {
						if !e.Started {
							wrong = append(wrong, fmt.Sprintf("%d: the drum is not started",
								f))
						}
						drumEnd[i] = r + ymxr.Duration(s.Rows(), slot.Select,
							slot.Count, song.PlayerHz)
					}
				}
			case e.Source != 0:
				drum := kindOf(tune.Sources[e.Source-1]) == ymxr.Drum
				if !drum || r >= drumEnd[i] {
					wrong = append(wrong, fmt.Sprintf("%d: effect %d runs source %d where"+
						" the dump flags no effect", f, i, e.Source))
				}
			}
			if e.Source != 0 && e.Target < 13 {
				owned |= 1 << e.Target
				if kindOf(tune.Sources[e.Source-1]) == ymxr.Drum {
					mixer |= 0x09 << (e.Target - 8)
				}
			}
		}
		for c := 0; c < 13; c++ {
			want := dump[c]
			if c == 7 {
				want = dump[7] | mixer
			}
			if owned&(1<<c) != 0 {
				// While an effect runs on a volume register no row sets
				// that column (SPEC.md 1.3, section 6 rule 1).
				if c >= 8 && c <= 10 && model.Written[c] >= 0 {
					wrong = append(wrong, fmt.Sprintf("%d: R%d's column is set to %d while"+
						" an effect runs on it", f, c, model.Written[c]))
				}
			} else if model.Registers[c] != want {
				wrong = append(wrong, fmt.Sprintf("%d: R%d is %d, not %d", f, c,
					model.Registers[c], want))
			}
		}
		if model.EnvelopeWritten != (dump[13] >= 0) ||
			(dump[13] >= 0 && model.Registers[13] != dump[13]) {
			was := "not written"
			if model.EnvelopeWritten {
				was = fmt.Sprintf("written %d", model.Registers[13])
			}
			does := "does not write"
			if dump[13] >= 0 {
				does = fmt.Sprintf("writes %d", dump[13])
			}
			wrong = append(wrong, fmt.Sprintf("%d: R13 %s, the dump %s", f, was, does))
		}
	}
	return wrong, nil
}

// registers is R0 to R13 of one frame with the dump's flag bits masked
// off, and -1 for R13 where the dump does not write it.
func registers(song ym.Song, frame int) [14]int {
	var out [14]int
	for i := 0; i < 14; i++ {
		out[i] = int(song.Values[i][frame]) & ymxr.Mask[i]
	}
	if song.Values[13][frame] == 0xFF {
		out[13] = -1
	}
	return out
}

func min(a, b int) int {
	if a < b {
		return a
	}
	return b
}

// Places reports source numbers above the file's source count,
// transformation numbers above its transformation count, cut numbers above
// its cut count, stops with a set mapping or cut column, and a start or a
// recut under a cut that ends past the last row of the source it runs
// (SPEC.md 6.4, rules 2(b), 2(i), 3(c)). A stop ignores those two columns.
func Places(file ymxr.File) []string {
	var lines []string
	// S counts copy from frame, source S without a table (3.1.7)
	sources := file.Count()
	// the kept cut of each effect after the row, and the source last
	// started on it, 0 before the first start (SPEC.md 1.11.3)
	var kept, last [4]int
	columns := ymxr.TableColumns(file.Table)
	for r := 0; r < file.Table.Rows(); r++ {
		for i := 0; i < 4; i++ {
			source := int(columns[ymxr.Effect+4*i+1][r])
			if source&0x80 != 0 && source&0x7F > sources {
				lines = append(lines, fmt.Sprintf("%d: effect %d starts source %d", r, i,
					source&0x7F)+", and the file has "+
					report.Count(sources, "source", "sources"))
			}
			mapping := 0
			if m := file.Mapping(i); m >= 0 {
				mapping = int(columns[m][r])
			}
			if mapping&0x80 != 0 && source == 0x80 {
				lines = append(lines, fmt.Sprintf("%d: effect %d stops and sets its mapping"+
					" column, and a stop leaves the mapping as it is", r, i))
			} else if mapping&0x80 != 0 && mapping&0x7F > len(file.Transformations) {
				lines = append(lines, fmt.Sprintf("%d: effect %d maps through transformation"+
					" %d", r, i, mapping&0x7F)+", and the file has "+
					report.Count(len(file.Transformations), "transformation",
						"transformations"))
			}
			starts := source&0x80 != 0 && source&0x7F >= 1 && source&0x7F <= sources
			if starts {
				last[i] = source & 0x7F
			}
			cut := 0
			if x := file.CutColumn(i); x >= 0 {
				cut = int(columns[x][r])
			}
			switch {
			case cut&0x80 != 0 && source == 0x80:
				lines = append(lines, fmt.Sprintf("%d: effect %d stops and sets its cut column,"+
					" and a stop leaves the cut as it is", r, i))
			case cut&0x80 != 0 && cut&0x7F > len(file.Cuts):
				lines = append(lines, fmt.Sprintf("%d: effect %d runs under cut %d", r, i,
					cut&0x7F)+", and the file has "+report.Count(len(file.Cuts), "cut", "cuts"))
			default:
				if cut&0x80 != 0 {
					kept[i] = cut & 0x7F
				}
				recuts := source&0x80 == 0 && cut&0x80 != 0
				if (starts || recuts) && kept[i] > 0 && last[i] > 0 {
					under := file.Cuts[kept[i]-1]
					// copy from frame is a source of one row (3.1.7)
					rows := 1
					if last[i] <= len(file.Sources) {
						rows = file.Sources[last[i]-1].Rows()
					}
					if under.Last >= rows {
						lines = append(lines, fmt.Sprintf("%d: effect %d runs source %d of %s"+
							" under cut %d, rows %d to %d", r, i, last[i],
							report.Count(rows, "row", "rows"), kept[i], under.First, under.Last))
					}
				}
			}
		}
	}
	return lines
}
