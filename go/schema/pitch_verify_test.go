package schema

import (
	"slices"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/ymxr"
	"github.com/odipar/ymxs/go/ymxs"
)

// verify must find each cell of the pitch columns, of a source and of the block
// that is not the one of the tune. The tune plays a tone on Timer A and the
// buzzer on Timer D.
func TestTheCheckOfThePitchColumnsFindsADamagedCell(t *testing.T) {
	damaged(t, nil, nil, nil)
}

// The same for a tune in which Timer A plays rows 1 to 2 and then rows 2 to 3 of
// its source, and for each cell of the cut columns and of the cut index.
func TestTheCheckOfThePitchColumnsFindsAnotherCut(t *testing.T) {
	cut := ymxr.CutColumnOf(ymxr.Cuts, 0)
	damaged(t, &ymxs.Cut{First: 1, Last: 2}, &ymxs.Cut{First: 2, Last: 3}, [][3]int{
		{cut, 0, 3}, {cut, 0, 0x81}, {cut, 1, 3}, {cut, 1, 0x82}, {cut + 1, 0, 0x81},
		{cut + 1, 1, 0x82}})
}

// damaged changes one cell after the other in the columns of a tune, also these
// ones: the column, the row and the bits that change. The start of Timer A has
// the first cut, and the change after it the second one.
func damaged(t *testing.T, first, second *ymxs.Cut, cells [][3]int) {
	t.Helper()
	start := func(source int, target ymxs.Target, note, detune int, cut *ymxs.Cut) ymxs.Start {
		prescaler, count := ymxs.By10, 100
		return ymxs.Start{Source: source, Target: target, Change: ymxs.Change{
			Prescaler: &prescaler, Count: &count, Note: &note, Detune: &detune, Cut: cut,
			PlaceReset: true}}
	}
	detune := 2
	rows := []ymxs.Row{
		{Operations: map[ymxs.Timer]ymxs.Operation{
			ymxs.TimerA: start(1, ymxs.PitchTone{Voice: ymxs.VoiceB}, 1000, 1, first),
			ymxs.TimerD: start(2, ymxs.PitchBuzzer{}, 700, 1, nil)}},
		{Operations: map[ymxs.Timer]ymxs.Operation{
			ymxs.TimerA: ymxs.Change{Detune: &detune, Cut: second}}},
	}
	tune := ymxs.Tune{Rate: 50, Table: ymxs.Repeating(rows, 0),
		ToneScale:   &ymxs.Scale{Period: 4000 << 16, Octave: 1024},
		BuzzerScale: &ymxs.Scale{Period: 1200 << 16, Octave: 512},
		Detunes: []ymxs.Detune{{Name: "up", Entries: []int{-10, 0, 12}},
			{Name: "wide", Entries: []int{-20, 0, 24}}},
		Sources: []ymxs.Source{ymxs.RepeatingSource("wave", []int{0, 1, 2, 1}, 0),
			{Name: "saw", Table: ymxs.Repeating([][]int{{0, 8}, {1, 12}}, 0)}}}
	made, err := Of(tune)
	if err != nil {
		t.Fatal(err)
	}
	_, pitch, err := pitched(tune, 0, passesOf(rows, 0), []int{0, 1})
	if err != nil {
		t.Fatal(err)
	}
	columns, sources := made.Columns, made.Sources.All()
	if err := pitch.verify(columns, sources); err != nil {
		t.Fatal(err)
	}
	finds := func(what string) {
		t.Helper()
		err := pitch.verify(columns, sources)
		if err == nil || !strings.HasSuffix(err.Error(),
			"play other periods than the tune on a pitch target") {
			t.Errorf("%s: %v", what, err)
		}
	}
	at := ymxr.PitchColumnOf(columns.Effects)
	for _, cell := range append([][3]int{
		{ymxr.Effect, 0, 1}, {ymxr.Effect + 1, 0, 3}, {ymxr.Effect + 1, 1, 0x80}, // target and source
		{at, 0, 1}, {at, 1, 1}, {at, 1, 0x40}, // the number of the detune
		{at + 4, 0, 1}, {at + 4, 1, ymxr.NoteSet}, {at + 8, 1, 4}, // the note
		{at + 5, 0, 1}, {at + 9, 0, 1}, // the note of the buzzer
	}, cells...) {
		c, row, bits := cell[0], cell[1], byte(cell[2])
		columns.Column[c][row] ^= bits
		finds(ymxr.NameIn(columns.Effects, c))
		columns.Column[c][row] ^= bits
	}
	sources[1].Columns[0][1] ^= 1
	finds("the shape of a row")
	sources[1].Columns[0][1] ^= 1
	sources[0].Columns[0][2] ^= 3
	finds("the level of a row")
	sources[0].Columns[0][2] ^= 3
	for i := range columns.Cuts {
		columns.Cuts[i].First--
		finds("the first row of a cut")
		columns.Cuts[i].First++
	}
	columns.Pitch.Detunes = slices.Clone(columns.Pitch.Detunes)
	columns.Pitch.Detunes[1] = []int{-20, 0, 25}
	finds("a detune")
}
