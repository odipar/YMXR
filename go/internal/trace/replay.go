// Package trace makes the record of a tune (SPEC.md 7): a line for each call
// of play, with the result of the call, the registers that the frame writes,
// and the effects that the row sets. The reference records of the conformance
// kit come from this package, and the rig compares the 68000 player with it.
package trace

import (
	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Effect is the state of an effect after a frame.
//
//   - Source is 0 if the effect is stopped.
//   - Set is true if the row sets a column of the effect.
//   - Timer, Place and Deferred are bits 6, 5 and 3 of the control column.
//   - Mapping is the mapping of the last start or remap. It begins at 0, which
//     leaves the values as they are.
//   - Cut is the cut of the last start or recut. It begins at 0, which is the
//     whole source.
//   - Note and Detune are those of the last row that sets them: an entry of
//     the scale, and the number of a detune in the list of the source. Both
//     begin at 0. Coarse is the coarse bit of the row (SPEC.md 1.14).
//
// Until a deferred start has happened, the source still runs with the mapping
// and the cut from before it. The model does not have this, since it does not
// have ticks (SPEC.md 1.10.3, 1.11.3, 7.3).
type Effect struct {
	Target   int
	Source   int
	Select   int
	Count    int
	Started  bool
	Set      bool
	Timer    bool
	Place    bool
	Deferred bool
	Mapping  int
	Cut      int
	Note     int
	Detune   int
	Coarse   bool
}

// Replay is the model for a table. Its Registers have the values after the
// last row, and Written those that this row wrote. A register is -1 if a row
// has not set it yet, and while an effect writes it, from the row after the
// start.
type Replay struct {
	Registers       [14]int
	Written         [14]int
	Effect          [4]Effect
	EnvelopeWritten bool
	// Syncs has the voices that the last row syncs, voice A in bit 0 to voice
	// C in bit 2. This is bit 5 of each coarse column in versions 13 to 15,
	// and from version 16 on with bit 15 of the word at 10 (SPEC.md 1.12,
	// 3.3.5).
	Syncs int
	// Evens has the voices with a sync length of 2 in version 14, for which
	// the last row sets bit 4 of the coarse column, voice A in bit 0 to voice
	// C in bit 2 (SPEC.md 1.12.2).
	Evens int
	// Lengths has the sync length of voices A, B and C in the last row, 1 to
	// 16. In version 15, and from version 16 on with bit 14 of the word at 10,
	// it is the sync length column plus 1. In version 14 it is 2 if bit 4 is
	// set. Otherwise it is 1 (SPEC.md 1.12.2).
	Lengths [3]int

	table   *dtx.Table
	columns [][]byte
	row     int

	// effects is the effects byte, with the marks of the file in the bits above
	// it. They determine which columns come after column 29 (SPEC.md 3.3.5).
	effects int
}

// Of returns a model at the first row of a table with this effects byte.
func Of(table *dtx.Table, effects int) *Replay {
	out := &Replay{table: table, columns: ymxr.TableColumns(table), effects: effects}
	for i := range out.Registers {
		out.Registers[i] = -1
	}
	return out
}

// Row returns the row that the next step reads.
func (m *Replay) Row() int {
	return m.row
}

// Rows returns the number of rows in the table.
func (m *Replay) Rows() int {
	return m.table.Rows()
}

// Step plays a frame: it reads the next row as SPEC.md section 4 defines.
func (m *Replay) Step() {
	r := make([]byte, len(m.columns))
	for c := range r {
		r[c] = m.columns[c][m.row]
	}
	m.Syncs = 0
	m.Evens = 0
	for v := 0; ymxr.HasSyncs(m.effects) && v < 3; v++ {
		if r[1+2*v]&ymxr.Sync != 0 {
			m.Syncs |= 1 << v
		}
		if ymxr.HasEvens(m.effects) && r[1+2*v]&ymxr.Even != 0 {
			m.Evens |= 1 << v
		}
		// bits 3 to 0 of the sync length column are the length less 1; bits 7
		// to 4 are not assigned, and are ignored (SPEC.md 1.12.2)
		switch {
		case ymxr.HasLengths(m.effects):
			m.Lengths[v] = int(r[ymxr.LengthColumnOf(m.effects, v)]&15) + 1
		case m.Evens&(1<<v) != 0:
			m.Lengths[v] = 2
		default:
			m.Lengths[v] = 1
		}
	}
	m.row++
	if m.row == m.table.Rows() {
		m.row = m.table.Repeat()
	}
	for i := 0; i < 4; i++ {
		t := ymxr.Effect + 4*i
		was := m.Effect[i]
		// While an effect writes a volume register, the rows do not set its column
		// (SPEC.md 6 rule 1), and its value is not in the model. The row that stops
		// the effect sets the register again.
		if was.Source != 0 && was.Target < 13 {
			m.Registers[was.Target] = -1
		}
		target := was.Target
		if r[t]&0x80 != 0 {
			target = int(r[t]) & 0x7F
		}
		source := was.Source
		started := false
		if r[t+1]&0x80 != 0 {
			source = int(r[t+1]) & 0x7F
			started = source != 0
		}
		selects := was.Select
		count := was.Count
		timer := false
		place := false
		deferred := false
		// A 0 in the count column normally means that the row does not set
		// it. With bit 4 of the control column it is the value 0, with which
		// the MFP counts 256 (SPEC.md 1.1, 1.9).
		value := r[t+2]&0x80 != 0 && r[t+2]&ymxr.CountValue != 0
		if r[t+3] != 0 || value {
			count = int(r[t+3])
		}
		if r[t+2]&0x80 != 0 {
			selects = int(r[t+2]) & 7
			timer = r[t+2]&0x40 != 0
			place = r[t+2]&0x20 != 0
			deferred = r[t+2]&ymxr.Deferred != 0
		}
		// A start or a remap can set the mapping, and a start or a recut the
		// cut. A stop ignores both columns, and ymxr-check reports a stop
		// that sets them (SPEC.md 1.10, 1.11, 6.4).
		mc := ymxr.MappingColumnOf(m.effects, i)
		xc := ymxr.CutColumnOf(m.effects, i)
		mapped := mc >= 0 && r[mc]&0x80 != 0
		cut := xc >= 0 && r[xc]&0x80 != 0
		stop := r[t+1] == 0x80
		mapping := was.Mapping
		if mapped && !stop {
			mapping = int(r[mc]) & 0x7F
		}
		kept := was.Cut
		if cut && !stop {
			kept = int(r[xc]) & 0x7F
		}
		// A row sets the note and the detune together. An effect also keeps
		// them while it does not run a pitch source (SPEC.md 1.14, 4.3.3).
		pc := ymxr.PitchColumnOf(m.effects)
		noted := pc >= 0 && r[pc+4+i]&ymxr.NoteSet != 0
		note, detune, coarse := was.Note, was.Detune, false
		if noted {
			note = int(r[pc+4+i]&ymxr.NoteHigh)<<8 | int(r[pc+8+i])
			detune = int(r[pc+i])
			coarse = r[pc+4+i]&ymxr.NoteCoarse != 0
		}
		set := (r[t]|r[t+1]|r[t+2])&0x80 != 0 || r[t+3] != 0 || mapped || cut || noted
		m.Effect[i] = Effect{Target: target, Source: source, Select: selects,
			Count: count, Started: started, Set: set, Timer: timer, Place: place,
			Deferred: deferred, Mapping: mapping, Cut: kept, Note: note, Detune: detune,
			Coarse: coarse}
	}
	m.EnvelopeWritten = false
	for i := range m.Written {
		m.Written[i] = -1
	}
	for c := 0; c < 13; c++ {
		if ymxr.BesideColumn[c] >= 0 {
			zero := r[ymxr.BesideColumn[c]]&byte(ymxr.BesideBit[c]) != 0
			if r[c] != 0 || zero {
				m.Registers[c] = int(r[c])
				m.Written[c] = m.Registers[c]
			}
		} else if r[c]&0x80 != 0 {
			m.Registers[c] = int(r[c]) & ymxr.Mask[c]
			m.Written[c] = m.Registers[c]
		}
	}
	if r[13]&0x80 != 0 {
		m.Registers[13] = int(r[13]) & 0x0F
		m.Written[13] = m.Registers[13]
		m.EnvelopeWritten = true
	}
}
