// Package check compares a converted tune with the dump that it was converted
// from. It plays the rows of the tune file with the model of package trace,
// and compares the registers of each frame, and the source, the target, the
// rate and the count of each effect. While an effect writes a volume
// register, it checks instead that the row does not set that register. The
// period of a silent tone or of silent noise is compared only if the row sets
// it.
package check

import (
	"fmt"

	"github.com/odipar/ymxr/go/internal/convert"
	"github.com/odipar/ymxr/go/internal/report"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ym"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Most is the number of listed differences after which the check of a tune
// stops. The differences of the last frame are still all listed.
const Most = 20

// Of returns the differences between a dump and its conversion with these
// flags. The list is empty if every frame is the same.
//
// It plays the first pass and one pass of the loop, as the records of the
// conformance kit do (SPEC.md 7), and compares each row with its frame of the
// dump.
//
// The converter reads the dump through YMXS. This check reads the frames, the
// slots and the sources itself (package ym, and sounds), so that it compares
// two independent readings.
func Of(dumped []byte, args []string) ([]string, error) {
	made, err := convert.Of(dumped, args, report.Quiet())
	if err != nil {
		return nil, err
	}
	return converted(dumped, made)
}

// converted returns the differences between a dump and this conversion of it.
func converted(dumped []byte, made convert.Converted) ([]string, error) {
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
	// the frame of the dump for each row of the table (SPEC.md 6, rule 6): -1
	// for a row that does not set a column; when rows of a loop are repeated
	// in the table, their frames are repeated here too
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
	envelope := envelope(ymxr.TableColumns(tune.Table))
	model := trace.Of(tune.Table, tune.Effects)
	drumEnd := [2]int{-1, -1}
	calls := trace.Calls(tune.Table)
	first := -1 // the frame of the repeat row
	if at := tune.Table.Repeat(); at < rows {
		first = frames[at]
	}
	for call := 0; call < calls && len(wrong) < Most; call++ {
		r := model.Row()
		if r == rows {
			break // the end of a tune that plays once
		}
		was := model.Effect
		model.Step()
		f := frames[r]
		if f < 0 {
			// a row that does not set a column: the registers keep their
			// values, and the effects continue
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
		// A drum has priority over a SID on the same voice. While the other
		// effect plays a drum on the voice of a slot, the SID of the dump does
		// not run, and the slot counts as off. An earlier drum of the slot on
		// another voice goes on.
		var under [2]bool
		for i, slot := range slots {
			o := model.Effect[1-i]
			under[i] = slot.Kind == ymxr.SID && o.Source != 0 &&
				kindOf(tune.Sources[o.Source-1]) == ymxr.Drum && o.Target == slot.Target
		}
		// If both slots then have the same target, the second one plays. The
		// first counts as off, and an earlier drum of it ends (YMXS, ym.md
		// 7.3).
		_, sounds0 := from.of(slots[0])
		_, sounds1 := from.of(slots[1])
		second := sounds0 && sounds1 && !under[0] && !under[1] &&
			slots[0].Target == slots[1].Target
		for i := 0; i < 2; i++ {
			e := model.Effect[i]
			slot := slots[i]
			o := model.Effect[1-i]
			preempted := under[i]
			replaced := second && i == 0
			flagged, sounds := from.of(slot)
			if f == first || replaced || sounds && !preempted && slot.Kind != ymxr.Drum {
				drumEnd[i] = -1 // the repeat row and another effect end a drum
			}
			if e.Source == 0 {
				// The dump marks only the start of a drum. A drum of the other
				// effect on the same register ends it.
				ended := o.Source != 0 && o.Target == was[i].Target
				if (preempted || !sounds) && r < drumEnd[i] && !ended {
					wrong = append(wrong, fmt.Sprintf("%d: effect %d runs no source, and"+
						" its drum has not ended", f, i))
				}
				drumEnd[i] = -1
			}
			own := e.Source != 0 && r < drumEnd[i] &&
				kindOf(tune.Sources[e.Source-1]) == ymxr.Drum
			if own && (preempted || !sounds) && (e.Started || e.Timer || e.Place ||
				e.Source != was[i].Source || e.Target != was[i].Target ||
				e.Select != was[i].Select || e.Count != was[i].Count) {
				wrong = append(wrong, fmt.Sprintf("%d: effect %d changes a drum that"+
					" has not ended", f, i))
			}
			switch {
			case replaced:
				if e.Source != 0 {
					wrong = append(wrong, fmt.Sprintf("%d: effect 0 runs source %d, and"+
						" effect 1 has the same target", f, e.Source))
				}
			case preempted:
				if e.Source != 0 && !own {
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
						if !e.Started || !e.Place {
							wrong = append(wrong, fmt.Sprintf("%d: the drum is not started",
								f))
						}
						drumEnd[i] = r + ymxr.Duration(s.Rows(), slot.Select,
							slot.Count, song.PlayerHz)
					}
				}
			case e.Source != 0 && !own:
				wrong = append(wrong, fmt.Sprintf("%d: effect %d runs source %d where"+
					" the dump flags no effect", f, i, e.Source))
			}
			if i == 1 && !second && e.Source != 0 && o.Source != 0 && e.Target == o.Target {
				wrong = append(wrong, fmt.Sprintf("%d: effect 0 and effect 1 run on R%d",
					f, e.Target))
			}
			if e.Source != 0 && e.Target < 13 {
				owned |= 1 << e.Target
				if kindOf(tune.Sources[e.Source-1]) == ymxr.Drum {
					mixer |= 0x09 << (e.Target - 8)
				}
			}
		}
		silent := silent(dump, dump[7]|mixer, owned)
		for c := 0; c < 13; c++ {
			want := dump[c]
			if c == 7 {
				want = dump[7] | mixer
			}
			if owned&(1<<c) != 0 {
				// While an effect writes a volume register, a row does not
				// set that column (SPEC.md 1.3, section 6 rule 1).
				if c >= 8 && c <= 10 && model.Written[c] >= 0 {
					wrong = append(wrong, fmt.Sprintf("%d: R%d's column is set to %d while"+
						" an effect runs on it", f, c, model.Written[c]))
				}
			} else if model.Registers[c] != want && (c < 11 || envelope) &&
				(silent&(1<<c) == 0 || model.Written[c] >= 0) {
				wrong = append(wrong, fmt.Sprintf("%d: R%d is %d, not %d", f, c,
					model.Registers[c], want))
			}
		}
		if envelope && (model.EnvelopeWritten != (dump[13] >= 0) ||
			(dump[13] >= 0 && model.Registers[13] != dump[13])) {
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

// silent returns the period registers of a frame that are silent, one bit for
// each register. The tone of a voice is silent where mixer, the value of R7,
// turns it off, or where the volume is 0 without an effect on it. R6 is silent
// where the noise of all three voices is. A row can leave such a period out
// (YMXS, SPEC.md 6, rule 5), and the check then does the same.
func silent(dump [14]int, mixer, owned int) int {
	off := mixer // bits 0 to 2 the tones, 3 to 5 the noise
	for v := 0; v < 3; v++ {
		if dump[8+v] == 0 && owned&(1<<(8+v)) == 0 {
			off |= 0x09 << v
		}
	}
	out := 0
	if off&0x38 == 0x38 {
		out = 1 << 6
	}
	for v := 0; v < 3; v++ {
		if off&(1<<v) != 0 {
			out |= 3 << (2 * v)
		}
	}
	return out
}

// envelope reports whether a row sets one of R11 to R13, or uses the envelope
// as a volume. Without either the converter leaves the three unset, and the
// check leaves them out.
func envelope(columns [][]byte) bool {
	for r := range columns[0] {
		if columns[11][r]|columns[12][r]|columns[13][r] != 0 ||
			(columns[8][r]|columns[9][r]|columns[10][r])&0x10 != 0 {
			return true
		}
	}
	return false
}

// registers returns R0 to R13 of a frame, without the flag bits of the dump.
// R13 is -1 if the dump does not write it.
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

// Places checks a tune file without a dump (SPEC.md 6.4, rules 2(b), 2(i),
// 3(c)). It reports:
//
//   - the number of a source, a transformation or a cut that the file does not
//     have
//   - a stop that sets a mapping or a cut column, which a stop ignores
//   - a start or a change of the cut after which the cut ends beyond the last
//     row of its source
//   - in a file with a pitch block, what does not follow rule 7: first in the
//     block, then in the rows, and last in one more pass of the loop
func Places(file ymxr.File) []string {
	var lines []string
	var pitch *pitches
	if ymxr.HasPitch(file.Effects) {
		pitch = pitchesOf(file)
		lines = pitch.block()
	}
	// this count includes copy from frame, the last source, which does not
	// have a table (3.1.7)
	sources := file.Count()
	// the cut of each effect after the row, and the source that was last
	// started on it, 0 before the first start (SPEC.md 1.11.3) and for a pitch
	// source of version 17, which does not use the cut (1.11.1)
	var kept, last [4]int
	columns := ymxr.TableColumns(file.Table)
	for r := 0; r < file.Table.Rows(); r++ {
		if pitch != nil {
			pitch.step()
		}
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
				if pitch != nil && !pitch.parts && pitch.target(i) {
					last[i] = 0
				}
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
			if pitch != nil {
				lines = append(lines, pitch.effect(i)...)
			}
		}
	}
	if pitch != nil {
		lines = append(lines, pitch.again(lines)...)
	}
	return lines
}
