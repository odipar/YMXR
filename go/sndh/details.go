package sndh

import (
	"fmt"
	"strings"

	"github.com/odipar/ymxr/go/ymxr"
)

// The details of a program's subtunes (doc/BINARIES.md 4.13), which the
// stub prints as a subtune starts: the author, the composer, the writer,
// the length and the notes of each, a text a subtune at the end of the
// program's data, before its relocation table.

// Notes is the flag of a note: -noteTEXT is the note of the first subtune,
// a second one that of the next.
var Notes = []string{"-note"}

// FlagDetails is flag bit 6: the program's data ends with the details of
// each subtune, which the program prints (BINARIES.md 4.13).
const FlagDetails = 64

// Credits is who made a subtune, who composed it and what wrote it, each
// empty where the input records none.
type Credits struct {
	Author   string
	Composer string
	Writer   string
}

// label is the byte before and after a label, which the stub prints in
// colour 1; the rows after the first of its paragraph are indented by its
// columns.
const label = "\x01"

// labelWide is the columns of a label, its spaces included, so the values
// of the four are in one column.
const labelWide = 10

// font is the characters $80 to $BF of the ST's font.
var font = []rune("ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥ßƒ" +
	"áíóúñÑªº¿⌐¬½¼¡«»ãõØøœŒÀÃÕ¨´†¶©®™")

// marks is the marks a word processor writes and the ST's font lacks, and
// the character of the font for each.
var marks = map[rune]rune{'\u2018': '\'', '\u2019': '\'', '\u201c': '"', '\u201d': '"',
	'\u2013': '-', '\u2014': '-', '\t': ' ', '\u00a0': ' '}

// NotesOf is the notes the flags name, a subtune each in order.
func NotesOf(args []string) []string {
	var notes []string
	for _, flag := range args {
		if strings.HasPrefix(flag, Notes[0]) {
			notes = append(notes, flag[len(Notes[0]):])
		}
	}
	return notes
}

// Credits is the credits of every subtune of the file: the composer and the
// writer named, in the letters the ST's font has, and those of the tags
// where the call names none. A converter no caller has named is left out.
func (tags Tagged) Credits(composer, writer string) []Credits {
	if composer == "" {
		composer = tags.Composer
	}
	if writer == "" && tags.Converter != Converter {
		writer = tags.Converter
	}
	credits := make([]Credits, tags.Subtunes)
	for i := range credits {
		credits[i] = Credits{Composer: composer, Writer: writer}
	}
	return credits
}

// Details is the program with the details of each subtune (BINARIES.md
// 4.13): a zero byte where the data would continue at an odd address, a
// long a subtune, the offset of its text from the first, and the texts,
// each ended by a zero byte, padded to an even length. prg has its ring's G
// words, credits are a composer and a writer a subtune, and notes a note a
// subtune, and none for each subtune past them. More notes than subtunes is
// an error.
func Details(prg, file []byte, credits []Credits, notes []string) ([]byte, error) {
	subtunes := ymxr.GetWord(prg, Header+stubSubtunesAt)
	if len(notes) > subtunes {
		return nil, fmt.Errorf("%s for %s", counted(len(notes), "note"),
			counted(subtunes, "subtune"))
	}
	core := ymxr.GetLong(prg, Header+StubCoreAt)
	out := append([]byte(nil), prg[:len(prg)-4]...)
	if len(out)&1 != 0 {
		out = append(out, 0)
	}
	at := len(out)
	out = append(out, make([]byte, 4*subtunes)...)
	for i := 0; i < subtunes; i++ {
		note := ""
		if i < len(notes) {
			note = notes[i]
		}
		ymxr.PutLong(out, at+4*i, len(out)-at)
		out = append(out, detailText(credits[i], detailLength(file, core, i), note)...)
		out = append(out, 0)
	}
	if len(out)&1 != 0 {
		out = append(out, 0)
	}
	ymxr.PutWord(out, Header+StubFlagsAt, ymxr.GetWord(out, Header+StubFlagsAt)|FlagDetails)
	ymxr.PutLong(out, PrgDataAt, len(out)-Header-ymxr.GetLong(out, 2))
	return append(out, 0, 0, 0, 0), nil
}

// DetailsMade is the bytes of the details of a program, and the subtunes of
// them with a note, for the report.
func DetailsMade(prg []byte, notes []string) string {
	text := Header + ymxr.GetLong(prg, 2)
	noted := 0
	for _, note := range notes {
		if len(detailClean(note)) > 0 {
			noted++
		}
	}
	subtunes := ymxr.GetWord(prg, Header+stubSubtunesAt)
	if ymxr.GetWord(prg, Header+StubFlagsAt)&FlagFill != 0 {
		text += 2 * subtunes
	}
	text += text & 1
	return fmt.Sprintf("%s of text, a note for %d of %s", counted(len(prg)-4-text, "byte"),
		noted, counted(subtunes, "subtune"))
}

func counted(n int, one string) string {
	if n == 1 {
		return "1 " + one
	}
	return fmt.Sprintf("%d %ss", n, one)
}

// detailText is a subtune's text: a row for each of the four the input
// records, the author only where it differs from the composer, an empty
// row, and the note.
func detailText(credits Credits, length, note string) []byte {
	var rows [][]byte
	labelled := func(name, value string) {
		text := strings.ReplaceAll(string(detailClean(value)), "\n", " ")
		if text != "" {
			rows = append(rows, []byte(fmt.Sprintf("%s%-*s%s%s", label, labelWide, name, label,
				text)))
		}
	}
	if strings.TrimSpace(string(detailClean(credits.Author))) !=
		strings.TrimSpace(string(detailClean(credits.Composer))) {
		labelled("Author:", credits.Author)
	}
	labelled("Composer:", credits.Composer)
	labelled("Writer:", credits.Writer)
	labelled("Length:", length)
	if body := detailClean(note); len(body) > 0 {
		if len(rows) > 0 {
			rows = append(rows, nil)
		}
		rows = append(rows, body)
	}
	return []byte(joinLines(rows))
}

func joinLines(rows [][]byte) string {
	lines := make([]string, len(rows))
	for i, row := range rows {
		lines[i] = string(row)
	}
	return strings.Join(lines, "\n")
}

// detailLength is how long a subtune, 0 up, plays: its seconds, a part of
// one counted as one, as the TIME tag's are; its rate; and whether it plays
// once or loops, and to which second it loops where that is past the first
// row. Empty where the subtune's image is no DTX table.
func detailLength(file []byte, core, subtune int) string {
	table := core + ymxr.GetLong(file, core+coreTableAt)
	tune := core + ymxr.GetLong(file, table+2+4*subtune)
	rate := ymxr.GetWord(file, tune+ymxr.FrameRateAt)
	at := tune + int(int32(ymxr.GetLong(file, tune+ImageAt))) +
		ymxr.GetLong(file, tune+BoundTableAt)
	if at < 0 || at+14 > len(file) || rate == 0 || string(file[at:at+3]) != "DTX" {
		return ""
	}
	rows, repeat := ymxr.GetLong(file, at+4), ymxr.GetLong(file, at+10)
	again := "loops to " + clock(repeat/rate)
	switch {
	case repeat >= rows:
		again = "once"
	case repeat == 0:
		again = "loops"
	}
	return fmt.Sprintf("%s at %d Hz, %s", clock((rows+rate-1)/rate), rate, again)
}

// clock is seconds as minutes, a colon and two digits of seconds.
func clock(seconds int) string {
	return fmt.Sprintf("%d:%02d", seconds/60, seconds%60)
}

// detailClean is a text in the ST's font, a byte a character: the printable
// ASCII, and a letter the font has past it. A tab is a space, and a
// character of neither is left out. The spaces at the end of a line, and
// the empty lines before and after the text, are left out.
func detailClean(said string) []byte {
	var out []byte
	trim := func() {
		for len(out) > 0 && out[len(out)-1] == ' ' {
			out = out[:len(out)-1]
		}
	}
	for _, c := range said {
		if plain, is := marks[c]; is {
			c = plain
		}
		switch {
		case c == '\n':
			trim()
			out = append(out, '\n')
		case c >= 0x20 && c < 0x7F:
			out = append(out, byte(c))
		default:
			for i, letter := range font {
				if letter == c {
					out = append(out, byte(0x80+i))
				}
			}
		}
	}
	trim()
	for len(out) > 0 && out[0] == '\n' {
		out = out[1:]
	}
	for len(out) > 0 && out[len(out)-1] == '\n' {
		out = out[:len(out)-1]
	}
	return out
}
