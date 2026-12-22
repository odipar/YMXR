package sndh

import (
	"fmt"
	"strings"

	"github.com/odipar/ymxr/go/ymxr"
)

// The details of the subtunes of a program (doc/BINARIES.md 4.13). The stub
// prints those of a subtune when it starts: the author, the composer, the
// writer, the length and the notes. They are one text for each subtune, at
// the end of the data of the program, before its relocation table.

// Notes is the flag for a note. The first -noteTEXT is for the first subtune,
// the second for the next, and so on.
var Notes = []string{"-note"}

// FlagDetails is flag bit 6: the data of the program ends with the details of
// each subtune, which the program prints (BINARIES.md 4.13).
const FlagDetails = 64

// Credits has who made a subtune, who composed it, and with what it was
// written. Each is empty if the input does not have it.
type Credits struct {
	Author   string
	Composer string
	Writer   string
}

// label is the byte before and after a label. The stub prints a label in
// colour 1, and indents the other rows of its paragraph to the column after
// it.
const label = "\x01"

// labelWide is the width of a label with its spaces. It is the same for all
// four, so that their values are below each other.
const labelWide = 10

// font has the characters $80 to $BF of the font of the ST.
var font = []rune("ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥ßƒ" +
	"áíóúñÑªº¿⌐¬½¼¡«»ãõØøœŒÀÃÕ¨´†¶©®™")

// marks has the characters that word processors write but the font of the ST
// lacks, each with the character that replaces it.
var marks = map[rune]rune{'\u2018': '\'', '\u2019': '\'', '\u201c': '"', '\u201d': '"',
	'\u2013': '-', '\u2014': '-', '\t': ' ', '\u00a0': ' '}

// NotesOf returns the notes in the flags, one for each subtune in order.
func NotesOf(args []string) []string {
	var notes []string
	for _, flag := range args {
		if strings.HasPrefix(flag, Notes[0]) {
			notes = append(notes, flag[len(Notes[0]):])
		}
	}
	return notes
}

// Credits returns the credits of every subtune of the file. The composer and
// the writer are those of the call, in letters that the font of the ST has,
// or else those of the tags. The default name of the converter is left out.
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

// Details returns the program with the details of each subtune added
// (BINARIES.md 4.13): for each subtune the offset of its text from the first
// of these offsets, a long, and then the texts, each ended by a zero byte. A
// zero byte comes before or after them if that is needed for an even address.
//
// In prg the size of the ring (G) is already filled in. credits has an entry
// for each subtune. notes can have fewer, but it is an error if it has more.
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

// DetailsMade returns the number of bytes in the details of a program and the
// number of subtunes with a note, for the report.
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

// detailText returns the text of a subtune: a row for each of the four values
// that the input has, an empty row, and the note. The author is left out if
// it is the same as the composer.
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

// detailLength returns how long a subtune plays, counted from 0: its length
// in seconds, rounded up as in the TIME tag, its rate, and whether it plays
// once or loops. If it does not loop to its first row, the text also has the
// second to which it loops. The result is empty if the image of the subtune
// is not a DTX table.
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

// clock returns seconds as minutes, a colon and two digits for the seconds.
func clock(seconds int) string {
	return fmt.Sprintf("%d:%02d", seconds/60, seconds%60)
}

// detailClean returns a text in the font of the ST, one byte for each
// character. It keeps the printable ASCII characters and the letters that the
// font has after them. A tab becomes a space, and other characters are left
// out. Spaces at the end of a line and empty lines before and after the text
// are left out too.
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
