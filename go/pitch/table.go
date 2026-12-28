// Package pitch has the pitch tables of a tune (SPEC.md 9, a proposal). A
// pitch table is a source of levels, which moves the tone period of a voice
// around its note. The rows of the tune have the note and the depth. The
// player calculates the period of each level when one of the two changes.
package pitch

import "math"

// Octave is the number of positions in an octave of the period table: 7 times
// 96. At depth D, two levels are D/96 of an octave apart for 7 steps, so one
// step of a level is D positions.
const Octave = 672

// steps and parts are the two factors of a period: 24 steps in an octave, and
// 28 parts in a step (68k/player/pitch.S, ymxr_psteps and ymxr_pparts).
const (
	steps = 24
	parts = Octave / steps
)

var (
	stepWords [steps]uint32
	partWords [parts]uint32
)

func init() {
	for i := range stepWords {
		stepWords[i] = uint32(math.Round(math.Pow(2, 15.5-float64(i)/steps)))
	}
	for j := range partWords {
		partWords[j] = uint32(math.Round(math.Pow(2, 15.5-float64(j)/Octave)))
	}
}

// Period returns the tone period at a position of the period table. It is
// 2^(12 - n/672) in the arithmetic of the player, with an error of 0.55 at
// most.
func Period(n int) int {
	step := n / parts
	product := stepWords[step%steps] * partWords[n%parts] >> 16
	shift := 3 + step/steps
	return int(product>>shift + product>>(shift-1)&1)
}

// PositionOf returns the position whose period is nearest to this one.
func PositionOf(period float64) int {
	return int(math.Round(Octave * (12 - math.Log2(period))))
}

// Note returns the position of level 8 for a note with this period and depth.
// It includes the correction that moves all periods of a cycle, so that their
// mean frequency is that of the note.
func Note(rows []Row, period, depth int) int {
	sum, length := 0.0, 0
	for _, row := range rows {
		sum += float64(row.Length) * math.Pow(2, float64((row.Level-8)*depth)/Octave)
		length += row.Length
	}
	return PositionOf(float64(period) * sum / float64(length))
}
