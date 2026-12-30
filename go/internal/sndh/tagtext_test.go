package sndh

import (
	"slices"
	"testing"
)

// A tag has the letter without its accent, and other characters are left out.
// A warning has the text of the tag (tools.md 12.1).
func TestATagHasLettersWithoutAccents(t *testing.T) {
	for said, want := range map[string]string{
		"Über alles":                           "Uber alles",
		"Jörg Müller, Straße":                  "Jorg Muller, Strasse",
		"Łódź\tÆon":                            "Lodz AEon",
		"\u201ca\u201d \u2013 it\u2019s\u2026": "\"a\" - it's...",
		"a\u0081\u2603\nb":                     "ab",
		"U\u0308ber":                           "Uber",
	} {
		if got := Clean(said); got != want {
			t.Errorf("%q becomes %q, not %q", said, got, want)
		}
	}
	const why = ": a tag has only the characters $20 to $7E"
	got := TagWarnings(Options{Title: "Über", Composer: "日本", Converter: "日本",
		Names: []string{"Über", "plain", "Zoë", "日本", " "}})
	want := []string{"the title in the tags is \"Uber\"" + why,
		"the composer is not in the tags" + why,
		"the converter in the tags is \"" + Converter + "\"" + why,
		"the name of subtune 3 in the tags is \"Zoe\"" + why,
		"the name of subtune 4 in the tags is \"(untitled)\"" + why}
	if !slices.Equal(got, want) {
		t.Errorf("the warnings are %q, not %q", got, want)
	}
	if got := TagWarnings(Options{Title: "One", Names: []string{"One", "Two"}}); got != nil {
		t.Errorf("a warning for texts of $20 to $7E: %q", got)
	}
}
