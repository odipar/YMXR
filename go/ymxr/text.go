package ymxr

import (
	"strconv"
	"strings"
	"unicode"
)

// Number returns the whole number in a flag. A number that does not fit in 32
// bits is an error, as it is in the Java tree.
func Number(said string) (int, error) {
	at, err := strconv.ParseInt(said, 10, 32)
	return int(at), err
}

// Strip returns a text without the white space before and after it. White
// space is what Java's Character.isWhitespace accepts, so that both trees
// write the same name: a no-break space remains, and U+001C to U+001F are
// removed. strings.TrimSpace differs in these characters.
func Strip(said string) string {
	return strings.TrimFunc(said, func(one rune) bool {
		switch one {
		case 0x85, 0xA0, 0x2007, 0x202F:
			return false
		case 0x1C, 0x1D, 0x1E, 0x1F:
			return true
		}
		return unicode.IsSpace(one)
	})
}
