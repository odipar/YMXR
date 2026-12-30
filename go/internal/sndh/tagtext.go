package sndh

import (
	"fmt"
	"strings"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// tagLetters has pairs: the characters that a tag has for a letter with an accent
// or for a sign that word processors write, and all characters that become
// these. TagText.java has the same pairs.
var tagLetters = []string{
	"A", "ÀÁÂÃÄÅĀĂĄ", "a", "àáâãäåāăą", "AE", "Æ", "ae", "æ", "C", "ÇĆĈĊČ", "c", "çćĉċč",
	"D", "ÐĎĐ", "d", "ðďđ", "E", "ÈÉÊËĒĔĖĘĚ", "e", "èéêëēĕėęě", "G", "ĜĞĠĢ", "g", "ĝğġģ",
	"H", "ĤĦ", "h", "ĥħ", "I", "ÌÍÎÏĨĪĬĮİ", "i", "ìíîïĩīĭįı", "IJ", "Ĳ", "ij", "ĳ", "J", "Ĵ",
	"j", "ĵ", "K", "Ķ", "k", "ķĸ", "L", "ĹĻĽĿŁ", "l", "ĺļľŀł", "N", "ÑŃŅŇŊ", "n", "ñńņňŉŋ",
	"O", "ÒÓÔÕÖØŌŎŐ", "o", "òóôõöøōŏő", "OE", "Œ", "oe", "œ", "R", "ŔŖŘ", "r", "ŕŗř",
	"S", "ŚŜŞŠȘ", "s", "śŝşšſș", "SS", "ẞ", "ss", "ß", "T", "ŢŤŦȚ", "t", "ţťŧț", "Th", "Þ",
	"th", "þ", "U", "ÙÚÛÜŨŪŬŮŰŲ", "u", "ùúûüũūŭůűų", "W", "Ŵ", "w", "ŵ", "Y", "ÝŶŸ",
	"y", "ýÿŷ", "Z", "ŹŻŽ", "z", "źżž", "'", "\u2018\u2019\u201a", "\"", "\u201c\u201d\u201e",
	"-", "\u2010\u2011\u2013\u2014", "...", "\u2026", " ", "\t\u00a0",
}

// inTags has the replacement for each character in tagLetters.
var inTags = func() map[rune]string {
	out := map[rune]string{}
	for i := 0; i < len(tagLetters); i += 2 {
		for _, c := range tagLetters[i+1] {
			out[c] = tagLetters[i]
		}
	}
	return out
}()

// Clean returns a text as a tag has it, with only the characters $20 to $7E.
// A letter with an accent becomes the letter without it. Any other character
// is left out: a title can come from the header of a dump, which can have any
// bytes.
func Clean(said string) string {
	var out strings.Builder
	for _, c := range said {
		if c >= 0x20 && c < 0x7F {
			out.WriteRune(c)
		} else {
			out.WriteString(inTags[c])
		}
	}
	return out.String()
}

// TagWarnings returns a line for each text of a file with these options that
// the tags have in other characters (tools.md 12.1).
func TagWarnings(options Options) []string {
	const why = ": a tag has only the characters $20 to $7E"
	var out []string
	changed := func(what, asked, written string) {
		switch {
		case ymxr.Strip(asked) == "" || asked == written:
		case written == "":
			out = append(out, what+" is not in the tags"+why)
		default:
			out = append(out, what+" in the tags is \""+written+"\""+why)
		}
	}
	changed("the title", options.Title, Clean(Named(options.Title)))
	changed("the composer", options.Composer, Clean(Comm(options)))
	changed("the converter", options.Converter, Clean(Conv(options)))
	for i, name := range options.Names {
		if name != options.Title {
			changed(fmt.Sprintf("the name of subtune %d", i+1), name, Clean(Named(name)))
		}
	}
	return out
}
