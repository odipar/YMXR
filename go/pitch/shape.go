package pitch

import (
	"fmt"
	"math"
)

// EnvelopeOctave is the number of positions in an octave of the table with the
// envelope periods. Position 0 is a period of 2^15.
const EnvelopeOctave = 48

// ShapeRow is a row of an envelope table: the shape, and the number of ramps
// that the envelope plays until the next row. The depth scales the number of
// ramps of a row with Scaled, by the depth divided by 96.
type ShapeRow struct {
	Shape  int     `json:"shape"`
	Ramps  float64 `json:"ramps"`
	Scaled bool    `json:"scaled"`
}

// EnvelopePeriod returns the envelope period at a position, in the arithmetic of
// the player.
func EnvelopePeriod(n int) int {
	second := uint32(46341) // 2^15.5, or a half of 1/24 of an octave lower
	if n&1 != 0 {
		second = 45677
	}
	step := n / 2
	product := stepWords[step%steps] * second >> 16
	shift := step / steps
	period := int(product >> shift)
	if shift > 0 {
		period += int(product >> (shift - 1) & 1)
	}
	return max(1, period)
}

// distance returns the positions between two periods with this ratio.
func distance(ratio float64) int {
	return int(math.Round(EnvelopeOctave * math.Log2(ratio)))
}

// shapeBytes returns the two columns of an envelope table in a tune file: the
// distance of each row, and its shape. Bit 5 of the shape is the sign of the
// distance, bit 4 is 1 if the depth scales the row, and bit 7 is the marker
// (SPEC.md 9.5).
func shapeBytes(rows []ShapeRow) (from, shapes []byte) {
	for _, row := range rows {
		n, shape := distance(row.Ramps), byte(row.Shape)
		if n < 0 {
			shape |= 0x20
		}
		if row.Scaled {
			shape |= 0x10
		}
		from, shapes = append(from, byte(n)), append(shapes, shape)
	}
	shapes[len(shapes)-1] |= 0x80
	return from, shapes
}

// shapeNote returns the two positions of a note: for a row of one ramp without
// the depth, and for one with it. In a table of R rows an envelope period is the
// tone period of the note, divided by 16 R times the number of ramps in a row.
func shapeNote(rows []ShapeRow, period, depth int) (int, int) {
	note := distance(32768 * 16 * float64(len(rows)) / float64(period))
	scaled := note
	lowest := 0
	for _, row := range rows {
		if row.Scaled {
			lowest = min(lowest, distance(row.Ramps))
		}
	}
	if depth > 0 {
		scaled += distance(float64(depth) / 96)
	} else {
		scaled = 0
	}
	return note, max(scaled, -lowest)
}

// shapePositions returns the position of each row for a note.
func shapePositions(rows []ShapeRow, period, depth int) []int {
	note, scaled := shapeNote(rows, period, depth)
	var out []int
	for _, row := range rows {
		if row.Scaled {
			out = append(out, scaled+distance(row.Ramps))
		} else {
			out = append(out, note+distance(row.Ramps))
		}
	}
	return out
}

// The end of interrupt of each effect, and the low word of its vector.
var ends = [4][4]int{{0x136, 0x11FC, 0xDF, 0xFA0F}, {0x112, 0x11FC, 0xEF, 0xFA11},
	{0x122, 0x11FC, 0xFE, 0xFA0F}, {0x116, 0x11FC, 0xDF, 0xFA11}}

// ShapeProgram returns the program of an envelope table: its handlers, and the
// code that writes the periods into them. wide has the high byte of the period
// in each handler.
func ShapeProgram(rows []ShapeRow, wide bool, effect int, lean bool) ([]byte, error) {
	if len(rows) < 2 || len(rows) > 64 {
		return nil, fmt.Errorf("%d rows, and an envelope table has 2 to 64", len(rows))
	}
	for i, row := range rows {
		if n := distance(row.Ramps); n < -256 || n > 255 {
			return nil, fmt.Errorf("row %d has %g ramps, and a row has 1/40 to 39", i+1, row.Ramps)
		}
	}
	size := aim + write + write + 2
	fine := aim + 4
	if !lean {
		size, fine = size+6, fine+6
	}
	if wide {
		size += write
	}
	c := &code{labels: map[string]int{}}
	c.put((len(rows)-1)*size + fine - 4)
	c.word("fast")
	c.put(size*len(rows), len(rows), -1, size)
	end := ends[effect]
	for _, row := range rows {
		c.put(0x31FC, 0, end[0])
		if !lean {
			c.put(end[1], end[2], end[3])
		}
		c.put(toChip, 0x0B00, 0, 0x8800)
		if wide {
			c.put(toChip, 0x0C00, 0, 0x8800)
		}
		c.put(toChip, 0x0D00, row.Shape<<8, 0x8800, rte)
	}
	c.label("fast")
	for i, row := range rows {
		read := 0x1B6C // move.b d16(a4),d16(a5)
		if row.Scaled {
			read = 0x1B6E // move.b d16(a6),d16(a5)
		}
		from, to := 2*distance(row.Ramps), i*size+fine
		if wide {
			c.put(0x40C1, 0x46FC, 0x2700) // move.w sr,d1; move.w #$2700,sr
			c.put(read, from, to+write)
		}
		c.put(read, from+1, to)
		if wide {
			c.put(0x46C1) // move.w d1,sr
		}
	}
	c.put(rts)
	return c.bytes()
}
