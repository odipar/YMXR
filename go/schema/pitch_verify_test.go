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
	start := func(source int, target ymxs.Target, note, detune int) ymxs.Start {
		prescaler, count := ymxs.By10, 100
		return ymxs.Start{Source: source, Target: target, Change: ymxs.Change{
			Prescaler: &prescaler, Count: &count, Note: &note, Detune: &detune,
			PlaceReset: true}}
	}
	detune := 2
	rows := []ymxs.Row{
		{Operations: map[ymxs.Timer]ymxs.Operation{
			ymxs.TimerA: start(1, ymxs.PitchTone{Voice: ymxs.VoiceB}, 1000, 1),
			ymxs.TimerD: start(2, ymxs.PitchBuzzer{}, 700, 1)}},
		{Operations: map[ymxs.Timer]ymxs.Operation{
			ymxs.TimerA: ymxs.Change{Detune: &detune}}},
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
	for _, cell := range [][3]int{
		{ymxr.Effect, 0, 1}, {ymxr.Effect + 1, 0, 3}, {ymxr.Effect + 1, 1, 0x80}, // target and source
		{at, 0, 1}, {at, 1, 1}, {at, 1, 0x40}, // the number of the detune
		{at + 4, 0, 1}, {at + 4, 1, ymxr.NoteSet}, {at + 8, 1, 4}, // the note
		{at + 5, 0, 1}, {at + 9, 0, 1}, // the note of the buzzer
	} {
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
	columns.Pitch.Detunes = slices.Clone(columns.Pitch.Detunes)
	columns.Pitch.Detunes[1] = []int{-20, 0, 25}
	finds("a detune")
}
