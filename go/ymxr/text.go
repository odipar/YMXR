package ymxr

import (
	"fmt"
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

// Decimal returns the decimal number in a flag, such as 2, 0.5 or 1e-2.
// strconv.ParseFloat also reads a hexadecimal number, one with an underscore,
// nan and inf. These are errors, as in the Java tree, and so is a number that
// is too large.
func Decimal(said string) (float64, error) {
	if strings.Trim(said, "0123456789.eE+-") != "" {
		return 0, fmt.Errorf("not a number: %s", said)
	}
	return strconv.ParseFloat(said, 64)
}

// Strip returns a text without the white space before and after it. It uses
// the definition of Java's Character.isWhitespace, so that both trees write
// the same name: a no-break space remains, and U+001C to U+001F are removed.
// strings.TrimSpace differs in these characters.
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
