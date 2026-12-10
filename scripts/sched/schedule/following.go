package schedule

import "github.com/odipar/ymxr/go/ymxr"

// following is pass 3a's model of the timers at the advance
// (odipar/YMXR#473, the tick model): each effect's select as the rows
// write it, 0 at a stop, and the halt of a source that plays once whose
// start resets the timer and the place (bits 7, 6 and 5 of the control
// column), at its start's play call plus its rows to the marker times its
// period. The select is 0 from the first play call after that halt. Any
// start ends the following of the start before it.
type following struct {
	tune ymxr.File
	fx   [4]followed
	// alone marks the model of the rows alone: the selects the rows
	// write, without a halt, which a subtune with a schedule runs on the
	// effects outside it (stage3e-design.md, section 3, step 3).
	alone bool
}

// followed is one effect's record.
type followed struct {
	selects int
	count   int
	// source is the source of the last start, 0 before the first.
	source int
	// target is the kept target, and using the target of the last start.
	target, using int
	// end is the time of the followed halt where active.
	end    float64
	active bool
	// mark is the control byte of a start of a source that plays once in
	// the frame before, which the next frame's pass reads; at is that
	// frame's play call.
	mark   byte
	marked bool
	at     float64
}

// pass is the model's pass at the head of the advance of the frame whose
// play call is at c: a start the frame before made a following, and a
// following whose halt is before c clears the select.
func (m *following) pass(c float64) {
	for e := range m.fx {
		fx := &m.fx[e]
		if fx.marked && m.alone {
			fx.marked = false
		}
		if fx.marked {
			fx.marked = false
			if fx.mark&0xE0 == 0xE0 && fx.selects != 0 {
				count := fx.count
				if count == 0 {
					count = 256
				}
				period := float64(Prescalers[fx.selects] * count)
				fx.end = fx.at + period + float64(m.rows(fx.source, e))*period
				fx.active = true
			}
		}
		if fx.active && fx.end < c {
			fx.selects = 0
			fx.active = false
		}
	}
}

// rows is the row of source s whose tick stops the timer: the first row
// with the marker in the column the effect's target writes last, and
// row R - 1 of a counted source or of one without a marker.
func (m *following) rows(s, e int) int {
	if s > len(m.tune.Sources) {
		return 0
	}
	source := m.tune.Sources[s-1]
	if m.tune.Counted[s-1] {
		return source.Rows() - 1
	}
	c := source.Columns() - 1
	if using := m.fx[e].using; using < len(lastColumn) {
		c = min(c, lastColumn[using])
	}
	for r, value := range source.Column(c) {
		if value&0x80 != 0 {
			return r
		}
	}
	return source.Rows() - 1
}

// counts is following's answer for effect e: whether its timer counts.
func (m *following) counts(e int) bool {
	return m.fx[e].selects != 0
}

// row is row r of the frame at play call c in the record.
func (m *following) row(c float64, r []byte) {
	for e := range m.fx {
		if m.tune.Effects&(1<<e) == 0 {
			continue
		}
		fx := &m.fx[e]
		at := ymxr.Effect + 4*e
		t, s, k, n := r[at], r[at+1], r[at+2], int(r[at+3])
		if t&0x80 != 0 {
			fx.target = int(t & 0x7F)
		}
		ks := k&0x80 != 0
		start := s&0x80 != 0 && s&0x7F != 0
		if start && ks && k&ymxr.Deferred != 0 && fx.selects != 0 && fx.source != 0 {
			continue
		}
		if start {
			fx.source = int(s & 0x7F)
			fx.using = fx.target
			fx.active = false
			fx.marked = false
			if m.once(fx.source) {
				fx.marked = true
				fx.at = c
				if ks {
					fx.mark = k
				} else {
					fx.mark = 0
				}
			}
		}
		if n != 0 || ks && k&ymxr.CountValue != 0 {
			fx.count = n
		}
		if s == 0x80 {
			fx.selects = 0
		}
		if ks {
			fx.selects = int(k & 7)
		}
	}
}

// once reports whether source s plays once: its RR is its R (SPEC.md
// 3.1.4).
func (m *following) once(s int) bool {
	if s > len(m.tune.Sources) {
		return false
	}
	source := m.tune.Sources[s-1]
	return source.Repeat() == source.Rows()
}
